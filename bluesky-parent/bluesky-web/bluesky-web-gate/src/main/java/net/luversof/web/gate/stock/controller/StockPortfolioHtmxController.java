package net.luversof.web.gate.stock.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import io.github.luversof.boot.security.access.prepost.BlueskyPreAuthorize;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.stock.domain.StockItem;
import net.luversof.web.gate.stock.domain.TradeProfit;
import net.luversof.web.gate.stock.domain.TradeProfitAggregator;
import net.luversof.web.gate.stock.dto.request.TradeProfitRequest;
import net.luversof.web.gate.stock.dto.request.TradeProfitRequestGroup;
import net.luversof.web.gate.stock.dto.request.TradeSearchRequest;
import net.luversof.web.gate.stock.dto.response.AssetStatusAccountHoldingView;
import net.luversof.web.gate.stock.dto.response.AssetStatusStockAccountView;
import net.luversof.web.gate.stock.dto.response.StockCashFlowResponse;
import net.luversof.web.gate.stock.dto.response.StockPriceHistoryPoint;
import net.luversof.web.gate.stock.dto.response.TradeResponse;
import net.luversof.web.gate.stock.httpexchange.AccountClient;
import net.luversof.web.gate.stock.httpexchange.DataFirstDateClient;
import net.luversof.web.gate.stock.httpexchange.DividendClient;
import net.luversof.web.gate.stock.httpexchange.StockItemClient;
import net.luversof.web.gate.stock.httpexchange.TradeClient;
import net.luversof.web.gate.stock.httpexchange.TradeProfitClient;
import net.luversof.web.gate.stock.support.StockAsyncSupport;
import net.luversof.web.gate.stock.util.StockAmountUtil;
import net.luversof.web.gate.stock.util.StockCombinedProfitUtil;
import net.luversof.web.gate.stock.util.StockPriceBasisUtil;
import net.luversof.web.gate.stock.util.StockSparklineUtil;
import net.luversof.web.gate.stock.util.StockYieldUtil;
import net.luversof.web.gate.stock.util.StockZoneUtil;

@Controller
@RequestMapping(value = "/stock/htmx", produces = MediaType.TEXT_HTML_VALUE)
// /stock/htmx/portfolio(tabsPortfolio.jte) 는 2026-09-09 에 지웠다 - 어떤 화면도 부르지 않는 서버 왕복 정렬 시절의 잔재였다
// (UnreachableEndpointTest 가 2026-08-23 부터 '알려진 죽은 경로' 로 들고 있던 것). 지금 보유 표는 assetStatus 다.
public class StockPortfolioHtmxController extends StockBaseHtmxController {

  /** 평가액 큰 순, 같으면 종목명 순(값이 없으면 뒤로). 계좌별 보유 상세와 종목별 표가 같은 순서를 쓴다(2026-10-22 까지 두 벌). */
  private static final Comparator<TradeProfit> BY_EVALUATION_DESC_THEN_NAME =
      Comparator.comparing(
              TradeProfit::evaluationAmount,
              Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()))
          .thenComparing(
              TradeProfit::stockItemName, Comparator.nullsLast(Comparator.naturalOrder()));

  private static final org.slf4j.Logger log =
      org.slf4j.LoggerFactory.getLogger(StockPortfolioHtmxController.class);

  /** 종목별 현황 표의 추이선 기간(2026-12-02). */
  private static final int SPARKLINE_MONTHS = 6;

  private final DataFirstDateClient dataFirstDateClient;

  private final StockAsyncSupport async;

  public StockPortfolioHtmxController(
      TradeProfitClient tradeProfitClient,
      TradeClient tradeClient,
      AccountClient accountClient,
      StockItemClient stockItemClient,
      DividendClient dividendClient,
      DataFirstDateClient dataFirstDateClient,
      MessageSource messageSource,
      StockAsyncSupport async) {
    super(
        tradeProfitClient,
        tradeClient,
        accountClient,
        stockItemClient,
        dividendClient,
        messageSource);
    this.dataFirstDateClient = dataFirstDateClient;
    this.async = async;
  }

  @BlueskyPreAuthorize
  @GetMapping("/asset-status")
  public String assetStatus(TradeProfitRequest request, Model model) {
    UUID userId = UserUtil.getUserId();
    if (userId == null) return loginRequiredView(model);
    request.setUserId(userId);
    // 이 화면은 '지금 보유'다. 기간이 실려 오면 api-stock 은 평가(현재가/평가금액/평가손익)를 아예
    // 계산하지 않으므로 수량과 평단만 있고 평가가 0 인 모순된 표가 된다(실측: 수량 N · 평단
    // 71,887 인데 현재가 0). 지금 화면에서는 기간을 보내지 않지만, 엔드포인트를 직접 부르면 그대로
    // 드러나므로 여기서 떨어낸다. 기간별 손익은 거래/자산추이 화면이 담당한다.
    request.setStartDate(null);
    request.setEndDate(null);

    // 이 프래그먼트는 원격 호출 8개를 순차로 던지고 있었다(계좌/종목 조회가 이름 붙이기 안에서
    // 두 번씩 더 나갔다). 이름 재료는 여기서 한 번만 읽어 두 손익 조회에 함께 넘기고,
    // 서로 의존이 없는 네 호출은 동시에 던진다.
    var stockItemsFuture =
        async.supply(() -> emptyIfNull((List<StockItem>) stockItemClient.getStockItems()));
    var accountsFuture = async.supply(() -> emptyIfNull(accountClient.getAccountsByUserId(userId)));

    // 위 portfolio 와 같은 이유로, 계좌 필터가 있으면 보내기 전에 이 사용자 계좌로 좁힌다.
    boolean emptyAccountSelection = narrowToOwnedAccounts(request, accountsFuture);

    var profitParams = request.toParams();
    var stockGroupedRequest = copyTradeProfitRequest(request);
    stockGroupedRequest.setGroupBy(TradeProfitRequestGroup.STOCKITEM);
    var stockGroupedParams = stockGroupedRequest.toParams();
    var rawProfitFuture =
        emptyAccountSelection
            ? null
            : async.supply(() -> emptyIfNull(tradeProfitClient.calculateProfit(profitParams)));
    // 종목별 누적 배당(세후). 종목 상세가 쓰는 것과 같은 잣대다.
    // 목록 전체(실측 202행 약 78KB)를 받지 않고 종목별 합계만 받는다(이 사용자 18행).
    var dividendByStockItemFuture =
        emptyAccountSelection
            ? null
            : async.supply(() -> dividendClient.findDividendTotalByStockItem(profitParams));
    var dividendByAccountFuture =
        emptyAccountSelection
            ? null
            : async.supply(() -> dividendClient.findDividendTotalByAccount(profitParams));
    var rawStockGroupedFuture =
        emptyAccountSelection
            ? null
            : async.supply(
                () -> emptyIfNull(tradeProfitClient.calculateProfit(stockGroupedParams)));
    // 종목별 최초 매수일. 보유 기간·연평균 수익률을 적으려면 처음 산 날이 필요한데, 원장 목록
    // (실측 2026-09-14: 258 행)을 다시 받는 대신 종목별 집계만 받는다 - 배당 합계와 같은 방식이다.
    // 종목별 하루치 순현금흐름(매수 · 매도 · 배당) - 연평균 수익률(XIRR)의 재료. 최초 매수일 하나로는 나눠 산 돈이 언제 들어갔는지
    // 알 수 없다(사용자 결정 2026-09-17: 복리 환산 -> XIRR). 최초 매수일 · 배당 합계와 같은 조건(계좌 필터 · 존)으로 받는다.
    var cashFlowFuture =
        emptyAccountSelection
            ? null
            : async.supply(() -> tradeClient.findCashFlowsByStockItem(profitParams));
    // 종목별 누적 배당의 연 수익률(사용자 요청 2026-09-28) - 배당 탭과 같은 잣대(날마다 들고 있던 원금의 합)를 내려면 거래 원장이 필요하다.
    var tradesForYieldFuture =
        emptyAccountSelection
            ? null
            : async.supply(() ->
                emptyIfNull(
                    tradeClient.findTrades(
                        new TradeSearchRequest(userId, request.getAccountIdList(), null, null, null)
                            .toParams())));
    var firstBuyDateFuture =
        emptyAccountSelection
            ? null
            : async.supply(() -> tradeClient.findFirstBuyDateByStockItem(profitParams));

    List<StockItem> stockItemList = StockAsyncSupport.join(stockItemsFuture);
    var accountList = StockAsyncSupport.join(accountsFuture);
    var tradeProfitNames = toTradeProfitNames(accountList, stockItemList);

    List<TradeProfit> enrichedList =
        new ArrayList<>(
            rawProfitFuture == null
                ? List.<TradeProfit>of()
                : enrichTradeProfits(
                    StockAsyncSupport.join(rawProfitFuture), userId, tradeProfitNames));
    // 계좌별 총손익은 이미 다 판 종목의 실현 · 배당까지 센다 - 걸러내기 전에 만든다.
    Map<UUID, StockCombinedProfitUtil.Breakdown> accountProfitBreakdown =
        StockCombinedProfitUtil.byAccount(
            enrichedList,
            dividendByAccountFuture == null
                ? Map.<UUID, BigDecimal>of()
                : emptyIfNullMap(StockAsyncSupport.join(dividendByAccountFuture)));
    enrichedList.removeIf(tp -> tp.holdingQuantity() == 0);
    BigDecimal totalEvaluationAmount =
        enrichedList.stream()
            .map(TradeProfit::evaluationAmount)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    Map<UUID, BigDecimal> accountPrincipalOverrideMap = accountPrincipalOverrides(accountList);

    AccountStatusTables accountTables =
        accountStatusTables(enrichedList, accountPrincipalOverrideMap, totalEvaluationAmount);
    Map<UUID, TradeProfit> accountTotalMap = accountTables.accountTotalMap();
    Map<UUID, BigDecimal> accountProfitBasisMap = accountTables.accountProfitBasisMap();
    Set<UUID> manualPrincipalAccountIds = accountTables.manualPrincipalAccountIds();
    Map<UUID, List<AssetStatusAccountHoldingView>> accountHoldingMap =
        accountTables.accountHoldingMap();

    // 종목별 보유 계좌(사용자 요청 2026-09-17: 계좌 표의 "보유 종목 보기" 처럼 종목 줄에서 그 종목을 가진 계좌를 펼쳐 본다).
    // 계좌 표 펼침과 같은 재료(계좌 x 종목 손익 행)를 뒤집어 모은다 - 두 펼침의 수량 · 금액이 서로 어긋나지 않게.
    Map<UUID, List<AssetStatusStockAccountView>> stockHoldingAccountMap =
        buildStockHoldingAccountViews(enrichedList, totalEvaluationAmount);

    // 종목별 집계 (계좌 무시)
    List<TradeProfit> stockGroupedList =
        new ArrayList<>(
            rawStockGroupedFuture == null
                ? List.<TradeProfit>of()
                : enrichTradeProfits(
                    StockAsyncSupport.join(rawStockGroupedFuture), userId, tradeProfitNames));
    // 걸러내기 전에 '이미 다 판 종목' 을 따로 잡는다(셈은 soldOutSummary). 이 표의 합계는 보유 종목만이라 전체 누적보다 작은데,
    // 얼마나 작은지는 화면 어디에도 없었다 - 실측 2026-09-11: 실현손익 합계가 자산 현황 N 인데
    // 대시보드·매매·자산 성장은 N 를 적는다(차이 37.8%). 그 차이를 숫자로 밝힌다.
    List<TradeProfit> soldOutList =
        stockGroupedList.stream().filter(tp -> tp.holdingQuantity() == 0).toList();
    // 종목 단위 손익에서 보유량 0 을 먼저 걸러낸다(예전 getStockGroupedTradeProfits(request, false) 와 같은 순서).
    stockGroupedList.removeIf(tp -> tp.holdingQuantity() == 0);
    List<TradeProfit> stockAggregated =
        stockGroupedList.stream()
            .map(this::toAssetStatusStock)
            .sorted(BY_EVALUATION_DESC_THEN_NAME)
            .toList();
    // 종목별 최근 6개월 종가 추이(표 안 작은 선, 2026-12-02 사용자 요청). 보유 종목을 안 뒤에야 부를 수 있어 여기서 모두 동시에 던지고
    // 맨 끝에서 받는다 - 아래 셈 동안 함께 돈다. 한 종목이 실패하면 그 선만 빠진다(recentCloses).
    ZoneId holdingZone = resolveZoneIdOrDefault(request.getTimeZone());
    LocalDate sparklineEnd = StockZoneUtil.ledgerToday(holdingZone);
    Map<UUID, CompletableFuture<List<StockPriceHistoryPoint>>> sparklineFutures =
        new LinkedHashMap<>();
    for (TradeProfit tp : stockAggregated) {
      UUID id = tp.stockItemId();
      if (id != null) sparklineFutures.put(id, async.supply(() -> recentCloses(id, sparklineEnd)));
    }
    BigDecimal totalEvaluationProfit =
        stockAggregated.stream()
            .map(TradeProfit::evaluationProfit)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    model.addAttribute("accountTotalMap", accountTotalMap);
    // 표에 없는(지금 보유가 없는) 계좌의 몫 - 합계가 대시보드의 총손익과 다른 까닭을 표 위에 숫자로 적는다.
    Map<UUID, StockCombinedProfitUtil.Breakdown> notListedAccounts =
        new LinkedHashMap<>(accountProfitBreakdown);
    notListedAccounts.keySet().removeAll(accountTotalMap.keySet());
    model.addAttribute("notListedAccountCount", notListedAccounts.size());
    model.addAttribute(
        "notListedAccountProfit",
        StockCombinedProfitUtil.total(notListedAccounts).combinedProfit());
    // 표에 있는(지금 보유가 있는) 계좌만 남겨 합계 줄이 줄들의 합과 같게 한다.
    accountProfitBreakdown.keySet().retainAll(accountTotalMap.keySet());
    model.addAttribute("accountProfitBreakdown", accountProfitBreakdown);
    model.addAttribute("accountProfitBasisMap", accountProfitBasisMap);
    // 수동 원금이 적용된 계좌를 화면이 표시할 수 있게 넘긴다. 표시가 없으면 그 값이
    // 사라져도(계좌 설정에는 갱신 UI 가 없다) 수익률만 조용히 달라진다.
    model.addAttribute("manualPrincipalAccountIds", manualPrincipalAccountIds);
    model.addAttribute("accountHoldingMap", accountHoldingMap);
    model.addAttribute("stockHoldingAccountMap", stockHoldingAccountMap);
    model.addAttribute("stockItemList", stockItemList);
    model.addAttribute("stockAggregated", stockAggregated);
    // 종목별 실현손익·누적배당·합산손익. 세 값은 종목 상세에만 있어서 종목끼리 견줄 수가 없었다.
    // 이 화면은 기간이 없는 '지금 보유' 스냅샷이라 전 기간이 대상이고, 전 기간의 평가 변동은 곧
    // 현재 평가손익이므로(기초가 0) 종목 상세의 '전체' 와 어긋나지 않는다.
    Map<UUID, BigDecimal> dividendByStockItem =
        dividendByStockItemFuture == null
            ? Map.<UUID, BigDecimal>of()
            : emptyIfNullMap(StockAsyncSupport.join(dividendByStockItemFuture));
    // 총손익 수익률의 분모는 지금까지 산 총액이다. stockAggregated 의 totalBuyCost 는 지금 보유 원가로 바뀐 값이라 원본에서 읽는다.
    Map<UUID, BigDecimal> totalBuyCostByStockItem = new HashMap<>();
    for (TradeProfit tp : stockGroupedList) {
      if (tp.stockItemId() != null && tp.totalBuyCost() != null) {
        totalBuyCostByStockItem.put(tp.stockItemId(), tp.totalBuyCost());
      }
    }
    var stockProfitBreakdown =
        StockCombinedProfitUtil.byStockItem(
            stockAggregated, dividendByStockItem, totalBuyCostByStockItem);
    SoldOutSummary soldOut = soldOutSummary(soldOutList, stockGroupedList, dividendByStockItem);
    model.addAttribute("soldOutStockCount", soldOut.stockCount());
    model.addAttribute("soldOutRealizedProfit", soldOut.realizedProfit());
    model.addAttribute("soldOutDividend", soldOut.dividend());
    model.addAttribute("stockProfitBreakdown", stockProfitBreakdown);
    model.addAttribute(
        "stockProfitBreakdownTotal", StockCombinedProfitUtil.total(stockProfitBreakdown));
    model.addAttribute("totalEvaluationAmount", totalEvaluationAmount);
    model.addAttribute("totalEvaluationProfit", totalEvaluationProfit);

    // 화면의 "현재가"는 마지막으로 수집된 종가다. 오늘 시세가 아직 없으면 며칠 전 값일 수 있어
    // 어느 날 기준인지 함께 보여준다(보유 종목 중 가장 최근 일자).
    LocalDate priceBasisDate = StockPriceBasisUtil.latestPriceBasisDate(enrichedList);
    model.addAttribute("priceBasisDate", priceBasisDate);
    // 그 날 시세를 장중에 받았으면 "종가" 가 아니라 받은 시각을 적는다(2026-10-02).
    model.addAttribute(
        "priceBasisIntradayTime", StockPriceBasisUtil.intradayTime(enrichedList, priceBasisDate));

    // 보유 기간의 끝은 '오늘'이다. 요청 존으로 잡는다 - 서버 존(UTC)으로 잡으면 KST 오전에 하루가 덜 센다.
    model.addAttribute("holdingBasisDate", StockZoneUtil.ledgerToday(holdingZone));
    model.addAttribute(
        "dividendAnnualizedByStockItem",
        dividendAnnualizedByStockItem(
            dividendByStockItem,
            tradesForYieldFuture == null ? List.of() : StockAsyncSupport.join(tradesForYieldFuture),
            StockZoneUtil.ledgerToday(holdingZone),
            holdingZone));
    model.addAttribute(
        "firstBuyDateByStockItem",
        firstBuyDateFuture == null
            ? Map.<UUID, LocalDate>of()
            : emptyIfNullMap(StockAsyncSupport.join(firstBuyDateFuture)));
    model.addAttribute(
        "cashFlowsByStockItem",
        cashFlowFuture == null
            ? Map.<UUID, List<StockCashFlowResponse>>of()
            : emptyIfNullMap(StockAsyncSupport.join(cashFlowFuture)));
    Map<UUID, StockSparklineUtil.Sparkline> sparklineByStockItem = new HashMap<>();
    sparklineFutures.forEach((id, future) -> {
      var sparkline = StockSparklineUtil.of(StockAsyncSupport.join(future));
      if (sparkline != null) sparklineByStockItem.put(id, sparkline);
    });
    model.addAttribute("sparklineByStockItem", sparklineByStockItem);
    return "stock/htmx/fragments/assetStatus";
  }

  /** 최근 {@value #SPARKLINE_MONTHS} 개월 종가. 실패해도 표를 막지 않는다 - 그 종목의 추이선만 빠진다. */
  private List<StockPriceHistoryPoint> recentCloses(UUID stockItemId, LocalDate end) {
    try {
      var params = new LinkedMultiValueMap<String, String>();
      params.add("startDate", end.minusMonths(SPARKLINE_MONTHS).toString());
      params.add("endDate", end.toString());
      var history = stockItemClient.getPriceHistory(stockItemId, params);
      return history != null ? history : List.of();
    } catch (Exception ex) {
      log.warn("추이선 종가 조회 실패: stockItemId={}", stockItemId, ex);
      return List.of();
    }
  }

  /**
   * 종목별 누적 배당 연 수익률 = 누적 배당(세후) x 365 / (첫 매수일부터 오늘까지 날마다 들고 있던 원금의 합). 배당 탭의 연 수익률과 같은 식이다 - 다만 배당
   * 탭 "전체" 는 첫 배당 기준일부터 세므로, 첫 배당 전 보유 기간이 긴 종목은 여기가 조금 낮다. 원금 기록이 없으면(배당만 있는 종목) 넣지 않는다.
   */
  static Map<UUID, BigDecimal> dividendAnnualizedByStockItem(
      Map<UUID, BigDecimal> dividendByStockItem,
      List<TradeResponse> trades,
      LocalDate today,
      ZoneId zone) {
    Map<UUID, BigDecimal> result = new LinkedHashMap<>();
    if (dividendByStockItem == null || dividendByStockItem.isEmpty()) {
      return result;
    }
    Map<UUID, BigDecimal> daySums =
        StockDividendHtmxController.principalCostDaySumByStock(trades, today, zone);
    dividendByStockItem.forEach((stockItemId, dividend) -> {
      BigDecimal pct = StockYieldUtil.annualizedPctOnHeldDays(dividend, daySums.get(stockItemId));
      if (pct != null && dividend != null && dividend.signum() > 0) {
        result.put(stockItemId, pct);
      }
    });
    return result;
  }

  /** 자산 현황 표에 없는 종목 몫 - 종목 수 · 실현손익(다 판 종목) · 배당(다 판 종목 + 배당만 있는 종목). */
  record SoldOutSummary(int stockCount, BigDecimal realizedProfit, BigDecimal dividend) {}

  /**
   * 표에 없는 종목 몫(2026-10-22 까지 assetStatus 안 두 곳에 나뉘어 적혀 있었다).
   *
   * <p>이 표에 없는 종목 = 다 판 종목 + '거래는 없는데 배당만 있는 종목'. 후자를 빼면 합이 맞지 않는다 - 실측 2026-09-11: 한 종목이 거래 행 없이
   * 배당 N 만 있어, 다 판 34 종목만 세면 N + N = N 로 전체 배당 N 에 N 모자랐다.
   */
  static SoldOutSummary soldOutSummary(
      List<TradeProfit> soldOutList,
      List<TradeProfit> heldList,
      Map<UUID, BigDecimal> dividendByStockItem) {
    Set<UUID> soldOutStockItemIds =
        soldOutList.stream()
            .map(TradeProfit::stockItemId)
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    BigDecimal soldOutRealizedProfit =
        soldOutList.stream()
            .map(TradeProfit::realizedProfit)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    Set<UUID> heldStockItemIds =
        heldList.stream()
            .map(TradeProfit::stockItemId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Set<UUID> notListedStockItemIds = new LinkedHashSet<>(soldOutStockItemIds);
    dividendByStockItem.forEach((stockItemId, amount) -> {
      if (stockItemId != null && !heldStockItemIds.contains(stockItemId)) {
        notListedStockItemIds.add(stockItemId);
      }
    });
    BigDecimal soldOutDividend =
        notListedStockItemIds.stream()
            .map(dividendByStockItem::get)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new SoldOutSummary(notListedStockItemIds.size(), soldOutRealizedProfit, soldOutDividend);
  }

  /** 자산 현황 계좌 표의 재료 넷 - 모두 계좌 id 가 키, 계좌 이름 차례(이름 없는 계좌는 뒤). */
  record AccountStatusTables(
      Map<UUID, TradeProfit> accountTotalMap,
      Map<UUID, BigDecimal> accountProfitBasisMap,
      Set<UUID> manualPrincipalAccountIds,
      Map<UUID, List<AssetStatusAccountHoldingView>> accountHoldingMap) {}

  /**
   * 계좌별 집계(2026-10-22 까지 assetStatus 안에 그대로 적혀 있었다). 수익률 기준(원금)은 계좌 설정의 수동 원금이 있으면 그것, 없으면 지금 보유
   * 원가다.
   */
  AccountStatusTables accountStatusTables(
      List<TradeProfit> enrichedList,
      Map<UUID, BigDecimal> accountPrincipalOverrideMap,
      BigDecimal totalEvaluationAmount) {
    // 계좌별 집계
    // 표시용 맵의 키는 계좌 id 다. 예전에는 계좌명을 키로 써서, 같은 이름의 계좌가 둘이면
    // 뒤에 담긴 쪽이 앞의 것을 덮어 한 행이 화면에서 사라졌다(집계 자체는 id 기준이라 정확했다).
    Map<UUID, TradeProfit> accountTotalMap = new LinkedHashMap<>();
    Map<UUID, BigDecimal> accountProfitBasisMap = new LinkedHashMap<>();
    // 원금이 계좌 설정의 수동 입력값인 계좌. 화면이 계산 원가와 구분해 표시한다.
    Set<UUID> manualPrincipalAccountIds = new LinkedHashSet<>();
    Map<UUID, List<AssetStatusAccountHoldingView>> accountHoldingMap = new LinkedHashMap<>();
    enrichedList.stream().collect(Collectors.groupingBy(TradeProfit::accountId)).entrySet().stream()
        .sorted(
            Comparator.comparing(
                entry -> {
                  List<TradeProfit> list = entry.getValue();
                  if (list == null || list.isEmpty()) {
                    return null;
                  }
                  return list.get(0).accountName();
                },
                Comparator.nullsLast(Comparator.naturalOrder())))
        .forEach(entry -> {
          UUID accountId = entry.getKey();
          List<TradeProfit> list = entry.getValue();
          TradeProfit first = list.get(0);
          String accountName = first.accountName();
          List<TradeProfit> sortedHoldings =
              list.stream().sorted(BY_EVALUATION_DESC_THEN_NAME).toList();
          var s = TradeProfitAggregator.aggregate(list);
          BigDecimal evaluationAmount =
              s.evaluationAmount() != null ? s.evaluationAmount() : BigDecimal.ZERO;
          BigDecimal holdingCost =
              resolveCurrentHoldingCost(
                  evaluationAmount, s.evaluationProfit(), s.avgBuyPrice(), s.holdingQuantity());
          BigDecimal defaultEvaluationProfit =
              s.evaluationProfit() != null ? s.evaluationProfit() : BigDecimal.ZERO;
          BigDecimal defaultPrincipal = holdingCost;
          BigDecimal manualPrincipal =
              accountId != null ? accountPrincipalOverrideMap.get(accountId) : null;
          BigDecimal profitBasis = manualPrincipal != null ? manualPrincipal : defaultPrincipal;
          accountProfitBasisMap.put(accountId, profitBasis);
          if (manualPrincipal != null && accountId != null) {
            manualPrincipalAccountIds.add(accountId);
          }
          accountHoldingMap.put(
              accountId,
              buildAccountHoldingViews(sortedHoldings, evaluationAmount, totalEvaluationAmount));
          accountTotalMap.put(
              accountId,
              TradeProfit.ofAccountStatus(
                  accountName,
                  evaluationAmount,
                  defaultEvaluationProfit,
                  s.realizedProfit(),
                  holdingCost,
                  s.totalSellProceeds()));
        });
    return new AccountStatusTables(
        accountTotalMap, accountProfitBasisMap, manualPrincipalAccountIds, accountHoldingMap);
  }

  private List<AssetStatusAccountHoldingView> buildAccountHoldingViews(
      List<TradeProfit> holdings,
      BigDecimal accountEvaluationAmount,
      BigDecimal totalEvaluationAmount) {
    if (holdings == null || holdings.isEmpty()) {
      return List.of();
    }

    List<AssetStatusAccountHoldingView> views = new ArrayList<>(holdings.size());
    for (TradeProfit holding : holdings) {
      BigDecimal evaluationAmount =
          holding.evaluationAmount() != null ? holding.evaluationAmount() : BigDecimal.ZERO;
      BigDecimal buyAmount = resolveCurrentHoldingCost(holding);
      BigDecimal averageBuyPrice = resolveHoldingAverageBuyPrice(holding, buyAmount);
      BigDecimal evaluationProfit =
          holding.evaluationProfit() != null ? holding.evaluationProfit() : BigDecimal.ZERO;

      views.add(
          new AssetStatusAccountHoldingView(
              holding.stockItemId(),
              holding.stockItemName(),
              holding.holdingQuantity(),
              averageBuyPrice,
              holding.currentPrice(),
              evaluationAmount,
              buyAmount,
              evaluationProfit,
              percentage(evaluationProfit, buyAmount),
              percentage(evaluationAmount, accountEvaluationAmount),
              percentage(evaluationAmount, totalEvaluationAmount)));
    }

    return views;
  }

  /**
   * 종목마다 그 종목을 가진 계좌(평가액 큰 순, 같으면 계좌 이름 순). 금액 규칙은 계좌 표 펼침({@link #buildAccountHoldingViews})과 같다
   * &mdash; 매수금액은 지금 보유분 원가, 평단은 그 계좌의 평단.
   */
  Map<UUID, List<AssetStatusStockAccountView>> buildStockHoldingAccountViews(
      List<TradeProfit> holdings, BigDecimal totalEvaluationAmount) {
    Map<UUID, List<TradeProfit>> byStock = new LinkedHashMap<>();
    if (holdings != null) {
      for (TradeProfit holding : holdings) {
        if (holding == null || holding.stockItemId() == null || holding.holdingQuantity() == 0) {
          continue;
        }
        byStock.computeIfAbsent(holding.stockItemId(), key -> new ArrayList<>()).add(holding);
      }
    }
    Map<UUID, List<AssetStatusStockAccountView>> result = new LinkedHashMap<>();
    byStock.forEach((stockItemId, rows) -> {
      BigDecimal stockEvaluationAmount =
          rows.stream()
              .map(TradeProfit::evaluationAmount)
              .filter(Objects::nonNull)
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      List<AssetStatusStockAccountView> views = new ArrayList<>(rows.size());
      for (TradeProfit holding : rows) {
        BigDecimal evaluationAmount =
            holding.evaluationAmount() != null ? holding.evaluationAmount() : BigDecimal.ZERO;
        BigDecimal buyAmount = resolveCurrentHoldingCost(holding);
        BigDecimal evaluationProfit =
            holding.evaluationProfit() != null ? holding.evaluationProfit() : BigDecimal.ZERO;
        views.add(
            new AssetStatusStockAccountView(
                holding.accountId(),
                holding.accountName(),
                holding.holdingQuantity(),
                resolveHoldingAverageBuyPrice(holding, buyAmount),
                evaluationAmount,
                buyAmount,
                evaluationProfit,
                percentage(evaluationProfit, buyAmount),
                percentage(evaluationAmount, stockEvaluationAmount),
                percentage(evaluationAmount, totalEvaluationAmount)));
      }
      views.sort(
          Comparator.comparing(
                  AssetStatusStockAccountView::evaluationAmount,
                  Comparator.nullsLast(Comparator.reverseOrder()))
              .thenComparing(
                  AssetStatusStockAccountView::accountName,
                  Comparator.nullsLast(Comparator.naturalOrder())));
      result.put(stockItemId, views);
    });
    return result;
  }

  private BigDecimal resolveHoldingAverageBuyPrice(TradeProfit holding, BigDecimal buyAmount) {
    if (holding == null) {
      return BigDecimal.ZERO;
    }

    if (holding.averageBuyPrice() != null) {
      return holding.averageBuyPrice();
    }

    if (holding.averageBuyPriceNet() != null) {
      return holding.averageBuyPriceNet();
    }

    if (holding.holdingQuantity() > 0) {
      return buyAmount.divide(
          BigDecimal.valueOf(holding.holdingQuantity()), 4, RoundingMode.HALF_UP);
    }

    return BigDecimal.ZERO;
  }

  private static <K, V> Map<K, V> emptyIfNullMap(Map<K, V> value) {
    return value != null ? value : Map.of();
  }

  private TradeProfit toAssetStatusStock(TradeProfit profit) {
    BigDecimal holdingCost =
        resolveCurrentHoldingCost(
            profit.evaluationAmount(),
            profit.evaluationProfit(),
            profit.averageBuyPrice(),
            profit.holdingQuantity());
    return TradeProfit.ofStockStatus(
        profit.stockItemId(),
        profit.stockItemName(),
        profit.averageBuyPrice(),
        profit.holdingQuantity(),
        profit.currentPrice(),
        profit.evaluationAmount(),
        profit.evaluationProfit(),
        profit.realizedProfit(),
        holdingCost);
  }

  /**
   * 백분율. <b>100 을 먼저 곱한 뒤</b> 나눈다 - 순서를 바꾸면 표시 자릿수보다 굵게 미리 반올림된다.
   *
   * <p>2026-09-12 까지는 {@code divide(base, 4).multiply(100)} 이라 <b>백분율이 소수 2 자리로 잘린 뒤</b> 화면이 다시 1
   * 자리로 반올림했다. 실측 2026-09-12(자산 현황, 계좌별 보유 종목 상세): 연금 계좌 의 한 ETF 가 N / N = 0.5454% 인데 0.0055 x 100
   * = 0.55% 를 거쳐 <b>0.6%</b> 로 나갔다(옳게 하면 0.5%). 같은 화면 37 행 중 이 한 줄이 걸렸다 - 나머지는 잔차가 0.x5 경계에 닿지 않았을
   * 뿐이다.
   *
   * <p>{@code StockDividendHtmxController.percentage} 는 처음부터 이 순서였다. 같은 규칙으로 맞춘다.
   */
  private BigDecimal percentage(BigDecimal amount, BigDecimal base) {
    return StockAmountUtil.nz(StockAmountUtil.percentOrNull(amount, base, 4));
  }
}
