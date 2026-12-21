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
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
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
import net.luversof.api.stock.util.StockIds;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse;

/** 보유 월배당 ETF 를 KOSPI200 총수익(분배금 재투자)과 견준다. */
@Service
public class IndexComparisonService {

  /**
   * 견줄 지수. KODEX 200TR 은 분배금을 나눠 주지 않고 다시 투자해 원주가가 곧 KOSPI200 총수익이다. 매매 · 프로필이 없어 시세 갱신이 직접
   * 등록한다(KisStockPriceUpdateService).
   */
  public static final String INDEX_SYMBOL = "278530";

  public static final String INDEX_NAME = "KODEX 200TR";

  public static final LocalDate INDEX_LISTING_DATE = LocalDate.of(2017, 11, 21);

  /** 배당소득세(지방세 포함). */
  private static final BigDecimal DIVIDEND_TAX_RATE = new BigDecimal("0.154");

  static final String KIND_COVERED_CALL = "COVERED_CALL";
  static final String KIND_REIT = "REIT";
  static final String KIND_OTHER = "OTHER";

  private static final List<Integer> PERIOD_MONTHS = List.of(1, 3, 6, 12, 24, 36, 60, 120);

  /** KODEX 200TR 상장 전 1 년. 10 년 수익률에만 쓰며 2027-11-21 부터는 필요 없다. */
  private static final List<String> INDEX_HISTORY = readIndexHistory();

  private static final ZoneId MARKET_ZONE_ID = ZoneId.of("Asia/Seoul");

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

  public IndexComparisonResponse compare(UUID userId) {
    Map<UUID, String> accountNames =
        accountRepository.findByUserId(userId).stream()
            .collect(Collectors.toMap(Account::getId, Account::getName));
    Set<UUID> profileIds =
        monthlyDividendProfileRepository.findAllByOrderByDisplayOrderAscUpdatedDateDesc().stream()
            .map(MonthlyDividendProfile::getStockItemId)
            .collect(Collectors.toCollection(HashSet::new));
    profileIds.remove(null);
    StockItem index = stockItemRepository.findBySymbol(INDEX_SYMBOL);
    if (index == null || accountNames.isEmpty() || profileIds.isEmpty()) {
      return new IndexComparisonResponse(null, List.of(), List.of(), List.of());
    }

    List<UUID> accountIds = List.copyOf(accountNames.keySet());
    Map<UUID, List<Trade>> tradesByItem =
        tradeRepository
            .findByAccountIdInAndStockItemIdIn(accountIds, List.copyOf(profileIds))
            .stream()
            .collect(Collectors.groupingBy(Trade::getStockItemId));
    tradesByItem.values().removeIf(trades -> heldQuantity(trades) <= 0);
    Set<UUID> heldIds = tradesByItem.keySet();

    Set<UUID> priceIds = new HashSet<>(heldIds);
    priceIds.add(index.getId());
    Map<UUID, List<StockDailyClosePrice>> prices =
        stockPriceService.getRawClosePricesForItems(
            StockIds.joinOrNull(priceIds), INDEX_LISTING_DATE);
    NavigableMap<LocalDate, Double> indexSeries =
        IndexComparisonCalculator.totalReturn(
            prices.getOrDefault(index.getId(), List.of()), List.of());
    if (indexSeries.isEmpty() || heldIds.isEmpty()) {
      return new IndexComparisonResponse(null, List.of(), List.of(), List.of());
    }

    Map<UUID, List<Dividend>> dividendsByItem =
        dividendRepository
            .findByAccountIdInAndStockItemIdIn(accountIds, List.copyOf(heldIds))
            .stream()
            .collect(Collectors.groupingBy(Dividend::getStockItemId));
    Map<UUID, List<MonthlyDividendPayout>> payoutsByItem =
        monthlyDividendPayoutQuery
            .findByStockItemIdInOrderByPayDateDescRecordDateDesc(heldIds)
            .stream()
            .collect(Collectors.groupingBy(MonthlyDividendPayout::getStockItemId));
    Map<UUID, Set<String>> tagsByItem =
        stockItemTagRepository.findByStockItemIdIn(heldIds).stream()
            .collect(
                Collectors.groupingBy(
                    StockItemTag::getStockItemId,
                    Collectors.mapping(StockItemTag::getTag, Collectors.toSet())));

    LocalDate asOf = indexSeries.lastKey();
    LocalDate indexPeak = IndexComparisonCalculator.peakDate(indexSeries);
    NavigableMap<LocalDate, Double> longIndexSeries =
        IndexComparisonCalculator.withHistory(
            indexSeries,
            prices.get(index.getId()).get(0).closePrice().doubleValue(),
            INDEX_HISTORY);
    List<IndexComparisonResponse.Item> items = new ArrayList<>();
    for (StockItem stockItem : stockItemRepository.findAllById(heldIds)) {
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
          IndexComparisonCalculator.totalReturn(itemPrices, payoutPoints);
      // 지수 시세가 늦으면 막 상장한 종목은 견줄 지수가 하루도 없다
      if (series.isEmpty() || series.firstKey().isAfter(asOf)) {
        continue;
      }
      LocalDate start = series.firstKey();
      BiFunction<LocalDate, LocalDate, IndexComparisonResponse.Split> splitOf =
          (from, to) -> IndexComparisonCalculator.split(itemPrices, payoutPoints, from, to);
      items.add(
          new IndexComparisonResponse.Item(
              stockItem.getSymbol(),
              stockItem.getName(),
              kind(stockItem.getName(), tagsByItem.getOrDefault(id, Set.of())),
              start,
              IndexComparisonCalculator.returnPct(series, start, asOf),
              IndexComparisonCalculator.returnPct(indexSeries, start, asOf),
              splitOf.apply(start, asOf),
              IndexComparisonCalculator.living(
                  itemPrices, netPayoutPoints, indexSeries, start, asOf),
              // 최고점이 한 달이 안 됐으면 견줄 내림이 없다
              start.isAfter(indexPeak) || indexPeak.isAfter(asOf.minusMonths(1))
                  ? null
                  : IndexComparisonCalculator.living(
                      itemPrices, netPayoutPoints, indexSeries, indexPeak, asOf),
              IndexComparisonCalculator.maxDrawdownPct(series),
              IndexComparisonCalculator.maxDrawdownPct(indexSeries.tailMap(start, true)),
              IndexComparisonCalculator.capturePct(series, indexSeries, true),
              IndexComparisonCalculator.capturePct(series, indexSeries, false),
              IndexComparisonCalculator.currentDrawdownPct(series),
              IndexComparisonCalculator.currentDrawdownPct(indexSeries.tailMap(start, true)),
              IndexComparisonCalculator.holdResult(series, indexSeries, 12),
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
              IndexComparisonCalculator.weeklyPoints(series),
              money(
                  tradesByItem.get(id),
                  dividendsByItem.getOrDefault(id, List.of()),
                  itemPrices.get(itemPrices.size() - 1).closePrice(),
                  indexSeries,
                  accountNames)));
    }
    items.sort(
        Comparator.comparing(IndexComparisonResponse.Item::kind)
            .thenComparing(item -> item.money().value(), Comparator.reverseOrder()));
    return new IndexComparisonResponse(
        asOf,
        IndexComparisonCalculator.years(indexSeries, indexSeries, (from, to) -> null),
        IndexComparisonCalculator.weeklyPoints(indexSeries),
        items);
  }

  /**
   * 같은 날 같은 돈으로 지수를 사고팔았다면(받은 배당은 지수를 그만큼 판 것으로 센다) 지금 얼마인가.
   *
   * <p>지금 보유한 계좌만 센다 - 다 판 계좌를 넣으면 판 뒤에도 가상의 지수가 계속 불어 차이가 부푼다.
   */
  static IndexComparisonResponse.Money money(
      Collection<Trade> trades,
      Collection<Dividend> dividends,
      BigDecimal currentPrice,
      NavigableMap<LocalDate, Double> index,
      Map<UUID, String> accountNames) {
    Map<UUID, Integer> quantityByAccount =
        trades.stream()
            .collect(
                Collectors.groupingBy(
                    Trade::getAccountId,
                    Collectors.summingInt(IndexComparisonService::signedQuantity)));
    quantityByAccount.values().removeIf(quantity -> quantity <= 0);
    BigDecimal paid = BigDecimal.ZERO;
    BigDecimal sold = BigDecimal.ZERO;
    BigDecimal dividendsNet = BigDecimal.ZERO;
    double indexUnits = 0;
    for (Trade trade : trades) {
      if (!quantityByAccount.containsKey(trade.getAccountId())) {
        continue;
      }
      BigDecimal gross = trade.getPrice().multiply(BigDecimal.valueOf(trade.getQuantity()));
      BigDecimal cost = nz(trade.getFee()).add(nz(trade.getTax()));
      boolean buy = trade.getType() == TradeType.BUY;
      BigDecimal amount = buy ? gross.add(cost) : gross.subtract(cost);
      if (buy) {
        paid = paid.add(amount);
      } else {
        sold = sold.add(amount);
      }
      indexUnits += (buy ? 1 : -1) * amount.doubleValue() / at(index, trade.getTradeDate());
    }
    for (Dividend dividend : dividends) {
      if (!quantityByAccount.containsKey(dividend.getAccountId())) {
        continue;
      }
      BigDecimal net =
          nz(dividend.getGrossAmount())
              .subtract(nz(dividend.getTax()))
              .subtract(nz(dividend.getFee()));
      dividendsNet = dividendsNet.add(net);
      indexUnits -= net.doubleValue() / at(index, dividend.getPayDate());
    }
    int quantity = quantityByAccount.values().stream().mapToInt(Integer::intValue).sum();
    Set<String> names = new TreeSet<>();
    quantityByAccount.keySet().forEach(id -> names.add(accountNames.getOrDefault(id, "")));
    return new IndexComparisonResponse.Money(
        List.copyOf(names),
        won(paid),
        won(sold),
        won(dividendsNet),
        won(currentPrice.multiply(BigDecimal.valueOf(quantity))),
        won(BigDecimal.valueOf(indexUnits * index.lastEntry().getValue())));
  }

  private static double at(NavigableMap<LocalDate, Double> index, Instant instant) {
    Map.Entry<LocalDate, Double> entry =
        index.floorEntry(instant.atZone(MARKET_ZONE_ID).toLocalDate());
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
