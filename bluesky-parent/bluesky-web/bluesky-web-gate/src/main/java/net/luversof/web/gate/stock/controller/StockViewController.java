package net.luversof.web.gate.stock.controller;

import static net.luversof.web.gate.stock.support.StockViewSupport.msg;
import static net.luversof.web.gate.stock.util.StockAmountUtil.nz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.github.luversof.boot.security.access.prepost.BlueskyPreAuthorize;
import jakarta.servlet.http.HttpServletRequest;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.stock.dto.request.MonthlyDividendSnapshotUpsertRequest;
import net.luversof.web.gate.stock.dto.request.RetirementPlanForm;
import net.luversof.web.gate.stock.dto.response.MonthlyDividendCatalogResponse;
import net.luversof.web.gate.stock.dto.response.MonthlyDividendPayoutResponse;
import net.luversof.web.gate.stock.dto.response.MonthlyDividendProfileResponse;
import net.luversof.web.gate.stock.dto.response.MonthlyDividendSnapshotResponse;
import net.luversof.web.gate.stock.dto.view.MonthlyDividendReferenceSummaryView;
import net.luversof.web.gate.stock.httpexchange.DataStatusClient;
import net.luversof.web.gate.stock.httpexchange.LedgerIntegrityClient;
import net.luversof.web.gate.stock.httpexchange.MonthlyDividendCatalogClient;
import net.luversof.web.gate.stock.httpexchange.MonthlyDividendSnapshotClient;
import net.luversof.web.gate.stock.httpexchange.StockAdminClient;
import net.luversof.web.gate.stock.service.HighDividendAdminSupport;
import net.luversof.web.gate.stock.service.MonthlyContributionPickSupport;
import net.luversof.web.gate.stock.service.MonthlyDividendCalculator;
import net.luversof.web.gate.stock.service.MonthlyDividendGoalCalculator;
import net.luversof.web.gate.stock.service.MonthlyDividendReferenceSupport;
import net.luversof.web.gate.stock.service.MonthlyDividendViewSupport;
import net.luversof.web.gate.stock.service.RetirementPlanSupport;
import net.luversof.web.gate.stock.support.StockAsyncSupport;
import net.luversof.web.gate.stock.support.StockViewSupport;
import net.luversof.web.gate.stock.util.KrxRecordDateUtil;
import net.luversof.web.gate.stock.util.StockTabLinkUtil;

@Controller
@RequestMapping(value = "/stock", produces = MediaType.TEXT_HTML_VALUE)
public class StockViewController {

  private static final Logger log = LoggerFactory.getLogger(StockViewController.class);

  private static final String ADMIN_TAB_DATA_MANAGEMENT = "data-management";
  private static final String MONTHLY_DIVIDEND_PROFILE_SORT_DISPLAY_ORDER = "display-order";

  @org.springframework.beans.factory.annotation.Autowired private DataStatusClient dataStatusClient;

  @Autowired private LedgerIntegrityClient ledgerIntegrityClient;

  /** 관리 화면의 두 조회를 나란히 던지기 위한 공용 실행기(다른 화면들이 쓰는 것과 같다). */
  @Autowired private ExecutorService stockRemoteCallExecutor;

  /** 상세 화면의 서로 독립적인 api-stock 조회를 동시에 던지기 위한 실행기. */
  @org.springframework.beans.factory.annotation.Autowired private StockAsyncSupport stockAsync;

  /** 적립 추천에 쓰는 종목 단위 정보(연배당 수익률 · 분배금 추세)는 이 창구에만 있다. */
  @org.springframework.beans.factory.annotation.Autowired
  private MonthlyDividendCatalogClient monthlyDividendCatalogClient;

  @org.springframework.beans.factory.annotation.Autowired
  private MonthlyContributionPickSupport monthlyContributionPickSupport;

  private MonthlyDividendSnapshotClient monthlyDividendSnapshotClient;

  private StockAdminClient stockAdminClient;

  private MonthlyDividendCalculator monthlyDividendCalculator;

  private MonthlyDividendViewSupport monthlyDividendViewSupport;

  @Autowired private MonthlyDividendReferenceSupport monthlyDividendReferenceSupport;

  @Autowired private HighDividendAdminSupport highDividendAdminSupport;

  @Autowired private RetirementPlanSupport retirementPlanSupport;

  @Autowired
  public void setMonthlyDividendViewSupport(MonthlyDividendViewSupport monthlyDividendViewSupport) {
    this.monthlyDividendViewSupport = monthlyDividendViewSupport;
  }

  public void setMonthlyDividendReferenceSupport(
      MonthlyDividendReferenceSupport monthlyDividendReferenceSupport) {
    this.monthlyDividendReferenceSupport = monthlyDividendReferenceSupport;
  }

  @Autowired
  public void setStockAdminClient(StockAdminClient stockAdminClient) {
    this.stockAdminClient = stockAdminClient;
  }

  @Autowired
  public void setMonthlyDividendCalculator(MonthlyDividendCalculator monthlyDividendCalculator) {
    this.monthlyDividendCalculator = monthlyDividendCalculator;
  }

  @Autowired
  public void setMonthlyDividendSnapshotClient(
      MonthlyDividendSnapshotClient monthlyDividendSnapshotClient) {
    this.monthlyDividendSnapshotClient = monthlyDividendSnapshotClient;
  }

  @BlueskyPreAuthorize
  @GetMapping
  public String index(HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }

    // dashboard.jte 는 셸만 렌더하고 데이터는 htmx 조각이 각자 로드한다.
    // (계좌/종목 목록을 여기서 조회해도 템플릿이 쓰지 않아 API 2회가 낭비였다.)
    return "stock/dashboard";
  }

  @BlueskyPreAuthorize
  @GetMapping("/analytics")
  public String analyticsPage(HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    return "stock/analytics";
  }

  @BlueskyPreAuthorize
  @GetMapping("/dashboard")
  public String dashboard(HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    return "redirect:/stock";
  }

  @BlueskyPreAuthorize
  @GetMapping("/activity")
  public String activityPage(HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    return "stock/activity";
  }

  /**
   * 원장 점검에서 규칙마다 받아 올 예시 개수. api-stock 의 상한은 100 이다.
   *
   * <p>기본값(3)으로 두면 화면이 발견의 절반 이상을 감춘다 &mdash; 실측 2026-08-23: 발견 45 건 중 25 건이 예시 밖이었다. 조치하려면 어느 행인지
   * 알아야 하므로 넉넉히 받아 온다(현재 가장 많은 규칙이 12 건).
   */
  static final int LEDGER_INTEGRITY_MAX_EXAMPLES = 20;

  @BlueskyPreAuthorize
  @GetMapping("/trade")
  public String tradePage(HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }

    // 계좌·종목 목록은 조각(tradeList.jte)이 스스로 받아 그린다. 예전에는 여기서도 api-stock 을 두 번 불러 모델에 넣었지만
    // trade.jte 는 그 값을 읽지 않았다(실측 2026-09-09: 페이지마다 헛호출 2회, api-stock 이 내려가면 껍데기 대신 전체 오류 화면).
    // 껍데기는 백엔드 없이도 그려지고, 데이터 실패는 조각이 각자 안내한다 - 배당·활동 화면과 같은 규칙.
    return "stock/trade";
  }

  @BlueskyPreAuthorize
  @GetMapping("/asset-growth")
  public String assetGrowthPage(HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    return "stock/assetGrowth";
  }

  /** 구 "실현 손익" 페이지 — "매매 내역"으로 통합됨. 북마크 호환용 리다이렉트. */
  @BlueskyPreAuthorize
  @GetMapping("/realized-profit")
  public String realizedProfitPage() {
    return "redirect:/stock/trade";
  }

  @BlueskyPreAuthorize
  @GetMapping("/simulator")
  public String simulatorPage(
      HttpServletRequest request,
      Model model,
      @RequestParam(required = false) String tab,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String direction,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) BigDecimal minAnnualYield,
      @RequestParam(defaultValue = "false") boolean positiveOnly,
      @RequestParam(required = false) String payoutWindow,
      @RequestParam(required = false) String account,
      @RequestParam(required = false) String symbol) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }

    String simulatorTab = resolveSimulatorTab(tab);
    model.addAttribute("simulatorTab", simulatorTab);
    // 탭은 탭만 바꾼다 - 실측 2026-09-12: 월배당 표를 종목코드로 정렬한 뒤 다른 탭에 갔다 돌아오면
    // sort/direction 이 주소에서 사라져 기본 순서로 되돌아갔다. 배당 화면과 같은 규칙을 쓴다.
    String simulatorQuery = request.getQueryString();
    for (String each :
        new String[] {"sustainability", "retirement", "monthly-dividend", "compound"}) {
      model.addAttribute(
          simulatorTabHrefAttribute(each),
          StockTabLinkUtil.tabHref("/stock/simulator", simulatorQuery, each));
    }

    if ("retirement".equals(simulatorTab)) {
      RetirementPlanSupport.View retirementPlan = retirementPlanSupport.load(UserUtil.getUserId());
      if (model.getAttribute("retirementDraft") instanceof RetirementPlanForm draft) {
        retirementPlan = retirementPlan.withDraft(draft);
      }
      model.addAttribute("retirementPlan", retirementPlan);
    }

    if ("monthly-dividend".equals(simulatorTab)) {
      UUID userId = UserUtil.getUserId();
      // 결과 코드/저장건수는 POST 후 flash 로만 전달된다 (URL 쿼리로 받으면
      // 새로고침마다 이전 결과 메시지가 재표시되는 버그가 있어 제거 — 관리 페이지와 동일 패턴).
      populateMonthlyDividendModel(
          model,
          userId,
          sort,
          direction,
          keyword,
          minAnnualYield,
          positiveOnly,
          payoutWindow,
          account,
          symbol);
      // 목표 월배당까지(2026-10-20) - 주소의 goalMonthly · goalContribution 으로 계산한다. 전 종목 기준이라 표 거르기와 무관하다.
      // 메서드 인자를 늘리지 않고 요청에서 읽는다(인자 순서로 부르는 시험이 있다).
      BigDecimal goalMonthly = parseGoalAmount(request.getParameter("goalMonthly"));
      BigDecimal goalContribution = parseGoalAmount(request.getParameter("goalContribution"));
      model.addAttribute("monthlyDividendGoalMonthly", goalMonthly);
      model.addAttribute("monthlyDividendGoalContribution", goalContribution);
      Object goalBasis = model.getAttribute("monthlyDividendGoalBasis");
      if (goalMonthly != null
          && goalMonthly.signum() > 0
          && goalBasis instanceof MonthlyDividendGoalCalculator.Basis basis) {
        model.addAttribute(
            "monthlyDividendGoal",
            MonthlyDividendGoalCalculator.compute(basis, goalMonthly, goalContribution));
      }
    }

    return "stock/simulator";
  }

  /** 목표 월배당 입력 칸 값. 비었거나 숫자가 아니거나 음수 · 1 조 원 넘으면 null(입력을 무시한다). 쉼표는 지운다. */
  static BigDecimal parseGoalAmount(String raw) {
    if (!StringUtils.hasText(raw)) {
      return null;
    }
    // 숫자(와 쉼표)만 받는다(2026-10-20 검토): new BigDecimal 은 "1E-600000000" 같은 지수 표기를 받아 setScale 이 10^6 억
    // 자리를
    // 만들려다 요청 스레드를 몇 분씩 붙잡았다. 원 단위 금액에 소수 · 지수 · 부호는 필요 없다.
    String digits = raw.replace(",", "").trim();
    if (digits.isEmpty() || digits.length() > 13) {
      return null;
    }
    for (int i = 0; i < digits.length(); i++) {
      char c = digits.charAt(i);
      if (c < '0' || c > '9') {
        return null;
      }
    }
    BigDecimal value = new BigDecimal(digits);
    return value.compareTo(new BigDecimal("1000000000000")) > 0 ? null : value;
  }

  @BlueskyPreAuthorize
  @PostMapping("/simulator/monthly-dividend")
  public String saveMonthlyDividend(
      HttpServletRequest request,
      RedirectAttributes redirectAttributes,
      Model model,
      @ModelAttribute MonthlyDividendSnapshotUpsertRequest monthlyDividendForm,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String direction,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) BigDecimal minAnnualYield,
      @RequestParam(defaultValue = "false") boolean positiveOnly) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }

    UUID userId = UserUtil.getUserId();
    try {
      normalizeMonthlyDividendRequest(monthlyDividendForm, userId);
      applyMonthlyDividendReferenceData(monthlyDividendForm);
      validateMonthlyDividendRequest(monthlyDividendForm);
      monthlyDividendSnapshotClient.upsertSnapshot(monthlyDividendForm);
      return buildMonthlyDividendRedirect(
          request,
          redirectAttributes,
          sort,
          direction,
          keyword,
          minAnnualYield,
          positiveOnly,
          "single-saved",
          1);
    } catch (IllegalArgumentException ex) {
      return renderMonthlyDividendError(
          request,
          model,
          userId,
          sort,
          direction,
          keyword,
          minAnnualYield,
          positiveOnly,
          ex.getMessage(),
          monthlyDividendForm);
    } catch (Exception ex) {
      log.warn("월배당 데이터 저장 실패: userId={}", userId, ex);
      return renderMonthlyDividendError(
          request,
          model,
          userId,
          sort,
          direction,
          keyword,
          minAnnualYield,
          positiveOnly,
          StockViewSupport.failureMessage(
              ex, msg("stock.monthly.reference.error.snapshot.save.failed")),
          monthlyDividendForm);
    }
  }

  @BlueskyPreAuthorize
  @PostMapping("/simulator/monthly-dividend/import-sheet")
  public String importMonthlyDividendFromSheet(
      HttpServletRequest request,
      RedirectAttributes redirectAttributes,
      Model model,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String direction,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) BigDecimal minAnnualYield,
      @RequestParam(defaultValue = "false") boolean positiveOnly) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }

    UUID userId = UserUtil.getUserId();
    try {
      int processed = stockAdminClient.monthlyDividendSnapshotImportFromSheet(userId);
      return buildMonthlyDividendRedirect(
          request,
          redirectAttributes,
          sort,
          direction,
          keyword,
          minAnnualYield,
          positiveOnly,
          "sheet-imported",
          processed);
    } catch (Exception ex) {
      log.warn("배당주 검색 시트에서 월배당 보유/평단가 가져오기 실패: userId={}", userId, ex);
      return renderMonthlyDividendError(
          request,
          model,
          userId,
          sort,
          direction,
          keyword,
          minAnnualYield,
          positiveOnly,
          msg("stock.monthly.reference.error.sheet.import.failed"),
          buildDefaultMonthlyDividendForm());
    }
  }

  private String resolveSimulatorTab(String tab) {
    if ("monthly-dividend".equalsIgnoreCase(tab) || "monthly".equalsIgnoreCase(tab)) {
      return "monthly-dividend";
    }

    if ("compound".equalsIgnoreCase(tab)) {
      return "compound";
    }

    if ("retirement".equalsIgnoreCase(tab)) {
      return "retirement";
    }

    return "sustainability";
  }

  private String resolveAdminTab(String tab) {
    if (MonthlyDividendReferenceSupport.DIVIDEND_TAB_MONTHLY_REFERENCE.equalsIgnoreCase(tab)) {
      return MonthlyDividendReferenceSupport.DIVIDEND_TAB_MONTHLY_REFERENCE;
    }
    return HighDividendAdminSupport.ADMIN_TAB_HIGH_DIVIDEND.equalsIgnoreCase(tab)
        ? HighDividendAdminSupport.ADMIN_TAB_HIGH_DIVIDEND
        : ADMIN_TAB_DATA_MANAGEMENT;
  }

  /** 줄마다 지급 이력 기준 과세표준 비중(종목 id 기준). 심볼은 앞뒤 공백을 빼고 대문자로 맞춰 찾는다. 없으면 그 줄은 빠진다. */
  static Map<UUID, BigDecimal> referenceTaxableRatios(
      List<MonthlyDividendSnapshotResponse> rows,
      Map<String, BigDecimal> referenceTaxableRatioBySymbol) {
    Map<UUID, BigDecimal> ratios = new LinkedHashMap<>();
    for (MonthlyDividendSnapshotResponse row : rows) {
      if (row.stockItemId() == null || row.stockItemSymbol() == null) {
        continue;
      }
      BigDecimal referenceRatio =
          referenceTaxableRatioBySymbol.get(row.stockItemSymbol().trim().toUpperCase(Locale.ROOT));
      if (referenceRatio != null) {
        ratios.put(row.stockItemId(), referenceRatio);
      }
    }
    return ratios;
  }

  /** 지급 이력 기준 예상 월 과세표준 합과, 저장된 비중과 1%p 이상 다른 줄 수. */
  record ReferenceTaxableSummary(BigDecimal total, int staleCount) {}

  /**
   * 지급 이력 기준 비중이 있는 줄은 예상 월배당 x 그 비중(원 단위 반올림), 없는 줄은 저장된 예상 과세표준을 더한다. 저장 비중(1 년 평균)과 1%p 이상 다르면
   * 낡은 줄로 센다. 2026-10-22 까지 populateMonthlyDividendModel 안에 그대로 적혀 있었다.
   */
  static ReferenceTaxableSummary referenceTaxableSummary(
      List<MonthlyDividendSnapshotResponse> rows, Map<UUID, BigDecimal> referenceTaxableRatios) {
    BigDecimal total = BigDecimal.ZERO;
    int staleCount = 0;
    for (MonthlyDividendSnapshotResponse row : rows) {
      BigDecimal expectedDividend =
          row.expectedMonthlyDividend() != null ? row.expectedMonthlyDividend() : BigDecimal.ZERO;
      BigDecimal referenceRatio =
          row.stockItemId() != null ? referenceTaxableRatios.get(row.stockItemId()) : null;
      if (referenceRatio == null) {
        total =
            total.add(
                row.expectedTaxableBaseAmount() != null
                    ? row.expectedTaxableBaseAmount()
                    : BigDecimal.ZERO);
        continue;
      }
      total =
          total.add(
              expectedDividend
                  .multiply(referenceRatio)
                  .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP));
      BigDecimal savedRatio =
          row.averageTaxableBaseRatio1y() != null
              ? row.averageTaxableBaseRatio1y()
              : BigDecimal.ZERO;
      if (referenceRatio.subtract(savedRatio).abs().compareTo(BigDecimal.ONE) >= 0) {
        staleCount++;
      }
    }
    return new ReferenceTaxableSummary(total, staleCount);
  }

  private void populateMonthlyDividendModel(
      Model model,
      UUID userId,
      String sort,
      String direction,
      String keyword,
      BigDecimal minAnnualYield,
      boolean positiveOnly,
      String payoutWindow,
      String account,
      String prefillSymbol) {
    String monthlyDividendSort = monthlyDividendViewSupport.resolveRowSort(sort);
    String monthlyDividendDirection =
        monthlyDividendViewSupport.resolveRowDirection(monthlyDividendSort, direction);
    String monthlyDividendKeyword = keyword != null ? keyword.trim() : "";
    // 원장 수량 조회는 스냅샷/프로필 조회와 서로 의존이 없다. 순차로 붙이면 그대로 왕복이 더해진다
    // (실측 2026-08-23: 이 조회 하나가 p50 31ms).
    var currentHoldingsFuture =
        stockAsync.supply(() -> monthlyDividendReferenceSupport.loadCurrentHoldings(userId));
    // 표가 보여 주는 과세표준 비중은 스냅샷에 저장된 값이라, 지급 이력이 갱신돼도 사용자가 다시 채우기 전까지 옛 값이다
    // (실측 2026-09-11: 8 종목 전부 달랐고 최대 13.42% 對 100%). 같은 화면에서 차이를 알 수 있게 이력 기준 값도 함께 싣는다.
    var referenceRatioFuture =
        stockAsync.supply(() -> monthlyDividendReferenceSupport.referenceTaxableRatioBySymbol());
    // 표의 과세표준 비중은 원장 최근 1 년을 모든 계좌 합쳐 낸 값이라 과세이연 계좌 몫이 비중을 끌어내린다 - 행마다 그 나눔을 적는다
    // (실측 2026-09-17: 과세이연 계좌에서만 받은 두 종목이 0%, 사용자 결정: 계산은 두고 표기를 바로잡는다).
    var taxableRatioBasisFuture =
        stockAsync.supply(() -> monthlyDividendReferenceSupport.loadTaxableRatioBasis(userId));
    // 지급 시기 · 계좌 필터와 적립 추천이 같은 카탈로그를 쓴다 - 한 번만 받아 둘 다 같은 답을 내게 한다(사용자 요청 2026-09-23).
    var catalogFuture = stockAsync.supply(this::loadMonthlyDividendCatalog);
    // 입력 폼의 종목 목록(월배당 태그). 다른 조회와 의존이 없는데 맨 끝에서 따로 불러 카탈로그가 끝난 뒤에야 출발했다
    // (실측 2026-09-23: 카탈로그 완료 +30~37ms 뒤). 함께 던진다.
    var monthlyDividendStockItemsFuture =
        stockAsync.supply(monthlyDividendReferenceSupport::loadMonthlyDividendStockItems);
    List<MonthlyDividendSnapshotResponse> allRows =
        monthlyDividendReferenceSupport.loadMonthlyDividendRows(userId);
    List<MonthlyDividendProfileResponse> monthlyDividendProfiles =
        monthlyDividendViewSupport.sortProfiles(
            monthlyDividendReferenceSupport.loadMonthlyDividendProfiles(),
            MONTHLY_DIVIDEND_PROFILE_SORT_DISPLAY_ORDER,
            "asc");
    Map<String, Integer> monthlyDividendProfileDisplayOrders =
        monthlyDividendViewSupport.buildProfileDisplayOrderMap(monthlyDividendProfiles);
    // 지급 시기(월중 · 월말) · 계좌(위탁 · ISA/연금) 자리로 좁힌다(사용자 요청 2026-09-23, 결정: 적립 추천과 같은 규칙).
    String monthlyDividendPayoutWindowFilter =
        MonthlyContributionPickSupport.resolveSlotWindow(payoutWindow);
    String monthlyDividendAccountFilter =
        MonthlyContributionPickSupport.resolveSlotAccount(account);
    List<MonthlyDividendCatalogResponse> monthlyDividendCatalog =
        StockAsyncSupport.join(catalogFuture);
    boolean slotFilterRequested =
        !monthlyDividendPayoutWindowFilter.isEmpty() || !monthlyDividendAccountFilter.isEmpty();
    // 카탈로그를 못 받으면 자리를 못 정한다 - 조용히 전체를 보이면 걸린 줄로 읽히므로 화면에 알린다.
    boolean monthlyDividendSlotFilterUnavailable =
        slotFilterRequested && monthlyDividendCatalog == null;
    Set<String> slotSymbols =
        slotFilterRequested && monthlyDividendCatalog != null
            ? monthlyContributionPickSupport.symbolsInSlot(
                monthlyDividendPayoutWindowFilter,
                monthlyDividendAccountFilter,
                monthlyDividendCatalog)
            : null;
    List<MonthlyDividendSnapshotResponse> filteredRows =
        monthlyDividendViewSupport.sortRows(
            keepSlotRows(
                monthlyDividendViewSupport.filterRows(
                    allRows, monthlyDividendKeyword, minAnnualYield, positiveOnly),
                slotSymbols),
            monthlyDividendSort,
            monthlyDividendDirection,
            monthlyDividendProfileDisplayOrders);

    // 지급 시기 칩(전체 · 월중 · 월말)에 적을 개수(2026-10-13 사용자 요청 - 한 번 눌러 거르기). 검색어 · 수익률 · 양수만 · 계좌는
    // 그대로 둔 채 지급 시기만 바꿨을 때 남는 줄 수다. 카탈로그를 못 받으면 개수를 비운다(칩은 그대로 쓸 수 있다).
    Map<String, Integer> monthlyDividendPayoutWindowCounts = new LinkedHashMap<>();
    if (monthlyDividendCatalog != null) {
      List<MonthlyDividendSnapshotResponse> windowBaseRows =
          monthlyDividendViewSupport.filterRows(
              allRows, monthlyDividendKeyword, minAnnualYield, positiveOnly);
      for (String window : List.of("", "MID_MONTH", "MONTH_END")) {
        Set<String> windowSymbols =
            window.isEmpty() && monthlyDividendAccountFilter.isEmpty()
                ? null
                : monthlyContributionPickSupport.symbolsInSlot(
                    window, monthlyDividendAccountFilter, monthlyDividendCatalog);
        monthlyDividendPayoutWindowCounts.put(
            window, keepSlotRows(windowBaseRows, windowSymbols).size());
      }
    }

    Map<String, String> monthlyDividendPayoutWindowBySymbol = new LinkedHashMap<>();
    for (MonthlyDividendProfileResponse profile : monthlyDividendProfiles) {
      String profileSymbol =
          monthlyDividendReferenceSupport.normalizeMonthlyDividendSymbol(profile.stockItemSymbol());
      if (profileSymbol != null
          && profile.payoutWindow() != null
          && !monthlyDividendPayoutWindowBySymbol.containsKey(profileSymbol)) {
        monthlyDividendPayoutWindowBySymbol.put(profileSymbol, profile.payoutWindow());
      }
    }

    // 스냅샷의 보유 수량은 사람이 갱신한 시점의 값이라 원장과 어긋날 수 있다. 이 표는 그 수량을
    // 그대로 '보유수량' 으로 찍으므로, 어긋나면 사용자는 자기 보유량을 잘못 읽는다
    // (실측 2026-08-23: 8 종목 중 7 종목이 달랐고 전부 현재가 더 많았다).
    MonthlyDividendReferenceSupport.CurrentHoldings currentHoldings =
        StockAsyncSupport.join(currentHoldingsFuture);
    Map<UUID, Integer> monthlyDividendCurrentQuantities = currentHoldings.quantities();
    model.addAttribute("monthlyDividendCurrentQuantities", monthlyDividendCurrentQuantities);
    // 다음 분배금 기준일 · 매수 마감(2026-10-20) - 적립 추천 바로 위에서 사는 날을 정하게(월배당 ETF 화면 머리와 같은 계산).
    LocalDateTime marketToday = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
    model.addAttribute("monthlyDividendBuyBy", KrxRecordDateUtil.nextBuyByAllWindows(marketToday));
    // 목표 월배당까지(2026-10-20)의 기준 - 전 종목(표 거르기 전), 원장 지금 수량.
    model.addAttribute(
        "monthlyDividendGoalBasis",
        MonthlyDividendGoalCalculator.basisOf(allRows, monthlyDividendCurrentQuantities));
    model.addAttribute(
        "monthlyDividendCurrentAverageBuyPrices", currentHoldings.averageBuyPrices());
    // 이 표는 배당 기준값(스냅샷 시점)과 시세(최근 종가) 두 시점을 한 줄에 섞는다. 앞의 날짜만 적혀 있었다.
    model.addAttribute("monthlyDividendPriceBasisDate", currentHoldings.priceBasisDate());
    // 그 날 시세를 장중에 받았으면 "종가" 가 아니라 받은 시각을 적는다(2026-10-02).
    model.addAttribute(
        "monthlyDividendPriceBasisIntradayTime", currentHoldings.priceBasisIntradayTime());
    // 원장 조회가 실패하면 어긋난 줄에 붙던 "현재 N" 표시가 통째로 사라진다 - 사라진 표시는
    // "원장과 같다" 로 읽히므로(실측 2026-09-12: 8 줄 중 3 줄이 이 표시를 달고 있었다),
    // 실패했다는 사실을 화면에 남긴다.
    model.addAttribute("monthlyDividendCurrentHoldingsUnavailable", currentHoldings.unavailable());
    Map<String, BigDecimal> referenceTaxableRatioBySymbol =
        StockAsyncSupport.join(referenceRatioFuture);
    Map<UUID, BigDecimal> monthlyDividendReferenceTaxableRatios =
        referenceTaxableRatios(allRows, referenceTaxableRatioBySymbol);
    model.addAttribute(
        "monthlyDividendReferenceTaxableRatios", monthlyDividendReferenceTaxableRatios);
    model.addAttribute(
        "monthlyDividendTaxableRatioBasis", StockAsyncSupport.join(taxableRatioBasisFuture));
    // 행마다 "지급 이력 기준 N%" 를 알려도 합계 카드는 저장값으로만 계산된다 - 실측 2026-09-11:
    // 총 예상 월 과세표준액이 220,539 인데 지급 이력 기준이면 994,375(4.5 배)였다. 세금은 이 값에 붙는다.
    ReferenceTaxableSummary referenceTaxable =
        referenceTaxableSummary(filteredRows, monthlyDividendReferenceTaxableRatios);
    model.addAttribute("monthlyDividendReferenceTaxableTotal", referenceTaxable.total());
    model.addAttribute("monthlyDividendReferenceTaxableStaleCount", referenceTaxable.staleCount());
    // 이번에 무엇을 적립할까(사용자 요청 2026-09-22). 자리는 지급 시기 x 계좌(과세표준 10% 경계)로 갈리고,
    // 점수는 연배당 수익률 + min(분배금 추세, 0) 이다. 연배당 수익률과 추세는 종목 단위 정보라 카탈로그에서만 온다.
    // 원격 호출이 실패해도 화면은 살린다 - 추천은 덧붙인 것이고, 실패는 로그로 남긴다.
    model.addAttribute(
        "monthlyContributionPicks",
        loadContributionPicks(
            monthlyDividendCatalog,
            monthlyDividendPayoutWindowFilter,
            monthlyDividendAccountFilter));
    model.addAttribute("monthlyDividendRows", filteredRows);
    model.addAttribute(
        "monthlyDividendSummary",
        monthlyDividendCalculator.buildSimulatorSummary(
            filteredRows, monthlyDividendPayoutWindowBySymbol));
    // 합계 카드도 스냅샷 수량으로 계산된다. 행에는 "현재 N 주" 경고가 뜨는데 헤드라인만 조용하면
    // 사용자는 합계를 현재 기준으로 읽는다(실측 2026-08-23: 7/8 종목이 어긋나 1.66% 낮았다).
    // 요약 화면의 다가오는 배당 카드와 같은 규칙·같은 문구를 쓴다.
    var monthlyDividendQuantityBasis =
        MonthlyDividendCalculator.currentQuantitySummary(
            filteredRows, monthlyDividendCurrentQuantities);
    model.addAttribute(
        "monthlyDividendStaleQuantityCount", monthlyDividendQuantityBasis.staleCount());
    model.addAttribute(
        "monthlyDividendCurrentQuantityTotal",
        monthlyDividendQuantityBasis.totalAtCurrentQuantity());
    model.addAttribute("monthlyDividendPayoutWindowBySymbol", monthlyDividendPayoutWindowBySymbol);
    model.addAttribute("monthlyDividendProfileDisplayOrders", monthlyDividendProfileDisplayOrders);
    model.addAttribute(
        "monthlyDividendProfileOrderedSymbols",
        monthlyDividendProfiles.stream()
            .map(MonthlyDividendProfileResponse::stockItemSymbol)
            .map(monthlyDividendReferenceSupport::normalizeMonthlyDividendSymbol)
            .filter(StringUtils::hasText)
            .distinct()
            .toList());
    model.addAttribute(
        "monthlyDividendReorderEnabled",
        MONTHLY_DIVIDEND_PROFILE_SORT_DISPLAY_ORDER.equals(monthlyDividendSort)
            && "asc".equals(monthlyDividendDirection));
    model.addAttribute("stockItems", StockAsyncSupport.join(monthlyDividendStockItemsFuture));
    model.addAttribute("monthlyDividendSort", monthlyDividendSort);
    model.addAttribute("monthlyDividendDirection", monthlyDividendDirection);
    model.addAttribute("monthlyDividendKeyword", monthlyDividendKeyword);
    model.addAttribute("monthlyDividendMinAnnualYield", minAnnualYield);
    model.addAttribute("monthlyDividendPositiveOnly", positiveOnly);
    model.addAttribute("monthlyDividendPayoutWindowFilter", monthlyDividendPayoutWindowFilter);
    model.addAttribute("monthlyDividendPayoutWindowCounts", monthlyDividendPayoutWindowCounts);
    model.addAttribute("monthlyDividendAccountFilter", monthlyDividendAccountFilter);
    model.addAttribute(
        "monthlyDividendSlotFilterUnavailable", monthlyDividendSlotFilterUnavailable);
    model.addAttribute("monthlyDividendHasSavedRows", !allRows.isEmpty());

    if (!model.containsAttribute("monthlyDividendForm")) {
      model.addAttribute(
          "monthlyDividendForm", buildDefaultMonthlyDividendForm(prefillSymbol, allRows));
    }
    if (!model.containsAttribute("monthlyDividendErrorMessage")) {
      model.addAttribute("monthlyDividendErrorMessage", "");
    }
    if (!model.containsAttribute("monthlyDividendResult")) {
      model.addAttribute("monthlyDividendResult", "");
    }
    if (!model.containsAttribute("monthlyDividendSavedCount")) {
      model.addAttribute("monthlyDividendSavedCount", null);
    }
  }

  private String buildMonthlyDividendRedirect(
      HttpServletRequest request,
      RedirectAttributes redirectAttributes,
      String sort,
      String direction,
      String keyword,
      BigDecimal minAnnualYield,
      boolean positiveOnly,
      String result,
      Integer savedCount) {
    // 결과 코드는 URL 이 아니라 flash 로 전달한다 (URL 잔류 시 새로고침마다 재표시되는 버그 방지)
    if (redirectAttributes != null && StringUtils.hasText(result)) {
      redirectAttributes.addFlashAttribute("monthlyDividendResult", result);
      if (savedCount != null) {
        redirectAttributes.addFlashAttribute("monthlyDividendSavedCount", savedCount);
      }
    }
    StringBuilder redirectUrl = new StringBuilder("redirect:/stock/simulator?tab=monthly-dividend");
    String resolvedSort = monthlyDividendViewSupport.resolveRowSort(sort);
    StockViewSupport.appendQueryParam(redirectUrl, "sort", resolvedSort);
    StockViewSupport.appendQueryParam(
        redirectUrl,
        "direction",
        monthlyDividendViewSupport.resolveRowDirection(resolvedSort, direction));
    // 저장 · 시트 가져오기 뒤에도 표 좁히기를 그대로 둔다(2026-10-13 자율 - 관리 화면은 이미 그렇다). 예전에는 정렬만 남아
    // 검색어 · 지급 시기 · 계좌로 좁혀 보던 표가 저장할 때마다 전체로 풀렸다.
    StockViewSupport.appendQueryParam(redirectUrl, "keyword", keyword);
    StockViewSupport.appendQueryParam(
        redirectUrl,
        "minAnnualYield",
        minAnnualYield != null ? minAnnualYield.toPlainString() : null);
    StockViewSupport.appendQueryParam(redirectUrl, "positiveOnly", positiveOnly ? "true" : null);
    if (request != null) {
      StockViewSupport.appendQueryParam(
          redirectUrl,
          "payoutWindow",
          MonthlyContributionPickSupport.resolveSlotWindow(request.getParameter("payoutWindow")));
      StockViewSupport.appendQueryParam(
          redirectUrl,
          "account",
          MonthlyContributionPickSupport.resolveSlotAccount(request.getParameter("account")));
    }
    return redirectUrl.toString();
  }

  private String renderMonthlyDividendError(
      HttpServletRequest request,
      Model model,
      UUID userId,
      String sort,
      String direction,
      String keyword,
      BigDecimal minAnnualYield,
      boolean positiveOnly,
      String errorMessage,
      MonthlyDividendSnapshotUpsertRequest monthlyDividendForm) {
    model.addAttribute("simulatorTab", "monthly-dividend");
    model.addAttribute("monthlyDividendForm", monthlyDividendForm);
    model.addAttribute("monthlyDividendErrorMessage", errorMessage);
    model.addAttribute("monthlyDividendResult", "");
    model.addAttribute("monthlyDividendSavedCount", null);
    populateMonthlyDividendModel(
        model,
        userId,
        sort,
        direction,
        keyword,
        minAnnualYield,
        positiveOnly,
        request != null ? request.getParameter("payoutWindow") : null,
        request != null ? request.getParameter("account") : null,
        null);
    return "stock/simulator";
  }

  /** 탭 값에서 모델 속성 이름을 만든다(monthly-dividend -> simulatorTabHrefMonthlyDividend). */
  private static String simulatorTabHrefAttribute(String tabValue) {
    StringBuilder sb = new StringBuilder("simulatorTabHref");
    boolean upper = true;
    for (char c : tabValue.toCharArray()) {
      if (c == '-') {
        upper = true;
        continue;
      }
      sb.append(upper ? Character.toUpperCase(c) : c);
      upper = false;
    }
    return sb.toString();
  }

  private MonthlyDividendSnapshotUpsertRequest buildDefaultMonthlyDividendForm() {
    MonthlyDividendSnapshotUpsertRequest request = new MonthlyDividendSnapshotUpsertRequest();
    request.setAsOfDate(LocalDate.now());
    return request;
  }

  private MonthlyDividendSnapshotUpsertRequest buildDefaultMonthlyDividendForm(
      String symbol, List<MonthlyDividendSnapshotResponse> allRows) {
    MonthlyDividendSnapshotUpsertRequest request = buildDefaultMonthlyDividendForm();
    if (!StringUtils.hasText(symbol)) {
      return request;
    }

    String normalizedSymbol = symbol.trim().toUpperCase(Locale.ROOT);
    request.setSymbol(normalizedSymbol);

    MonthlyDividendSnapshotResponse savedRow =
        allRows.stream()
            .filter(row ->
                normalizedSymbol.equalsIgnoreCase(
                    StockViewSupport.safeString(row.stockItemSymbol())))
            .findFirst()
            .orElse(null);
    if (savedRow != null) {
      request.setAsOfDate(
          savedRow.asOfDate() != null ? savedRow.asOfDate() : request.getAsOfDate());
      request.setHeldQuantity(savedRow.heldQuantity());
      request.setAverageBuyPrice(savedRow.averageBuyPrice());
    }

    List<MonthlyDividendPayoutResponse> payouts =
        monthlyDividendReferenceSupport.loadMonthlyDividendPayouts(normalizedSymbol);
    MonthlyDividendReferenceSummaryView summary =
        monthlyDividendCalculator.buildReferenceSummary(normalizedSymbol, payouts);
    if (summary.payoutCount() > 0) {
      LocalDate referenceDate =
          summary.latestPayDate() != null ? summary.latestPayDate() : summary.latestRecordDate();
      if (referenceDate != null) {
        request.setAsOfDate(referenceDate);
      }
      request.setLatestMonthlyDividendPerShare(summary.latestDividendAmountPerShare());
      request.setAverageMonthlyDividendPerShare1y(summary.averageDividendAmountPerShare1y());
      request.setAverageTaxableBaseRatio1y(summary.averageTaxableBaseRatio1y());
    }

    return request;
  }

  private void applyMonthlyDividendReferenceData(MonthlyDividendSnapshotUpsertRequest request) {
    monthlyDividendReferenceSupport.validateMonthlyDividendSymbol(request.getSymbol());

    List<MonthlyDividendPayoutResponse> payouts =
        monthlyDividendReferenceSupport.loadMonthlyDividendPayouts(request.getSymbol());
    MonthlyDividendReferenceSummaryView summary =
        monthlyDividendCalculator.buildReferenceSummary(request.getSymbol(), payouts);
    if (summary.payoutCount() <= 0) {
      throw new IllegalArgumentException(msg("stock.monthly.reference.error.reference.missing"));
    }

    LocalDate referenceDate =
        summary.latestPayDate() != null ? summary.latestPayDate() : summary.latestRecordDate();
    if (referenceDate == null) {
      throw new IllegalArgumentException(
          msg("stock.monthly.reference.error.reference.pay.date.missing"));
    }

    request.setAsOfDate(referenceDate);
    request.setLatestMonthlyDividendPerShare(summary.latestDividendAmountPerShare());
    request.setAverageMonthlyDividendPerShare1y(summary.averageDividendAmountPerShare1y());
    request.setAverageTaxableBaseRatio1y(summary.averageTaxableBaseRatio1y());
  }

  private void normalizeMonthlyDividendRequest(
      MonthlyDividendSnapshotUpsertRequest request, UUID userId) {
    request.setUserId(userId);
    request.setSymbol(
        StringUtils.hasText(request.getSymbol())
            ? request.getSymbol().trim().toUpperCase(Locale.ROOT)
            : null);
  }

  private void validateMonthlyDividendRequest(MonthlyDividendSnapshotUpsertRequest request) {
    if (!StringUtils.hasText(request.getSymbol())) {
      throw new IllegalArgumentException(msg("stock.monthly.reference.error.symbol.required"));
    }
    if (request.getAsOfDate() == null) {
      throw new IllegalArgumentException(msg("stock.monthly.reference.error.as.of.date.required"));
    }
    if (request.getHeldQuantity() == null || request.getHeldQuantity() <= 0) {
      throw new IllegalArgumentException(msg("stock.monthly.reference.error.held.quantity.min"));
    }
    StockViewSupport.requireNonNegative(
        request.getLatestMonthlyDividendPerShare(),
        msg("stock.monthly.reference.error.latest.dividend.negative"));
    StockViewSupport.requireNonNegative(
        request.getAverageMonthlyDividendPerShare1y(),
        msg("stock.monthly.reference.error.average.dividend.negative"));
    StockViewSupport.requireNonNegative(
        request.getAverageBuyPrice(),
        msg("stock.monthly.reference.error.average.buy.price.negative"));

    BigDecimal taxableBaseRatio = nz(request.getAverageTaxableBaseRatio1y());
    if (taxableBaseRatio.compareTo(BigDecimal.ZERO) < 0
        || taxableBaseRatio.compareTo(BigDecimal.valueOf(100)) > 0) {
      throw new IllegalArgumentException(msg("stock.monthly.reference.error.taxable.ratio.range"));
    }
  }

  /**
   * 등록된 월배당 종목 전부에서 자리마다 하나씩 고른다(사용자 요청 2026-09-22, 2026-10-02 부터 보유 여부와 상관없이 - "보유 여부와 상관없이 추천하는게
   * 좋을거 같아"). 연배당 수익률과 분배금 추세는 종목 단위 정보라 카탈로그에서 가져온다.
   *
   * <p>지급 시기 · 계좌 필터가 걸려 있으면 그 자리의 추천만 남긴다 - 필터는 자리를 고르는 것이라 같은 경계(resolveSlotWindow ·
   * resolveSlotAccount)로 거른다.
   */
  private List<MonthlyContributionPickSupport.ContributionPick> loadContributionPicks(
      List<MonthlyDividendCatalogResponse> catalog,
      String payoutWindowFilter,
      String accountFilter) {
    // 카탈로그를 못 받은 까닭은 loadMonthlyDividendCatalog 가 이미 남겼다.
    if (catalog == null) {
      return List.of();
    }
    try {
      // 후보 만드는 규칙은 월배당 ETF 목록의 "이번 적립" 배지와 같이 쓴다(pickFromCatalog).
      return monthlyContributionPickSupport.pickFromCatalog(catalog).stream()
          .filter(pick ->
              (payoutWindowFilter == null
                      || payoutWindowFilter.isEmpty()
                      || payoutWindowFilter.equals(pick.payoutWindow()))
                  && (accountFilter == null
                      || accountFilter.isEmpty()
                      || accountFilter.equals(pick.account())))
          .toList();
    } catch (Exception ex) {
      // 조용히 삼키면 추천이 사라진 까닭을 못 찾는다.
      log.warn("적립 추천을 못 냈다(화면은 그대로 둔다)", ex);
      return List.of();
    }
  }

  /** 월배당 카탈로그. 실패하면 null - 적립 추천과 지급 시기 · 계좌 필터가 함께 쉬고, 까닭은 여기서 남긴다. */
  private List<MonthlyDividendCatalogResponse> loadMonthlyDividendCatalog() {
    try {
      return monthlyDividendCatalogClient.findCatalog(
          new org.springframework.util.LinkedMultiValueMap<>());
    } catch (Exception ex) {
      log.warn("월배당 카탈로그를 못 받았다 - 적립 추천 · 지급 시기/계좌 필터를 건너뛴다", ex);
      return null;
    }
  }

  /** 지급 시기 · 계좌 자리에 드는 행만 남긴다. 자리 조건이 없으면(null) 그대로. */
  static List<MonthlyDividendSnapshotResponse> keepSlotRows(
      List<MonthlyDividendSnapshotResponse> rows, Set<String> slotSymbols) {
    if (slotSymbols == null) {
      return rows;
    }
    return rows.stream()
        .filter(row ->
            row.stockItemSymbol() != null && slotSymbols.contains(row.stockItemSymbol().trim()))
        .toList();
  }

  @BlueskyPreAuthorize
  @GetMapping("/admin")
  public String adminPage(
      HttpServletRequest request,
      Model model,
      @RequestParam(required = false) String tab,
      @RequestParam(required = false) String symbol,
      @RequestParam(required = false) String profileSort,
      @RequestParam(required = false) String profileDirection,
      @RequestParam(required = false) LocalDate payoutRecordDate,
      @RequestParam(required = false) LocalDate payoutPayDate,
      @RequestParam(required = false) String profileWindow,
      @RequestParam(required = false) UUID designationId) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }

    String adminTab = resolveAdminTab(tab);
    model.addAttribute("adminTab", adminTab);

    // 데이터 최신 시점은 서버에서 구한다. 예전에는 브라우저 로컬의 '마지막 갱신 클릭 시각'만 보여줘
    // 다른 브라우저에서 보거나 갱신이 실패했을 때 실제로 어디까지 채워졌는지 알 수 없었다.
    // 조회에 실패해도 관리 화면 자체는 떠야 하므로 값 없이 계속 진행한다.
    UUID dataStatusUserId = UserUtil.getUserId();
    // 이 두 값은 데이터 관리 탭의 adminActions 조각만 쓴다 - 월배당 기준 데이터 탭에서는 받아서 버렸다.
    // 실측 2026-09-12: 그 탭 문서가 89ms(64~96) 였고 데이터 관리 탭은 67ms 다. 안 쓰는 탭에서는 묻지 않는다.
    boolean adminDataStatusNeeded = ADMIN_TAB_DATA_MANAGEMENT.equals(adminTab);
    if (dataStatusUserId != null && adminDataStatusNeeded) {
      // 두 조회는 서로 의존이 없는데 순차로 돌고 있었다 - 실측 2026-09-10: 데이터 상태 113ms +
      // 원장 점검 45ms 가 그대로 합산돼 이 화면만 TTFB 165~244ms 였다(대시보드 15ms·배당 25ms).
      // 한꺼번에 던지고 결과만 모은다.
      CompletableFuture<?> dataStatusFuture =
          CompletableFuture.supplyAsync(
              () -> dataStatusClient.findDataStatus(dataStatusUserId), stockRemoteCallExecutor);
      CompletableFuture<?> ledgerFuture =
          CompletableFuture.supplyAsync(
              () -> ledgerIntegrityClient.check(dataStatusUserId, LEDGER_INTEGRITY_MAX_EXAMPLES),
              stockRemoteCallExecutor);
      try {
        model.addAttribute("dataStatus", dataStatusFuture.join());
      } catch (RuntimeException e) {
        log.warn("data status lookup failed: {}", e.toString());
      }
      // 원장 점검도 같은 이유로 실패해도 화면은 떠야 한다. 다만 "이상 0 건"과 "검사가 못 돌았다"는
      // 구분돼야 하므로, 실패하면 모델에 아무것도 넣지 않고 화면이 그 사실을 따로 적는다.
      try {
        // 예시를 기본 3 건만 받으면 발견의 절반 이상을 화면에서 볼 수 없다(실측 2026-08-23: 45 건 중 25 건).
        // 조치하려면 어느 행인지 알아야 하므로 넉넉히 받아 접이식으로 보여 준다.
        model.addAttribute("ledgerIntegrity", ledgerFuture.join());
      } catch (RuntimeException e) {
        log.warn("ledger integrity check failed: userId={}", dataStatusUserId, e);
      }
    }

    if (MonthlyDividendReferenceSupport.DIVIDEND_TAB_MONTHLY_REFERENCE.equals(adminTab)) {
      // 결과 코드(monthlyDividendReferenceResult)는 POST 후 flash 로만 전달된다.
      // URL 쿼리로 받으면 새로고침마다 이전 결과 메시지가 재표시되는 버그가 있어 제거했다.
      monthlyDividendReferenceSupport.populateMonthlyDividendReferenceModel(
          model,
          symbol,
          profileSort,
          profileDirection,
          payoutRecordDate,
          payoutPayDate,
          profileWindow);
    }
    if (HighDividendAdminSupport.ADMIN_TAB_HIGH_DIVIDEND.equals(adminTab)) {
      highDividendAdminSupport.populate(model, designationId);
    }

    return "stock/admin";
  }
}
