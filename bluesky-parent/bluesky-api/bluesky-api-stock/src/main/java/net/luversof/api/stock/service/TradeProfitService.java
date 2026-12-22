package net.luversof.api.stock.service;

import static net.luversof.api.stock.util.StockMath.nz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.luversof.boot.exception.BlueskyException;
import net.luversof.api.stock.constant.StockErrorCode;
import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Account;
import net.luversof.api.stock.domain.Dividend;
import net.luversof.api.stock.domain.StockDailyClosePrice;
import net.luversof.api.stock.domain.StockItem;
import net.luversof.api.stock.domain.StockRawClose;
import net.luversof.api.stock.domain.Trade;
import net.luversof.api.stock.domain.TradeProfit;
import net.luversof.api.stock.service.strategy.ProfitCalculator;
import net.luversof.api.stock.web.dto.request.DividendSearchRequest;
import net.luversof.api.stock.web.dto.request.TradeProfitRequest;
import net.luversof.api.stock.web.dto.request.TradeProfitRequestType;
import net.luversof.api.stock.web.dto.request.TradeSearchRequest;
import net.luversof.api.stock.web.dto.response.HoldingsSnapshotItem;
import net.luversof.api.stock.web.dto.response.StockPriceHistoryPoint;
import net.luversof.api.stock.web.dto.response.TradeProfitPeriodSummary;
import net.luversof.api.stock.web.dto.response.TradeProfitTimeSeriesPoint;
import net.luversof.api.stock.web.dto.response.TradeProfitTimeSeriesResult;
import net.luversof.api.stock.web.dto.response.TradeProfitTimeSeriesSummary;
import net.luversof.api.stock.web.dto.response.TradeProfitYearlySummary;
import net.luversof.api.stock.web.dto.response.TradeResponse;
import net.luversof.api.stock.web.support.RequestZoneUtil;
import net.luversof.core.calendar.KrxTradingDays;

/** 통합 주식 손익 계산 서비스 실현손익(매매손익)과 미실현손익(보유손익)을 하나의 객체로 제공 */
@Service
public class TradeProfitService {

  private static final Logger log = LoggerFactory.getLogger(TradeProfitService.class);
  private static final BigDecimal MIN_CORPORATE_ACTION_FACTOR = BigDecimal.valueOf(2);
  private static final BigDecimal CORPORATE_ACTION_FACTOR_TOLERANCE = new BigDecimal("0.15");

  private final AccountService accountService;
  private final TradeService tradeService;
  private final StockPriceService stockPriceService;
  private final ProfitCalculator profitCalculator;
  private final StockItemService stockItemService;
  private final DividendService dividendService;

  public TradeProfitService(
      AccountService accountService,
      TradeService tradeService,
      StockPriceService stockPriceService,
      ProfitCalculator profitCalculator,
      StockItemService stockItemService,
      DividendService dividendService) {
    this.accountService = accountService;
    this.tradeService = tradeService;
    this.stockPriceService = stockPriceService;
    this.profitCalculator = profitCalculator;
    this.stockItemService = stockItemService;
    this.dividendService = dividendService;
  }

  public List<TradeProfit> calculateProfit(TradeProfitRequest request) {
    // 거래 조회 규칙(요청 유형별 조회 · 소유권 검사 · 빈 사용자 처리)은 loadAllTrades 하나에 있다.
    // 2026-09-08 까지 여기 46 줄이 그 메서드와 같은 스위치를 한 번 더 갖고 있었다(공통 블록 23 개).
    // 기간 요청이 있더라도 평단가 계산을 위해 전체 거래를 읽는다.
    List<Trade> tradeList = loadAllTrades(request);

    // 그룹별로 기본 손익 계산
    List<TradeProfit> base =
        switch (request.getGroupBy()) {
          case ACCOUNT_AND_STOCKITEM -> calculateProfitByAccountAndStock(tradeList, request);
          case STOCKITEM -> calculateProfitByStock(tradeList, request);
        };

    return base;
  }

  /** 현재가가 필요한 경로(기간 미지정)에서만 종목별 최신 종가를 일괄 조회한다. */
  private Map<UUID, StockDailyClosePrice> loadLatestPricesIfNeeded(
      List<Trade> tradeList, TradeProfitRequest request) {
    if (request.hasDateRange() || tradeList == null || tradeList.isEmpty()) {
      return Map.of();
    }
    return stockPriceService.getLatestPrices(
        tradeList.stream().map(Trade::getStockItemId).filter(Objects::nonNull).toList());
  }

  /** accountId+stockItemId별 통합 손익 통계 (실현손익 + 미실현손익) */
  public List<TradeProfit> calculateProfitByAccountAndStock(
      List<Trade> tradeList, TradeProfitRequest request) {
    Map<String, List<Trade>> grouped =
        tradeList.stream()
            .collect(Collectors.groupingBy(t -> t.getAccountId() + "-" + t.getStockItemId()));
    List<TradeProfit> result = new ArrayList<>();

    // 기간 미지정(현재 보유 현황) 경로에서만 현재가가 필요하다. 그룹마다 1건씩 조회하면
    // 종목 수만큼 DB 왕복이 생기므로(실측: 스택 샘플의 다수가 이 조회) 한 번에 받아 둔다.
    var latestPrices = loadLatestPricesIfNeeded(tradeList, request);

    for (List<Trade> group : grouped.values()) {
      Trade first = group.get(0);
      UUID accountId = first.getAccountId();
      UUID stockItemId = first.getStockItemId();

      TradeProfit profit =
          profitCalculator.calculate(group, request, stockPriceService, latestPrices);
      // 기간 조회면 그 기간에 활동(실현손익·매도·매수)이 있던 줄만, 아니면 빈 줄만 뺀다.
      if (request.hasDateRange() ? hadActivityInRange(profit) : !isEmptyProfit(profit)) {
        result.add(profit);
      }
    }
    // 이 목록은 groupingBy 가 만든 HashMap 의 values() 순서로 쌓인다. 같은 입력이면 재현되지만
    // 뜻이 없는 순서라, 계좌 하나만 늘어도 전체가 뒤섞인다. 같은 서비스의 다른 목록은 모두 정렬해서
    // 내보낸다(보유 스냅샷·시계열·거래 목록). 거래 목록에는 그 이유가 이미 적혀 있다 - 받는 쪽이
    // 페이지로 자르면 같은 행이 두 페이지에 나오거나 빠질 수 있다.
    //
    // 업무상 순위를 주장하지 않는 키(종목 -> 계좌)로만 고정한다. 화면은 각자 필요한 기준으로 다시
    // 정렬하므로(실측: 소비하는 컨트롤러 5 곳이 모두 자체 정렬한다) 표시 순서는 바뀌지 않는다.
    result.sort(
        Comparator.comparing(
                TradeProfit::getStockItemId,
                Comparator.nullsLast(Comparator.comparing(UUID::toString)))
            .thenComparing(
                TradeProfit::getAccountId,
                Comparator.nullsLast(Comparator.comparing(UUID::toString))));
    return result;
  }

  /**
   * 한 종목의 거래를 계좌별로 계산한 뒤 하나로 합친다.
   *
   * <p>합계 항목(금액·수량·손익)은 단순 합, 평단은 수량 가중 평균이다. 전량 매도해 잔량이 0 인 계좌는 가중치 0 이라 평단에 영향을 주지 않는다 — 이것이 계좌를
   * 합쳐 한 번에 WMA 를 돌리는 것과 다른 점이다.
   */
  private TradeProfit mergeByAccount(
      List<Trade> group, TradeProfitRequest request, Map<UUID, StockDailyClosePrice> latestPrices) {
    Map<UUID, List<Trade>> byAccount =
        group.stream()
            .collect(
                Collectors.groupingBy(
                    Trade::getAccountId, LinkedHashMap::new, Collectors.toList()));
    if (byAccount.size() <= 1) {
      return profitCalculator.calculate(group, request, stockPriceService, latestPrices);
    }

    List<TradeProfit> parts = new ArrayList<>();
    for (List<Trade> accountTrades : byAccount.values()) {
      parts.add(
          profitCalculator.calculate(accountTrades, request, stockPriceService, latestPrices));
    }

    TradeProfit merged = new TradeProfit();
    merged.setStockItemId(group.get(0).getStockItemId());
    merged.setTotalBuyAmount(sum(parts, TradeProfit::getTotalBuyAmount));
    merged.setTotalBuyCost(sum(parts, TradeProfit::getTotalBuyCost));
    merged.setTotalBuyFee(sum(parts, TradeProfit::getTotalBuyFee));
    merged.setTotalSellAmount(sum(parts, TradeProfit::getTotalSellAmount));
    merged.setTotalSellProceeds(sum(parts, TradeProfit::getTotalSellProceeds));
    merged.setTotalSellFee(sum(parts, TradeProfit::getTotalSellFee));
    merged.setTotalSellTax(sum(parts, TradeProfit::getTotalSellTax));
    merged.setRealizedProfit(sum(parts, TradeProfit::getRealizedProfit));
    merged.setRealizedProfitNet(sum(parts, TradeProfit::getRealizedProfitNet));
    merged.setEvaluationAmount(sum(parts, TradeProfit::getEvaluationAmount));
    merged.setEvaluationProfit(sum(parts, TradeProfit::getEvaluationProfit));
    merged.setEvaluationProfitNet(sum(parts, TradeProfit::getEvaluationProfitNet));
    merged.setTotalProfit(sum(parts, TradeProfit::getTotalProfit));
    merged.setTotalProfitNet(sum(parts, TradeProfit::getTotalProfitNet));

    int holdingQuantity = 0;
    int totalSellQuantity = 0;
    for (TradeProfit part : parts) {
      holdingQuantity += part.getHoldingQuantity();
      totalSellQuantity += part.getTotalSellQuantity();
    }
    merged.setHoldingQuantity(holdingQuantity);
    merged.setTotalSellQuantity(totalSellQuantity);
    merged.setAverageBuyPrice(
        weighted(parts, TradeProfit::getAverageBuyPrice, TradeProfit::getHoldingQuantity));
    merged.setAverageBuyPriceNet(
        weighted(parts, TradeProfit::getAverageBuyPriceNet, TradeProfit::getHoldingQuantity));
    merged.setAverageSellPrice(
        weighted(parts, TradeProfit::getAverageSellPrice, TradeProfit::getTotalSellQuantity));
    merged.setAverageSellPriceNet(
        weighted(parts, TradeProfit::getAverageSellPriceNet, TradeProfit::getTotalSellQuantity));

    for (TradeProfit part : parts) {
      if (part.getCurrentPrice() != null) {
        merged.setCurrentPrice(part.getCurrentPrice());
        merged.setCurrentPriceDate(part.getCurrentPriceDate());
        merged.setCurrentPriceUpdatedAt(part.getCurrentPriceUpdatedAt());
        break;
      }
    }
    return merged;
  }

  private static BigDecimal sum(List<TradeProfit> parts, Function<TradeProfit, BigDecimal> getter) {
    BigDecimal total = BigDecimal.ZERO;
    boolean any = false;
    for (TradeProfit part : parts) {
      BigDecimal value = getter.apply(part);
      if (value != null) {
        total = total.add(value);
        any = true;
      }
    }
    return any ? total : null;
  }

  /**
   * 수량 가중 평균. 가중치 합이 0 이면(전량 매도 등) 0 을 준다 — 계산기가 보유 0 일 때 0 을 주므로 그쪽에 맞춘다(null 을 주면 계좌별 경로와 달라져
   * 화면에서 빈칸이 된다).
   */
  static BigDecimal weighted(
      List<TradeProfit> parts,
      Function<TradeProfit, BigDecimal> priceGetter,
      ToIntFunction<TradeProfit> quantityGetter) {
    BigDecimal weightedSum = BigDecimal.ZERO;
    long quantitySum = 0;
    for (TradeProfit part : parts) {
      BigDecimal price = priceGetter.apply(part);
      int quantity = quantityGetter.applyAsInt(part);
      if (price == null || quantity <= 0) {
        continue;
      }
      weightedSum = weightedSum.add(price.multiply(BigDecimal.valueOf(quantity)));
      quantitySum += quantity;
    }
    if (quantitySum == 0) {
      return BigDecimal.ZERO;
    }
    // 스케일 10 은 의도적이다. 계좌별로 이미 2자리로 반올림된 평단을 다시 평균 내므로,
    // 여기서 2자리로 또 자르면 (평단 x 수량) 합이 계좌별 합계와 원 단위로 어긋난다.
    return weightedSum.divide(BigDecimal.valueOf(quantitySum), 10, RoundingMode.HALF_UP);
  }

  /** 종목 id -> 종목(태그 없이 한 번에 읽는다 - 손익 · 시뮬레이션 경로는 심볼 / 이름만 쓴다). */
  private Map<UUID, StockItem> loadStockItemMap(Collection<UUID> stockItemIds) {
    Map<UUID, StockItem> stockItemMap = new HashMap<>();
    stockItemService
        .findAllByIdWithoutTags(stockItemIds)
        .forEach(si -> stockItemMap.put(si.getId(), si));
    return stockItemMap;
  }

  /**
   * 종목 식별 키 - 같은 종목이 여러 stockItemId 로 들어와도 하나로 본다(심볼 -> 이름 -> id 순). 손익의 종목 묶음과 시계열 시뮬레이션이 같은 키를
   * 쓴다(예전엔 두 곳에 같은 식이 따로 있었다 - 2026-10-22 정리). 이름은 앞뒤 공백만 걷는다(2026-01-17 데이터 불일치 대응).
   */
  static String stockKey(StockItem stockItem, UUID stockItemId) {
    if (stockItem != null) {
      if (stockItem.getSymbol() != null && !stockItem.getSymbol().isBlank()) {
        return "S:" + stockItem.getSymbol();
      }
      if (stockItem.getName() != null && !stockItem.getName().isBlank()) {
        return "N:" + stockItem.getName().trim();
      }
    }
    return "I:" + stockItemId;
  }

  /**
   * stockItemId별 통합 손익 통계 (accountId 무시, 실현손익 + 미실현손익) StockItem Symbol이 같으면 통합하여 계산 (중복 데이터 보정)
   */
  public List<TradeProfit> calculateProfitByStock(
      List<Trade> tradeList, TradeProfitRequest request) {
    // 1. StockItem 정보 조회 (Symbol 기준 병합을 위해)
    Map<UUID, StockItem> stockItemMap =
        loadStockItemMap(tradeList.stream().map(Trade::getStockItemId).collect(Collectors.toSet()));

    // 2. 그룹핑 (Symbol -> Name -> ID 순으로 식별)
    Map<String, List<Trade>> grouped =
        tradeList.stream()
            .collect(
                Collectors.groupingBy(
                    t -> stockKey(stockItemMap.get(t.getStockItemId()), t.getStockItemId())));

    List<TradeProfit> result = new ArrayList<>();

    // 위와 같은 이유로 현재가는 한 번에 받아 둔다.
    var latestPrices = loadLatestPricesIfNeeded(tradeList, request);

    for (List<Trade> group : grouped.values()) {
      if (group.isEmpty()) continue;

      // 대표 ID 사용 (첫번째 Trade의 StockItemId)
      UUID stockItemId = group.get(0).getStockItemId();

      // 계좌를 합쳐 WMA 를 한 번 돌리면, 이미 전량 매도한 계좌의 매입가가 남아 있는 보유분의
      // 평단에 섞인다. 그러면 같은 화면의 계좌별 합계와 종목별 합계가 어긋난다
      // (실측: 잔여원가가 계좌별로 계산한 값과 0.028% 어긋났다 — 다계좌 보유 2종목에서 발생).
      // 계좌별로 계산한 뒤 합쳐야 "지금 들고 있는 수량을 실제로 얼마에 샀는지"가 된다.
      TradeProfit profit = mergeByAccount(group, request, latestPrices);
      // 기간 조회면 그 기간에 활동(실현손익·매도·매수)이 있던 줄만, 아니면 빈 줄만 뺀다.
      if (request.hasDateRange() ? hadActivityInRange(profit) : !isEmptyProfit(profit)) {
        result.add(profit);
      }
    }
    return result;
  }

  /**
   * 기간 조회에서 그 줄을 남길지. 실현손익이 있거나 매도·매수가 하나라도 있었으면 남긴다 &mdash; 기간 안에 아무 일도 없던 보유 줄은 뺀다(그 줄의 평가손익은 기간의
   * 성과가 아니다).
   *
   * <p>2026-09-08 까지 이 판정이 계좌·종목 집계와 종목 집계에 17 줄씩 두 벌 있었다.
   */
  private static boolean hadActivityInRange(TradeProfit profit) {
    boolean hasProfit = profit.getRealizedProfit().compareTo(BigDecimal.ZERO) != 0;
    boolean hasSell =
        profit.getTotalSellAmount() != null
            && profit.getTotalSellAmount().compareTo(BigDecimal.ZERO) > 0;
    boolean hasBuy =
        profit.getTotalBuyAmount() != null
            && profit.getTotalBuyAmount().compareTo(BigDecimal.ZERO) > 0;
    return hasProfit || hasSell || hasBuy;
  }

  private boolean isEmptyProfit(TradeProfit profit) {
    return profit.getHoldingQuantity() == 0
        && profit.getTotalSellQuantity() == 0
        && (profit.getTotalBuyAmount() == null
            || profit.getTotalBuyAmount().compareTo(BigDecimal.ZERO) == 0);
  }

  /**
   * 시간 시계열 집계: 전체 거래 내역을 바탕으로 Rolling WMA 계산을 수행한 후, 요청된 기간(start ~ end)에 해당하는 일별 누적 실현손익 스냅샷을
   * 반환합니다.
   */
  public static class WmaState {
    /** 평가용 보유 수량. 일반적으로 rawQuantity와 같고, 정수 배 분할/병합 추정 시에만 환산됩니다. */
    private BigDecimal quantity = BigDecimal.ZERO;

    /** 실제 정수 주식 수량 (전량 매도 여부 판단용) */
    private long rawQuantity = 0;

    private BigDecimal totalCost = BigDecimal.ZERO;
    private BigDecimal totalCostNet = BigDecimal.ZERO;
    private UUID stockItemId;

    /** 그날의 실제 주식 수(원주가 평가용). 분할 · 병합이 있던 날 배율을 곱한다 - RawValuation. */
    private BigDecimal rawShares = BigDecimal.ZERO;

    /** 스냅샷 캡처 때만: 그 날 평가에 쓴 원주가(원주가로 평가하지 않는 종목은 null). 시계열과 스냅샷이 같은 값을 내게 한다. */
    private BigDecimal capturedRawClose;

    public BigDecimal getQuantity() {
      return quantity;
    }

    public BigDecimal getRawShares() {
      return rawShares;
    }

    public void setRawShares(BigDecimal rawShares) {
      this.rawShares = rawShares;
    }

    public BigDecimal getCapturedRawClose() {
      return capturedRawClose;
    }

    public void setCapturedRawClose(BigDecimal capturedRawClose) {
      this.capturedRawClose = capturedRawClose;
    }

    public void setQuantity(BigDecimal quantity) {
      this.quantity = quantity;
    }

    public long getRawQuantity() {
      return rawQuantity;
    }

    public void setRawQuantity(long rawQuantity) {
      this.rawQuantity = rawQuantity;
    }

    public BigDecimal getTotalCost() {
      return totalCost;
    }

    public void setTotalCost(BigDecimal totalCost) {
      this.totalCost = totalCost;
    }

    public BigDecimal getTotalCostNet() {
      return totalCostNet;
    }

    public void setTotalCostNet(BigDecimal totalCostNet) {
      this.totalCostNet = totalCostNet;
    }

    public UUID getStockItemId() {
      return stockItemId;
    }

    public void setStockItemId(UUID stockItemId) {
      this.stockItemId = stockItemId;
    }

    /** 보유 스냅샷 캡처용 얕은 복사(필드가 모두 불변 타입이라 이것으로 충분). */
    private WmaState copy() {
      WmaState c = new WmaState();
      c.quantity = this.quantity;
      c.rawQuantity = this.rawQuantity;
      c.totalCost = this.totalCost;
      c.totalCostNet = this.totalCostNet;
      c.stockItemId = this.stockItemId;
      c.rawShares = this.rawShares;
      c.capturedRawClose = this.capturedRawClose;
      return c;
    }
  }

  private static final Set<String> SUPPORTED_GRANULARITIES =
      Set.of("DAILY", "WEEKLY", "MONTHLY", "AUTO");

  /**
   * 모르는 granularity 는 거절한다.
   *
   * <p>예전에는 인식 못 하는 값이 조용히 일별 원본으로 떨어졌다. 일별은 가장 무거운 응답이라 오타 하나가 응답 30 배·시간 2.7 배를 냈다(실측: AUTO
   * 51.6KB/29.4ms vs 오타 N.5KB/79.1ms). 시뮬레이션을 돌리기 전에 끊는다. 값을 아예 주지 않는 경우는 종전대로 일별이다.
   */
  private static void assertSupportedGranularity(String granularity) {
    if (granularity == null || granularity.isBlank()) {
      return;
    }
    if (!SUPPORTED_GRANULARITIES.contains(granularity.trim().toUpperCase(Locale.ROOT))) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST,
          "Unsupported granularity: " + granularity);
    }
  }

  private static final Set<String> SUPPORTED_BREAKDOWNS = Set.of("AUTO", "MONTH", "YEAR");

  /**
   * 모르는 breakdown 은 거절한다 &mdash; granularity 와 같은 규칙.
   *
   * <p>실측 2026-09-11: {@code granularity=BOGUS} 는 400 인데 {@code breakdown=BOGUS} 는 <b>200 에 달 단위 9
   * 행</b>이었다 (같은 요청의 {@code breakdown=123} 도 마찬가지). 호출자는 해 단위를 달라고 적었다고 믿는데 달 단위가 오고, 오타는 끝까지 드러나지
   * 않는다. 값을 아예 주지 않는 경우는 종전대로 "쪼개지 않음" 이다.
   */
  private static void assertSupportedBreakdown(String breakdown) {
    if (breakdown == null || breakdown.isBlank()) {
      return;
    }
    if (!SUPPORTED_BREAKDOWNS.contains(breakdown.trim().toUpperCase(Locale.ROOT))) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST, "Unsupported breakdown: " + breakdown);
    }
  }

  public List<TradeProfitTimeSeriesPoint> aggregateTimeSeries(
      TradeProfitRequest request, String granularity) {
    assertSupportedGranularity(granularity);
    return applyGranularity(
        simulateDailySeries(request, null, null, null, null, null),
        granularity,
        request.resolveZoneId());
  }

  /**
   * 시리즈와 기간 요약(TWR/손익 등)을 한 번의 시뮬레이션으로 함께 계산한다.
   *
   * <p>예전에는 화면이 시리즈용과 요약용으로 각각 호출해 같은 시뮬레이션(전체 거래 이력)을 두 번 돌렸다. 요약은 다운샘플 이전의 일별 시리즈로 계산해야
   * 정확하므로(주/월봉으로 TWR을 계산하면 틀림) 여기서 함께 만들어 돌려준다.
   */
  public TradeProfitTimeSeriesResult aggregateTimeSeriesWithSummary(
      TradeProfitRequest request, String granularity) {
    return aggregateTimeSeriesWithSummary(request, granularity, null);
  }

  /**
   * @param breakdown 기간을 쪼개는 단위 &mdash; {@code AUTO} · {@code MONTH} · {@code YEAR}. 없으면 쪼개지 않는다(기존
   *     화면의 응답 크기를 그대로 둔다).
   */
  public TradeProfitTimeSeriesResult aggregateTimeSeriesWithSummary(
      TradeProfitRequest request, String granularity, String breakdown) {
    assertSupportedGranularity(granularity);
    assertSupportedBreakdown(breakdown);
    ZoneId zoneId = request.resolveZoneId();
    // 시작일을 주지 않은 조회('전체' 기간)는 이력 맨 앞부터다. 이때 첫 지점은 '이전부터 있던 상태'가
    // 아니라 그날 처음 생긴 자산이므로, 기초를 0 으로 잡아야 첫날의 손익과 원금이 집계에 들어간다
    // (실측: 첫 매수일의 손익과 원금이 '전체' 합계에서 통째로 빠져 있었다.
    //  기간을 2009-01-01 처럼 명시하면 시리즈 앞에 0 인 날이 들어와 값이 맞는 것과 대비된다).
    boolean fullHistory = request.getStartDate() == null;
    // 시작일을 준 조회는 하루 앞(시작 전날)부터 돌려 그날 마감을 기초로 쓴다(2026-11-02 사용자 결정). 첫 지점을 기초로 삼으면 시작일의
    // 등락 · 매매가 요약에서 빠져, 매도일 >= 시작으로 세는 다른 화면의 기간 집계와 하루 어긋났다. 시리즈 · 쪼갬 표에는 시작일부터만 낸다.
    LocalDate outputStart =
        fullHistory ? null : request.getStartDate().atZone(zoneId).toLocalDate();
    List<TradeProfitTimeSeriesPoint> withOpening =
        simulateDailySeries(
            fullHistory ? request : withStartDate(request, outputStart.minusDays(1), zoneId),
            null,
            null,
            null,
            null,
            null);
    List<TradeProfitTimeSeriesPoint> dailySeries =
        fullHistory ? withOpening : fromDate(withOpening, outputStart, zoneId);
    List<TradeProfitPeriodSummary> periodBreakdown =
        breakdown == null || breakdown.isBlank()
            ? List.of()
            : withoutBucketsBefore(
                summarizeByPeriod(
                    withOpening,
                    zoneId,
                    fullHistory,
                    resolveBreakdownUnit(dailySeries, zoneId, breakdown)),
                outputStart);
    List<TradeProfitYearlySummary> yearly = new ArrayList<>();
    for (TradeProfitPeriodSummary row :
        withoutBucketsBefore(
            summarizeByPeriod(withOpening, zoneId, fullHistory, "YEAR"), outputStart)) {
      yearly.add(
          new TradeProfitYearlySummary(
              Integer.parseInt(row.label()),
              row.fromDate(),
              row.toDate(),
              row.complete(),
              row.summary()));
    }
    return new TradeProfitTimeSeriesResult(
        applyGranularity(dailySeries, granularity, zoneId),
        summarizeSeries(withOpening, zoneId, fullHistory),
        yearly,
        periodBreakdown);
  }

  /** 시작일만 바꾼 요청 복사본(나머지 필터 · 존 · 끝날은 그대로). */
  private static TradeProfitRequest withStartDate(
      TradeProfitRequest request, LocalDate startDate, ZoneId zoneId) {
    TradeProfitRequest copy = new TradeProfitRequest();
    org.springframework.beans.BeanUtils.copyProperties(request, copy);
    copy.setStartDate(startDate.atStartOfDay(zoneId).toInstant());
    return copy;
  }

  /** 그 날짜부터의 지점만. */
  static List<TradeProfitTimeSeriesPoint> fromDate(
      List<TradeProfitTimeSeriesPoint> series, LocalDate from, ZoneId zoneId) {
    return series.stream().filter(point -> !pointDate(point, zoneId).isBefore(from)).toList();
  }

  /**
   * 기초로만 붙인 시작 전날을 쪼갬 표에서 걷어낸다 - 그날이 홀로 만든 구간(끝이 시작일 전)은 빼고, 같은 구간에 들었으면 시작을 시작일로 되돌린다. 그대로 두면 2 일
   * 시작 조회의 그 달이 1 일부터 덮은 "온전한 달" 로 나온다.
   */
  static List<TradeProfitPeriodSummary> withoutBucketsBefore(
      List<TradeProfitPeriodSummary> rows, LocalDate from) {
    if (from == null) {
      return rows;
    }
    List<TradeProfitPeriodSummary> result = new ArrayList<>();
    for (TradeProfitPeriodSummary row : rows) {
      if (row.toDate() != null && row.toDate().isBefore(from)) {
        continue;
      }
      if (row.fromDate() != null && row.fromDate().isBefore(from)) {
        boolean monthly = "MONTH".equals(row.unit());
        row =
            new TradeProfitPeriodSummary(
                row.unit(),
                row.label(),
                from,
                row.toDate(),
                row.toDate() != null && coversWholeBucket(from, row.toDate(), monthly),
                row.summary());
      }
      result.add(row);
    }
    return result;
  }

  /**
   * 연도별 성과. 각 연도 구간의 앞에 전년도 마지막 지점을 기초로 붙여 계산한다. 그래야 연초 첫날의 수익률이 빠지지 않고, 기초 평가액이 전년도 종가가 되어 연 단위
   * 비교가 맞는다.
   */
  // summarizeSeries 와 같은 이유로 static + package-private.
  static List<TradeProfitYearlySummary> summarizeByYear(
      List<TradeProfitTimeSeriesPoint> dailySeries, ZoneId zoneId, boolean fullHistory) {
    List<TradeProfitYearlySummary> result = new ArrayList<>();
    for (TradeProfitPeriodSummary period :
        summarizeByPeriod(dailySeries, zoneId, fullHistory, "YEAR")) {
      result.add(
          new TradeProfitYearlySummary(
              Integer.parseInt(period.label()),
              period.fromDate(),
              period.toDate(),
              period.complete(),
              period.summary()));
    }
    return result;
  }

  /**
   * 기간을 달 또는 해로 쪼갠 성과.
   *
   * <p>각 구간 앞에 <b>직전 구간의 마지막 지점</b>을 기초로 붙여 계산한다. 그래야 그 달/해 첫날의 손익이 빠지지 않고, 기초 평가액이 직전 구간의 종가가 되어
   * 구간끼리 견줄 수 있다.
   *
   * @param unit {@code YEAR} 또는 {@code MONTH}
   */
  static List<TradeProfitPeriodSummary> summarizeByPeriod(
      List<TradeProfitTimeSeriesPoint> dailySeries,
      ZoneId zoneId,
      boolean fullHistory,
      String unit) {
    if (dailySeries == null || dailySeries.isEmpty()) {
      return List.of();
    }
    boolean monthly = "MONTH".equalsIgnoreCase(unit);

    Map<String, List<TradeProfitTimeSeriesPoint>> byBucket = new LinkedHashMap<>();
    TradeProfitTimeSeriesPoint previousPoint = null;
    String previousKey = null;

    for (TradeProfitTimeSeriesPoint point : dailySeries) {
      if (point == null || point.timestamp() == null) {
        continue;
      }
      String key = bucketKey(pointDate(point, zoneId), monthly);
      List<TradeProfitTimeSeriesPoint> bucket = byBucket.get(key);
      if (bucket == null) {
        bucket = new ArrayList<>();
        // 구간이 바뀌는 지점: 직전 구간의 마지막 값을 기초로 삼는다.
        if (previousPoint != null && previousKey != null && !previousKey.equals(key)) {
          bucket.add(previousPoint);
        }
        byBucket.put(key, bucket);
      }
      bucket.add(point);
      previousPoint = point;
      previousKey = key;
    }

    List<TradeProfitPeriodSummary> result = new ArrayList<>();
    // 첫 구간만 앞에 붙일 직전 지점이 없어 자기 첫 지점을 기초로 쓰게 된다. 이력 맨 앞부터 보는
    // 조회라면 그 이전에는 아무것도 없었으므로 기초를 0 으로 잡는다(첫날이 빠지지 않게).
    String firstKey = byBucket.keySet().stream().findFirst().orElse(null);
    byBucket.forEach((key, points) -> {
      TradeProfitTimeSeriesSummary summary =
          summarizeSeries(points, zoneId, fullHistory && key.equals(firstKey));
      // 보유도 거래도 없던 구간(전부 0)은 표에 노이즈만 되므로 제외한다.
      if (isEmptyBucket(summary)) {
        return;
      }
      // 실제로 덮은 구간. 앞에 붙인 기초 지점은 제외하고 그 구간의 날짜만 본다.
      LocalDate from = null;
      LocalDate to = null;
      for (TradeProfitTimeSeriesPoint point : points) {
        LocalDate date = pointDate(point, zoneId);
        if (!bucketKey(date, monthly).equals(key)) {
          continue;
        }
        if (from == null) {
          from = date;
        }
        to = date;
      }
      boolean complete = from != null && to != null && coversWholeBucket(from, to, monthly);
      result.add(
          new TradeProfitPeriodSummary(
              monthly ? "MONTH" : "YEAR", key, from, to, complete, summary));
    });
    // 최신이 위로. 문자열 키가 YYYY / YYYY-MM 라 사전순 역정렬이 곧 시간 역순이다.
    result.sort(Comparator.comparing(TradeProfitPeriodSummary::label).reversed());
    return result;
  }

  private static String bucketKey(LocalDate date, boolean monthly) {
    return monthly
        ? String.format("%04d-%02d", date.getYear(), date.getMonthValue())
        : String.valueOf(date.getYear());
  }

  /** 그 달/해를 첫날부터 마지막 날까지 온전히 덮었는지. */
  private static boolean coversWholeBucket(LocalDate from, LocalDate to, boolean monthly) {
    if (monthly) {
      return from.getDayOfMonth() == 1 && to.equals(from.withDayOfMonth(from.lengthOfMonth()));
    }
    return from.getDayOfYear() == 1 && to.equals(LocalDate.of(from.getYear(), 12, 31));
  }

  /**
   * 조회 기간에 맞는 쪼갬 단위.
   *
   * <p>연 단위만 쓰면 "올해" 처럼 짧은 구간이 한 줄로 끝나 아무것도 말해 주지 않는다(실측 2026-08-31 한 종목 '올해': 연도별 1 행). 반대로 17 년치를
   * 달로 쪼개면 200 줄이 되어 읽히지 않는다.
   */
  static String resolveBreakdownUnit(
      List<TradeProfitTimeSeriesPoint> dailySeries, ZoneId zoneId, String requested) {
    if ("MONTH".equalsIgnoreCase(requested) || "YEAR".equalsIgnoreCase(requested)) {
      return requested.toUpperCase(Locale.ROOT);
    }
    if (dailySeries == null || dailySeries.size() < 2) {
      return "MONTH";
    }
    LocalDate first = pointDate(dailySeries.get(0), zoneId);
    LocalDate last = pointDate(dailySeries.get(dailySeries.size() - 1), zoneId);
    long months = ChronoUnit.MONTHS.between(first, last);
    return months > MAX_MONTHLY_BREAKDOWN_MONTHS ? "YEAR" : "MONTH";
  }

  /** 이 개월수를 넘는 구간은 달이 아니라 해로 쪼갠다. 3 년치 36 줄이 표로 읽히는 한계다. */
  private static final int MAX_MONTHLY_BREAKDOWN_MONTHS = 36;

  /**
   * 시계열 집계. captureDates 가 주어지면 해당 날짜의 보유 상태(WmaState)를 capturedStates 에 담는다. 보유 스냅샷 조회가 이 캡처를 쓰므로,
   * 차트 값과 스냅샷 값이 같은 계산에서 나와 항상 일치한다.
   */
  private List<TradeProfitTimeSeriesPoint> simulateDailySeries(
      TradeProfitRequest request,
      Set<LocalDate> captureDates,
      Map<LocalDate, Map<String, WmaState>> capturedStates,
      Map<LocalDate, Map<UUID, BigDecimal>> capturedPrices,
      Map<LocalDate, Map<UUID, LocalDate>> capturedPriceDates,
      Map<UUID, StockItem> capturedStockItems) {
    Instant end = request.getEndDate() != null ? request.getEndDate() : Instant.now();
    Instant start = request.getStartDate();
    // 일자 집계 기준 타임존. 요청 값을 존중하지 않으면 컨테이너가 UTC 로 뜬 환경에서
    // KST 오전 거래가 전날로 집계돼 차트가 하루씩 밀린다.
    ZoneId zoneId = request.resolveZoneId();

    // 1) 전체 트레이드 조회 (날짜 제한 없이 전체 로딩)
    List<Trade> allTrades = new ArrayList<>(loadAllTrades(request));

    if (allTrades.isEmpty()) {
      return new ArrayList<>();
    }
    // 2) StockItem 정보 로딩 및 그룹핑 키 생성 (calculateProfitByStock 과 같은 loadStockItemMap · stockKey)
    var stockItemIds = allTrades.stream().map(Trade::getStockItemId).collect(Collectors.toSet());
    Map<UUID, StockItem> stockItemMap = loadStockItemMap(stockItemIds);
    // 보유 스냅샷 경로가 이 맵을 다시 읽지 않도록 그대로 넘겨준다.
    // (실측: holdingsSnapshotBatch 한 요청이 StockItem 조회를 2회 냈다. 두 번째 대상은
    //  첫 번째의 부분집합이라 통째로 중복이었다.)
    if (capturedStockItems != null) {
      capturedStockItems.putAll(stockItemMap);
    }

    // Fetch Dividends for the user/accounts
    DividendSearchRequest dividendRequest = new DividendSearchRequest();
    dividendRequest.setUserId(request.getUserId());
    dividendRequest.setAccountIdList(request.getAccountIdList());
    if (request.getRequestType() == TradeProfitRequestType.USER_STOCKITEM
        || request.getRequestType() == TradeProfitRequestType.USER_ACCOUNT_STOCKITEM) {
      dividendRequest.setStockItemIdList(request.getStockItemIdList());
    }
    List<Dividend> allDividends = new ArrayList<>(dividendService.findDividends(dividendRequest));
    // 배당은 배당락일에 센다(2026-11-02 사용자 결정) - 가격이 떨어지는 날이 그날이라, 지급일로 세면 월말 기준일 종목은 한 달은 하락만,
    // 다음 달은 배당만 잡혀 월 · 연 쪼갬 표가 기운다. 기간 수익률(PeriodReturnCalculator)과 같은 규칙.
    allDividends.sort(Comparator.comparing(dividend -> dividendDay(dividend, zoneId)));
    Iterator<Dividend> divIt = allDividends.iterator();
    Dividend nextDividend = divIt.hasNext() ? divIt.next() : null;
    // 거래 커서와 같은 이유로 배당일도 옮겨갈 때만 계산한다.
    LocalDate nextDividendDay = nextDividend == null ? null : dividendDay(nextDividend, zoneId);

    // 종목 식별 키. 같은 종목이 여러 stockItemId 로 들어오는 경우를 하나로 본다(심볼 -> 이름 -> id 순).
    Function<Trade, String> getStockKey =
        t -> stockKey(stockItemMap.get(t.getStockItemId()), t.getStockItemId());

    // 평균단가(WMA) 상태의 키는 '계좌 + 종목'이다. 종목만으로 묶으면 계좌를 가로질러 원가가 섞인다 —
    // A 계좌에서 판 수량의 원가가 B 계좌 평균단가로 빠져나가 남은 원가가 실제와 달라진다.
    // 실측: 같은 보유(수량 전부 일치)인데 이 경로의 원가 합이 계좌별로 계산하는 calculateProfit 과
    // 0.030% 어긋났다. 한 ETF는 계좌별 단가가
    // 4,366~4,367 인데 합쳐 굴리면 4,380.85 가 나왔다(화면 두 곳이 서로 다른 평균단가를 보여줬다).
    // 표시(보유 스냅샷)는 예전처럼 종목 단위라, 아래에서 계좌별 상태를 종목으로 합산해 내보낸다.
    Function<Trade, String> getGroupKey =
        t ->
            (t.getAccountId() == null ? "A:-" : "A:" + t.getAccountId())
                + "|"
                + getStockKey.apply(t);

    // 3) 거래 정렬 (날짜 오름차순)
    // 같은 날짜 내에서는 BUY 먼저 처리 (논리적 재고 확보)
    // 마지막 id 비교는 유형까지 같은 동률을 없애 DB 행 순서 의존을 끊는다(쿼리에 ORDER BY 가 없다).
    allTrades.sort(
        Comparator.comparing(Trade::getTradeDate)
            .thenComparing(trade -> trade.getType() == TradeType.BUY ? 0 : 1)
            .thenComparing(Trade::getId, Comparator.nullsLast(Comparator.naturalOrder())));

    // 4) 시뮬레이션 상태 관리 (WMA)
    Map<String, WmaState> stateMap = new HashMap<>();

    BigDecimal globalCumulativeRealized = BigDecimal.ZERO;
    BigDecimal globalCumulativeDividend = BigDecimal.ZERO;
    // 누적 순현금흐름: 산 돈 + 수수료 - (판 돈 - 세금 - 수수료). 시간가중 수익률이 원가 기준과 무관하게 하루 손익을 잰다.
    BigDecimal globalCumulativeNetCash = BigDecimal.ZERO;
    // 누적 총 매수액(산 돈 + 수수료). 보유가 없던 날 사고판 돈이 그날의 운용 원금이다 - summarizeSeries.
    BigDecimal globalCumulativeGrossInflow = BigDecimal.ZERO;

    // 5) 시뮬레이션 루프
    // 시작일: 데이터가 있는 첫 로컬 거래일부터 시작 (Cost Basis 구축을 위해)
    LocalDate firstTradeDate = toRecordedDate(allTrades.get(0).getTradeDate(), zoneId);
    LocalDate simulationStart = firstTradeDate;
    // 출력 시작일: 요청상 start 날짜 (없으면 첫 거래일)
    LocalDate outputStart = start != null ? toLocalDate(start, zoneId) : firstTradeDate;
    LocalDate outputEnd = toInclusiveEndDate(end, zoneId);
    // 아직 오지 않은 날은 시뮬레이션하지 않는다. 예전에는 요청한 끝날까지 그대로 굴려,
    // 마지막으로 아는 평가액을 미래로 끌고 갔다 - 실측 2026-09-13: 2030 년 구간을 물으면
    // 54 개 점이 오고 화면의 '월별 성과' 가 2030-01~12 를 손익 0 · 수익률 0.00% 로 그렸으며
    // '연도별 성과' 는 2030 년 기말 평가액을 N 원이라고 적었다. 오지 않은 해의 기록이다.
    // 현실적인 경우도 같다 - 2026-01-01~2026-12-31 을 고르면 10 · 11 · 12 월이 0 원 줄로 붙었다.
    // 자료가 아예 없는 과거 구간(2000 년)은 이미 빈 표로 나오므로, 미래도 같게 만든다.
    LocalDate lastRealDay = LocalDate.now(zoneId);
    if (outputEnd.isAfter(lastRealDay)) {
      outputEnd = lastRealDay;
    }

    // Price History (Bulk Load)
    LocalDate startLocalDate =
        simulationStart.isBefore(outputStart) ? simulationStart : outputStart;
    LocalDate endLocalDate = outputEnd;
    // 시뮬레이션은 종가만 쓴다. 엔티티로 읽으면 쓰지 않는 컬럼까지 매핑하느라
    // 이 조회 하나가 응답 시간의 대부분을 차지한다(스택 샘플 28/28).
    //
    // 조회 범위도 나눈다. 출력 구간은 매일 평가액을 내야 하므로 일별 전부 읽지만,
    // 그 이전 과거에서 가격을 쓰는 곳은 "거래 수량의 수정주가 환산" 한 곳뿐이라
    // 거래가 있는 날의 최근 종가만 있으면 된다(측정: 전체 6441일 중 거래일 140일).
    // 종목마다 가격이 실제로 쓰이는 구간만 읽는다.
    //  - 시작: 그 종목의 첫 거래일 (그 전에는 보유 수량이 0)
    //  - 끝  : 전량 매도로 잔량이 0이 된 그룹은 마지막 거래일까지 (그 뒤로는 평가 대상이 아님)
    // 잔량 판정은 그룹 키 기준이다. 같은 종목이 여러 stockItemId 로 들어와 한 상태로 합쳐질 수 있는데,
    // id 별로 따지면 아직 보유 중인 그룹의 가격을 끊어버릴 수 있다.
    Map<String, Long> netQuantityByGroup = new HashMap<>();
    Map<String, LocalDate> lastTradeDayByGroup = new HashMap<>();
    Map<UUID, String> groupByStockItem = new HashMap<>();
    Map<UUID, LocalDate> firstTradeDayByStockItem = new HashMap<>();
    for (Trade trade : allTrades) {
      LocalDate tradeDay = toRecordedDate(trade.getTradeDate(), zoneId);
      String groupKey = getStockKey.apply(trade);
      groupByStockItem.put(trade.getStockItemId(), groupKey);
      firstTradeDayByStockItem.merge(
          trade.getStockItemId(), tradeDay, (a, b) -> a.isBefore(b) ? a : b);
      lastTradeDayByGroup.merge(groupKey, tradeDay, (a, b) -> a.isAfter(b) ? a : b);
      long signed = trade.getType() == TradeType.BUY ? trade.getQuantity() : -trade.getQuantity();
      netQuantityByGroup.merge(groupKey, signed, Long::sum);
    }

    Map<UUID, LocalDate[]> priceRangeByStockItem = new HashMap<>();
    for (Map.Entry<UUID, LocalDate> entry : firstTradeDayByStockItem.entrySet()) {
      UUID stockItemId = entry.getKey();
      String groupKey = groupByStockItem.get(stockItemId);
      LocalDate from = entry.getValue().isBefore(outputStart) ? outputStart : entry.getValue();
      LocalDate to = holdingEnd(groupKey, endLocalDate, netQuantityByGroup, lastTradeDayByGroup);
      if (from.isAfter(endLocalDate) || to.isBefore(from)) {
        continue;
      }
      priceRangeByStockItem.put(stockItemId, new LocalDate[] {from, to});
    }

    // 조회하면서 바로 (일자 -> (종목 -> 종가)) 로 담는다. 예전에는 87,465 행짜리 리스트를 만든 뒤
    // 아래에서 다시 전체를 훑어 같은 맵으로 옮겼다(레코드 8.7만 개 + 두 번째 순회가 통째로 낭비).
    // 원주가(수정 전 종가) - 보유 기간(첫 매매일 ~ 다 판 날, 아직 들고 있으면 끝날) 전부. 보유 기간에 빈 날이 없는 종목은 평가를 원주가 x 실제
    // 주식 수로 한다(RawValuation). 매매일 값은 수정 단위 평가 수량의 계수에도 쓴다(evaluationQuantity).
    Map<UUID, LocalDate[]> rawRangeByStockItem = new HashMap<>();
    for (Map.Entry<UUID, LocalDate> entry : firstTradeDayByStockItem.entrySet()) {
      String groupKey = groupByStockItem.get(entry.getKey());
      LocalDate to = holdingEnd(groupKey, endLocalDate, netQuantityByGroup, lastTradeDayByGroup);
      if (!to.isBefore(entry.getValue())) {
        rawRangeByStockItem.put(entry.getKey(), new LocalDate[] {entry.getValue(), to});
      }
    }
    Map<UUID, List<StockRawClose>> rawRows = stockPriceService.getRawCloses(rawRangeByStockItem);
    // 일별 종가(수정 종가)도 같은 행에서 꺼낸다 - 원주가 범위(첫 매매일부터)가 종가 범위(출력 시작일부터)를 늘 감싸고, 거래량 0 제외도 같다.
    // 따로 한 번 더 읽으면 같은 행을 두 번 훑는다(실측 2026-10-02 JFR: 두 조회가 요청의 30%, 시계열 25 -> 50ms).
    // 원주가 열이 없는 DB 면 행이 없으므로 예전 조회로.
    Map<LocalDate, Map<UUID, BigDecimal>> dailyPriceMap =
        rawRows.isEmpty()
            ? stockPriceService.getDailyClosePricesGrouped(priceRangeByStockItem)
            : dailyClosesFromRawRows(rawRows, priceRangeByStockItem);
    RawValuation rawValuation = RawValuation.of(rawRows);
    Map<UUID, Map<LocalDate, BigDecimal>> rawCloseByStockItem = rawValuation.rawCloseByStockItem();
    Map<UUID, BigDecimal> lastKnownRawCloses = new HashMap<>();

    // 폴백 시드(직전 최근 종가). 예전에는 (outputStart 이전 거래일 전체) x (전 종목) 을 다 조회했는데
    // 실제로 쓰이는 값은 '각 종목이 자기 거래일에 갖는 가격'과 '구간 첫날 값'뿐이다
    // (실측: 날짜 115개 x 종목 42개 = N 쌍 -> 실제 필요한 쌍 300개 미만).
    Set<String> pairSeen = new HashSet<>();
    List<UUID> asOfIds = new ArrayList<>();
    List<LocalDate> asOfDayList = new ArrayList<>();
    for (Trade trade : allTrades) {
      LocalDate tradeDay = toRecordedDate(trade.getTradeDate(), zoneId);
      if (tradeDay.isBefore(outputStart)
          && trade.getStockItemId() != null
          && pairSeen.add(trade.getStockItemId() + "@" + tradeDay)) {
        asOfIds.add(trade.getStockItemId());
        asOfDayList.add(tradeDay);
      }
    }
    for (UUID stockItemId : stockItemIds) {
      if (stockItemId != null && pairSeen.add(stockItemId + "@" + outputStart)) {
        asOfIds.add(stockItemId);
        asOfDayList.add(outputStart);
      }
    }

    for (StockDailyClosePrice h :
        stockPriceService.getLatestClosePricesForPairs(asOfIds, asOfDayList)) {
      // 루프가 방문하지 않는 날(startLocalDate 이전)의 행은 예전 조회에서도 읽지 않았다.
      // 넣어두면 lastKnownPrices 반영 없이 결과만 달라질 수 있으므로 제외한다.
      if (h.tradeDate().isBefore(startLocalDate)) {
        continue;
      }
      dailyPriceMap
          .computeIfAbsent(h.tradeDate(), k -> new HashMap<>())
          .put(h.stockItemId(), h.closePrice());
    }

    Map<UUID, BigDecimal> lastKnownPrices = new HashMap<>();
    // 각 종가가 '어느 날 종가'인지. 스냅샷이 사용자가 고른 날짜의 시세가 없을 때 조용히 옛 값을
    // 보여주는 것을 막기 위해 함께 들고 다닌다.
    Map<UUID, LocalDate> lastKnownPriceDates = new HashMap<>();

    List<TradeProfitTimeSeriesPoint> series = new ArrayList<>();
    Iterator<Trade> it = allTrades.iterator();
    Trade nextTrade = it.hasNext() ? it.next() : null;
    // 아래 일별 루프는 하루마다 '다음 거래가 오늘 것인지' 들여다본다. 그 자리에서 Instant 를 매번
    // LocalDate 로 바꾸면 같은 값을 하루에 한 번씩, 15년이면 5,800 번 다시 계산한다
    // (실측: java.time 변환이 이 엔드포인트 샘플의 15.3%). 커서가 옮겨갈 때만 계산해 들고 있는다.
    LocalDate nextTradeDay =
        nextTrade == null ? null : toRecordedDate(nextTrade.getTradeDate(), zoneId);

    // simulationStart 와 outputStart 중 이른 날부터 돈다(= 위 가격 조회의 startLocalDate). simulationStart 가 더
    // 늦으면(데이터가
    // 출력 구간 뒤에 시작) 그 사이는 데이터 없음(0)으로 채워진다. 예전엔 같은 값을 if/else 로 한 번 더 계산했다(2026-10-22 정리).
    LocalDate currentDay = startLocalDate;

    while (!currentDay.isAfter(outputEnd)) {
      // 해당 일자(currentDay)에 포함되는 모든 거래 처리
      long dailyTradeCount = 0;
      long dailyBuyCount = 0;
      long dailyVolume = 0;
      BigDecimal dailyRealizedGain = BigDecimal.ZERO;

      // 분할 · 병합(원주가 평가 종목): 주식 수는 그날 장 시작 전에 바뀐다 - 그날 매매는 이미 바뀐 단위로 적혀 있다.
      Map<UUID, BigDecimal> shareEvents = rawValuation.shareEventsByDay().get(currentDay);
      if (shareEvents != null) {
        for (WmaState state : stateMap.values()) {
          BigDecimal multiplier = shareEvents.get(state.getStockItemId());
          if (multiplier != null && state.getRawShares().signum() > 0) {
            state.setRawShares(state.getRawShares().multiply(multiplier));
          }
        }
      }

      // nextTrade가 currentDay의 끝(inclusive)까지인지 확인
      // tradeDate는 시분초를 포함하므로 로컬 거래일로 변환해 비교한다.
      while (nextTrade != null) {
        LocalDate tradeDay = nextTradeDay;
        if (tradeDay.isAfter(currentDay)) {
          break; // 미래의 거래는 대기
        }

        // 거래 처리 logic (WMA)
        Trade trade = nextTrade;
        String key = getGroupKey.apply(trade);
        WmaState state =
            stateMap.computeIfAbsent(
                key,
                k -> {
                  WmaState s = new WmaState();
                  s.setStockItemId(trade.getStockItemId());
                  return s;
                });
        if (state.getStockItemId() == null) state.setStockItemId(trade.getStockItemId());

        BigDecimal fee = nz(trade.getFee());
        BigDecimal tax = nz(trade.getTax());
        int q = trade.getQuantity();
        BigDecimal tradePrice = trade.getPrice();
        BigDecimal amount = tradePrice.multiply(BigDecimal.valueOf(q));

        // 수정주가 기준 환산 수량 계산:
        // 거래일의 수정주가(StockPriceHistory.closePrice)로 수량을 정규화한다.
        // totalCost = rawQty × tradePrice (불변, 실제 투자금)
        // adjustedQty = totalCost / adjustedClosePrice
        // → 향후 평가액 = adjustedClosePrice × adjustedQty = totalCost 와 일치 (손익=0 기준선)
        // 거래일의 수정주가(StockPriceHistory)로 adjustedQty 계산
        // fallback 순서: 당일 수정주가 → 가장 최근 알려진 수정주가 → tradePrice(원주가)
        // 마지막 fallback(tradePrice)은 분할/합병 후 18배 오류를 유발할 수 있으므로 경고 로그 발생
        Map<UUID, BigDecimal> tradeDayPrices = dailyPriceMap.getOrDefault(currentDay, Map.of());
        BigDecimal adjustedClose = tradeDayPrices.get(trade.getStockItemId());
        if (adjustedClose == null) adjustedClose = lastKnownPrices.get(trade.getStockItemId());
        if (adjustedClose == null || adjustedClose.compareTo(BigDecimal.ZERO) == 0) {
          log.warn(
              "[WMA] 수정주가 없음 - stockItemId={}, tradeDate={}, tradePrice={}. adjustedQty 계산에 원주가를 사용합니다. 액면분할/합병이 있었다면 평가액이 부정확할 수 있습니다.",
              trade.getStockItemId(),
              trade.getTradeDate(),
              tradePrice);
          adjustedClose = tradePrice;
        }

        if (trade.getType() == TradeType.BUY) {
          if (q > 0) {
            BigDecimal adjustedQty =
                evaluationQuantity(
                    q,
                    tradePrice,
                    tradeDayPrices.get(trade.getStockItemId()),
                    rawCloseOn(rawCloseByStockItem, trade.getStockItemId(), tradeDay),
                    adjustedClose);
            state.setQuantity(state.getQuantity().add(adjustedQty));
            // 무상증자 신주 입고(0 원 매수)는 권리락 날 배율로 이미 셌다 - 또 더하면 두 번 센다.
            if (!(tradePrice.signum() == 0
                && rawValuation.isListingOfPriorShareEvent(trade.getStockItemId(), tradeDay))) {
              state.setRawShares(
                  state
                      .getRawShares()
                      .add(
                          rawShareQuantity(
                              q,
                              tradePrice,
                              rawCloseOn(rawCloseByStockItem, trade.getStockItemId(), tradeDay),
                              rawValuation.adjustedCloseOn(trade.getStockItemId(), tradeDay))));
            }
            state.setRawQuantity(state.getRawQuantity() + q);
            state.setTotalCost(state.getTotalCost().add(amount));
            state.setTotalCostNet(state.getTotalCostNet().add(amount).add(fee));
            globalCumulativeNetCash = globalCumulativeNetCash.add(amount).add(fee);
            globalCumulativeGrossInflow = globalCumulativeGrossInflow.add(amount).add(fee);
            dailyTradeCount++;
            dailyBuyCount++;
          }
        } else if (trade.getType() == TradeType.SELL) {
          BigDecimal realProfit = nz(trade.getRealizedProfit());
          BigDecimal tradeSellAmount = tradePrice.multiply(BigDecimal.valueOf(q));

          BigDecimal cogs =
              trade.getRealizedProfit() == null
                  ? averageCost(state.getTotalCost(), state.getRawQuantity(), q)
                  : costOfGoodsSold(tradeSellAmount, tax, realProfit);

          if (state.getQuantity().compareTo(BigDecimal.ZERO) > 0) {
            // 평가액에 들어 있던 주식을 판 것만 현금으로 센다(보유 없이 들어온 매도는 평가액에도 없었다).
            globalCumulativeNetCash =
                globalCumulativeNetCash.subtract(tradeSellAmount.subtract(tax).subtract(fee));
            BigDecimal adjustedSellQty =
                evaluationQuantity(
                    q,
                    tradePrice,
                    tradeDayPrices.get(trade.getStockItemId()),
                    rawCloseOn(rawCloseByStockItem, trade.getStockItemId(), tradeDay),
                    adjustedClose);
            if (state.getQuantity().compareTo(adjustedSellQty) >= 0) {
              state.setQuantity(state.getQuantity().subtract(adjustedSellQty));
              state.setTotalCost(state.getTotalCost().subtract(cogs));
            } else {
              state.setQuantity(BigDecimal.ZERO);
              state.setTotalCost(BigDecimal.ZERO);
            }
            BigDecimal soldShares =
                rawShareQuantity(
                    q,
                    tradePrice,
                    rawCloseOn(rawCloseByStockItem, trade.getStockItemId(), tradeDay),
                    rawValuation.adjustedCloseOn(trade.getStockItemId(), tradeDay));
            state.setRawShares(state.getRawShares().subtract(soldShares).max(BigDecimal.ZERO));

            state.setRawQuantity(state.getRawQuantity() - q);
            // rawQuantity가 0 이하이면 전량 매도: adjustedQty 반올림 오차 강제 제거
            if (state.getRawQuantity() <= 0) {
              state.setQuantity(BigDecimal.ZERO);
              state.setRawShares(BigDecimal.ZERO);
              state.setTotalCost(BigDecimal.ZERO);
              state.setRawQuantity(0);
            } else if (state.getQuantity().compareTo(BigDecimal.ZERO) == 0) {
              state.setTotalCost(BigDecimal.ZERO);
            }
          }

          dailyRealizedGain = dailyRealizedGain.add(realProfit);

          dailyTradeCount++;
          dailyVolume += q;
        }

        nextTrade = it.hasNext() ? it.next() : null;
        nextTradeDay = nextTrade == null ? null : toRecordedDate(nextTrade.getTradeDate(), zoneId);
      }

      // 배당 처리 logic
      while (nextDividend != null) {
        LocalDate payDay = nextDividendDay;
        if (payDay.isAfter(currentDay)) {
          break;
        }
        BigDecimal gross = nz(nextDividend.getGrossAmount());
        BigDecimal fee = nz(nextDividend.getFee());
        BigDecimal tax = nz(nextDividend.getTax());
        BigDecimal netDiv = gross.subtract(fee).subtract(tax);
        globalCumulativeDividend = globalCumulativeDividend.add(netDiv);

        nextDividend = divIt.hasNext() ? divIt.next() : null;
        nextDividendDay = nextDividend == null ? null : dividendDay(nextDividend, zoneId);
      }

      // 하루 마감 -> Global Cumulative Update
      globalCumulativeRealized = globalCumulativeRealized.add(dailyRealizedGain);

      // lastKnownPrices는 outputStart 여부와 무관하게 항상 업데이트
      // (주말/공휴일 거래, 스냅샷 복원 직후 첫 거래에서 adjustedClose fallback 방지)
      Map<UUID, BigDecimal> dayPricesForLastKnown =
          dailyPriceMap.getOrDefault(currentDay, Map.of());
      lastKnownPrices.putAll(dayPricesForLastKnown);
      for (UUID pricedItemId : dayPricesForLastKnown.keySet()) {
        lastKnownPriceDates.put(pricedItemId, currentDay);
      }
      Map<UUID, BigDecimal> rawClosesToday = rawValuation.rawClosesByDay().get(currentDay);
      if (rawClosesToday != null) {
        lastKnownRawCloses.putAll(rawClosesToday);
      }

      // 출력 범위 내인지 확인 후 추가
      if (!currentDay.isBefore(outputStart)) {
        // Calculate Holdings Value
        BigDecimal totalHoldingsValue = BigDecimal.ZERO;
        BigDecimal totalHoldingsCost = BigDecimal.ZERO;

        for (WmaState state : stateMap.values()) {
          if (state.getQuantity().compareTo(BigDecimal.ZERO) > 0) {
            totalHoldingsCost = totalHoldingsCost.add(state.getTotalCost());

            BigDecimal price = lastKnownPrices.get(state.getStockItemId());
            if (price == null) price = BigDecimal.ZERO;

            // 보유 기간 원주가가 다 있으면 원주가 x 실제 주식 수(RawValuation). 아니면 예전처럼 수정주가 x 환산 수량.
            BigDecimal rawPrice =
                rawValuation.covers(state.getStockItemId())
                    ? lastKnownRawCloses.get(state.getStockItemId())
                    : null;
            BigDecimal value =
                rawPrice != null
                    ? rawPrice.multiply(state.getRawShares())
                    : price.multiply(state.getQuantity());
            totalHoldingsValue = totalHoldingsValue.add(value);
          }
        }

        BigDecimal cumulativeTotalProfit =
            globalCumulativeRealized.add(totalHoldingsValue.subtract(totalHoldingsCost));

        series.add(
            new TradeProfitTimeSeriesPoint(
                currentDay.atStartOfDay(zoneId).toInstant(),
                globalCumulativeRealized,
                dailyRealizedGain,
                dailyTradeCount,
                dailyBuyCount,
                dailyVolume,
                totalHoldingsValue,
                totalHoldingsCost,
                cumulativeTotalProfit,
                globalCumulativeDividend,
                currentDay,
                globalCumulativeNetCash,
                globalCumulativeGrossInflow));
        // 보유 스냅샷 조회용 캡처: 요청된 날짜의 보유 상태를 그 시점 그대로 복사해 둔다.
        // (DB 캐시 대신 이 캡처를 쓰므로 시계열과 스냅샷이 어긋날 수 없다.)
        if (captureDates != null && capturedStates != null && captureDates.contains(currentDay)) {
          Map<String, WmaState> copied = new HashMap<>();
          stateMap.forEach((stateKey, stateValue) -> {
            WmaState copy = stateValue.copy();
            // 시계열 평가액과 같은 값(원주가 x 실제 주식 수)을 스냅샷도 내도록 그 날 쓴 원주가를 붙인다.
            copy.setCapturedRawClose(
                rawValuation.covers(stateValue.getStockItemId())
                    ? lastKnownRawCloses.get(stateValue.getStockItemId())
                    : null);
            copied.put(stateKey, copy);
          });
          capturedStates.put(currentDay, copied);
          // 그 날 시점의 최근 종가도 함께 남긴다. 스냅샷 표시가격을 종목마다 다시 조회하면
          // (날짜 x 종목) 만큼 단건 쿼리가 나가는데, 여기 값이 그 조회 결과와 같다.
          if (capturedPrices != null) {
            capturedPrices.put(currentDay, new HashMap<>(lastKnownPrices));
          }
          if (capturedPriceDates != null) {
            capturedPriceDates.put(currentDay, new HashMap<>(lastKnownPriceDates));
          }
        }
      }

      currentDay = currentDay.plusDays(1);
    }

    // 다운샘플은 호출부에서 수행한다(요약은 일별 시리즈로 계산해야 정확하므로).
    return series;
  }

  /** 이력 맨 앞의 전날 - 평가액 · 원가 · 실현 · 배당 · 현금흐름 모두 0. 값만 읽는다(날짜는 쓰지 않는다). */
  private static final TradeProfitTimeSeriesPoint ZERO_POINT =
      new TradeProfitTimeSeriesPoint(
          Instant.EPOCH,
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          0L,
          0L,
          0L,
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          BigDecimal.ZERO,
          null,
          BigDecimal.ZERO,
          BigDecimal.ZERO);

  /**
   * 일별 시리즈로부터 기간 요약(성장률/TWR/손익 분해)을 계산한다. 인스턴스 상태를 쓰지 않아 static 이며, 같은 패키지의 테스트가 직접 부를 수 있게
   * package-private 이다.
   */
  static TradeProfitTimeSeriesSummary summarizeSeries(
      List<TradeProfitTimeSeriesPoint> series, ZoneId zoneId, boolean zeroOpening) {
    if (series == null || series.isEmpty()) {
      return TradeProfitTimeSeriesSummary.empty();
    }

    TradeProfitTimeSeriesPoint firstPoint = null;
    TradeProfitTimeSeriesPoint lastPoint = null;
    // 이력 맨 앞부터면 첫 점 앞은 아무것도 없던 날이다 - 그 날을 0 으로 두어야 첫 매수일 손익도 센다. 실측 2026-10-02 한 종목: 종목 하나의
    // 시계열은 매수일(공모주 135,000 x 2, 상장일 종가 평가 516,000)이 첫 점이라 그 날이 빠져 -33.3%(실제 +27.8%).
    TradeProfitTimeSeriesPoint previousPoint = zeroOpening ? ZERO_POINT : null;
    // TWR(시간가중수익률): 일별로 입출금(원금 변동)을 제거한 수익률을 곱해 누적한다.
    // 평가액 성장률은 입금까지 성과로 잡히므로, 순수 운용 성과는 이 값으로 본다.
    double timeWeightedFactor = 1.0d;
    // MDD(최대 낙폭)는 위 TWR 지수(=입출금 제거한 기준가) 위에서 구한다.
    // 평가액으로 구하면 입금으로 값이 뛰어 낙폭이 실제보다 작게 나온다.
    double peakFactor = 1.0d;
    double maxDrawdown = 0.0d;
    // 실제로 곱해진 일수. 0 이면 TWR/현재낙폭은 '측정되지 않음'이지 '0%' 가 아니다.
    // (실측: 거래가 하나도 없는 구간 2000~2005 을 물으면 growthRatePct/maxDrawdownPct 는 null 인데
    //  timeWeightedReturnPct 와 currentDrawdownPct 만 0.0 이 나가, 화면이 "수익률 +0.00%" 와
    //  "신고점"(currentDrawdownPct > -0.01 판정)으로 그렸다.)
    int compoundedDays = 0;
    LocalDate runningPeakDate = null;
    LocalDate drawdownPeakDate = null;
    LocalDate drawdownTroughDate = null;
    // 기간 중 평가액 고점/저점. 최대 낙폭(입출금 제거한 기준가 기준)과 달리 <b>화면에 찍히는 그 금액</b>이다.
    //
    // 평가액이 0 인 날은 세지 않는다 - 보유가 하나도 없던 날이라 "저점" 의 기준이 될 수 없다.
    // 실측 2026-08-27 '전체' 기간: N 일 중 N 일이 평가액 0 이라, 세면 저점이 늘 0 원이 되어
    // 아무것도 말해 주지 않는다.
    TradeProfitTimeSeriesPoint peakPoint = null;
    TradeProfitTimeSeriesPoint troughPoint = null;
    LocalDate peakValueDate = null;
    LocalDate troughValueDate = null;

    for (TradeProfitTimeSeriesPoint point : series) {
      if (point == null || point.timestamp() == null) {
        continue;
      }
      LocalDate pointDate = pointDate(point, zoneId);
      if (firstPoint == null) {
        firstPoint = point;
        runningPeakDate = pointDate;
      }
      lastPoint = point;

      BigDecimal holdingsValue = point.totalHoldingsValue();
      if (holdingsValue != null && holdingsValue.signum() > 0) {
        if (peakPoint == null || holdingsValue.compareTo(peakPoint.totalHoldingsValue()) > 0) {
          peakPoint = point;
          peakValueDate = pointDate;
        }
        if (troughPoint == null || holdingsValue.compareTo(troughPoint.totalHoldingsValue()) < 0) {
          troughPoint = point;
          troughValueDate = pointDate;
        }
      }

      if (previousPoint != null) {
        BigDecimal previousValue = nz(previousPoint.totalHoldingsValue());
        // 보유가 없던 다음 날의 첫 매수도 센다(현금흐름을 알 때) - 분모 = 그날 들어간 돈, 손익 = 그날 종가 평가액 - 들어간 돈.
        // 예전에는 전날 평가액이 0 이면 그날을 건너뛰어 공모주의 상장일 상승분이 통째로 빠졌다(실측 2026-10-02 한 종목: N 에 사
        // 172,500 에 팔았는데 상장일 종가 255,420 부터만 세어 -32.63% - 실제 +27.8%).
        // 그날 산 돈(총 매수액). 보유가 없던 날은 이것이 그날 운용한 돈이다 - 같은 날 사고팔아 번 날은 순현금흐름이 음수라 0 으로 읽혔다.
        BigDecimal grossInflow =
            point.cumulativeGrossInflow() != null && previousPoint.cumulativeGrossInflow() != null
                ? point.cumulativeGrossInflow().subtract(previousPoint.cumulativeGrossInflow())
                : null;
        boolean firstBuyDay =
            previousValue.signum() == 0 && grossInflow != null
                ? grossInflow.signum() > 0
                : previousValue.signum() == 0
                    && point.cumulativeNetCashFlow() != null
                    && previousPoint.cumulativeNetCashFlow() != null
                    && point
                            .cumulativeNetCashFlow()
                            .subtract(previousPoint.cumulativeNetCashFlow())
                            .signum()
                        > 0;
        if (previousValue.compareTo(BigDecimal.ZERO) > 0 || firstBuyDay) {
          // 당일 순수 손익 = (평가액 증가 - 원금 유입) + 실현손익 증가 + 배당 증가
          BigDecimal cashFlow =
              nz(point.totalHoldingsCost()).subtract(nz(previousPoint.totalHoldingsCost()));
          BigDecimal realizedGain =
              nz(point.cumulativeRealizedProfit())
                  .subtract(nz(previousPoint.cumulativeRealizedProfit()));
          BigDecimal dividendGain =
              nz(point.cumulativeDividend()).subtract(nz(previousPoint.cumulativeDividend()));
          BigDecimal dailyGain =
              nz(point.totalHoldingsValue())
                  .subtract(previousValue)
                  .subtract(cashFlow)
                  .add(realizedGain)
                  .add(dividendGain);
          // 현금흐름을 알면 그것으로 잰다: 하루 손익 = 평가액 변화 - 순현금흐름 + 배당. 원가 변동 + 실현손익은 실현손익이
          // 증권사 기록값이라 장부 원가와 어긋나면 그 차가 판 날 손익으로 튄다(실측 2026-10-01 한 ETF 2025-10-22:
          // 장부 원가 5,966,415 인 403 주를 증권사는 실현 +405,412 로 기록 -> 하루 -19.23%, 현금 기준 +1.47%).
          if (point.cumulativeNetCashFlow() != null
              && previousPoint.cumulativeNetCashFlow() != null) {
            cashFlow =
                point.cumulativeNetCashFlow().subtract(previousPoint.cumulativeNetCashFlow());
            dailyGain =
                nz(point.totalHoldingsValue())
                    .subtract(previousValue)
                    .subtract(cashFlow)
                    .add(dividendGain);
          }
          // 그날 들어온 돈(매수)은 그날 처음부터 운용된 것으로 본다 - 분모에 더한다. 나간 돈(매도)은 그날 끝까지
          // 운용됐으므로 분모는 전날 평가액 그대로다. 예전에는 유입도 그날 끝에 들어온 것으로 봐 분모가 전날 평가액뿐이었다:
          // 작은 보유 위에 크게 산 날, 체결가와 종가 차(보통 1% 안쪽)가 작은 분모로 나뉘어 하루 수익률이 폭증했다
          // (실측 2026-10-01 한 ETF: 1/5 보유 N 위 N 매수, 그날 -N ->
          // 하루 -15.51%, 1월 -16.90% - 가격은 한 달 1% 안쪽. 포트폴리오 '전체' 투자 수익률도 1561% 로 부풀었다 -> 804%).
          BigDecimal base =
              previousValue.signum() == 0 && grossInflow != null
                  ? grossInflow
                  : previousValue.add(cashFlow.max(BigDecimal.ZERO));
          timeWeightedFactor *=
              1.0d + dailyGain.divide(base, 10, RoundingMode.HALF_UP).doubleValue();
          compoundedDays++;

          if (timeWeightedFactor > peakFactor) {
            peakFactor = timeWeightedFactor;
            runningPeakDate = pointDate;
          } else if (peakFactor > 0.0d) {
            double drawdown = (timeWeightedFactor - peakFactor) / peakFactor;
            if (drawdown < maxDrawdown) {
              maxDrawdown = drawdown;
              drawdownPeakDate = runningPeakDate;
              drawdownTroughDate = pointDate;
            }
          }
        }
      }
      previousPoint = point;
    }

    if (firstPoint == null || lastPoint == null) {
      return TradeProfitTimeSeriesSummary.empty();
    }

    // zeroOpening: 기초 이전에 아무 자산도 없던 구간(이력 맨 앞). 첫 지점을 기초로 소비하지 않는다.
    BigDecimal openingValue = zeroOpening ? BigDecimal.ZERO : nz(firstPoint.totalHoldingsValue());
    BigDecimal openingCost = zeroOpening ? BigDecimal.ZERO : nz(firstPoint.totalHoldingsCost());
    BigDecimal openingAccumulated = zeroOpening ? BigDecimal.ZERO : accumulatedProfit(firstPoint);
    BigDecimal closingValue = nz(lastPoint.totalHoldingsValue());

    // 기간 총 손익 = 누적손익(미실현 + 실현 + 배당)의 기말 - 기초
    BigDecimal periodProfit = accumulatedProfit(lastPoint).subtract(openingAccumulated);
    BigDecimal principalDelta = nz(lastPoint.totalHoldingsCost()).subtract(openingCost);
    // 기간 손익이 "손실 회복분"인지 "순수 이익"인지 구분되도록 평가손익 기초/기말도 함께 준다.
    BigDecimal unrealizedStart = openingValue.subtract(openingCost);
    BigDecimal unrealizedEnd = closingValue.subtract(nz(lastPoint.totalHoldingsCost()));
    BigDecimal endCost = nz(lastPoint.totalHoldingsCost());
    Double unrealizedEndPct =
        endCost.compareTo(BigDecimal.ZERO) > 0
            ? unrealizedEnd
                .multiply(BigDecimal.valueOf(100))
                .divide(endCost, 4, RoundingMode.HALF_UP)
                .doubleValue()
            : null;

    // 기간 손익 = 손실 회복분 + 순증분 (순증분은 잔차로 구해 합이 항상 맞게 한다)
    BigDecimal recoveredAmount =
        unrealizedStart
            .min(BigDecimal.ZERO)
            .negate()
            .subtract(unrealizedEnd.min(BigDecimal.ZERO).negate());
    BigDecimal netNewProfit = periodProfit.subtract(recoveredAmount);

    // 자산 증가율(입금 포함)은 기초 평가액이 의미 있는 규모일 때만 뜻이 있다.
    // 기초가 거의 0인 구간(예: 최초 매수 직후부터 시작하는 '전체' 기간)에서는 이후 유입된
    // 원금이 분자를 채워 386,300% 같은 해석 불가능한 값이 나온다. 기초가 '기초 + 유입원금'의
    // 1% 미만이면 성장률을 내보내지 않고(null) 화면이 금액(기초→기말)으로 답하게 한다.
    BigDecimal capitalBase = openingValue.add(principalDelta.max(BigDecimal.ZERO));
    boolean openingBaseMeaningful =
        openingValue.compareTo(BigDecimal.ZERO) > 0
            && (capitalBase.compareTo(BigDecimal.ZERO) <= 0
                || openingValue.multiply(BigDecimal.valueOf(100)).compareTo(capitalBase) >= 0);
    Double growthRatePct =
        openingBaseMeaningful
            ? closingValue
                .subtract(openingValue)
                .multiply(BigDecimal.valueOf(100))
                .divide(openingValue, 6, RoundingMode.HALF_UP)
                .doubleValue()
            : null;

    // 기간 손익률 - 넣어 둔 돈 대비 얼마를 벌었나. 자산 증가율(평가액 기준)·TWR(입출금 제거)과 분모가
    // 다른 별개의 값이다. 실측 2026-08-27(올해): 76.66% / 92.88% / 94.93% 로 셋 다 다르다.
    //
    // 기초 평가액이 0 이라 증가율을 못 내는 '전체' 기간에서도 이 값은 나온다 - 분모에 유입 원금이
    // 들어가기 때문이다(실측 '전체': 증가율 계산 불가, 손익률 190.18%).
    Double periodProfitRatePct =
        capitalBase.compareTo(BigDecimal.ZERO) > 0
            ? periodProfit
                .multiply(BigDecimal.valueOf(100))
                .divide(capitalBase, 6, RoundingMode.HALF_UP)
                .doubleValue()
            : null;

    return new TradeProfitTimeSeriesSummary(
        openingValue,
        closingValue,
        growthRatePct,
        compoundedDays > 0 && Double.isFinite(timeWeightedFactor)
            ? (timeWeightedFactor - 1.0d) * 100.0d
            : null,
        periodProfit,
        principalDelta,
        unrealizedStart,
        unrealizedEnd,
        unrealizedEndPct,
        recoveredAmount,
        netNewProfit,
        maxDrawdown < 0.0d ? maxDrawdown * 100.0d : null,
        maxDrawdown < 0.0d ? drawdownPeakDate : null,
        maxDrawdown < 0.0d ? drawdownTroughDate : null,
        compoundedDays > 0 && peakFactor > 0.0d
            ? ((timeWeightedFactor - peakFactor) / peakFactor) * 100.0d
            : null,
        periodProfitRatePct,
        peakPoint == null ? null : peakPoint.totalHoldingsValue(),
        peakValueDate,
        troughPoint == null ? null : troughPoint.totalHoldingsValue(),
        troughValueDate);
  }

  /**
   * 매도로 빠져나가는 원가(COGS)를 증권사 기록 실현손익에서 역산한다.
   *
   * <p>기록 실현손익의 정의는 {@code 매도금액 - 원가 - 세금} 이다 &mdash; <b>매도 수수료는 빼지 않는다.</b> 실측(사용자 매도 중 실현손익이 기록된
   * 54 건 전부): 40 건이 이 정의와 1 원 이내로 일치했고, 수수료까지 뺀 정의와 일치한 건은 <b>0 건</b>이었다. 나머지 14 건은 증권사 평균단가가 앱의
   * WMA 와 달라 어느 쪽과도 맞지 않는다.
   *
   * <p>그래서 매도 <i>실수령</i>(수수료까지 뺀 금액)에서 역산하면 COGS 가 매도 수수료만큼 작아지고, 그만큼 보유 원가가 부풀어 남는다. 실측 피해: 한 종목
   * 보유 원가가 시계열과 종목별 표(WMA)에서 어긋났는데, 그 차이가 마지막 전량매도 이후의 <b>매도 수수료 합과 1 원 오차 없이 같았다</b> &mdash; 원인이
   * 수수료라는 것을 그대로 보여 준다.
   *
   * @param sellAmount 매도금액(단가 x 수량, 수수료·세금 차감 전)
   * @param tax 매도 세금
   * @param recordedProfit 증권사가 기록한 실현손익
   */
  static BigDecimal costOfGoodsSold(
      BigDecimal sellAmount, BigDecimal tax, BigDecimal recordedProfit) {
    return nz(sellAmount).subtract(nz(tax)).subtract(nz(recordedProfit));
  }

  /** 실현손익 기록이 없어 역산할 수 없는 매도의 원가: 평균단가 x 수량(AverageCostProfitCalculator 와 같다). */
  static BigDecimal averageCost(BigDecimal totalCost, long heldQuantity, int soldQuantity) {
    return heldQuantity <= 0
        ? BigDecimal.ZERO
        : totalCost
            .multiply(BigDecimal.valueOf(soldQuantity))
            .divide(BigDecimal.valueOf(heldQuantity), 10, RoundingMode.HALF_UP);
  }

  /** 타임존 ID 문자열을 해석한다. 비었으면 서버 기본 타임존, 알 수 없으면 400. */
  private static ZoneId resolveZoneIdOrDefault(String timeZone) {
    return RequestZoneUtil.parse(timeZone, ZoneId.systemDefault());
  }

  /** 보유·거래·손익이 모두 0인 해(자산이 비어 있던 기간)인지. */
  private static boolean isEmptyBucket(TradeProfitTimeSeriesSummary summary) {
    return summary == null
        || (nz(summary.periodProfit()).signum() == 0
            && nz(summary.principalDelta()).signum() == 0
            && nz(summary.closingValue()).signum() == 0
            && nz(summary.openingValue()).signum() == 0);
  }

  /** 시점까지 쌓인 총 손익 = 미실현(평가액 - 원금) + 누적 실현손익 + 누적 배당. */
  private static BigDecimal accumulatedProfit(TradeProfitTimeSeriesPoint point) {
    return nz(point.totalHoldingsValue())
        .subtract(nz(point.totalHoldingsCost()))
        .add(nz(point.cumulativeRealizedProfit()))
        .add(nz(point.cumulativeDividend()));
  }

  private LocalDate toLocalDate(Instant instant, ZoneId zoneId) {
    return instant.atZone(zoneId).toLocalDate();
  }

  /**
   * 종목 그룹의 가격이 쓰이는 마지막 날. 다 팔아 잔량이 0 이하인 그룹은 마지막 거래일까지(그 뒤로는 평가 대상이 아니다), 아니면 출력 끝까지. 종가 조회 범위와 원주가
   * 조회 범위가 같은 규칙을 쓴다(예전엔 두 벌 - 2026-10-22 정리).
   */
  private static LocalDate holdingEnd(
      String groupKey,
      LocalDate outputEnd,
      Map<String, Long> netQuantityByGroup,
      Map<String, LocalDate> lastTradeDayByGroup) {
    Long net = netQuantityByGroup.get(groupKey);
    if (net != null && net <= 0L) {
      LocalDate closedOn = lastTradeDayByGroup.get(groupKey);
      if (closedOn != null && closedOn.isBefore(outputEnd)) {
        return closedOn;
      }
    }
    return outputEnd;
  }

  /**
   * 시계열에서 배당을 세는 날 - 기준일이 있으면 배당락일(기준일의 앞 거래일), 없으면 지급일.
   *
   * <p>기준일이 지급일과 같으면 모르는 것으로 본다 - 원장 가져오기는 기준일 칸에 지급일을 넣는다(실측 2026-11-02: 228 건 전부 같음). 그 값으로 배당락일을
   * 내면 "지급일 하루 전 평일" 이라는 실제와 다른 날이 된다.
   */
  static LocalDate dividendDay(Dividend dividend, ZoneId zoneId) {
    Instant recordDate = dividend.getRecordDate();
    return recordDate != null && !recordDate.equals(dividend.getPayDate())
        ? KrxTradingDays.exDividendDate(toRecordedDate(recordDate, zoneId))
        : toRecordedDate(dividend.getPayDate(), zoneId);
  }

  /**
   * 거래·배당 "일자"를 읽는다.
   *
   * <p>이 값들은 시각이 아니라 날짜다. 저장할 때 KST 09:00(= 자정 UTC)으로 박아 넣는다({@code StockAdminService} 의 변환 규칙, 실측:
   * 거래 250건·배당 193건 전부 00:00:00Z). 그런 값을 요청 타임존으로 변환하면 UTC 서쪽에서 하루 앞당겨져, 가격(LocalDate)과 하루씩 어긋난 채로
   * 시뮬레이션이 돈다.
   *
   * <p>실측 피해: {@code timeZone=America/New_York} 이면 TWR 이 +N% -> -292.65%, 최대 낙폭이 -57% -> -311.65% 로
   * 나왔다. 낙폭은 정의상 -100% 를 넘을 수 없으므로 명백한 오류다.
   *
   * <p>자정 UTC 인 값은 날짜 전용으로 보고 UTC 날짜를 쓴다(= KST 날짜와 같다). 실제 시각이 들어 있는 데이터는 예전처럼 요청 타임존을 따른다.
   */
  static LocalDate toRecordedDate(Instant instant, ZoneId zoneId) {
    ZonedDateTime utc = instant.atZone(ZoneOffset.UTC);
    if (utc.toLocalTime().equals(LocalTime.MIDNIGHT)) {
      return utc.toLocalDate();
    }
    return instant.atZone(zoneId).toLocalDate();
  }

  /** 시계열 지점의 '거래일'. 시뮬레이션이 담아 둔 값을 그대로 쓰고, 없을 때만 예전처럼 타임스탬프를 되돌린다. */
  private static LocalDate pointDate(TradeProfitTimeSeriesPoint point, ZoneId zoneId) {
    LocalDate date = point.date();
    return date != null ? date : point.timestamp().atZone(zoneId).toLocalDate();
  }

  private LocalDate toInclusiveEndDate(Instant instant, ZoneId zoneId) {
    return instant.atZone(zoneId).minusNanos(1).toLocalDate();
  }

  // 인스턴스 상태를 쓰지 않아 static 이며, 같은 패키지의 테스트가 경계를 직접 확인할 수 있게 package-private 이다.
  static BigDecimal resolveEvaluationQuantity(
      int rawQuantity, BigDecimal tradePrice, BigDecimal referencePrice) {
    BigDecimal rawQuantityValue = BigDecimal.valueOf(rawQuantity);
    if (rawQuantity <= 0
        || tradePrice == null
        || tradePrice.compareTo(BigDecimal.ZERO) <= 0
        || referencePrice == null
        || referencePrice.compareTo(BigDecimal.ZERO) <= 0) {
      return rawQuantityValue;
    }

    BigDecimal priceRatio = tradePrice.divide(referencePrice, 10, RoundingMode.HALF_UP);
    BigDecimal corporateActionFactor = detectLikelyCorporateActionFactor(priceRatio);
    return corporateActionFactor != null
        ? rawQuantityValue.multiply(corporateActionFactor)
        : rawQuantityValue;
  }

  /**
   * 평가 수량(수정주가 기준). 그 날의 원주가와 수정 종가가 둘 다 있으면 계수 = 원주가 / 수정 종가로 정확히 환산하고, 없으면 거래가 / 수정 종가를 정수배로
   * 추정한다(resolveEvaluationQuantity).
   *
   * <p>정수배 추정은 공모주(상장일 종가가 공모가 2 배 안팎 = 1/2 병합으로 오판)와 비정수 계수(감자 · 유상증자 조정 - 한 종목 4.45 · 한 종목
   * 1/40~48)를 못 맞췄다(실측 2026-10-01: 43 종목 중 14 종목). 원주가는 그 날 이후의 기업행위를 모두 반영한 정확한 배율이다 - 기업행위가 없던 날은
   * 원주가 = 수정 종가라 계수 1.
   *
   * @param dayAdjustedClose 그 거래일의 수정 종가(다른 날 값이면 계수가 틀리므로 그 날 값만)
   * @param dayRawClose 그 거래일의 원주가(없으면 null)
   * @param fallbackClose 정수배 추정에 쓸 종가(그 날 값이 없으면 직전 값)
   */
  static BigDecimal evaluationQuantity(
      int rawQuantity,
      BigDecimal tradePrice,
      BigDecimal dayAdjustedClose,
      BigDecimal dayRawClose,
      BigDecimal fallbackClose) {
    if (rawQuantity > 0
        && dayRawClose != null
        && dayRawClose.signum() > 0
        && dayAdjustedClose != null
        && dayAdjustedClose.signum() > 0
        && tradePrice != null
        && tradePrice.signum() > 0) {
      // (1) 원장이 이미 수정 단위로 적혀 있으면(거래가가 원주가보다 수정 종가에 가깝다) 환산하지 않는다.
      //     실측 2026-10-02: 한 종목 2018 년 5:1 분할 전 매수가 원장에 분할 뒤 수량 · 가격(220 주 · N 원)으로 적혀 있어
      //     원주가 / 수정 종가(5)를 곱하자 수량이 5 배로 부풀었다(수익률 99% -> -60%).
      double toRaw = Math.abs(Math.log(tradePrice.doubleValue() / dayRawClose.doubleValue()));
      double toAdjusted =
          Math.abs(Math.log(tradePrice.doubleValue() / dayAdjustedClose.doubleValue()));
      if (toAdjusted <= toRaw) {
        return BigDecimal.valueOf(rawQuantity);
      }
      // (2) 수량이 바뀌는 기업행위만 - 수정주가는 분배금 · 배당도 조정해(ETF 1.02~1.03) 그대로 곱하면 배당을 수량으로 한 번 더 센다.
      //     배율이 1 에서 15% 안이면(정수배 추정의 허용 폭과 같다) 수량 그대로.
      BigDecimal factor = dayRawClose.divide(dayAdjustedClose, 10, RoundingMode.HALF_UP);
      if (Math.abs(Math.log(factor.doubleValue())) < Math.log(1.15d)) {
        return BigDecimal.valueOf(rawQuantity);
      }
      return BigDecimal.valueOf(rawQuantity)
          .multiply(dayRawClose)
          .divide(dayAdjustedClose, 10, RoundingMode.HALF_UP);
    }
    return resolveEvaluationQuantity(rawQuantity, tradePrice, fallbackClose);
  }

  /**
   * 원주가 행에서 (일자 -> (종목 -> 수정 종가)) 를 만든다 - 종목마다 종가 범위(priceRange) 안의 날만. 따로 조회하던
   * getDailyClosePricesGrouped 와 같은 결과다(같은 표, 같은 거래량 0 제외, 원주가 범위가 종가 범위를 감싼다).
   */
  static Map<LocalDate, Map<UUID, BigDecimal>> dailyClosesFromRawRows(
      Map<UUID, List<StockRawClose>> rawRows, Map<UUID, LocalDate[]> priceRangeByStockItem) {
    Map<LocalDate, Map<UUID, BigDecimal>> daily = new HashMap<>();
    for (Map.Entry<UUID, LocalDate[]> range : priceRangeByStockItem.entrySet()) {
      List<StockRawClose> rows = rawRows.get(range.getKey());
      if (rows == null) {
        continue;
      }
      LocalDate from = range.getValue()[0];
      LocalDate to = range.getValue()[1];
      for (var row : rows) {
        if (row.adjustedClose() == null
            || row.tradeDate().isBefore(from)
            || row.tradeDate().isAfter(to)) {
          continue;
        }
        daily
            .computeIfAbsent(row.tradeDate(), k -> new HashMap<>())
            .put(range.getKey(), row.adjustedClose());
      }
    }
    return daily;
  }

  /**
   * 가격 차트용 종가 - 원주가를 분할 · 병합 배율로만 맞춘 값(2026-10-02). 그 날 이후에 있었던 배율로 나눈다(한 종목 2018-10-11 원주가 N 은 5:1
   * 분할 뒤 단위로 N).
   *
   * <p>수정 종가는 분배금까지 깎는데 그 수정이 받은 때마다 달라, 처음 한꺼번에 받은 옛 구간만 깎인 채 매일 이어 받은 최근 구간과 붙어 있었다 - 경계에 가짜 하루
   * 변동이 생겼다(종목코드 2026-03-25 수정 +18.65% / 실제 +1.92%). 실제 거래 가격에 분할만 맞추면 어디서나 같은 기준이다. 배율을 정하는 규칙은
   * 평가와 같다(RawValuation · shareMultiplier). 원주가로 이을 수 없는 종목이면 null - 호출부가 수정 종가로 돌아간다.
   *
   * @param rowsAsc 한 종목의 원주가 · 수정 종가, 날짜순(거래량 0 인 날은 빠져 있다)
   */
  static List<StockPriceHistoryPoint> splitAdjustedCloses(List<StockRawClose> rowsAsc) {
    if (rowsAsc == null || rowsAsc.isEmpty()) {
      return null;
    }
    UUID id = rowsAsc.get(0).stockItemId();
    RawValuation valuation = RawValuation.of(Map.of(id, rowsAsc));
    if (!valuation.covers(id)) {
      return null;
    }
    Map<LocalDate, BigDecimal> raw = valuation.rawCloseByStockItem().getOrDefault(id, Map.of());
    List<StockPriceHistoryPoint> descending = new ArrayList<>();
    BigDecimal factor = BigDecimal.ONE;
    for (int index = rowsAsc.size() - 1; index >= 0; index--) {
      LocalDate day = rowsAsc.get(index).tradeDate();
      BigDecimal close = raw.get(day);
      if (close == null) {
        continue;
      }
      if (factor.compareTo(BigDecimal.ONE) != 0) {
        close = close.divide(factor, 2, RoundingMode.HALF_UP);
        if (close.stripTrailingZeros().scale() <= 0) {
          close = close.setScale(0, RoundingMode.UNNECESSARY);
        }
      }
      descending.add(new StockPriceHistoryPoint(day, close));
      Map<UUID, BigDecimal> events = valuation.shareEventsByDay().get(day);
      BigDecimal multiplier = events != null ? events.get(id) : null;
      if (multiplier != null) {
        // 그 날 장 시작 전에 주식 수가 배율만큼 바뀌었다 - 그 앞날들의 가격은 배율로 나눠야 같은 단위다.
        factor = factor.multiply(multiplier);
      }
    }
    Collections.reverse(descending);
    return descending;
  }

  /** 하루 원주가 변화가 이 밖이면 시장 움직임이 아니다(가격제한폭 ±30%, 2015-06 이전은 ±15% 라 더 안쪽). */
  private static final double PRICE_LIMIT_UP = 1.3d;

  private static final double PRICE_LIMIT_DOWN = 0.7d;

  /**
   * 원주가 평가(2026-10-02). 수정 종가는 받은 때마다 기준이 달라(KIS 는 분배금까지 수정한다) 같은 종목 안에서도 이어지지 않았고, 분배락 하락을 지운 채
   * 지급일에 분배금을 또 더해 두 번 셌다. 원주가 x 그날의 실제 주식 수는 실제 평가액 그대로다.
   *
   * <p>실제 주식 수는 매매로만 바뀌지 않는다 - 분할 · 병합 · 무상증자 날 배율을 곱한다(shareMultiplier). 원주가가 빈 날은 직전 날 배율로 메운다.
   * 보유 첫날부터 원주가가 없거나 배율을 못 정한 날이 있는 종목은 covers=false - 예전처럼 수정 종가로 평가한다.
   *
   * @param rawCloseByStockItem 종목 -> 날짜 -> 원주가(빈 날 제외)
   * @param adjustedCloseByStockItem 종목 -> 날짜 -> 수정 종가
   * @param rawClosesByDay 날짜 -> 종목 -> 원주가(원주가로 평가하는 종목만)
   * @param shareEventsByDay 날짜 -> 종목 -> 주식 수 배율(그날 장 시작 전에 곱한다)
   * @param covered 원주가로 평가하는 종목
   */
  record RawValuation(
      Map<UUID, Map<LocalDate, BigDecimal>> rawCloseByStockItem,
      Map<UUID, Map<LocalDate, BigDecimal>> adjustedCloseByStockItem,
      Map<LocalDate, Map<UUID, BigDecimal>> rawClosesByDay,
      Map<LocalDate, Map<UUID, BigDecimal>> shareEventsByDay,
      Set<UUID> covered) {

    /** 0 원 매수가 이 날수 안에서 배율 뒤에 오면 같은 기업행위다(무상증자 신주 입고 - 한 종목 권리락 10-08, 입고 10-28). */
    static final int BONUS_LISTING_DAYS = 60;

    static RawValuation of(Map<UUID, List<StockRawClose>> rows) {
      Map<UUID, Map<LocalDate, BigDecimal>> raw = new HashMap<>();
      Map<UUID, Map<LocalDate, BigDecimal>> adjusted = new HashMap<>();
      Map<LocalDate, Map<UUID, BigDecimal>> byDay = new HashMap<>();
      Map<LocalDate, Map<UUID, BigDecimal>> events = new HashMap<>();
      Set<UUID> covered = new HashSet<>();
      for (Map.Entry<UUID, List<StockRawClose>> entry : rows.entrySet()) {
        UUID id = entry.getKey();
        boolean complete = !entry.getValue().isEmpty();
        Map<LocalDate, BigDecimal> stockEvents = new HashMap<>();
        StockRawClose previous = null;
        for (var original : entry.getValue()) {
          var row = original;
          if (row.adjustedClose() != null) {
            adjusted
                .computeIfAbsent(id, key -> new HashMap<>())
                .put(row.tradeDate(), row.adjustedClose());
          }
          if (row.rawClose() == null || row.rawClose().signum() <= 0) {
            // 원주가가 빈 날(받기 실패 · 아직 안 받은 오늘)은 직전 날의 원주가 / 수정 종가 배율로 메운다. 이 하루 때문에 종목 전체를 수정 종가
            // 평가로 되돌리면 지난 수익률이 통째로 바뀐다. 수정 종가와 같이 움직이므로 기업행위로 읽히지 않는다. 앞에 받은 날이 없으면 못 메운다.
            if (previous == null
                || row.adjustedClose() == null
                || row.adjustedClose().signum() <= 0
                || previous.adjustedClose() == null
                || previous.adjustedClose().signum() <= 0) {
              complete = false;
              continue;
            }
            row =
                new StockRawClose(
                    id,
                    row.tradeDate(),
                    row.adjustedClose()
                        .multiply(previous.rawClose())
                        .divide(previous.adjustedClose(), 4, RoundingMode.HALF_UP),
                    row.adjustedClose());
          }
          raw.computeIfAbsent(id, key -> new HashMap<>()).put(row.tradeDate(), row.rawClose());
          if (previous != null) {
            BigDecimal multiplier =
                shareMultiplier(
                    previous.rawClose(),
                    row.rawClose(),
                    previous.adjustedClose(),
                    row.adjustedClose());
            if (multiplier == null && outsidePriceLimit(previous.rawClose(), row.rawClose())) {
              // 시장 움직임은 아닌데 배율을 못 정했다(수정 종가도 같이 뛰었다) - 이 종목은 원주가로 평가하지 않는다.
              log.warn(
                  "[raw valuation] share multiplier unresolved - stockItemId={}, {} -> {}",
                  id,
                  previous.tradeDate(),
                  row.tradeDate());
              complete = false;
            } else if (multiplier != null) {
              stockEvents.put(row.tradeDate(), multiplier);
            }
          }
          previous = row;
        }
        if (complete) {
          covered.add(id);
          raw.getOrDefault(id, Map.of())
              .forEach((day, close) ->
                  byDay.computeIfAbsent(day, key -> new HashMap<>()).put(id, close));
          stockEvents.forEach((day, multiplier) ->
              events.computeIfAbsent(day, key -> new HashMap<>()).put(id, multiplier));
        }
      }
      return new RawValuation(raw, adjusted, byDay, events, covered);
    }

    boolean covers(UUID stockItemId) {
      return covered.contains(stockItemId);
    }

    BigDecimal adjustedCloseOn(UUID stockItemId, LocalDate day) {
      Map<LocalDate, BigDecimal> byDay = adjustedCloseByStockItem.get(stockItemId);
      return byDay == null ? null : byDay.get(day);
    }

    /** 이 0 원 매수가 바로 앞 배율(무상증자 · 분할)의 신주 입고인가 - 그렇다면 주식 수는 배율로 이미 늘었다. */
    boolean isListingOfPriorShareEvent(UUID stockItemId, LocalDate day) {
      if (!covers(stockItemId)) {
        return false;
      }
      for (int back = 0; back <= BONUS_LISTING_DAYS; back++) {
        Map<UUID, BigDecimal> events = shareEventsByDay.get(day.minusDays(back));
        if (events != null && events.containsKey(stockItemId)) {
          return true;
        }
      }
      return false;
    }
  }

  private static boolean outsidePriceLimit(BigDecimal previousRaw, BigDecimal raw) {
    double move = raw.doubleValue() / previousRaw.doubleValue();
    return move > PRICE_LIMIT_UP || move < PRICE_LIMIT_DOWN;
  }

  /**
   * 하루 사이 주식 수 배율(분할 5:1 이면 5, 병합 10:1 이면 0.1). 기업행위가 없으면 null.
   *
   * <p>원주가가 가격제한폭 밖으로 움직였을 때만 본다(시장 움직임으로는 못 넘는다). 배율은 (전날 원주가 / 수정 종가) / (그날 원주가 / 수정 종가) - 수정 종가는
   * 그 기업행위를 지운 값이라 둘의 비가 정확한 배율이다. 단순 비율(snapToSimpleRatio)에 0.5% 안이면 그 비율로 맞춘다(한 종목 4.9929 -> 5).
   * 배율이 1 에서 15% 안이면(분배금 수정 수준) 주식 수는 그대로다. 수정 종가도 가격제한폭 밖으로 뛰었으면 둘을 가를 수 없어 null - 호출한 쪽이 그 종목을
   * 원주가 평가에서 뺀다.
   *
   * <p>한계: 출자전환 같은 희석(한 종목 2017-10-30 재상장, 배율 2.0)도 수정 종가가 지운 값이라 분할처럼 읽힌다 - 그 날 보유가 없어 지금 결과에는 영향이
   * 없다.
   */
  static BigDecimal shareMultiplier(
      BigDecimal previousRaw, BigDecimal raw, BigDecimal previousAdjusted, BigDecimal adjusted) {
    if (previousRaw == null
        || raw == null
        || previousAdjusted == null
        || adjusted == null
        || previousRaw.signum() <= 0
        || raw.signum() <= 0
        || previousAdjusted.signum() <= 0
        || adjusted.signum() <= 0
        || !outsidePriceLimit(previousRaw, raw)
        || outsidePriceLimit(previousAdjusted, adjusted)) {
      return null;
    }
    BigDecimal multiplier =
        previousRaw
            .multiply(adjusted)
            .divide(raw.multiply(previousAdjusted), 10, RoundingMode.HALF_UP);
    multiplier = snapToSimpleRatio(multiplier);
    if (Math.abs(Math.log(multiplier.doubleValue())) < Math.log(1.15d)) {
      return null;
    }
    return multiplier;
  }

  /**
   * 매매 한 건의 실제 주식 수(원주가 평가용). 원장은 보통 그날의 실제 주식 수로 적혀 있다. 원장이 나중 기업행위 단위로 고쳐 적혀 있으면(거래가가 원주가보다 수정
   * 종가에 가깝고, 둘의 배율이 1 에서 15% 밖) 수량 x 수정 종가 / 원주가 - 한 종목 2018-04 매수가 분할 뒤 단위(220 주 · N 원)로 적혀 그날
   * 실제로는 44 주였다.
   */
  static BigDecimal rawShareQuantity(
      int quantity, BigDecimal tradePrice, BigDecimal dayRawClose, BigDecimal dayAdjustedClose) {
    BigDecimal shares = BigDecimal.valueOf(quantity);
    if (quantity <= 0
        || tradePrice == null
        || tradePrice.signum() <= 0
        || dayRawClose == null
        || dayRawClose.signum() <= 0
        || dayAdjustedClose == null
        || dayAdjustedClose.signum() <= 0) {
      return shares;
    }
    double toRaw = Math.abs(Math.log(tradePrice.doubleValue() / dayRawClose.doubleValue()));
    double toAdjusted =
        Math.abs(Math.log(tradePrice.doubleValue() / dayAdjustedClose.doubleValue()));
    double factor = Math.abs(Math.log(dayRawClose.doubleValue() / dayAdjustedClose.doubleValue()));
    // 고쳐 적힌 원장은 거래가가 수정 종가와 거의 같다(한 종목 N / N). 공모가는 그날 종가와 멀어 수정 종가 쪽이 "더 가까울" 뿐인
    // 경우가 있다 - 한 종목 공모 35,000 · 상장일 원주가 91,000 · 수정 45,500(뒤의 1:1 무상증자) 을 고쳐 적힌 것으로 읽어 4 주를 2 주로
    // 셌다(2026-10-02). 그래서 수정 종가에서 10% 안일 때만 고쳐 적힌 것으로 본다.
    if (toAdjusted < toRaw && toAdjusted < Math.log(1.1d) && factor >= Math.log(1.15d)) {
      // 배율은 단순 비율로 맞춘다 - 수정 종가는 분배금까지 조금 깎여 있어(한 종목 2018-04-12 원주가 / 수정 4.99) 그대로 나누면 주식 수가
      // 0.1% 남짓 어긋나고 그 시점 평균 단가도 N 이 아니라 N 로 그려졌다(2026-10-02).
      BigDecimal splitFactor =
          snapToSimpleRatio(dayRawClose.divide(dayAdjustedClose, 10, RoundingMode.HALF_UP));
      return shares.divide(splitFactor, 10, RoundingMode.HALF_UP);
    }
    return shares;
  }

  /**
   * 분할 · 병합 · 무상증자에 실제로 나오는 비율(정수배, 1/2 · 1/4 · 1/5 · 1/10, 3/2 · 6/5 같은 분모 2 · 4 · 5 · 10)에서 0.5%
   * 안이면 그 비율로 맞춘다(4.9929 -> 5). 아니면 그대로(4.45 -> 4.45). 분모를 1~10 전부 · 2% 로 두면 거의 아무 값이나 가까운 분수로
   * 끌려갔다(4.45 -> 4.5, 31/7).
   */
  static BigDecimal snapToSimpleRatio(BigDecimal ratio) {
    double value = ratio.doubleValue();
    for (int denominator : new int[] {1, 2, 4, 5, 10}) {
      long numerator = Math.round(value * denominator);
      if (numerator >= 1 && Math.abs(Math.log(value * denominator / numerator)) < 0.005d) {
        return BigDecimal.valueOf(numerator)
            .divide(BigDecimal.valueOf(denominator), 10, RoundingMode.HALF_UP);
      }
    }
    return ratio;
  }

  private static BigDecimal rawCloseOn(
      Map<UUID, Map<LocalDate, BigDecimal>> rawCloseByStockItem, UUID stockItemId, LocalDate day) {
    Map<LocalDate, BigDecimal> byDay = rawCloseByStockItem.get(stockItemId);
    return byDay == null ? null : byDay.get(day);
  }

  static BigDecimal detectLikelyCorporateActionFactor(BigDecimal priceRatio) {
    if (priceRatio == null || priceRatio.compareTo(BigDecimal.ZERO) <= 0) {
      return null;
    }

    if (priceRatio.compareTo(BigDecimal.ONE) >= 0) {
      BigDecimal directFactor = priceRatio.setScale(0, RoundingMode.HALF_UP);
      if (directFactor.compareTo(MIN_CORPORATE_ACTION_FACTOR) >= 0
          && isWithinCorporateActionTolerance(priceRatio, directFactor)) {
        return directFactor;
      }
    }

    BigDecimal inverseRatio = BigDecimal.ONE.divide(priceRatio, 10, RoundingMode.HALF_UP);
    BigDecimal reverseSplitBase = inverseRatio.setScale(0, RoundingMode.HALF_UP);
    if (reverseSplitBase.compareTo(MIN_CORPORATE_ACTION_FACTOR) >= 0) {
      BigDecimal reverseSplitFactor =
          BigDecimal.ONE.divide(reverseSplitBase, 10, RoundingMode.HALF_UP);
      if (isWithinCorporateActionTolerance(priceRatio, reverseSplitFactor)) {
        return reverseSplitFactor;
      }
    }

    return null;
  }

  private static boolean isWithinCorporateActionTolerance(
      BigDecimal actualRatio, BigDecimal candidateFactor) {
    BigDecimal relativeDelta =
        actualRatio
            .subtract(candidateFactor)
            .abs()
            .divide(candidateFactor.abs(), 6, RoundingMode.HALF_UP);
    return relativeDelta.compareTo(CORPORATE_ACTION_FACTOR_TOLERANCE) <= 0;
  }

  /**
   * 요청에 실린 계좌가 모두 그 사용자 것인지 확인한다. calculateProfit 이 하던 검증과 같다.
   *
   * <p>비교는 <b>요청자 기준</b>으로 한다. 계좌 쪽을 기준으로 삼으면 소유자가 비어 있는 계좌에서 {@link NullPointerException} 이 나 인가
   * 거부(400) 대신 500 이 된다. 소유자를 모르는 계좌는 "그 사용자 것이 아니다" 로 보는 편이 안전하다.
   */
  private void assertAccountsOwnedBy(List<Account> accountList, UUID userId) {
    for (Account account : accountList) {
      if (userId == null || !userId.equals(account.getUserId())) {
        StockErrorCode.INVALID_USER_ID.throwException(userId, account.getId());
      }
    }
  }

  private List<Trade> loadAllTrades(TradeProfitRequest request) {
    return switch (request.getRequestType()) {
      case USER -> {
        // 계좌를 먼저 읽어 id 를 뽑고 다시 거래를 읽던 왕복 2회를 조인 1회로 줄인다.
        // 이 엔드포인트는 시간의 3/4 을 DB 왕복 대기로 쓰므로(실측: 소켓 대기 51.6% + 드라이버 9.1%)
        // 왕복 하나가 그대로 응답 시간이다.
        //
        // 계좌도 거래도 없는 사용자는 오류가 아니라 '아직 아무것도 없는 사용자'다. 예전에는 여기서
        // 400 을 던져, 가입만 하고 계좌를 아직 안 만든 사용자에게 대시보드 조각이 통째로 오류 상자로
        // 나갔다(실측: 데이터 없는 userId 로 calculateProfit, timeSeries, timeSeriesWithSummary,
        // holdingsSnapshot, holdingsSnapshotBatch 5 개가 모두 400 · StockErrorCode.INVALID_USER_ID).
        // 빈 결과를 돌려주면 화면이 "데이터 없음" 을 그린다.
        //
        // 남의 계좌를 보려는 요청은 이 분기로 오지 않는다. accountIdList 를 준 요청은 USER_ACCOUNT
        // 경로로 가고 거기서 소유권을 검사한다.
        yield tradeService.findByUserId(request.getUserId());
      }
      case USER_ACCOUNT -> {
        var accountList = accountService.findByIdIn(request.getAccountIdList());
        if (accountList.isEmpty()) {
          StockErrorCode.INVALID_USER_ID.throwException();
        }
        // 남의 계좌 id 를 넣어도 그대로 읽히던 구멍(한때 여기만 검증이 빠져 있었다). 계좌는 이미
        // 읽어둔 것이라 조회가 늘지 않는다. calculateProfit 도 이 메서드를 쓴다.
        assertAccountsOwnedBy(accountList, request.getUserId());
        yield tradeService.findByAccountIdIn(request.getAccountIdList());
      }
      case USER_STOCKITEM -> {
        var accountList = accountService.findByUserId(request.getUserId());
        // 계좌가 아직 없는 사용자는 오류가 아니라 빈 결과다.
        if (accountList.isEmpty()) {
          yield List.of();
        }
        assertAccountsOwnedBy(accountList, request.getUserId());
        yield tradeService.findByAccountIdInAndStockItemIdIn(
            accountList.stream().map(Account::getId).toList(), request.getStockItemIdList());
      }
      case USER_ACCOUNT_STOCKITEM -> {
        var accountList = accountService.findByIdIn(request.getAccountIdList());
        if (accountList.isEmpty()) {
          StockErrorCode.INVALID_USER_ID.throwException();
        }
        assertAccountsOwnedBy(accountList, request.getUserId());
        yield tradeService.findByAccountIdInAndStockItemIdIn(
            request.getAccountIdList(), request.getStockItemIdList());
      }
    };
  }

  List<TradeProfitTimeSeriesPoint> applyGranularity(
      List<TradeProfitTimeSeriesPoint> series, String granularity, ZoneId zoneId) {
    // AUTO: 일별은 400 점(1 년 남짓)까지 그대로, 주는 1,500 점(약 4 년)까지, 그 위는 달. 예전 기준(180 · 730)은 1 년을 주 56 점으로
    // 줄여 PC 폭 그래프의 선이 성겼다(2026-12-03).
    boolean weekly =
        "WEEKLY".equalsIgnoreCase(granularity)
            || ("AUTO".equalsIgnoreCase(granularity)
                && series.size() > 400
                && series.size() <= 1500);
    boolean monthly =
        "MONTHLY".equalsIgnoreCase(granularity)
            || ("AUTO".equalsIgnoreCase(granularity) && series.size() > 1500);
    if (!weekly && !monthly) {
      return series;
    }
    List<TradeProfitTimeSeriesPoint> downsampled =
        weekly ? downsampleWeekly(series, zoneId) : downsampleMonthly(series, zoneId);
    // 다운샘플은 각 버킷의 '마지막 거래일' 값만 남기므로, 버킷 중간(예: 주중)에 발생한 실제 일별
    // 최고/최저 평가액이 후보에서 누락된다. 구간 내 실제 최고·최저 '그 날' 포인트를 결과 시리즈에
    // 반드시 포함시켜, 차트의 최고/최저 주석이 정확한 값·날짜를 가리키고 선이 그 지점을 지나게 한다.
    return mergeOpeningPoint(series, mergeHoldingsValueExtremes(series, downsampled));
  }

  /**
   * 구간의 <b>기초</b> 지점을 반드시 남긴다.
   *
   * <p>다운샘플은 버킷마다 마지막 날만 남기므로 첫 버킷의 앞머리가 통째로 사라진다. 그런데 요약의 {@code openingValue} 는 그 사라진 첫 지점의 값이라,
   * 차트의 왼쪽 끝과 카드가 서로 다른 수를 말하게 된다.
   *
   * <p>실측 2026-09-13: '2025년' 은 차트 첫 점이 2025-01-04 N 인데 기초는 2024-12-31 N 이었고, '최근 3년' 은 차트
   * 2023-09-29 N · 기초 2023-09-13 N 로 N 만 원 차이에 오르내림의 방향까지 달라 보였다. 끝 지점은 마지막 버킷의 마지막 날이라 이미 남는다.
   *
   * <p>흐름값(거래 건수 · 매도 수량 · 일별 실현손익)은 0 으로 둔다 - 그 날의 흐름은 이미 첫 버킷의 대표 지점에 합산돼 있어, 다시 실으면 두 번 세어진다. 최고
   * · 최저 waypoint 와 같은 규칙이다.
   */
  private List<TradeProfitTimeSeriesPoint> mergeOpeningPoint(
      List<TradeProfitTimeSeriesPoint> daily, List<TradeProfitTimeSeriesPoint> downsampled) {
    if (daily == null || daily.isEmpty()) {
      return downsampled;
    }
    TradeProfitTimeSeriesPoint opening = daily.get(0);
    if (opening == null || opening.timestamp() == null) {
      return downsampled;
    }
    for (TradeProfitTimeSeriesPoint point : downsampled) {
      if (point != null && opening.timestamp().equals(point.timestamp())) {
        return downsampled;
      }
    }
    List<TradeProfitTimeSeriesPoint> result = new ArrayList<>(downsampled);
    result.add(
        new TradeProfitTimeSeriesPoint(
            opening.timestamp(),
            opening.cumulativeRealizedProfit(),
            BigDecimal.ZERO,
            0L,
            0L,
            0L,
            opening.totalHoldingsValue(),
            opening.totalHoldingsCost(),
            opening.cumulativeTotalProfit(),
            opening.cumulativeDividend(),
            opening.date(),
            opening.cumulativeNetCashFlow(),
            opening.cumulativeGrossInflow()));
    result.sort(Comparator.comparing(TradeProfitTimeSeriesPoint::timestamp));
    return result;
  }

  /** 구간 내 실제 일별 최고/최저 평가액 포인트를 다운샘플 결과에 병합한다(누락 시에만 추가). */
  private List<TradeProfitTimeSeriesPoint> mergeHoldingsValueExtremes(
      List<TradeProfitTimeSeriesPoint> daily, List<TradeProfitTimeSeriesPoint> downsampled) {
    TradeProfitTimeSeriesPoint maxPoint = null;
    TradeProfitTimeSeriesPoint minPoint = null;
    for (TradeProfitTimeSeriesPoint p : daily) {
      // 요약(summarizeSeries)과 같은 규칙으로 0 인 날을 뺀다. 규칙이 갈리면 카드가 말하는 저점과
      // 차트가 찍는 저점이 달라진다(실측 '전체': 0 을 세면 차트는 늘 "최저 0원" 을 그린다).
      if (p == null
          || p.timestamp() == null
          || p.totalHoldingsValue() == null
          || p.totalHoldingsValue().signum() <= 0) {
        continue;
      }
      if (maxPoint == null || p.totalHoldingsValue().compareTo(maxPoint.totalHoldingsValue()) > 0) {
        maxPoint = p;
      }
      if (minPoint == null || p.totalHoldingsValue().compareTo(minPoint.totalHoldingsValue()) < 0) {
        minPoint = p;
      }
    }
    if (maxPoint == null) {
      return downsampled;
    }
    Set<Instant> present =
        downsampled.stream()
            .map(TradeProfitTimeSeriesPoint::timestamp)
            .collect(Collectors.toCollection(HashSet::new));
    List<TradeProfitTimeSeriesPoint> result = new ArrayList<>(downsampled);
    for (TradeProfitTimeSeriesPoint extreme : List.of(maxPoint, minPoint)) {
      if (present.add(extreme.timestamp())) {
        // 순수 평가액 waypoint: 거래 카운트/매도 수량/일별 실현손익은 이미 인접 버킷 합계에
        // 반영되어 있으므로 0으로 두어 이중 계산을 막는다.
        result.add(
            new TradeProfitTimeSeriesPoint(
                extreme.timestamp(),
                extreme.cumulativeRealizedProfit(),
                BigDecimal.ZERO,
                0L,
                0L,
                0L,
                extreme.totalHoldingsValue(),
                extreme.totalHoldingsCost(),
                extreme.cumulativeTotalProfit(),
                extreme.cumulativeDividend(),
                extreme.date(),
                extreme.cumulativeNetCashFlow(),
                extreme.cumulativeGrossInflow()));
      }
    }
    result.sort(Comparator.comparing(TradeProfitTimeSeriesPoint::timestamp));
    return result;
  }

  /** 주(ISO, 월요일 시작)마다 줄인다. */
  static List<TradeProfitTimeSeriesPoint> downsampleWeekly(
      List<TradeProfitTimeSeriesPoint> series, ZoneId zoneId) {
    // 주 키도 월과 같은 '거래일'(pointDate)에서 만든다(2026-10-21 정리). 예전엔 주만 타임스탬프를 요청 타임존으로 되돌려 읽었는데,
    // 시계열 지점의 타임스탬프가 그 존의 0 시라 결과는 같았다 - 두 갈래가 같은 읽기를 쓰게 맞춘 것뿐이다.
    return downsample(series, p -> pointDate(p, zoneId).with(WeekFields.ISO.dayOfWeek(), 1));
  }

  /** 달마다 줄인다. */
  static List<TradeProfitTimeSeriesPoint> downsampleMonthly(
      List<TradeProfitTimeSeriesPoint> series, ZoneId zoneId) {
    return downsample(series, p -> YearMonth.from(pointDate(p, zoneId)));
  }

  /**
   * 구간(주 · 달)마다 마지막 지점을 남긴다 - 총자산 · 원금 같은 상태값은 그 지점 값이다. 흐름값(tradeCount · buyCount · tradeVolume ·
   * dailyRealizedProfit)은 구간 합으로 바꾼다.
   *
   * <p>tradeVolume 도 흐름값(그 기간의 매도 수량)이라 합산해야 한다. 마지막 날 값을 그대로 쓰면 그 하루에 매도가 없었으면 0 이 되어, 같은 구간인데
   * granularity 에 따라 합계가 달라진다(실측: 일 N / 주 680 / 월 N).
   */
  private static <K> List<TradeProfitTimeSeriesPoint> downsample(
      List<TradeProfitTimeSeriesPoint> series, Function<TradeProfitTimeSeriesPoint, K> bucketKey) {
    return series.stream().collect(Collectors.groupingBy(bucketKey)).values().stream()
        .map(bucket -> {
          TradeProfitTimeSeriesPoint last =
              bucket.stream()
                  .max(Comparator.comparing(TradeProfitTimeSeriesPoint::timestamp))
                  .orElse(null);
          if (last == null) return null;
          long tradeCount = bucket.stream().mapToLong(TradeProfitTimeSeriesPoint::tradeCount).sum();
          long buyCount = bucket.stream().mapToLong(TradeProfitTimeSeriesPoint::buyCount).sum();
          long tradeVolume =
              bucket.stream().mapToLong(TradeProfitTimeSeriesPoint::tradeVolume).sum();
          BigDecimal dailyRealized =
              bucket.stream()
                  .map(p ->
                      p.dailyRealizedProfit() != null ? p.dailyRealizedProfit() : BigDecimal.ZERO)
                  .reduce(BigDecimal.ZERO, BigDecimal::add);
          return new TradeProfitTimeSeriesPoint(
              last.timestamp(),
              last.cumulativeRealizedProfit(),
              dailyRealized,
              tradeCount,
              buyCount,
              tradeVolume,
              last.totalHoldingsValue(),
              last.totalHoldingsCost(),
              last.cumulativeTotalProfit(),
              last.cumulativeDividend(),
              last.date(),
              last.cumulativeNetCashFlow(),
              last.cumulativeGrossInflow());
        })
        .filter(Objects::nonNull)
        .sorted(Comparator.comparing(TradeProfitTimeSeriesPoint::timestamp))
        .collect(Collectors.toList());
  }

  public List<TradeResponse> getTradeHistory(TradeSearchRequest request) {
    // 사용자 자체가 없는 요청은 "거래가 없는 사용자" 가 아니라 잘못된 요청이다. 빈 배열을 돌려주면
    // 부르는 쪽이 userId 를 흘린 것을 눈치채지 못하고 "거래 0건" 으로 읽는다 - 원장에서는 가장 나쁜 실패다.
    // 실측 2026-09-11: userId 없이 부르면 같은 계열 8개(dividend·ledgerIntegrity·dataStatus·dataFirstDate
    // ·periodSummary·yearlyCost·activityFilterIds)는 400 인데 이 엔드포인트만 200 [] 이었다.
    // 계좌가 아직 없는 '정상적인 빈 사용자' 는 그대로 빈 결과다(아래 accountList.isEmpty()).
    if (request.userId() == null) {
      StockErrorCode.INVALID_USER_ID.throwException();
    }

    // 1. Fetch all trades for the accounts/stockItems
    List<Trade> tradeList = null;

    List<Account> accountList = accountService.findByUserId(request.userId());
    List<UUID> validAccountIds = accountList.stream().map(Account::getId).toList();

    // 남의 계좌 id 를 짚은 요청은 계좌가 하나도 없는 사용자에게도 똑같이 거절해야 한다.
    // 예전에는 accountList 가 비면 소유권 검사 앞에서 먼저 빈 결과로 돌아가, 계좌를 가진 사용자는 400 인데
    // 계좌가 없는 사용자는 200 [] 라는 두 갈래가 생겼다(실측 2026-09-11: 없는 userId + 실제 계좌 id 로 200 []).
    // 데이터가 새지는 않았지만, 같은 잘못을 다르게 답하면 부르는 쪽이 그 잘못을 못 본다.
    if (request.accountIdList() != null
        && !request.accountIdList().isEmpty()
        && !validAccountIds.containsAll(request.accountIdList())) {
      StockErrorCode.INVALID_USER_ID.throwException();
    }

    // 계좌가 아직 없는 사용자는 오류가 아니라 '아직 아무것도 없는 사용자' 다(빈 결과).
    if (accountList.isEmpty()) {
      return List.of();
    }

    if (request.accountIdList() != null && !request.accountIdList().isEmpty()) {
      if (request.stockItemIdList() != null && !request.stockItemIdList().isEmpty()) {
        tradeList =
            tradeService.findByAccountIdInAndStockItemIdIn(
                request.accountIdList(), request.stockItemIdList());
      } else {
        tradeList = tradeService.findByAccountIdIn(request.accountIdList());
      }
    } else {
      // All user accounts
      if (request.stockItemIdList() != null && !request.stockItemIdList().isEmpty()) {
        tradeList =
            tradeService.findByAccountIdInAndStockItemIdIn(
                validAccountIds, request.stockItemIdList());
      } else {
        tradeList = tradeService.findByAccountIdIn(validAccountIds);
      }
    }

    if (tradeList == null || tradeList.isEmpty()) {
      return List.of();
    }

    // 거래 목록에 붙일 종목 '이름'만 필요하다. 예전에는 종목 테이블을 통째로 읽었는데
    // (실측: 전체 86개 중 이 사용자가 거래한 것은 42개 -> 44개가 낭비), findAll 은 태그 테이블까지
    // 한 번 더 읽는다(실측: /api/trade 한 요청의 DB 커넥션 획득 6회). 이름만 쓰므로 거래에 실제로
    // 등장하는 종목만, 태그 없이 읽는다. 사용자가 늘어도 조회량이 전체 종목 수를 따라가지 않는다.
    Set<UUID> tradedStockItemIds = new HashSet<>();
    for (Trade trade : tradeList) {
      if (trade.getStockItemId() != null) {
        tradedStockItemIds.add(trade.getStockItemId());
      }
    }
    Map<UUID, String> stockItemNames = new HashMap<>();
    stockItemService
        .findAllByIdWithoutTags(tradedStockItemIds)
        .forEach(item -> stockItemNames.put(item.getId(), item.getName()));

    List<TradeResponse> result = new ArrayList<>();

    // Group by accountId and stockItemId to calculate realized profit dynamically
    for (Trade trade : tradeList) {
      boolean inRange = true;
      if (request.startDate() != null && trade.getTradeDate().isBefore(request.startDate()))
        inRange = false;
      // endDate 는 배타적이다 - 게이트는 "선택한 마지막 날 + 1 일 00:00" 을 보낸다(게이트의
      // resolvePeriodEndDate 주석과 date-range-picker 가 같은 규약). 시계열(toInclusiveEndDate)과
      // 필터 id 조회(< :endDate)도 배타로 보는데 이 목록만 포함(<=)이라, 종료 시각에 정확히 걸린
      // 기록이 목록에는 나오고 필터 목록에는 빠졌다(실측: 시작=끝인 창에서 표 14건 · 필터 0건).
      if (request.endDate() != null && !trade.getTradeDate().isBefore(request.endDate()))
        inRange = false;

      if (inRange) {
        int q = trade.getQuantity();
        BigDecimal price = trade.getPrice() != null ? trade.getPrice() : BigDecimal.ZERO;
        BigDecimal amount = price.multiply(BigDecimal.valueOf(q));

        result.add(
            new TradeResponse(
                trade.getId(),
                trade.getAccountId(),
                trade.getStockItemId(),
                stockItemNames.getOrDefault(trade.getStockItemId(), ""),
                trade.getType(),
                trade.getQuantity(),
                trade.getPrice(),
                trade.getFee(),
                trade.getTax(),
                amount,
                trade.getType() == TradeType.SELL ? trade.getRealizedProfit() : null,
                trade.getTradeDate()));
      }
    }

    // Global sort by date descending
    // id 를 부키로 둬야 같은 시각 거래의 순서가 고정된다. 조회 쿼리에 ORDER BY 가 없어 DB 행 순서에
    // 기대면, 게이트가 이 목록을 페이지로 잘라 여러 번 요청할 때 같은 행이 두 페이지에 나오거나 빠질 수 있다.
    result.sort(
        Comparator.comparing(TradeResponse::tradeDate).thenComparing(TradeResponse::id).reversed());

    return result;
  }

  /** 보유 스냅샷. accountId 가 있으면 해당 계좌, 없으면 사용자 전체 기준. */
  public List<HoldingsSnapshotItem> getHoldingsSnapshot(
      UUID userId, LocalDate date, UUID accountId, String timeZone) {
    if (date == null) {
      return List.of();
    }
    return getHoldingsSnapshotBatch(userId, List.of(date), accountId, timeZone)
        .getOrDefault(date, List.of());
  }

  /**
   * 여러 날짜의 보유 스냅샷을 한 번의 시뮬레이션으로 계산한다.
   *
   * <p>예전에는 DailyAccountSnapshot 캐시를 읽었는데, 그 캐시는 한번 쓰이면 갱신되지 않아 거래 추가/정정이나 수정주가 반영 후 시계열 값과 어긋났다(실측
   * 62일 중 3일 불일치). 이제 시계열과 같은 시뮬레이션에서 해당 날짜 상태를 캡처하므로 두 값이 어긋날 수 없다. 날짜가 여러 개여도 시뮬레이션은 한 번만 돈다.
   */
  public Map<LocalDate, List<HoldingsSnapshotItem>> getHoldingsSnapshotBatch(
      UUID userId, List<LocalDate> dates, UUID accountId, String timeZone) {
    return getHoldingsSnapshotBatch(
        userId, dates, accountId != null ? List.of(accountId) : null, null, timeZone);
  }

  /**
   * 계좌·종목을 <b>여럿</b> 골라 조회한다.
   *
   * <p>화면이 다중 선택 필터를 갖고 있는데 스냅샷만 계좌 하나를 받으면, 그 필터를 건 화면에서 평가 부분만 전 계좌를 보게 된다. 종목별 기여 표가 정확히 그 경우다
   * &mdash; 실현·배당은 필터를 따르는데 평가 변동만 따르지 않아 합계가 기간 손익과 어긋난다.
   */
  public Map<LocalDate, List<HoldingsSnapshotItem>> getHoldingsSnapshotBatch(
      UUID userId,
      List<LocalDate> dates,
      List<UUID> accountIdList,
      List<UUID> stockItemIdList,
      String timeZone) {
    Map<LocalDate, List<HoldingsSnapshotItem>> result = new LinkedHashMap<>();
    if (userId == null || dates == null || dates.isEmpty()) {
      return result;
    }

    TreeSet<LocalDate> targetDates = new TreeSet<>();
    for (LocalDate date : dates) {
      if (date != null) {
        targetDates.add(date);
      }
    }
    if (targetDates.isEmpty()) {
      return result;
    }

    ZoneId zoneId = resolveZoneIdOrDefault(timeZone);
    TradeProfitRequest request = new TradeProfitRequest();
    request.setTimeZone(timeZone);
    request.setUserId(userId);
    if (accountIdList != null && !accountIdList.isEmpty()) {
      request.setAccountIdList(accountIdList);
    }
    if (stockItemIdList != null && !stockItemIdList.isEmpty()) {
      request.setStockItemIdList(stockItemIdList);
    }
    request.setStartDate(targetDates.first().atStartOfDay(zoneId).toInstant());
    request.setEndDate(targetDates.last().plusDays(1).atStartOfDay(zoneId).toInstant());

    Map<LocalDate, Map<String, WmaState>> capturedStates = new HashMap<>();
    Map<LocalDate, Map<UUID, BigDecimal>> capturedPrices = new HashMap<>();
    Map<LocalDate, Map<UUID, LocalDate>> capturedPriceDates = new HashMap<>();
    Map<UUID, StockItem> capturedStockItems = new HashMap<>();
    try {
      simulateDailySeries(
          request,
          targetDates,
          capturedStates,
          capturedPrices,
          capturedPriceDates,
          capturedStockItems);
    } catch (BlueskyException ex) {
      // 잘못된 사용자/계좌 같은 '거절'을 여기서 삼키면 화면에는 오류가 아니라 '보유 없음'이 뜬다.
      // 뜻이 분명한 오류는 그대로 올리고, 데이터 문제로 인한 나머지 예외만 아래처럼 비워서 넘긴다.
      throw ex;
    } catch (Exception ex) {
      log.warn("Failed to build holdings snapshot: userId={}, dates={}", userId, targetDates, ex);
      return result;
    }

    // 종목 정보는 전 날짜에 걸쳐 한 번만 읽는다. 날짜마다 종목마다 findById 를 부르면
    // (날짜 x 종목) 만큼 단건 쿼리가 나간다.
    // 시뮬레이션이 이미 읽어 둔 종목 맵을 그대로 쓴다(위 capturedStockItems).
    Map<UUID, StockItem> stockItemMap = capturedStockItems;

    for (LocalDate date : targetDates) {
      result.put(
          date,
          buildHoldingsSnapshotItems(
              capturedStates.get(date),
              date,
              capturedPrices.get(date),
              capturedPriceDates.get(date),
              stockItemMap));
    }
    return result;
  }

  /**
   * WMA 상태를 종목 단위로 합친다.
   *
   * <p>상태의 키는 '계좌 + 종목'이라 같은 종목이 계좌 수만큼 들어 있다(계좌를 가로질러 원가가 섞이지 않게 하려는 의도적 분리). 화면의 보유 목록은 종목 단위 한
   * 줄이므로 여기서 수량과 원가를 더해 되돌린다. 평균단가는 합산 원가 ÷ 합산 수량이 되어 계좌별 평균단가와 앞뒤가 맞는다.
   */
  static Map<UUID, WmaState> mergeStatesByStockItem(Map<String, WmaState> stateMap) {
    Map<UUID, WmaState> mergedByStockItem = new LinkedHashMap<>();
    if (stateMap == null) {
      return mergedByStockItem;
    }
    for (WmaState state : stateMap.values()) {
      if (state == null || state.getStockItemId() == null) {
        continue;
      }
      WmaState merged =
          mergedByStockItem.computeIfAbsent(
              state.getStockItemId(),
              id -> {
                WmaState s = new WmaState();
                s.setStockItemId(id);
                return s;
              });
      merged.setQuantity(merged.getQuantity().add(state.getQuantity()));
      merged.setRawQuantity(merged.getRawQuantity() + state.getRawQuantity());
      merged.setRawShares(merged.getRawShares().add(state.getRawShares()));
      if (state.getCapturedRawClose() != null) {
        merged.setCapturedRawClose(state.getCapturedRawClose());
      }
      merged.setTotalCost(merged.getTotalCost().add(state.getTotalCost()));
      merged.setTotalCostNet(merged.getTotalCostNet().add(state.getTotalCostNet()));
    }
    return mergedByStockItem;
  }

  /** 캡처된 보유 상태(WmaState)를 화면용 항목으로 변환한다. */
  List<HoldingsSnapshotItem> buildHoldingsSnapshotItems(
      Map<String, WmaState> stateMap,
      LocalDate date,
      Map<UUID, BigDecimal> capturedPrices,
      Map<UUID, LocalDate> capturedPriceDates,
      Map<UUID, StockItem> stockItemMap) {
    if (stateMap == null || stateMap.isEmpty()) {
      return List.of();
    }

    List<HoldingsSnapshotItem> result = new ArrayList<>();
    for (WmaState state : mergeStatesByStockItem(stateMap).values()) {
      if (state.getQuantity().compareTo(BigDecimal.ZERO) <= 0 || state.getStockItemId() == null)
        continue;

      String name = state.getStockItemId().toString();
      String symbol = null;
      StockItem item = stockItemMap != null ? stockItemMap.get(state.getStockItemId()) : null;
      if (item != null) {
        name = item.getName() != null ? item.getName() : name;
        symbol = item.getSymbol();
      }

      // 표시용 수량: rawQuantity(정수)가 있으면 사용, 없으면 반올림 처리
      long displayQty =
          state.getRawQuantity() > 0
              ? state.getRawQuantity()
              : state.getQuantity().setScale(0, RoundingMode.HALF_UP).longValue();
      BigDecimal displayQtyBd = BigDecimal.valueOf(displayQty);

      BigDecimal avgCost =
          displayQty > 0
              ? state.getTotalCost().divide(displayQtyBd, 2, RoundingMode.HALF_UP)
              : BigDecimal.ZERO;
      // 시뮬레이션이 그 날 시점에 들고 있던 최근 종가를 그대로 쓴다(= getPriceAt 과 같은 값).
      // 캡처가 없을 때만 예전처럼 단건 조회로 폴백한다.
      BigDecimal price = capturedPrices != null ? capturedPrices.get(state.getStockItemId()) : null;
      if (price == null) {
        price = stockPriceService.getPriceAt(state.getStockItemId(), date);
      }
      BigDecimal value = price.multiply(state.getQuantity());
      // 원주가로 평가한 종목은 시계열과 같은 값으로: 원주가 x 실제 주식 수, 표시도 그 날의 실제 주식 수와 원주가(2026-10-02).
      // 수정 종가 x 환산 수량으로 내면 같은 날 차트 평가액과 어긋난다(분배금 · 분할 조정만큼).
      boolean rawValued = state.getCapturedRawClose() != null && state.getRawShares().signum() > 0;
      if (rawValued) {
        value = state.getCapturedRawClose().multiply(state.getRawShares());
        displayQty = state.getRawShares().setScale(0, RoundingMode.HALF_UP).longValue();
        displayQtyBd = BigDecimal.valueOf(displayQty);
        avgCost =
            displayQty > 0
                ? state.getTotalCost().divide(displayQtyBd, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
      }
      BigDecimal unrealizedProfit = value.subtract(state.getTotalCost());

      // 표시 가격은 표시 수량과 같은 기준이어야 한다.
      // 수정주가가 반영된 종목은 시뮬레이션 내부 수량(state.getQuantity())과 실제 보유 주수
      // (rawQuantity)가 배수만큼 다르다. 이때 내부 가격을 그대로 내보내면 수량 x 가격 != 평가액 이 되고,
      // 게이트의 시가배당률(priceAtDate x 배당 수량)이 그 배수만큼 어긋난다
      // (실측: 종목코드/종목코드 의 8개 스냅샷 행에서 최대 13배).
      BigDecimal displayPrice = rawValued ? state.getCapturedRawClose() : price;
      if (!rawValued && displayQty > 0 && state.getQuantity().compareTo(BigDecimal.ZERO) > 0) {
        BigDecimal ratio = state.getQuantity().divide(displayQtyBd, 10, RoundingMode.HALF_UP);
        if (ratio.subtract(BigDecimal.ONE).abs().compareTo(new BigDecimal("0.0001")) > 0) {
          displayPrice = value.divide(displayQtyBd, 2, RoundingMode.HALF_UP);
        }
      }

      result.add(
          new HoldingsSnapshotItem(
              state.getStockItemId(),
              name,
              symbol,
              displayQtyBd,
              avgCost,
              displayPrice,
              capturedPriceDates != null ? capturedPriceDates.get(state.getStockItemId()) : null,
              value,
              unrealizedProfit));
    }

    result.sort(Comparator.comparing(HoldingsSnapshotItem::unrealizedProfit).reversed());
    return result;
  }
}
