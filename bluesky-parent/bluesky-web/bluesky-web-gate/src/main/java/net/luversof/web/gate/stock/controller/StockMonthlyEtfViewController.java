package net.luversof.web.gate.stock.controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.luversof.boot.security.access.prepost.BlueskyPreAuthorize;
import jakarta.servlet.http.HttpServletRequest;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.stock.dto.response.MonthlyDividendCatalogResponse;
import net.luversof.web.gate.stock.dto.view.MonthlyEtfRowView;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient;
import net.luversof.web.gate.stock.httpexchange.MonthlyDividendCatalogClient;
import net.luversof.web.gate.stock.service.EtfCheckSupport;
import net.luversof.web.gate.stock.service.MonthlyContributionPickSupport;
import net.luversof.web.gate.stock.service.MonthlyDividendReferenceSupport;
import net.luversof.web.gate.stock.service.MonthlyEtfViewSupport;
import net.luversof.web.gate.stock.support.StockAsyncSupport;
import net.luversof.web.gate.stock.support.StockViewSupport;
import net.luversof.web.gate.stock.util.KrxRecordDateUtil;

/**
 * 월배당 ETF 목록 화면.
 *
 * <p>사용자 요청 2026-09-21: "보유하지 않은 종목 등록이 많아질 테니 월배당 ETF 정보를 보여 주는 메뉴가 따로 있어야 할 것 같다. 등록된 데이터를 기준으로
 * 정렬하고 검색할 수 있는 메뉴다." 시뮬레이터의 월배당 탭은 <b>내가 받을 배당금</b>을 다루므로 보유 종목만 두고, 성격이 다른 종목 정보는 이 화면이 맡는다.
 *
 * <p>줄은 등록된 월배당 프로필 전부다(보유 여부와 무관). 금액 · 수량은 적지 않고, 보유 중인지만 표시한다.
 */
@Controller
@RequestMapping(value = "/stock", produces = MediaType.TEXT_HTML_VALUE)
public class StockMonthlyEtfViewController {

  private static final Logger log = LoggerFactory.getLogger(StockMonthlyEtfViewController.class);

  @Autowired private MonthlyDividendCatalogClient monthlyDividendCatalogClient;

  @Autowired private MonthlyDividendReferenceSupport monthlyDividendReferenceSupport;

  @Autowired private MonthlyEtfViewSupport monthlyEtfViewSupport;

  @Autowired private MonthlyContributionPickSupport monthlyContributionPickSupport;

  @Autowired private StockAsyncSupport stockAsync;

  @Autowired private IndexComparisonClient indexComparisonClient;

  /** 내 주식 점검 탭(2026-12-23, 2026-12-24 부터 개별 주식도). 셈의 재료는 지수 비교와 같다 - 두 화면의 수익률이 어긋날 수 없다. */
  @BlueskyPreAuthorize
  @GetMapping("/monthly-etf/check")
  public String etfCheckPage(HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    try {
      UUID userId = UserUtil.getUserId();
      var stocksFuture = stockAsync.supply(() -> indexComparisonClient.stocks(userId));
      IndexComparisonClient.Comparison comparison = indexComparisonClient.compare(userId, true);
      model.addAttribute("comparison", comparison);
      model.addAttribute(
          "checks", EtfCheckSupport.check(comparison, StockAsyncSupport.join(stocksFuture)));
    } catch (RuntimeException ex) {
      log.warn("etf check load failed", ex);
      model.addAttribute("loadError", true);
    }
    return "stock/etfCheck";
  }

  @BlueskyPreAuthorize
  @GetMapping("/monthly-etf")
  public String monthlyEtfPage(
      HttpServletRequest request,
      Model model,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String direction,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) BigDecimal minAnnualYield,
      @RequestParam(required = false) String payoutWindow,
      @RequestParam(required = false) String holding,
      @RequestParam(required = false) String account,
      @RequestParam(required = false) String view,
      @RequestParam(required = false) Integer period,
      @RequestParam(required = false) String basis) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }

    UUID userId = UserUtil.getUserId();
    // 자리별 적립 추천 보기를 정렬 없이 열면(시뮬레이터 카드의 "다른 기준이면" 링크) 자리 차례로 - 그 보기의 단추가 거는 정렬과 같다.
    String resolvedSort =
        monthlyEtfViewSupport.resolveSort(
            sort == null && MonthlyEtfViewSupport.VIEW_CONTRIBUTION.equals(view)
                ? MonthlyEtfViewSupport.SORT_SLOT
                : sort);
    String resolvedDirection = monthlyEtfViewSupport.resolveDirection(resolvedSort, direction);
    String resolvedHolding = monthlyEtfViewSupport.resolveHolding(holding);
    String resolvedPayoutWindow = monthlyEtfViewSupport.resolvePayoutWindow(payoutWindow);
    String resolvedAccount = monthlyEtfViewSupport.resolveAccount(account);
    String resolvedKeyword = keyword != null ? keyword.trim() : "";

    int resolvedPeriod = monthlyEtfViewSupport.resolvePeriod(period);
    // 서로 의존이 없는 원격 호출 셋을 먼저 다 던지고 받는다. 예전에는 카탈로그 -> 원장 보유 -> 월배당 스냅샷을 차례로
    // 불러 카탈로그(~30ms)가 끝나야 다음이 나갔다(실측 2026-09-23: 둘째 호출이 +101ms 에 출발).
    var catalogFuture =
        stockAsync.supply(
            () -> monthlyDividendCatalogClient.findCatalog(new LinkedMultiValueMap<>()));
    var holdingsFuture =
        stockAsync.supply(() -> monthlyDividendReferenceSupport.loadCurrentHoldings(userId));
    // 수익률 기간이 12 개월이 아니면 추천의 배당 값을 최근 N 회 분배금으로 다시 낸다(2026-10-14) - 그때만 지급 이력을 받는다.
    var payoutHistoryFuture =
        resolvedPeriod == MonthlyContributionPickSupport.TOTAL_RETURN_MONTHS
            ? null
            : stockAsync.supply(
                monthlyDividendReferenceSupport::loadAllMonthlyDividendPayoutsQuietly);
    // 이번 매수 탭의 추천 카드에 점검 탭과 같은 판정을 적는다 - 한쪽은 사라 하고 한쪽은 점검하라 하면 믿을 수 없다(2026-12-23).
    var checksFuture =
        MonthlyEtfViewSupport.VIEW_CONTRIBUTION.equals(view)
            ? stockAsync.supply(() -> loadChecks(userId))
            : null;
    List<MonthlyDividendCatalogResponse> catalog = StockAsyncSupport.join(catalogFuture);
    List<MonthlyEtfRowView> allRows =
        loadRows(resolvedPeriod, catalog, StockAsyncSupport.join(holdingsFuture));
    // "이번 적립" 배지 - 시뮬레이터 월배당 탭(필터 없는 기본 화면)과 같은 답을 내야 한다(사용자 요청 2026-09-22 의 잇기).
    // 거르기 전에 낸다 - "이번 적립만 보기" 가 이것으로 거른다(사용자 요청 2026-09-23).
    // 추천 기준(사용자 요청 2026-10-06) - 자리 추천과 "지금 눈여겨볼 종목" 이 같은 기준을 쓴다. 모르는 값은 배당.
    MonthlyContributionPickSupport.Basis resolvedBasis =
        MonthlyContributionPickSupport.Basis.of(basis);
    // 추천 후보는 고른 수익률 기간으로 한 번 만든다(사용자 요청 2026-10-14 - 기간을 바꿔도 같은 종목만 추천됐다). "이번 적립" 과
    // "지금 눈여겨볼 종목" 이 같은 후보를 써야 서로 다른 말을 하지 않는다.
    Map<String, BigDecimal> periodYieldBySymbol =
        payoutHistoryFuture == null
            ? Map.of()
            : MonthlyContributionPickSupport.periodYieldBySymbol(
                StockAsyncSupport.join(payoutHistoryFuture), catalog, resolvedPeriod);
    Map<String, MonthlyContributionPickSupport.ContributionCandidate> candidateBySymbol =
        new LinkedHashMap<>();
    for (MonthlyDividendCatalogResponse item : catalog) {
      if (item != null && item.stockItemSymbol() != null) {
        candidateBySymbol.put(
            item.stockItemSymbol(),
            MonthlyContributionPickSupport.candidateOf(
                item, resolvedPeriod, periodYieldBySymbol.get(item.stockItemSymbol())));
      }
    }
    Map<String, MonthlyContributionPickSupport.ContributionPick> contributionPicks =
        loadContributionPicks(catalog, resolvedBasis, resolvedPeriod, periodYieldBySymbol);
    String resolvedView = monthlyEtfViewSupport.resolveView(view);
    // 자리별 적립 추천 보기는 자리 차례(월중 → 월말, 위탁 → ISA/연금)로 놓는다(사용자 요청 2026-09-30). 전체 보기면 표시 순서.
    String viewSort = monthlyEtfViewSupport.resolveSortForView(resolvedSort, resolvedView);
    // 화면에 남는 줄 - 지급 시기 하나를 받아 다른 조건(검색어 · 수익률 · 보유 · 계좌 · 이번 적립 보기)으로 거른다. 목록과 지급 시기 칩
    // 개수가 이 하나를 쓴다(따로 적으면 칩 개수가 목록과 어긋날 수 있다).
    Function<String, List<MonthlyEtfRowView>> visibleRows =
        window ->
            monthlyEtfViewSupport.filterContribution(
                monthlyEtfViewSupport.filterRows(
                    allRows,
                    resolvedKeyword,
                    minAnnualYield,
                    window,
                    resolvedHolding,
                    resolvedAccount),
                contributionPicks.keySet(),
                resolvedView);
    List<MonthlyEtfRowView> rows =
        monthlyEtfViewSupport.sortRows(
            visibleRows.apply(resolvedPayoutWindow),
            viewSort,
            resolvedDirection,
            List.copyOf(contributionPicks.keySet()));

    model.addAttribute("monthlyEtfRows", rows);
    // 지급 시기 칩(2026-10-13 사용자 요청 - 폼의 칸 대신 한 번 눌러 거르기)에 적을 개수. 다른 조건(검색어 · 수익률 · 보유 · 계좌 ·
    // 이번 적립 보기)은 그대로 두고 지급 시기만 바꿨을 때 남는 줄 수다.
    Map<String, Integer> payoutWindowCounts = new LinkedHashMap<>();
    for (String window : List.of("", "MID_MONTH", "MONTH_END", "OTHER", "UNKNOWN")) {
      payoutWindowCounts.put(window, visibleRows.apply(window).size());
    }
    model.addAttribute("monthlyEtfPayoutWindowCounts", payoutWindowCounts);
    model.addAttribute("monthlyEtfContributionPicks", contributionPicks);
    model.addAttribute("monthlyEtfView", resolvedView);
    // 추천은 걸러 놓은 목록 안에서 고른다 - 화면에 안 보이는 종목을 추천하면 안 된다. 후보는 위에서 기간으로 만든 것 그대로.
    model.addAttribute(
        "monthlyEtfPicks", monthlyEtfViewSupport.pickRows(rows, resolvedBasis, candidateBySymbol));
    model.addAttribute("monthlyEtfBasis", resolvedBasis.param());
    model.addAttribute("monthlyEtfCandidates", candidateBySymbol);
    model.addAttribute("monthlyEtfTotalCount", allRows.size());
    model.addAttribute(
        "monthlyEtfHeldCount", allRows.stream().filter(MonthlyEtfRowView::held).count());
    model.addAttribute(
        "monthlyEtfMissingPayoutCount",
        allRows.stream().filter(row -> row.payoutCount() <= 0).count());
    model.addAttribute("monthlyEtfSort", viewSort);
    model.addAttribute("monthlyEtfDirection", resolvedDirection);
    model.addAttribute("monthlyEtfKeyword", resolvedKeyword);
    model.addAttribute("monthlyEtfMinAnnualYield", minAnnualYield);
    model.addAttribute("monthlyEtfPayoutWindow", resolvedPayoutWindow);
    model.addAttribute("monthlyEtfHolding", resolvedHolding);
    model.addAttribute("monthlyEtfAccount", resolvedAccount);
    model.addAttribute("monthlyEtfPeriod", resolvedPeriod);
    model.addAttribute("monthlyEtfPeriods", MonthlyEtfViewSupport.PERIODS);
    // 다음 분배금 기준일 · 매수 마감일(2026-10-20) - 적립하는 날을 정하는 데 쓴다. 거래소 날짜라 존을 박는다.
    LocalDateTime marketToday = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
    model.addAttribute("monthlyEtfBuyBy", KrxRecordDateUtil.nextBuyByAllWindows(marketToday));
    if (checksFuture != null) {
      model.addAttribute("monthlyEtfChecks", StockAsyncSupport.join(checksFuture));
    }
    return "stock/monthlyEtf";
  }

  /** 종목코드 -> 점검 판정. 못 받아도 추천은 살린다 - 판정만 빠지고 까닭은 로그에 남긴다. */
  private Map<String, EtfCheckSupport.EtfCheck> loadChecks(UUID userId) {
    try {
      return EtfCheckSupport.bySymbol(indexComparisonClient.compare(userId, true));
    } catch (RuntimeException ex) {
      log.warn("추천 카드의 점검 판정을 못 냈다", ex);
      return Map.of();
    }
  }

  /**
   * 종목코드 -> 이번 적립 자리. 등록된 종목 전부가 후보다(보유 여부와 상관없이 - 사용자 요청 2026-10-02). 실패해도 목록은 살린다 - 배지는 덧붙인 것이고,
   * 실패는 로그로 남긴다.
   */
  private Map<String, MonthlyContributionPickSupport.ContributionPick> loadContributionPicks(
      List<MonthlyDividendCatalogResponse> catalog,
      MonthlyContributionPickSupport.Basis basis,
      int months,
      Map<String, BigDecimal> yields) {
    try {
      Map<String, MonthlyContributionPickSupport.ContributionPick> bySymbol = new LinkedHashMap<>();
      var picks = monthlyContributionPickSupport.pickFromCatalog(catalog, basis, months, yields);
      for (var pick : picks) {
        bySymbol.putIfAbsent(pick.symbol(), pick);
      }
      return bySymbol;
    } catch (Exception ex) {
      log.warn("이번 적립 배지를 못 냈다(목록은 그대로 둔다)", ex);
      return Map.of();
    }
  }

  /** 등록된 프로필 전부 + 내 원장의 보유 여부. 보유 수량 · 금액은 화면에 싣지 않는다. */
  private List<MonthlyEtfRowView> loadRows(
      int period,
      List<MonthlyDividendCatalogResponse> catalog,
      MonthlyDividendReferenceSupport.CurrentHoldings holdings) {
    Map<UUID, Integer> heldQuantities = holdings.quantities();

    List<MonthlyEtfRowView> rows = new ArrayList<>();
    for (MonthlyDividendCatalogResponse row : catalog) {
      Integer quantity = row.stockItemId() != null ? heldQuantities.get(row.stockItemId()) : null;
      // 고른 기간의 수익률만 행에 싣는다(없으면 null - 화면이 "이력 시작일" 을 대신 적는다).
      MonthlyDividendCatalogResponse.PeriodReturnView periodReturn =
          row.periodReturns() == null
              ? null
              : row.periodReturns().stream()
                  .filter(one -> one.months() == period)
                  .findFirst()
                  .orElse(null);
      rows.add(
          new MonthlyEtfRowView(
              row.stockItemId(),
              row.stockItemSymbol(),
              row.stockItemName(),
              row.payoutWindow(),
              row.sourceUrl(),
              row.lastVerifiedDate(),
              row.active(),
              row.displayOrder(),
              row.payoutCount(),
              row.latestRecordDate(),
              row.latestPayDate(),
              row.latestDividendPerShare(),
              row.averageDividendPerShare1y(),
              row.averageTaxableBaseRatio1y(),
              row.averageTaxableBasePerShare1y(),
              row.currentPrice(),
              row.currentPriceDate(),
              row.monthlyYieldPct(),
              row.annualYieldPct(),
              row.priceHistoryStartDate(),
              periodReturn != null ? periodReturn.priceReturnPct() : null,
              periodReturn != null ? periodReturn.totalReturnPct() : null,
              periodReturn != null ? periodReturn.baseDate() : null,
              row.averageDividendPerShare3m(),
              row.payoutTrendPct(),
              row.maxDrawdownPct(),
              row.volatilityPct(),
              row.riskFromDate(),
              quantity != null && quantity > 0,
              row.totalExpenseRatioPct(),
              row.listingDate()));
    }
    return rows;
  }
}
