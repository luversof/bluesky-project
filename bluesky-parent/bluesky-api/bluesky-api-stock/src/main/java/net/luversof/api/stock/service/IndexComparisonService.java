package net.luversof.api.stock.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Account;
import net.luversof.api.stock.domain.Dividend;
import net.luversof.api.stock.domain.MonthlyDividendPayout;
import net.luversof.api.stock.domain.MonthlyDividendProfile;
import net.luversof.api.stock.domain.StockDailyClosePrice;
import net.luversof.api.stock.domain.StockItem;
import net.luversof.api.stock.domain.StockItemTag;
import net.luversof.api.stock.domain.Trade;
import net.luversof.api.stock.repository.AccountRepository;
import net.luversof.api.stock.repository.DividendRepository;
import net.luversof.api.stock.repository.MonthlyDividendPayoutQuery;
import net.luversof.api.stock.repository.MonthlyDividendProfileRepository;
import net.luversof.api.stock.repository.StockItemRepository;
import net.luversof.api.stock.repository.StockItemTagRepository;
import net.luversof.api.stock.repository.TradeRepository;
import net.luversof.api.stock.service.PeriodReturnCalculator.PayoutPoint;
import net.luversof.api.stock.service.analysis.StockAnalysisService;
import net.luversof.api.stock.service.tax.DividendTaxReportCalculator;
import net.luversof.api.stock.util.StockIds;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse;

/** 월배당 ETF(보유 · 미보유)를 KOSPI200 총수익(분배금 재투자)과 견준다. */
@Service
public class IndexComparisonService {

  /**
   * 견줄 지수. KODEX 200TR 은 분배금을 나눠 주지 않고 다시 투자해 원주가가 곧 KOSPI200 총수익이다. 매매 · 프로필이 없어 시세 갱신이 직접
   * 등록한다(KisStockPriceUpdateService).
   */
  public static final String INDEX_SYMBOL = "278530";

  public static final String INDEX_NAME = "KODEX 200TR";

  public static final LocalDate INDEX_LISTING_DATE = LocalDate.of(2017, 11, 21);

  /** 배당을 뺀 비교의 지수. KODEX 200 은 분배금을 나눠 주므로 원주가가 곧 배당을 뺀 KOSPI200 이다. */
  public static final String PRICE_INDEX_SYMBOL = "069500";

  public static final String PRICE_INDEX_NAME = "KODEX 200";

  /** 배당을 뺀 지수의 시세를 받는 첫날. INDEX_HISTORY 의 첫날과 같아 10 년 수익률까지 낸다. */
  public static final LocalDate PRICE_INDEX_FIRST_DATE = LocalDate.of(2016, 12, 1);

  /** 배당소득세(지방세 포함). */
  private static final BigDecimal DIVIDEND_TAX_RATE = new BigDecimal("0.154");

  static final String KIND_COVERED_CALL = "COVERED_CALL";
  static final String KIND_REIT = "REIT";
  static final String KIND_OTHER = "OTHER";

  /** 개별 주식. */
  static final String KIND_STOCK = "STOCK";

  /** 시세가 이만큼 끊긴 종목은 견줄 상대에서 뺀다. */
  private static final int STALE_DAYS = 14;

  private static final List<Integer> PERIOD_MONTHS = List.of(1, 3, 6, 12, 24, 36, 60, 120);

  /** KODEX 200TR 상장 전 1 년. 10 년 수익률에만 쓰며 2027-11-21 부터는 필요 없다. */
  private static final List<String> INDEX_HISTORY = readIndexHistory();

  private static final ZoneId MARKET_ZONE_ID = ZoneId.of("Asia/Seoul");

  private static final IndexComparisonResponse EMPTY =
      new IndexComparisonResponse(
          null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

  @Autowired private AccountRepository accountRepository;

  @Autowired private TradeRepository tradeRepository;

  @Autowired private DividendRepository dividendRepository;

  @Autowired private MonthlyDividendProfileRepository monthlyDividendProfileRepository;

  @Autowired private MonthlyDividendPayoutQuery monthlyDividendPayoutQuery;

  @Autowired private StockItemRepository stockItemRepository;

  @Autowired private StockItemTagRepository stockItemTagRepository;

  @Autowired private StockPriceService stockPriceService;

  static List<String> readIndexHistory() {
    try (var in =
        IndexComparisonService.class.getResourceAsStream(
            "/index/kospi200-total-return-before-listing.csv")) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * @param dividends false 면 종목과 지수 모두 배당을 빼고 시세만 견준다. 시작일은 배당을 더한 비교와 같다
   */
  public IndexComparisonResponse compare(UUID userId, boolean dividends) {
    Map<UUID, String> accountNames =
        accountRepository.findByUserId(userId).stream()
            .collect(Collectors.toMap(Account::getId, Account::getName));
    Set<UUID> profileIds =
        monthlyDividendProfileRepository.findAllByOrderByDisplayOrderAscUpdatedDateDesc().stream()
            .map(MonthlyDividendProfile::getStockItemId)
            .collect(Collectors.toCollection(HashSet::new));
    profileIds.remove(null);
    StockItem index =
        stockItemRepository.findBySymbol(dividends ? INDEX_SYMBOL : PRICE_INDEX_SYMBOL);
    if (index == null || accountNames.isEmpty() || profileIds.isEmpty()) {
      return EMPTY;
    }

    // 시세 5 만 줄이라 이 응답에서 가장 오래 걸리고 다른 조회와 무관하다 - 먼저 던져 둔다.
    CompletableFuture<List<MarketSeries>> marketsFuture =
        CompletableFuture.supplyAsync(() -> marketSeries(dividends));

    List<UUID> accountIds = List.copyOf(accountNames.keySet());
    Map<UUID, List<Trade>> tradesByItem =
        tradeRepository
            .findByAccountIdInAndStockItemIdIn(accountIds, List.copyOf(profileIds))
            .stream()
            .collect(Collectors.groupingBy(Trade::getStockItemId));
    tradesByItem.values().removeIf(trades -> heldQuantity(trades) <= 0);
    Set<UUID> heldIds = tradesByItem.keySet();

    Set<UUID> priceIds = new HashSet<>(profileIds);
    priceIds.add(index.getId());
    Map<UUID, List<StockDailyClosePrice>> prices =
        stockPriceService.getRawClosePricesForItems(
            StockIds.joinOrNull(priceIds), INDEX_LISTING_DATE);
    NavigableMap<LocalDate, Double> indexSeries =
        IndexComparisonCalculator.totalReturn(
            prices.getOrDefault(index.getId(), List.of()), List.of());
    if (indexSeries.isEmpty() || heldIds.isEmpty()) {
      return EMPTY;
    }
    // 지수 시세가 첫 매수보다 늦게 시작하면 그날 얼마어치 샀는지 셀 수 없다(시세 갱신이 앞을 채우기 전)
    LocalDate firstTrade =
        tradesByItem.values().stream()
            .flatMap(List::stream)
            .map(trade -> dateOf(trade.getTradeDate()))
            .min(LocalDate::compareTo)
            .orElseThrow();
    if (indexSeries.firstKey().isAfter(INDEX_LISTING_DATE)
        && indexSeries.firstKey().isAfter(firstTrade)) {
      return EMPTY;
    }

    Map<UUID, List<Dividend>> dividendsByItem =
        dividendRepository
            .findByAccountIdInAndStockItemIdIn(accountIds, List.copyOf(heldIds))
            .stream()
            .collect(Collectors.groupingBy(Dividend::getStockItemId));
    Map<UUID, List<MonthlyDividendPayout>> payoutsByItem =
        monthlyDividendPayoutQuery
            .findByStockItemIdInOrderByPayDateDescRecordDateDesc(profileIds)
            .stream()
            .collect(Collectors.groupingBy(MonthlyDividendPayout::getStockItemId));
    Map<UUID, Set<String>> tagsByItem =
        stockItemTagRepository.findByStockItemIdIn(profileIds).stream()
            .collect(
                Collectors.groupingBy(
                    StockItemTag::getStockItemId,
                    Collectors.mapping(StockItemTag::getTag, Collectors.toSet())));

    LocalDate asOf = indexSeries.lastKey();
    LocalDate indexPeak = IndexComparisonCalculator.peakDate(indexSeries);
    NavigableMap<LocalDate, Double> longIndexSeries =
        longIndexSeries(index, prices.get(index.getId()), indexSeries, dividends);
    List<IndexComparisonResponse.Item> items = new ArrayList<>();
    List<IndexComparisonResponse.Item> others = new ArrayList<>();
    List<Position> positions = new ArrayList<>();
    for (StockItem stockItem : stockItemRepository.findAllById(profileIds)) {
      UUID id = stockItem.getId();
      List<StockDailyClosePrice> itemPrices = prices.getOrDefault(id, List.of());
      if (itemPrices.isEmpty()) {
        continue;
      }
      List<MonthlyDividendPayout> payouts = payoutsByItem.getOrDefault(id, List.of());
      List<PayoutPoint> payoutPoints =
          payouts.stream()
              .map(payout ->
                  new PayoutPoint(payout.getRecordDate(), payout.getDividendAmountPerShare()))
              .toList();
      // 생활비로 쓸 수 있는 것은 세금을 뺀 배당이다. 과세 비율이 종목마다 4~100% 로 달라 세전으로 견주면 리츠가 유리해 보인다.
      List<PayoutPoint> netPayoutPoints =
          payouts.stream().map(IndexComparisonService::net).toList();
      NavigableMap<LocalDate, Double> series =
          IndexComparisonCalculator.totalReturn(itemPrices, payoutPoints, dividends);
      // 지수 시세가 늦으면 막 상장한 종목은 견줄 지수가 하루도 없다
      if (series.isEmpty() || series.firstKey().isAfter(asOf)) {
        continue;
      }
      boolean held = heldIds.contains(id);
      IndexComparisonResponse.Money money = null;
      if (held) {
        Position position =
            Position.of(
                tradesByItem.get(id),
                dividends ? dividendsByItem.getOrDefault(id, List.of()) : List.of(),
                itemPrices);
        positions.add(position);
        money = position.money(indexSeries, LocalDate.MAX, accountNames);
      }
      LocalDate start = series.firstKey();
      // 종목이 상장한 날을 지수 시세가 덮지 못하면 상장 뒤를 견준 값은 모두 비운다
      NavigableMap<LocalDate, Double> indexSinceStart =
          indexSeries.firstKey().isAfter(start)
              ? Collections.emptyNavigableMap()
              : indexSeries.tailMap(start, true);
      List<PayoutPoint> countedPayouts = dividends ? payoutPoints : List.of();
      BiFunction<LocalDate, LocalDate, IndexComparisonResponse.Split> splitOf =
          (from, to) -> IndexComparisonCalculator.split(itemPrices, countedPayouts, from, to);
      (held ? items : others)
          .add(
              new IndexComparisonResponse.Item(
                  id,
                  stockItem.getSymbol(),
                  stockItem.getName(),
                  kind(stockItem.getName(), tagsByItem.getOrDefault(id, Set.of())),
                  start,
                  IndexComparisonCalculator.returnPct(series, start, asOf),
                  IndexComparisonCalculator.returnPct(indexSeries, start, asOf),
                  splitOf.apply(start, asOf),
                  dividends
                      ? IndexComparisonCalculator.living(
                          itemPrices, netPayoutPoints, indexSeries, start, asOf)
                      : null,
                  // 최고점이 한 달이 안 됐으면 견줄 내림이 없다
                  !dividends || start.isAfter(indexPeak) || indexPeak.isAfter(asOf.minusMonths(1))
                      ? null
                      : IndexComparisonCalculator.living(
                          itemPrices, netPayoutPoints, indexSeries, indexPeak, asOf),
                  IndexComparisonCalculator.maxDrawdownPct(series),
                  IndexComparisonCalculator.maxDrawdownPct(indexSinceStart),
                  IndexComparisonCalculator.capturePct(series, indexSinceStart, true),
                  IndexComparisonCalculator.capturePct(series, indexSinceStart, false),
                  IndexComparisonCalculator.currentDrawdownPct(series),
                  IndexComparisonCalculator.currentDrawdownPct(indexSinceStart),
                  IndexComparisonCalculator.holdResult(series, indexSinceStart, 12),
                  taxableRatioPct(payouts, asOf.minusYears(1)),
                  IndexComparisonCalculator.payoutChange(
                      payoutPoints, itemPrices.get(itemPrices.size() - 1).closePrice()),
                  payouts.stream()
                      .map(MonthlyDividendPayout::getRecordDate)
                      .max(LocalDate::compareTo)
                      .orElse(null),
                  IndexComparisonCalculator.years(series, indexSeries, splitOf),
                  IndexComparisonCalculator.periods(
                      series, longIndexSeries, asOf, PERIOD_MONTHS, splitOf),
                  IndexComparisonCalculator.chartPoints(series, asOf, PERIOD_MONTHS),
                  money));
    }
    positions.addAll(outsidePositions(accountNames.keySet(), profileIds, dividends, indexSeries));
    items.sort(
        Comparator.comparing(IndexComparisonResponse.Item::kind)
            .thenComparing(item -> item.money().value(), Comparator.reverseOrder()));
    others.sort(
        Comparator.comparing(IndexComparisonResponse.Item::kind)
            .thenComparing(IndexComparisonResponse.Item::name));
    List<MarketSeries> markets =
        marketsFuture.join().stream()
            .filter(market -> !market.series().firstKey().isAfter(asOf))
            .toList();
    return new IndexComparisonResponse(
        asOf,
        IndexComparisonCalculator.years(indexSeries, indexSeries, (from, to) -> null),
        IndexComparisonCalculator.chartPoints(indexSeries, asOf, PERIOD_MONTHS),
        moneyPoints(positions, indexSeries),
        items,
        others,
        markets.stream()
            .map(market ->
                priceItem(
                    market.stockItemId(),
                    market.etf().symbol(),
                    market.etf().name(),
                    market.etf().kind(),
                    market.series(),
                    indexSeries,
                    longIndexSeries,
                    asOf,
                    null))
            .toList(),
        alternatives(positions, markets));
  }

  /** 시장 ETF 와 그 시세. */
  private record MarketSeries(
      UUID stockItemId, MarketEtf etf, NavigableMap<LocalDate, Double> series) {}

  /**
   * 시장 ETF 의 시세. 분배금 이력이 없어 총수익은 수정 종가로 센다 - 분배락만큼 앞 시세가 깎여 있어 분배금을 다시 투자한 값과 같다. 분배락 뒤에 앞 시세를 다시
   * 받는 일은 시세 갱신이 한다(KisStockPriceUpdateService).
   */
  private List<MarketSeries> marketSeries(boolean dividends) {
    Map<String, UUID> ids =
        stockItemRepository
            .findBySymbolIn(MarketEtf.ALL.stream().map(MarketEtf::symbol).toList())
            .stream()
            .collect(Collectors.toMap(StockItem::getSymbol, StockItem::getId));
    if (ids.isEmpty()) {
      return List.of();
    }
    String joined = StockIds.joinOrNull(Set.copyOf(ids.values()));
    Map<UUID, List<StockDailyClosePrice>> prices =
        dividends
            ? stockPriceService.getAdjustedClosePricesForItems(joined, MarketEtf.FIRST_DATE)
            : stockPriceService.getRawClosePricesForItems(joined, MarketEtf.FIRST_DATE);
    return MarketEtf.ALL.stream()
        .filter(etf -> ids.containsKey(etf.symbol()))
        .map(etf ->
            new MarketSeries(
                ids.get(etf.symbol()),
                etf,
                IndexComparisonCalculator.totalReturn(
                    prices.getOrDefault(ids.get(etf.symbol()), List.of()), List.of())))
        .filter(market -> !market.series().isEmpty())
        .toList();
  }

  /** 종목마다 넣고 뺀 돈이 같은 날 시장 ETF 로 갔다면 지금 얼마인지. */
  private static List<IndexComparisonResponse.Alternative> alternatives(
      List<Position> positions, List<MarketSeries> markets) {
    return markets.stream()
        .map(market ->
            new IndexComparisonResponse.Alternative(
                market.etf().symbol(),
                market.etf().name(),
                market.etf().kind(),
                positions.stream()
                    .filter(position -> !beforeIndex(position, market.series()))
                    .collect(
                        Collectors.toMap(
                            position -> position.trades().get(0).getStockItemId(),
                            position ->
                                position
                                    .money(market.series(), LocalDate.MAX, Map.of())
                                    .indexValue()))))
        .toList();
  }

  /**
   * 월배당 목록 밖의 보유 종목(money 가 있다)과, 그것과 견줄 개별 주식(시황 분석 대상, money 가 null).
   *
   * <p>shortcut: 개별 주식의 배당 이력이 없어 수정 종가의 등락만 센다(배당만큼 낮게 나온다). 배당 이력을 받게 되면 더한다.
   *
   * @param dividends 견줄 지수와 받은 배당. {@link #compare} 와 같은 지수를 써야 한 표에 놓을 수 있다
   */
  public List<IndexComparisonResponse.Item> stocks(UUID userId, boolean dividends) {
    StockItem index =
        stockItemRepository.findBySymbol(dividends ? INDEX_SYMBOL : PRICE_INDEX_SYMBOL);
    if (index == null) {
      return List.of();
    }
    List<StockDailyClosePrice> indexPrices =
        stockPriceService
            .getRawClosePricesForItems(index.getId().toString(), INDEX_LISTING_DATE)
            .getOrDefault(index.getId(), List.of());
    if (indexPrices.isEmpty()) {
      return List.of();
    }
    NavigableMap<LocalDate, Double> indexSeries =
        IndexComparisonCalculator.totalReturn(indexPrices, List.of());
    NavigableMap<LocalDate, Double> longIndexSeries =
        longIndexSeries(index, indexPrices, indexSeries, dividends);
    LocalDate asOf = indexSeries.lastKey();

    Map<UUID, String> accountNames =
        accountRepository.findByUserId(userId).stream()
            .collect(Collectors.toMap(Account::getId, Account::getName));
    Map<UUID, List<Trade>> tradesByItem =
        outsideTrades(
            accountNames.keySet(),
            monthlyDividendProfileRepository
                .findAllByOrderByDisplayOrderAscUpdatedDateDesc()
                .stream()
                .map(MonthlyDividendProfile::getStockItemId)
                .collect(Collectors.toCollection(HashSet::new)));

    Set<UUID> ids = new HashSet<>(tradesByItem.keySet());
    stockItemTagRepository
        .findByTag(StockAnalysisService.ANALYSIS_TAG)
        .forEach(tag -> ids.add(tag.getStockItemId()));
    if (ids.isEmpty()) {
      return List.of();
    }
    Map<UUID, List<StockDailyClosePrice>> prices =
        stockPriceService.getAdjustedClosePricesForItems(
            StockIds.joinOrNull(ids), MarketEtf.FIRST_DATE);
    Map<UUID, List<Dividend>> dividendsByItem =
        outsideDividends(accountNames.keySet(), tradesByItem.keySet(), dividends);
    List<IndexComparisonResponse.Item> result = new ArrayList<>();
    for (StockItem stockItem : stockItemRepository.findAllById(ids)) {
      UUID id = stockItem.getId();
      boolean held = tradesByItem.containsKey(id);
      boolean company = DividendTaxReportCalculator.grossUpEligible(stockItem.getName());
      List<StockDailyClosePrice> itemPrices = prices.getOrDefault(id, List.of());
      // 견줄 상대는 회사 주식만, 시세가 끊기지 않은 것만 쓴다
      if (itemPrices.isEmpty()
          || (!held
              && (!company
                  || itemPrices
                      .get(itemPrices.size() - 1)
                      .tradeDate()
                      .isBefore(asOf.minusDays(STALE_DAYS))))) {
        continue;
      }
      NavigableMap<LocalDate, Double> series =
          IndexComparisonCalculator.totalReturn(itemPrices, List.of());
      if (series.isEmpty() || series.firstKey().isAfter(asOf)) {
        continue;
      }
      result.add(
          priceItem(
              id,
              stockItem.getSymbol(),
              stockItem.getName(),
              company ? KIND_STOCK : kind(stockItem.getName(), Set.of()),
              series,
              indexSeries,
              longIndexSeries,
              asOf,
              held
                  ? stockMoney(
                      Position.of(
                          tradesByItem.get(id),
                          dividendsByItem.getOrDefault(id, List.of()),
                          itemPrices),
                      indexSeries,
                      accountNames)
                  : null));
    }
    result.sort(Comparator.comparing(IndexComparisonResponse.Item::name));
    return result;
  }

  /** 월배당 목록 밖에서 지금 가진 종목의 거래. */
  private Map<UUID, List<Trade>> outsideTrades(Set<UUID> accountIds, Set<UUID> profileIds) {
    Map<UUID, List<Trade>> tradesByItem =
        accountIds.stream()
            .flatMap(accountId -> tradeRepository.findByAccountId(accountId).stream())
            .filter(trade -> !profileIds.contains(trade.getStockItemId()))
            .collect(Collectors.groupingBy(Trade::getStockItemId));
    tradesByItem.values().removeIf(trades -> heldQuantity(trades) <= 0);
    return tradesByItem;
  }

  private Map<UUID, List<Dividend>> outsideDividends(
      Set<UUID> accountIds, Set<UUID> itemIds, boolean dividends) {
    return itemIds.isEmpty() || !dividends
        ? Map.of()
        : dividendRepository
            .findByAccountIdInAndStockItemIdIn(List.copyOf(accountIds), List.copyOf(itemIds))
            .stream()
            .collect(Collectors.groupingBy(Dividend::getStockItemId));
  }

  /** 손익 흐름에 더할 월배당 목록 밖의 보유 종목. 손익 표와 같게, 지수보다 먼저 산 종목은 뺀다. */
  private List<Position> outsidePositions(
      Set<UUID> accountIds,
      Set<UUID> profileIds,
      boolean dividends,
      NavigableMap<LocalDate, Double> index) {
    Map<UUID, List<Trade>> tradesByItem = outsideTrades(accountIds, profileIds);
    if (tradesByItem.isEmpty()) {
      return List.of();
    }
    Map<UUID, List<StockDailyClosePrice>> prices =
        stockPriceService.getAdjustedClosePricesForItems(
            StockIds.joinOrNull(tradesByItem.keySet()), MarketEtf.FIRST_DATE);
    Map<UUID, List<Dividend>> dividendsByItem =
        outsideDividends(accountIds, tradesByItem.keySet(), dividends);
    return tradesByItem.entrySet().stream()
        .filter(entry -> {
          List<StockDailyClosePrice> itemPrices = prices.getOrDefault(entry.getKey(), List.of());
          return !itemPrices.isEmpty() && !itemPrices.get(0).tradeDate().isAfter(index.lastKey());
        })
        .map(entry ->
            Position.of(
                entry.getValue(),
                dividendsByItem.getOrDefault(entry.getKey(), List.of()),
                prices.get(entry.getKey())))
        .filter(position -> !beforeIndex(position, index))
        .toList();
  }

  /** 코스피200 총수익 지수. 상장 전은 옛 지수 자료로 잇는다. */
  public NavigableMap<LocalDate, Double> index() {
    StockItem index = stockItemRepository.findBySymbol(INDEX_SYMBOL);
    List<StockDailyClosePrice> prices =
        index == null
            ? List.of()
            : stockPriceService
                .getRawClosePricesForItems(index.getId().toString(), INDEX_LISTING_DATE)
                .getOrDefault(index.getId(), List.of());
    return prices.isEmpty()
        ? new TreeMap<>()
        : longIndexSeries(
            index, prices, IndexComparisonCalculator.totalReturn(prices, List.of()), true);
  }

  private static boolean beforeIndex(Position position, NavigableMap<LocalDate, Double> index) {
    return position.trades().stream()
        .anyMatch(trade -> dateOf(trade.getTradeDate()).isBefore(index.firstKey()));
  }

  /** 지수 ETF 상장 전까지 이은 지수. 배당을 더한 지수는 옛 지수 자료로, 시세만의 지수는 먼저 상장한 ETF 로 잇는다. */
  private NavigableMap<LocalDate, Double> longIndexSeries(
      StockItem index,
      List<StockDailyClosePrice> indexPrices,
      NavigableMap<LocalDate, Double> indexSeries,
      boolean dividends) {
    return dividends
        ? IndexComparisonCalculator.withHistory(
            indexSeries, indexPrices.get(0).closePrice().doubleValue(), INDEX_HISTORY)
        : IndexComparisonCalculator.totalReturn(
            stockPriceService
                .getRawClosePricesForItems(index.getId().toString(), PRICE_INDEX_FIRST_DATE)
                .getOrDefault(index.getId(), List.of()),
            List.of());
  }

  /** 지수 시세보다 먼저 산 종목은 그날 지수를 얼마어치 샀는지 셀 수 없어 indexValue 를 비운다. */
  private static IndexComparisonResponse.Money stockMoney(
      Position position, NavigableMap<LocalDate, Double> index, Map<UUID, String> accountNames) {
    IndexComparisonResponse.Money money = position.money(index, LocalDate.MAX, accountNames);
    return beforeIndex(position, index)
        ? new IndexComparisonResponse.Money(
            money.accountNames(),
            money.paid(),
            money.sold(),
            money.dividends(),
            money.value(),
            null,
            money.totalPaid(),
            money.totalProfit())
        : money;
  }

  /** 분배금 이력 없이 시세만으로 세는 종목. 고점에서 내린 폭은 가진 종목만 낸다. */
  private static IndexComparisonResponse.Item priceItem(
      UUID stockItemId,
      String symbol,
      String name,
      String kind,
      NavigableMap<LocalDate, Double> series,
      NavigableMap<LocalDate, Double> indexSeries,
      NavigableMap<LocalDate, Double> longIndexSeries,
      LocalDate asOf,
      IndexComparisonResponse.Money money) {
    LocalDate start = series.firstKey();
    return new IndexComparisonResponse.Item(
        stockItemId,
        symbol,
        name,
        kind,
        start,
        IndexComparisonCalculator.returnPct(series, start, asOf),
        IndexComparisonCalculator.returnPct(longIndexSeries, start, asOf),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        money == null ? null : IndexComparisonCalculator.currentDrawdownPct(series),
        null,
        null,
        null,
        null,
        null,
        IndexComparisonCalculator.years(series, indexSeries, (from, to) -> null),
        IndexComparisonCalculator.periods(
            series, longIndexSeries, asOf, PERIOD_MONTHS, (from, to) -> null),
        IndexComparisonCalculator.chartPoints(series, asOf, PERIOD_MONTHS),
        money);
  }

  /** 처음 산 주부터 주마다, 그때까지의 내 손익과 지수를 샀다면 냈을 손익. */
  static List<IndexComparisonResponse.MoneyPoint> moneyPoints(
      List<Position> positions, NavigableMap<LocalDate, Double> index) {
    LocalDate first =
        positions.stream()
            .flatMap(position -> position.trades().stream())
            .map(trade -> dateOf(trade.getTradeDate()))
            .min(LocalDate::compareTo)
            .orElse(null);
    if (first == null) {
      return List.of();
    }
    List<IndexComparisonResponse.MoneyPoint> points = new ArrayList<>();
    for (LocalDate date : IndexComparisonCalculator.weekEnds(index)) {
      if (date.isBefore(first)) {
        continue;
      }
      // 마지막 점은 표와 같아야 한다 - 지수 시세가 늦은 날의 거래 · 시세까지 표처럼 센다
      LocalDate until = date.equals(index.lastKey()) ? LocalDate.MAX : date;
      BigDecimal profit = BigDecimal.ZERO;
      BigDecimal indexProfit = BigDecimal.ZERO;
      for (Position position : positions) {
        IndexComparisonResponse.Money money = position.money(index, until, Map.of());
        BigDecimal cash = money.sold().add(money.dividends()).subtract(money.paid());
        profit = profit.add(money.value()).add(cash);
        indexProfit = indexProfit.add(money.indexValue()).add(cash);
      }
      points.add(new IndexComparisonResponse.MoneyPoint(date, profit, indexProfit));
    }
    return points;
  }

  /**
   * 한 종목을 지금 보유한 계좌의 거래 · 배당 · 종가.
   *
   * <p>다 판 계좌를 넣으면 판 뒤에도 가상의 지수가 계속 불어 차이가 부푼다. 그 계좌의 산 금액과 손익은 종목 전체 손익에만 쓴다.
   *
   * @param totalAdjustment 보유 계좌의 손익에 더하면 종목 전체 총손익이 되는 값(다 판 계좌의 손익 + 살 때 낸 수수료)
   */
  record Position(
      List<Trade> trades,
      List<Dividend> dividends,
      NavigableMap<LocalDate, BigDecimal> prices,
      BigDecimal closedPaid,
      BigDecimal totalAdjustment) {

    static Position of(
        Collection<Trade> trades,
        Collection<Dividend> dividends,
        List<StockDailyClosePrice> closePrices) {
      Map<UUID, Integer> quantityByAccount =
          trades.stream()
              .collect(
                  Collectors.groupingBy(
                      Trade::getAccountId,
                      Collectors.summingInt(IndexComparisonService::signedQuantity)));
      quantityByAccount.values().removeIf(quantity -> quantity <= 0);
      NavigableMap<LocalDate, BigDecimal> prices = new TreeMap<>();
      closePrices.forEach(price -> prices.put(price.tradeDate(), price.closePrice()));
      BigDecimal closedPaid = BigDecimal.ZERO;
      BigDecimal totalAdjustment = BigDecimal.ZERO;
      for (Trade trade : trades) {
        if (trade.getType() == TradeType.BUY) {
          // 다른 화면의 총손익은 살 때 낸 수수료를 빼지 않는다 - 같은 이름의 값이 갈리지 않게 되돌린다
          totalAdjustment = totalAdjustment.add(cost(trade));
        }
        if (quantityByAccount.containsKey(trade.getAccountId())) {
          continue;
        }
        if (trade.getType() == TradeType.BUY) {
          closedPaid = closedPaid.add(cash(trade));
          totalAdjustment = totalAdjustment.subtract(cash(trade));
        } else {
          totalAdjustment = totalAdjustment.add(cash(trade));
        }
      }
      for (Dividend dividend : dividends) {
        if (!quantityByAccount.containsKey(dividend.getAccountId())) {
          totalAdjustment = totalAdjustment.add(cash(dividend));
        }
      }
      return new Position(
          trades.stream().filter(x -> quantityByAccount.containsKey(x.getAccountId())).toList(),
          dividends.stream().filter(x -> quantityByAccount.containsKey(x.getAccountId())).toList(),
          prices,
          closedPaid,
          totalAdjustment);
    }

    /** 수수료 · 세금까지 넣어 산 값, 또는 빼고 받은 값. */
    private static BigDecimal cash(Trade trade) {
      BigDecimal gross = trade.getPrice().multiply(BigDecimal.valueOf(trade.getQuantity()));
      return trade.getType() == TradeType.BUY
          ? gross.add(cost(trade))
          : gross.subtract(cost(trade));
    }

    private static BigDecimal cost(Trade trade) {
      return nz(trade.getFee()).add(nz(trade.getTax()));
    }

    private static BigDecimal cash(Dividend dividend) {
      return nz(dividend.getGrossAmount())
          .subtract(nz(dividend.getTax()))
          .subtract(nz(dividend.getFee()));
    }

    /** until 까지 같은 날 같은 돈으로 지수를 사고팔았다면(받은 배당은 지수를 그만큼 판 것으로 센다) 그날 얼마인가. */
    IndexComparisonResponse.Money money(
        NavigableMap<LocalDate, Double> index, LocalDate until, Map<UUID, String> accountNames) {
      BigDecimal paid = BigDecimal.ZERO;
      BigDecimal sold = BigDecimal.ZERO;
      BigDecimal dividendsNet = BigDecimal.ZERO;
      double indexUnits = 0;
      int quantity = 0;
      Set<String> names = new TreeSet<>();
      for (Trade trade : trades) {
        if (dateOf(trade.getTradeDate()).isAfter(until)) {
          continue;
        }
        boolean buy = trade.getType() == TradeType.BUY;
        BigDecimal amount = cash(trade);
        if (buy) {
          paid = paid.add(amount);
        } else {
          sold = sold.add(amount);
        }
        quantity += signedQuantity(trade);
        indexUnits += (buy ? 1 : -1) * amount.doubleValue() / at(index, trade.getTradeDate());
        names.add(accountNames.getOrDefault(trade.getAccountId(), ""));
      }
      for (Dividend dividend : dividends) {
        if (dateOf(dividend.getPayDate()).isAfter(until)) {
          continue;
        }
        BigDecimal net = cash(dividend);
        dividendsNet = dividendsNet.add(net);
        indexUnits -= net.doubleValue() / at(index, dividend.getPayDate());
      }
      Map.Entry<LocalDate, BigDecimal> price = prices.floorEntry(until);
      Map.Entry<LocalDate, Double> indexPrice = index.floorEntry(until);
      BigDecimal value =
          (price != null ? price : prices.firstEntry())
              .getValue()
              .multiply(BigDecimal.valueOf(quantity));
      return new IndexComparisonResponse.Money(
          List.copyOf(names),
          won(paid),
          won(sold),
          won(dividendsNet),
          won(value),
          won(
              BigDecimal.valueOf(
                  indexUnits * (indexPrice != null ? indexPrice : index.firstEntry()).getValue())),
          won(paid.add(closedPaid)),
          won(value.add(sold).add(dividendsNet).subtract(paid).add(totalAdjustment)));
    }
  }

  private static LocalDate dateOf(Instant instant) {
    return instant.atZone(MARKET_ZONE_ID).toLocalDate();
  }

  private static double at(NavigableMap<LocalDate, Double> index, Instant instant) {
    Map.Entry<LocalDate, Double> entry = index.floorEntry(dateOf(instant));
    return (entry != null ? entry : index.firstEntry()).getValue();
  }

  static String kind(String name, Set<String> tags) {
    if (tags.contains("리츠")) {
      return KIND_REIT;
    }
    return tags.contains("커버드콜") || (name != null && name.contains("커버드콜"))
        ? KIND_COVERED_CALL
        : KIND_OTHER;
  }

  /** 배당소득세를 뺀 주당 분배금. 과세표준을 모르면 그대로 둔다. */
  static PayoutPoint net(MonthlyDividendPayout payout) {
    BigDecimal amount = payout.getDividendAmountPerShare();
    return new PayoutPoint(
        payout.getRecordDate(),
        amount == null
            ? null
            : amount.subtract(nz(payout.getTaxableBasePerShare()).multiply(DIVIDEND_TAX_RATE)));
  }

  private static BigDecimal taxableRatioPct(List<MonthlyDividendPayout> payouts, LocalDate after) {
    BigDecimal amount = BigDecimal.ZERO;
    BigDecimal taxable = BigDecimal.ZERO;
    for (MonthlyDividendPayout payout : payouts) {
      if (payout.getRecordDate().isAfter(after) && payout.getTaxableBasePerShare() != null) {
        amount = amount.add(nz(payout.getDividendAmountPerShare()));
        taxable = taxable.add(payout.getTaxableBasePerShare());
      }
    }
    return amount.signum() == 0
        ? null
        : taxable.multiply(BigDecimal.valueOf(100)).divide(amount, 1, RoundingMode.HALF_UP);
  }

  private static int heldQuantity(List<Trade> trades) {
    return trades.stream().mapToInt(IndexComparisonService::signedQuantity).sum();
  }

  private static int signedQuantity(Trade trade) {
    return trade.getType() == TradeType.BUY ? trade.getQuantity() : -trade.getQuantity();
  }

  private static BigDecimal nz(BigDecimal value) {
    return value != null ? value : BigDecimal.ZERO;
  }

  private static BigDecimal won(BigDecimal value) {
    return value.setScale(0, RoundingMode.HALF_UP);
  }
}
