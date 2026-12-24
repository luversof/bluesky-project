package net.luversof.api.stock.service;

import static net.luversof.api.stock.util.StockMath.nz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Account;
import net.luversof.api.stock.domain.Dividend;
import net.luversof.api.stock.domain.StockItem;
import net.luversof.api.stock.domain.Trade;
import net.luversof.api.stock.repository.AccountRepository;
import net.luversof.api.stock.repository.MonthlyDividendPayoutQuery;
import net.luversof.api.stock.repository.MonthlyDividendSnapshotRepository;
import net.luversof.api.stock.repository.StockItemRepository;
import net.luversof.api.stock.web.dto.request.DividendSearchRequest;
import net.luversof.api.stock.web.dto.response.LedgerIntegrityFinding;
import net.luversof.api.stock.web.dto.response.LedgerIntegrityResponse;

/**
 * 원장에서 산술적으로 불가능한 기록을 찾는다.
 *
 * <p>이 앱의 원장은 증권사 화면을 사람이 옮겨 담은 것이라 실제로 잘못된 값이 들어와 있다(실측 2026-08-25: 옛 계좌 계좌는 수수료 기록이 한 건도 없고 매도 12
 * 건은 거래세 기록도 없어, 그 계좌 실현손익이 빠진 몫만큼 크게 잡혀 있다 &mdash; {@code FEE_RECORDS_UNAVAILABLE}). 화면은 그 값을 그대로
 * 더할 뿐이라 사용자가 스스로 눈치채지 못하면 잘못된 값이 계속 합계에 섞인다.
 *
 * <p>처음 예로 들었던 한 ETF 8 건(실측 2026-08-23: 세금 &gt; 과세표준, 과세표준 = 주당 세전 x 77 주)은 오류가 아니었다 &mdash; 분리과세
 * 혜택 뒤 남은 몫을 과세금액으로 적은 것이다(2026-08-24 확인, checkInternal 의 "원장(구글 시트)의 값을 그대로 믿는다" 주석). 그 8 건을 잡던 규칙
 * 넷은 걷어냈다.
 *
 * <p>규칙은 <b>도메인 지식이 필요 없는 산술 모순</b>만 넣는다. 예를 들어 "개별주식 매도인데 증권거래세가 0" 은 실제 문제지만(실측 12 건) ETF 인지를 알아야
 * 판정할 수 있고, 종목 태그가 21 종목에서 빠져 있어 그대로 쓰면 오탐이 난다. 잘못 울리는 경고는 아예 없는 것보다 나쁘므로 여기서는 다루지 않는다.
 *
 * <p>도메인 지식이 필요한 판정은 그 근거를 원장 자체에서 끌어낼 수 있을 때만 둔다 &mdash; {@code
 * STOCK_DIVIDEND_WITHOUT_WITHHOLDING} 은 증권거래세가 붙은 매도가 있는 종목을 개별 주식으로 보고, 과세이연 계좌는 계좌 설정으로 가린다.
 *
 * <p>실측 기준선(2026-08-22, 배당 193 / 매매 250, 그때 규칙 11 개): {@code DIVIDEND_TAX_EXCEEDS_TAXABLE} 만 8 건이고
 * 나머지는 모두 0 건이었다. 그 8 건이 위 리츠 ETF 오탐이라 그 규칙은 지금 없다.
 */
@Service
public class LedgerIntegrityService {

  /**
   * 계좌 설정 키 &mdash; <b>수수료 기록을 되받을 수 없는 계좌</b>.
   *
   * <p>이 값이 참이면 {@code ACCOUNT_WITHOUT_ANY_FEE} 를 내지 않는다. 지적은 "고칠 수 있는 것" 만 남겨야 하는데, 폐쇄된 증권사 계좌처럼
   * 원본 기록 자체가 사라진 경우는 영원히 고칠 수 없다. 그런 지적이 남아 있으면 점검 화면 전체가 "늘 빨간 화면" 이 되어 새로 생긴 진짜 문제를 가린다.
   *
   * <p>다만 사실이 사라지면 안 된다 &mdash; 그 계좌의 실현손익은 빠진 수수료/거래세만큼 부풀려져 있다. 그래서 계좌 상세 화면이 이 값을 읽어 그 자리에
   * 밝힌다(gate {@code accountDetail.jte}).
   *
   * <p>실측 2026-08-25: 옛 계좌 계좌는 수수료 기록이 한 건도 없고, 매도 12 건은 거래세 기록도 없다. 빠진 몫만큼 그 계좌 실현손익이 크게 잡혀 있다(하한
   * 추정으로 그 계좌 실현손익의 약 2.4%).
   */
  static final String FEE_RECORDS_UNAVAILABLE = "feeRecordsUnavailable";

  /**
   * 계좌 전체에 수수료가 없다고 볼 최소 거래 건수.
   *
   * <p>거래가 한두 건이면 공모주 청약만 있는 계좌일 수 있어 우연이다. 실측 2026-08-23 기준 이 원장에서 문제가 된 계좌는 26 건이고, 수수료가 붙는 계좌 중
   * 가장 작은 것도 25 건이다.
   */
  private static final int MIN_TRADES_FOR_FEELESS_ACCOUNT = 10;

  /**
   * 기본 예시 개수. 관리 화면의 경고 블록이 길어지지 않을 만큼만 보여 준다.
   *
   * <p>다만 이 값만으로는 <b>조치할 수 없는</b> 발견이 생긴다 &mdash; 실측 2026-08-23: 발견 45 건 중 25 건(55%)이 예시 밖이라 화면에서
   * 어느 행인지 볼 수 없었다(수수료·거래세가 없는 매도 12 건 중 9 건 등). 그래서 호출자가 더 달라고 할 수 있게 했다.
   */
  private static final int DEFAULT_MAX_EXAMPLES = 3;

  /** 예시 개수의 상한. 응답이 무한정 커지지 않게 한다. */
  static final int MAX_EXAMPLES_LIMIT = 100;

  private static final ZoneId MARKET_ZONE_ID = ZoneId.of("Asia/Seoul");

  /**
   * 배당소득 원천징수 세율(소득세 14% + 지방소득세 1.4%). 과세표준에 이 비율을 곱한 값이 세금이다.
   *
   * <p>이 사용자의 원장에서도 그대로 확인된다 &mdash; 실측 2026-08-23: 세금과 과세표준이 모두 있는 배당 중 36 건이 정확히 15.40%, 4 건이
   * 15.39%, 2 건이 15.34%(반올림 차)였다.
   *
   * <p>같은 값의 상수가 이 클래스에 두 개 있었다(WITHHOLDING_RATE / DIVIDEND_WITHHOLDING_RATE). 세율이 바뀌면 한쪽만 고쳐질 자리라
   * 하나로 합쳤다(2026-08-23).
   */
  private static final BigDecimal WITHHOLDING_RATE = new BigDecimal("0.154");

  /** 단가를 반올림해 생기는 차이. 산 금액의 0.1% 까지는 넘긴다. */
  private static final BigDecimal REALIZED_PROFIT_TOLERANCE = new BigDecimal("0.001");

  /**
   * 계좌 수수료율 중앙값을 믿을 만큼의 최소 거래 건수. 한두 건이면 중앙값이 곧 그 값이라 의미가 없다.
   *
   * <p>이 중앙값은 <b>전체 이력</b>에서 뽑는다. 지급 지연 문턱은 같은 방식이 문제가 됐지만(주기가 분기→월로 바뀐 종목에서 옛 간격이 기준으로 남았다, {@code
   * DataStatusController.widestRecentGapDays} 참고) 수수료율은 그렇지 않다는 것을 확인했다 &mdash; 실측 2026-08-23: 계좌 5
   * 개 모두 전체 중앙값과 최근 12 건 중앙값이 소수 6 자리에서 거의 같고(예: 0.004181% vs 0.004184%), 이상치 배수도 152.5x vs 152.4x
   * 로 판정이 바뀌지 않는다. 요율은 0.0034~0.0045% 사이에서만 오르내려 구조적 전환이 없다.
   */
  private static final int MIN_TRADES_FOR_FEE_RATE_MEDIAN = 5;

  /**
   * 계좌 중앙값 대비 몇 배부터 이상으로 볼지.
   *
   * <p>실측 2026-08-23: 정상 계좌 4 개의 최대치가 1.0~1.2 배였고 이상 건은 152.5 배였다. 그 사이가 아주 넓어서 배수 선택이 결과를 가르지 않는다.
   * 10 배로 둔다.
   */
  private static final BigDecimal FEE_RATE_OUTLIER_MULTIPLE = BigDecimal.TEN;

  private final TradeService tradeService;
  private final DividendService dividendService;
  private final StockItemRepository stockItemRepository;
  private final AccountRepository accountRepository;
  private final MonthlyDividendPayoutQuery monthlyDividendPayoutQuery;
  private final MonthlyDividendSnapshotRepository monthlyDividendSnapshotRepository;

  public LedgerIntegrityService(
      TradeService tradeService,
      DividendService dividendService,
      StockItemRepository stockItemRepository,
      AccountRepository accountRepository,
      MonthlyDividendPayoutQuery monthlyDividendPayoutQuery,
      MonthlyDividendSnapshotRepository monthlyDividendSnapshotRepository) {
    this.tradeService = tradeService;
    this.dividendService = dividendService;
    this.stockItemRepository = stockItemRepository;
    this.accountRepository = accountRepository;
    this.monthlyDividendPayoutQuery = monthlyDividendPayoutQuery;
    this.monthlyDividendSnapshotRepository = monthlyDividendSnapshotRepository;
  }

  static boolean positive(BigDecimal value) {
    return value != null && value.compareTo(BigDecimal.ZERO) > 0;
  }

  static boolean negative(BigDecimal value) {
    return value != null && value.compareTo(BigDecimal.ZERO) < 0;
  }

  /** 장이 서지 않는 요일인지. 원장 날짜는 전부 자정(UTC)이라 시장 존으로 환산해도 날짜가 그대로다. */
  private static boolean isWeekend(Instant instant) {
    DayOfWeek dayOfWeek = instant.atZone(MARKET_ZONE_ID).getDayOfWeek();
    return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
  }

  private static String weekdayLabel(Instant instant) {
    return instant
        .atZone(MARKET_ZONE_ID)
        .getDayOfWeek()
        .getDisplayName(TextStyle.SHORT, Locale.KOREAN);
  }

  /**
   * 행 단위 색인. 한 행이 여러 규칙에 걸리는 것을 모아 둔다.
   *
   * <p>실측 2026-08-23: 발견 48 건이 실제로는 30 행이고, 그중 <b>10 행이 사유를 2~4 개씩</b> 달고 있었다. 한 ETF 배당 8 행이 전부 여기
   * 속하며 한 행은 4 가지(과세표준 3 종 + 예상 과세비율)에 걸렸다. 규칙별로만 보여 주면 사용자가 같은 행을 규칙 그룹마다 다시 만나고, 그 8 행이 사실 한 가지
   * 원인(과세표준을 옛 수량 77 주로 잡은 것)이라는 것도 드러나지 않는다.
   */
  static final class RowIndex {

    private final Map<String, Set<String>> codesByRow = new LinkedHashMap<>();
    private final Map<String, String> accountByRow = new LinkedHashMap<>();

    void add(String rowKey, String code, String accountName) {
      codesByRow.computeIfAbsent(rowKey, key -> new LinkedHashSet<>()).add(code);
      if (accountName != null) {
        accountByRow.putIfAbsent(rowKey, accountName);
      }
    }

    int size() {
      return codesByRow.size();
    }

    /** 사유가 둘 이상인 행만, 사유가 많은 순 &rarr; 날짜 내림차순으로. */
    List<LedgerIntegrityResponse.RowFindingSummary> multiReasonRows() {
      List<LedgerIntegrityResponse.RowFindingSummary> rows = new ArrayList<>();
      for (var entry : codesByRow.entrySet()) {
        if (entry.getValue().size() < 2) {
          continue;
        }
        String[] parts = entry.getKey().split("\\|", 2);
        rows.add(
            new LedgerIntegrityResponse.RowFindingSummary(
                parts.length > 0 && !parts[0].isEmpty() ? parts[0] : null,
                parts.length > 1 ? parts[1] : null,
                accountByRow.get(entry.getKey()),
                List.copyOf(entry.getValue())));
      }
      rows.sort(
          Comparator.comparingInt(
                  (LedgerIntegrityResponse.RowFindingSummary row) -> row.codes().size())
              .reversed()
              .thenComparing(
                  LedgerIntegrityResponse.RowFindingSummary::date,
                  Comparator.nullsLast(Comparator.reverseOrder())));
      return rows;
    }
  }

  private static String day(Instant instant) {
    return instant == null ? null : instant.atZone(MARKET_ZONE_ID).toLocalDate().toString();
  }

  public LedgerIntegrityResponse check(UUID userId) {
    return check(userId, DEFAULT_MAX_EXAMPLES);
  }

  /**
   * @param maxExamples 규칙마다 담을 예시 개수. 1 미만이면 기본값, {@link #MAX_EXAMPLES_LIMIT} 를 넘으면 그 값으로 자른다.
   */
  public LedgerIntegrityResponse check(UUID userId, int maxExamples) {
    int exampleLimit =
        maxExamples < 1 ? DEFAULT_MAX_EXAMPLES : Math.min(maxExamples, MAX_EXAMPLES_LIMIT);
    return checkInternal(userId, exampleLimit);
  }

  private LedgerIntegrityResponse checkInternal(UUID userId, int maxExamples) {
    // 한 행이 여러 규칙에 걸린다. 화면이 "45건" 만 보면 할 일이 실제보다 커 보이므로
    // 서로 다른 행 수를 함께 낸다. 예시 상한과 무관하게 <b>모든</b> 적중을 센다.
    RowIndex distinctRows = new RowIndex();
    // 계좌별 집계: 계좌명 -> (발견 수, 서로 다른 행 키). 규칙 헬퍼가 채운다.
    Map<String, long[]> accountFindingCounts = new LinkedHashMap<>();
    Map<String, Set<String>> accountDistinctRows = new LinkedHashMap<>();
    Map<UUID, String> accountNames = new HashMap<>();
    // 아래 비과세 · 수수료 기록 없음 판정도 같은 목록을 쓴다 - 한 번만 읽는다(예전엔 같은 조회를 두 번 했다).
    List<Account> userAccounts = accountRepository.findByUserId(userId);
    for (var account : userAccounts) {
      accountNames.put(account.getId(), account.getName());
    }

    List<Trade> trades = tradeService.findByUserId(userId);
    DividendSearchRequest dividendRequest = new DividendSearchRequest();
    dividendRequest.setUserId(userId);
    List<Dividend> dividends = dividendService.findDividends(dividendRequest);

    Map<UUID, String> names = new HashMap<>();
    for (StockItem stockItem : stockItemRepository.findAll()) {
      names.put(stockItem.getId(), stockItem.getName());
    }

    List<LedgerIntegrityFinding> findings = new ArrayList<>();
    // 규칙 헬퍼가 함께 채우는 것들. 2026-10-22 까지 규칙 18 곳이 같은 일곱 인자를 같은 순서로 넘겼다.
    RuleContext ctx =
        new RuleContext(
            findings,
            names,
            maxExamples,
            distinctRows,
            accountNames,
            accountFindingCounts,
            accountDistinctRows);

    // 과세금액(과세표준)은 원장(구글 시트)의 값을 그대로 믿는다. 앱이 다시 계산하지 않는다.
    //
    // 부동산 리츠 ETF 는 계좌에 따라 분리과세 혜택이 있어, 과세금액이 "주당 과세표준 x 수량" 도 아니고
    // "세금 / 15.4%" 도 아니다. 혜택을 받고 남은 몫을 따로 계산해 시트에 적어 둔 값이다.
    //
    // 실측 2026-08-24: 위탁 계좌 x 한 ETF 8 건 모두 세금이 세전의 9.82% 였다
    // (15.4% 가 아니다). 시트 과세금액은 세전의 0.75% 수준으로, 혜택 뒤 남은 몫만 적혀 있다. 예전에는 이
    // 8 건에서 네 가지 지적(세금>과세표준 · 다른 수량으로 계산 · 참조와 다름 · 예상 과세비율 어긋남)이
    // 한꺼번에 나왔는데, 넷 다 "세금 = 과세금액 x 15.4%" 를 전제로 한 것이라 전부 오탐이었다.
    //
    // 그래서 그 네 규칙을 걷어냈다. 참조 시트 자체의 입력 오류를 보던 REFERENCE_TAXABLE_RATIO_OUTLIER 도 같은 날
    // 걷어냈다 - 전제가 달라서다(아래 "참조 과세비율의 월별 편차는 규칙으로 잡지 않는다").
    //
    // 그 규칙들이 쓰던 헬퍼 셋(storedTaxableVerdict · effectiveRateOnReference · taxableImpliedQuantity)은
    // 2026-09-09 에 지웠다(어디서도 부르지 않았다). 거기 적혀 있던 실측만 남긴다 - 2026-08-23 어긋난 9 건은
    // 7 건이 저장 과세표준 쪽(참조 x 수량과 다름), 2 건이 세금 쪽(과세표준은 참조와 같은데 실효세율 6.12% / 5.18%)이었고,
    // '참조를 믿었을 때의 실효세율이 15.40% 인가' 로 참조가 맞는지 부풀려졌는지 가를 수 있었다.

    dividendRule(
        ctx,
        dividends,
        "DIVIDEND_TAXABLE_EXCEEDS_GROSS",
        d ->
            positive(d.getGrossAmount())
                && nz(d.getTaxableAmount()).compareTo(d.getGrossAmount()) > 0,
        d -> "taxable=" + nz(d.getTaxableAmount()) + ", gross=" + nz(d.getGrossAmount()));
    dividendRule(
        ctx,
        dividends,
        "DIVIDEND_PER_SHARE_MISMATCH",
        d ->
            d.getQuantity() != null
                && d.getQuantity() > 0
                && positive(d.getAmountPerShare())
                && nz(d.getAmountPerShare())
                        .multiply(BigDecimal.valueOf(d.getQuantity()))
                        .subtract(nz(d.getGrossAmount()))
                        .abs()
                        .compareTo(BigDecimal.ONE)
                    > 0,
        d ->
            "perShare="
                + nz(d.getAmountPerShare())
                + " x "
                + d.getQuantity()
                + " != gross="
                + nz(d.getGrossAmount()));
    dividendRule(
        ctx,
        dividends,
        "DIVIDEND_NEGATIVE_AMOUNT",
        d ->
            negative(d.getGrossAmount())
                || negative(d.getTax())
                || negative(d.getFee())
                || negative(d.getTaxableAmount()),
        d ->
            "gross="
                + nz(d.getGrossAmount())
                + ", tax="
                + nz(d.getTax())
                + ", fee="
                + nz(d.getFee())
                + ", taxable="
                + nz(d.getTaxableAmount()));
    dividendRule(
        ctx,
        dividends,
        "DIVIDEND_QUANTITY_NOT_POSITIVE",
        d -> (d.getQuantity() == null || d.getQuantity() <= 0) && positive(d.getGrossAmount()),
        d -> "quantity=" + d.getQuantity() + ", gross=" + nz(d.getGrossAmount()));

    // 비과세 계좌인데 세금이 기록된 배당.
    //
    // 화면은 계좌 설정의 isTaxDeferred 가 켜져 있으면 "세후액 = 총액" 으로 표시한다(세금을 떼지 않는
    // 계좌라는 전제). 그런데 그 계좌의 배당에 세금이 기록돼 있으면 실제 받은 돈보다 크게 보인다.
    // 지금은 그런 건이 없지만(실측 2026-08-22: 비과세 3계좌의 기록 세금 합 0 원) 화면이 이 전제에
    // 기대고 있으므로, 전제가 깨지는 순간 알 수 있어야 한다.
    Set<UUID> taxDeferredAccountIds = new HashSet<>();
    Set<UUID> feeRecordsUnavailableAccountIds = new HashSet<>();
    for (var account : userAccounts) {
      var config = account.getJsonConfig();
      if (config == null) {
        continue;
      }
      if (Boolean.TRUE.equals(config.get("isTaxDeferred"))) {
        taxDeferredAccountIds.add(account.getId());
      }
      if (Boolean.TRUE.equals(config.get(FEE_RECORDS_UNAVAILABLE))) {
        feeRecordsUnavailableAccountIds.add(account.getId());
      }
    }
    dividendRule(
        ctx,
        dividends,
        "DIVIDEND_TAX_IN_TAX_DEFERRED_ACCOUNT",
        d ->
            d.getAccountId() != null
                && taxDeferredAccountIds.contains(d.getAccountId())
                && positive(d.getTax()),
        d -> "tax=" + nz(d.getTax()) + ", gross=" + nz(d.getGrossAmount()));

    // 참조 과세비율의 월별 편차는 규칙으로 잡지 않는다.
    //
    // 예전에는 "그 종목 중앙값에서 크게 벗어난 달" 을 입력 오류로 봤다. 그런데 커버드콜·리츠 ETF 의 주당
    // 과세표준은 그 달 분배금의 재원(배당소득 vs 매매차익)에 따라 달마다 크게 달라진다. 크거나 작은 것이
    // 자연스러운 값이라, 중앙값에서 벗어난다는 것만으로는 아무것도 말해 주지 않는다.
    //
    // 실측 2026-08-24(참조 지급 이력 전체): 7 종목 중 6 종목이 최대-최소 편차 43~100%p 였다.
    //
    //   한 ETF  최근 12개월 21 / 0 / 12 / 28 / 100 / 72 / 0 / 39 / 9 / 7 / 0 / 20 %
    //   한 ETF        0 ~ 100%   ·  한 ETF  0 ~ 44%
    //
    // 즉 "중앙값에서 벗어나면 오류" 라는 전제가 이 자료에는 성립하지 않는다. 참조 시트 자체의 문제는 그 달
    // 참조가 통째로 빠진 경우(MONTHLY_DIVIDEND_REFERENCE_MISSING_MONTH)로만 본다.

    // 배당을 받았는데 그 달의 참조 지급 이력이 없다 - (종목, 달)로 묶는 규칙이라 따로 둔다.
    checkReferenceMissingMonths(ctx, dividends);

    // 개별 주식 배당인데 원천징수가 없다 - 개별 주식 · 원천징수 하한을 원장에서 끌어내는 규칙이라 따로 둔다.
    checkStockDividendWithholding(ctx, trades, dividends, taxDeferredAccountIds);

    // 배당을 매매 원장과 맞춰 보는 규칙 셋(checkDividendsAgainstTrades) - DIVIDEND_WITHOUT_TRADE ·
    // DIVIDEND_WITHOUT_HOLDING_ON_BASIS_DATE · DIVIDEND_QUANTITY_ABOVE_EVER_HELD
    checkDividendsAgainstTrades(ctx, trades, dividends);

    // 수수료 · 거래세가 빠진 기록을 보는 규칙 둘(checkMissingFeesAndTaxes) - SELL_WITHOUT_FEE_AND_TAX ·
    // ACCOUNT_WITHOUT_ANY_FEE
    checkMissingFeesAndTaxes(ctx, trades, feeRecordsUnavailableAccountIds);

    // (지운 규칙) DIVIDEND_TAXABLE_COMPUTED_WITH_OTHER_QUANTITY 가 여기 있었다 - 과세표준 / 주당 과세표준 이 수량과 다른
    // 배당을 잡았다(실측 2026-08-23: 한 ETF 8 건이 모두 77, 실제 수량 N). 리츠 ETF 는 분리과세
    // 혜택 뒤 남은 몫을 과세금액으로 적으므로 오탐이었다 - 위 "원장(구글 시트)의 값을 그대로 믿는다" 절의 네 규칙 중 하나.

    // 그 계좌의 평소 수수료율에서 크게 벗어난 거래(checkFeeRateOutliers) - TRADE_FEE_RATE_FAR_ABOVE_ACCOUNT_MEDIAN
    checkFeeRateOutliers(ctx, trades);

    // 한국 증시는 토·일에 열리지 않는다. 그런 날짜가 들어 있으면 입력 오류이고, 그 거래가 실제로
    // 언제였는지에 따라 기간별 손익 귀속이 달라진다.
    //
    // 실측 2026-08-23: 250 건 중 2 건 - 옛 계좌 한 종목 매수 2019-03-23(토) 460 주 @N 과
    // 매도 2019-04-21(일) 460 주 @N. 두 거래 모두 수수료·거래세가 0 이라
    // 이미 ACCOUNT_WITHOUT_ANY_FEE 로도 걸리는 계좌지만, 날짜 오류는 별개 사안이라 따로 낸다.
    //
    // 공휴일은 판정하지 않는다 - 원장만으로는 휴장일 달력을 알 수 없어서, 주말처럼 확실한 것만 낸다.
    tradeRule(
        ctx,
        trades,
        "TRADE_ON_WEEKEND",
        t -> t.getTradeDate() != null && isWeekend(t.getTradeDate()),
        t ->
            "거래일="
                + day(t.getTradeDate())
                + "("
                + weekdayLabel(t.getTradeDate())
                + "), "
                + t.getQuantity()
                + "주 @"
                + nz(t.getPrice()));
    tradeRule(
        ctx,
        trades,
        "TRADE_NEGATIVE_FEE_OR_TAX",
        t -> negative(t.getFee()) || negative(t.getTax()),
        t -> "fee=" + nz(t.getFee()) + ", tax=" + nz(t.getTax()));
    tradeRule(
        ctx,
        trades,
        "TRADE_BUY_WITH_TAX",
        t -> t.getType() == TradeType.BUY && positive(t.getTax()),
        t -> "tax=" + nz(t.getTax()));
    tradeRule(
        ctx,
        trades,
        "TRADE_SELL_WITHOUT_REALIZED_PROFIT",
        t -> t.getType() == TradeType.SELL && t.getRealizedProfit() == null,
        t -> "quantity=" + t.getQuantity());
    // 매수 행에 0 이 들어 있는 것은 정상 표현이다 - 조회 응답은 매수의 실현손익을 null 로 비워 보내지만
    // 저장값은 0 이다. 처음에 "null 이 아니면 이상" 으로 잡았다가 매수 196 건이 통째로 걸렸다.
    // 실제로 이상한 것은 매수인데 0 이 아닌 손익이 붙은 경우다.
    tradeRule(
        ctx,
        trades,
        "TRADE_BUY_WITH_REALIZED_PROFIT",
        t ->
            t.getType() == TradeType.BUY
                && t.getRealizedProfit() != null
                && t.getRealizedProfit().signum() != 0,
        t -> "realizedProfit=" + t.getRealizedProfit());
    tradeRule(
        ctx,
        trades,
        "TRADE_QUANTITY_NOT_POSITIVE",
        t -> t.getQuantity() <= 0,
        t -> "quantity=" + t.getQuantity());
    tradeRule(
        ctx,
        trades,
        "TRADE_NEGATIVE_PRICE",
        t -> negative(t.getPrice()),
        t -> "price=" + nz(t.getPrice()));
    checkRealizedProfitAgainstTrades(ctx, trades);

    List<LedgerIntegrityResponse.AccountFindingSummary> accountSummary =
        accountFindingCounts.entrySet().stream()
            .map(entry ->
                new LedgerIntegrityResponse.AccountFindingSummary(
                    entry.getKey(),
                    entry.getValue()[0],
                    accountDistinctRows.getOrDefault(entry.getKey(), Set.of()).size()))
            .sorted(
                Comparator.comparingLong(
                        LedgerIntegrityResponse.AccountFindingSummary::findingCount)
                    .reversed()
                    .thenComparing(LedgerIntegrityResponse.AccountFindingSummary::accountName))
            .toList();
    return new LedgerIntegrityResponse(
        dividends.size(),
        trades.size(),
        distinctRows.size(),
        accountSummary,
        distinctRows.multiReasonRows(),
        findings);
  }

  /** 거래대금(단가 x 수량). 둘 중 하나라도 없으면 {@code null}. */
  private static BigDecimal tradeAmount(Trade trade) {
    if (trade == null || trade.getPrice() == null) {
      return null;
    }
    return trade.getPrice().multiply(BigDecimal.valueOf(trade.getQuantity()));
  }

  /**
   * 세금이 기록된 매도에서 연도별 거래세율(중앙값)을 뽑는다.
   *
   * <p>평균이 아니라 중앙값을 쓰는 이유는 한 건의 이상값이 기준을 끌고 가지 않게 하기 위해서다.
   */
  private static Map<Integer, BigDecimal> observedSellTaxRateByYear(List<Trade> trades) {
    Map<Integer, List<BigDecimal>> rates = new HashMap<>();
    for (Trade trade : trades) {
      if (trade.getType() != TradeType.SELL || !positive(trade.getTax())) {
        continue;
      }
      BigDecimal amount = tradeAmount(trade);
      if (amount == null || amount.signum() <= 0 || trade.getTradeDate() == null) {
        continue;
      }
      rates
          .computeIfAbsent(
              trade.getTradeDate().atZone(MARKET_ZONE_ID).getYear(), key -> new ArrayList<>())
          .add(
              trade
                  .getTax()
                  .multiply(BigDecimal.valueOf(100))
                  .divide(amount, 6, RoundingMode.HALF_UP));
    }
    Map<Integer, BigDecimal> median = new HashMap<>();
    for (var entry : rates.entrySet()) {
      List<BigDecimal> sorted = new ArrayList<>(entry.getValue());
      sorted.sort(Comparator.naturalOrder());
      median.put(entry.getKey(), sorted.get(sorted.size() / 2));
    }
    return median;
  }

  /**
   * 그 해에 실제로 관측된 요율로 빠진 거래세를 되짚어 준다.
   *
   * <p>같은 해 표본이 없으면 아무 말도 하지 않는다 &mdash; 세법 연혁을 끌어와 추정하면 원장으로 확인할 수 없는 숫자를 단언하게 된다. 실측 2026-08-23:
   * 옛 계좌 12 건 중 같은 해 표본이 있는 것은 2020 년 2 건뿐이었다.
   */
  private static String missingTaxHint(Trade trade, Map<Integer, BigDecimal> ratesByYear) {
    if (trade.getTradeDate() == null) {
      return "";
    }
    BigDecimal amount = tradeAmount(trade);
    if (amount == null) {
      return "";
    }
    int year = trade.getTradeDate().atZone(MARKET_ZONE_ID).getYear();
    BigDecimal rate = ratesByYear.get(year);
    if (rate != null) {
      return " (같은 해 관측 거래세율 "
          + rate.setScale(4, RoundingMode.HALF_UP)
          + "% 기준이면 "
          + amount.multiply(rate).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
          + "원이 빠졌다)";
    }
    // 같은 해 표본이 없으면 '가장 이른 관측 연도'의 세율로 하한을 낸다.
    //
    // 실측 거래세율은 해마다 낮아져 왔다(2020 0.25% -> 2021~22 0.23% -> 2023 0.20% -> 2025 0.15%).
    // 그래서 관측이 시작되는 해보다 오래된 매도에 그 해의 세율을 적용하면 실제보다 <b>낮게</b> 잡힌다 -
    // 단언이 아니라 하한이므로 원장 밖 지식을 끌어오지 않고도 "적어도 이만큼" 을 말할 수 있다.
    Integer earliestYear =
        ratesByYear.keySet().stream().min(Comparator.naturalOrder()).orElse(null);
    if (earliestYear == null || year > earliestYear) {
      return " (같은 해에 거래세가 기록된 매도가 없어 얼마가 빠졌는지 원장만으로는 알 수 없다)";
    }
    BigDecimal floorRate = ratesByYear.get(earliestYear);
    return " (같은 해 표본이 없다. 관측이 시작되는 "
        + earliestYear
        + "년 세율 "
        + floorRate.setScale(4, RoundingMode.HALF_UP)
        + "% 를 적용하면 최소 "
        + amount.multiply(floorRate).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
        + "원 — 세율은 해마다 낮아져 왔으므로 실제는 이보다 크다)";
  }

  /**
   * 기준일이 <b>따로</b> 적혀 있는가.
   *
   * <p>기준일 칸이 없어 지급일이 복사된 자료에서는 기준일을 안다고 할 수 없다. 실측 2026-08-24: 배당 193 건 전부 {@code recordDate ==
   * payDate} 라, 이 조건이 없으면 결산배당(기준일 전년 12-31)이 모두 "기준일에 보유 없음" 으로 걸린다.
   */
  private static boolean hasOwnRecordDate(Dividend dividend) {
    return dividend.getRecordDate() != null
        && dividend.getPayDate() != null
        && !day(dividend.getRecordDate()).equals(day(dividend.getPayDate()));
  }

  /** 배당의 기준일. 기준일이 없으면 지급일을 쓴다(화면·수익률 계산과 같은 규칙). */
  private static Instant basisDate(Dividend dividend) {
    return dividend.getRecordDate() != null ? dividend.getRecordDate() : dividend.getPayDate();
  }

  /**
   * 기준일 <b>이전</b>에 그 배당 수량을 마지막으로 보유하고 있던 날을 원장에서 되짚는다.
   *
   * <p>기준일에 보유가 0 이면 대개 <b>지급일이 기준일 자리에 들어간</b> 것이다. 실측 2026-08-23 의 3 건이 모두 그랬다 &mdash; 한 종목
   * 2021-04-08(300주, 마지막 보유 2021-01-17), 한 종목 2020-04-17(43주, 2020-01-27), 한 종목 2022-04-22(12주,
   * 2022-04-21). 셋 다 그 직전 12-31 에는 해당 수량을 들고 있었다.
   *
   * <p>진짜 배당기준일이 언제인지는 원장이 알 수 없으므로 단언하지 않는다. 대신 "언제까지 들고 있었는지"를 알려 주면 사람이 바로 맞출 수 있다.
   *
   * <p>기준일 이후의 재매수는 보지 않는다. 나중에 다시 사서 지금도 들고 있다고 해서, 그 배당이 어느 시점의 것인지 되짚는 데 도움이 되지는 않는다.
   */
  private static String lastHeldHint(List<Trade> stockItemTrades, Integer quantity, Instant basis) {
    if (stockItemTrades == null || quantity == null || quantity <= 0 || basis == null) {
      return "";
    }
    List<Trade> ordered =
        stockItemTrades.stream()
            .filter(t -> t.getTradeDate() != null && !t.getTradeDate().isAfter(basis))
            .sorted(Comparator.comparing(Trade::getTradeDate))
            .toList();
    Instant lastHeld = null;
    int running = 0;
    for (Trade trade : ordered) {
      int before = running;
      running += trade.getType() == TradeType.SELL ? -trade.getQuantity() : trade.getQuantity();
      if (before >= quantity && running < quantity) {
        // 이 거래로 수량이 깨졌다. 그 전날까지는 들고 있었다.
        lastHeld = trade.getTradeDate().minus(Duration.ofDays(1));
      }
    }
    if (lastHeld == null) {
      return "";
    }
    return ", 이 수량을 마지막으로 보유한 날=" + day(lastHeld);
  }

  /** 연도별로 실제 관측된 <b>가장 낮은</b> 수수료율(%). 하한 추정에 쓰므로 중앙값이 아니라 최저값이다. */
  private static Map<Integer, BigDecimal> observedFeeRateFloorByYear(List<Trade> trades) {
    Map<Integer, BigDecimal> floors = new HashMap<>();
    for (Trade trade : trades) {
      BigDecimal amount = tradeAmount(trade);
      if (trade.getTradeDate() == null
          || amount == null
          || amount.signum() <= 0
          || !positive(trade.getFee())) {
        continue;
      }
      floors.merge(
          trade.getTradeDate().atZone(MARKET_ZONE_ID).getYear(), feeRate(trade), BigDecimal::min);
    }
    return floors;
  }

  private static String feelessSellTaxHint(
      List<Trade> accountTrades, Map<Integer, BigDecimal> observedTaxRateByYear) {
    BigDecimal amount = BigDecimal.ZERO;
    int sellCount = 0;
    for (Trade trade : accountTrades) {
      if (trade.getType() != TradeType.SELL || positive(trade.getTax())) {
        continue;
      }
      BigDecimal tradeAmount = tradeAmount(trade);
      if (tradeAmount == null) {
        continue;
      }
      sellCount++;
      amount = amount.add(tradeAmount);
    }
    if (sellCount == 0 || amount.signum() <= 0) {
      return "";
    }
    BigDecimal floorRate = null;
    for (BigDecimal rate : observedTaxRateByYear.values()) {
      if (floorRate == null || rate.compareTo(floorRate) < 0) {
        floorRate = rate;
      }
    }
    if (floorRate == null) {
      return ". 거래세 없는 매도 "
          + sellCount
          + "건(매도금액 "
          + amount.setScale(0, RoundingMode.HALF_UP)
          + ")";
    }
    return ". 거래세 없는 매도 "
        + sellCount
        + "건(매도금액 "
        + amount.setScale(0, RoundingMode.HALF_UP)
        + ") — 관측 최저 세율 "
        + floorRate.setScale(4, RoundingMode.HALF_UP)
        + "% 를 적용하면 최소 "
        + amount.multiply(floorRate).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
        + "원";
  }

  private static String missingFeeHint(
      List<Trade> accountTrades, Map<Integer, BigDecimal> floorsByYear) {
    if (accountTrades.isEmpty() || floorsByYear.isEmpty()) {
      return "";
    }
    int earliestYear = floorsByYear.keySet().stream().min(Comparator.naturalOrder()).orElseThrow();
    BigDecimal total = BigDecimal.ZERO;
    int estimated = 0;
    for (Trade trade : accountTrades) {
      BigDecimal amount = tradeAmount(trade);
      if (trade.getTradeDate() == null || amount == null || amount.signum() <= 0) {
        continue;
      }
      int year = trade.getTradeDate().atZone(MARKET_ZONE_ID).getYear();
      BigDecimal rate = floorsByYear.get(year);
      if (rate == null && year < earliestYear) {
        rate = floorsByYear.get(earliestYear);
      }
      if (rate == null) {
        continue;
      }
      estimated++;
      total =
          total.add(amount.multiply(rate).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
    }
    if (estimated == 0) {
      return "";
    }
    return " (거래마다 그 해 관측 최저 수수료율을 적용하면 최소 "
        + total.setScale(0, RoundingMode.HALF_UP)
        + "원 — 수수료율은 해마다 낮아져 왔으므로 실제는 이보다 크다)";
  }

  /** 그 거래의 수수료율(%). 거래대금이 없으면 0. */
  private static BigDecimal feeRate(Trade trade) {
    BigDecimal amount = tradeAmount(trade);
    if (amount == null || amount.signum() <= 0) {
      return BigDecimal.ZERO;
    }
    return nz(trade.getFee())
        .multiply(BigDecimal.valueOf(100))
        .divide(amount, 6, RoundingMode.HALF_UP);
  }

  /** 그 계좌 중앙값의 몇 배인지. 판단할 수 없으면 null. */
  private static BigDecimal feeRateMultiple(Trade trade, Map<UUID, BigDecimal> medianFeeRate) {
    if (trade.getAccountId() == null || !positive(trade.getFee())) {
      return null;
    }
    BigDecimal median = medianFeeRate.get(trade.getAccountId());
    if (median == null || median.signum() <= 0) {
      return null;
    }
    return feeRate(trade).divide(median, 2, RoundingMode.HALF_UP);
  }

  /**
   * 그 시점까지 <b>한 번이라도</b> 보유했던 최대 수량.
   *
   * <p>{@link #holdingQuantityAt} 는 "그 날의 보유" 라 배당에는 그대로 쓸 수 없다 &mdash; 기준일이 비어 있으면 지급일로 대신하는데,
   * 기말배당은 기준일과 지급일이 서너 달 떨어져 그 사이에 팔면 지급일 보유가 0 이 된다(실측: 한 종목 2020-12 기준 배당의 지급일은 2021-04-08 인데
   * 2021-01-18 에 전량 매도). 그래서 "그때까지의 최대"로 보면 시차에 휘둘리지 않는다.
   *
   * <p>이 값보다 많은 수량에 배당이 붙었다면 시차로는 설명되지 않는다 &mdash; 배당 수량이 잘못됐거나 매수 기록이 빠진 것이다.
   */
  private static int maxHoldingQuantityUntil(List<Trade> stockItemTrades, Instant at) {
    if (stockItemTrades == null || at == null) {
      return 0;
    }
    List<Trade> ordered = new ArrayList<>();
    for (Trade trade : stockItemTrades) {
      if (trade.getTradeDate() != null && !trade.getTradeDate().isAfter(at)) {
        ordered.add(trade);
      }
    }
    ordered.sort(
        Comparator.comparing(Trade::getTradeDate)
            .thenComparing(trade -> trade.getType() == TradeType.SELL ? 1 : 0));
    int quantity = 0;
    int peak = 0;
    for (Trade trade : ordered) {
      quantity += trade.getType() == TradeType.SELL ? -trade.getQuantity() : trade.getQuantity();
      peak = Math.max(peak, quantity);
    }
    return peak;
  }

  /**
   * 그 시점까지의 매매를 더한 보유 수량. 같은 날 거래는 포함한다(기준일 당일 매수도 그 날 보유로 본다).
   *
   * <p>이 계산은 화면의 보유 스냅샷과 같은 규칙이다 - 분할·병합 환산은 수량을 바꾸지 않는다(실측 확인).
   */
  private static int holdingQuantityAt(List<Trade> stockItemTrades, Instant at) {
    if (stockItemTrades == null || at == null) {
      return 0;
    }
    int quantity = 0;
    for (Trade trade : stockItemTrades) {
      if (trade.getTradeDate() == null || trade.getTradeDate().isAfter(at)) {
        continue;
      }
      quantity += trade.getType() == TradeType.SELL ? -trade.getQuantity() : trade.getQuantity();
    }
    return quantity;
  }

  /** 계좌별 발견 수와 서로 다른 행을 모은다. 계좌를 모르는 발견은 세지 않는다. */
  private static void recordAccount(
      UUID accountId,
      Map<UUID, String> accountNames,
      String rowKey,
      Map<String, long[]> accountFindingCounts,
      Map<String, Set<String>> accountDistinctRows) {
    if (accountId == null) {
      return;
    }
    String accountName = accountNames.getOrDefault(accountId, "?");
    accountFindingCounts.computeIfAbsent(accountName, key -> new long[1])[0]++;
    accountDistinctRows.computeIfAbsent(accountName, key -> new LinkedHashSet<>()).add(rowKey);
  }

  /**
   * 발견에 계좌명을 붙인다.
   *
   * <p>계좌를 적어야 "한 계좌에 몰린 문제" 인지 "여기저기 흩어진 문제" 인지 보인다. 실측 2026-08-23: 규칙마다 발견이 <b>한 계좌에 100% 집중</b>돼
   * 있었다 &mdash; 과세표준 관련 배당 8 건은 전부 위탁 계좌, 매매 없는 배당 2 건은 위탁 계좌, 수수료·거래세가 없는 매도 12 건은 전부 옛 계좌이다. 즉 각
   * 결함이 한 계좌의 입력 경로에 묶여 있다.
   *
   * <p>계좌명이 없으면 같은 계좌의 다른 발견(예: {@code ACCOUNT_WITHOUT_ANY_FEE})과 이어지지 않는다.
   */
  private static String accountSuffix(UUID accountId, Map<UUID, String> accountNames) {
    if (accountId == null) {
      return "";
    }
    return " [" + accountNames.getOrDefault(accountId, "?") + "]";
  }

  private void dividendRule(
      RuleContext ctx,
      List<Dividend> dividends,
      String code,
      Predicate<Dividend> broken,
      Function<Dividend, String> detail) {
    addFinding(
        ctx,
        code,
        dividends.stream().filter(broken).toList(),
        d -> d.getPayDate() != null ? d.getPayDate() : d.getRecordDate(),
        Dividend::getStockItemId,
        Dividend::getAccountId,
        detail);
  }

  private void tradeRule(
      RuleContext ctx,
      List<Trade> trades,
      String code,
      Predicate<Trade> broken,
      Function<Trade, String> detail) {
    // 예시는 최신순으로 고른다.
    //
    // 배당 규칙은 목록이 지급일 내림차순으로 와서 이미 최신순인데 매매만 오래된 순이었다. 그래서 같은 화면에서
    // 규칙마다 예시 기준이 달랐고, 무엇보다 오래된 건이 자리를 다 차지했다 - 실측 2026-08-23: 수수료·거래세가
    // 없는 매도 12 건의 예시 3 개가 모두 2010 년 건이라 "원장만으로는 알 수 없다"만 세 번 나왔고, 금액을
    // 되짚어 줄 수 있는 2020 년 2 건은 가려졌다.
    List<Trade> hits =
        trades.stream()
            .filter(broken)
            .sorted(
                Comparator.comparing(
                        Trade::getTradeDate, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(
                        Trade::getId, Comparator.nullsLast(Comparator.comparing(UUID::toString))))
            .toList();
    addFinding(
        ctx, code, hits, Trade::getTradeDate, Trade::getStockItemId, Trade::getAccountId, detail);
  }

  /**
   * 개별 주식 배당인데 원천징수가 없다(STOCK_DIVIDEND_WITHOUT_WITHHOLDING) - 개별 주식인지는 매도 거래세로, 원천징수 하한은 원장에서 실제로 뗀
   * 가장 작은 세액으로 가른다. 판정 근거와 실측은 아래 주석. 2026-10-22 까지 checkInternal 안에 그대로 적혀 있었다.
   */
  private void checkStockDividendWithholding(
      RuleContext ctx,
      List<Trade> trades,
      List<Dividend> dividends,
      Set<UUID> taxDeferredAccountIds) {
    // 국내 상장 주식의 현금배당은 예외 없이 15.4% 를 원천징수한다. 반면 국내주식형 ETF 의 분배금은
    // 재원이 매매차익이면 비과세라 세금 0 이 정상이다. 그래서 "세금 0" 만으로는 판정할 수 없고,
    // 개별 주식인지 ETF 인지를 가려야 한다.
    //
    // 그 구분을 원장에서 끌어낸다 - 증권거래세는 개별 주식 매도에만 붙고 ETF 매도에는 붙지 않는다.
    // 실측 2026-08-23 로 검증: 매도 거래세가 붙은 종목 6 개(한 종목·한 종목·한 종목·한 종목·
    // 한 종목·한 종목)는 전부 개별 주식이고, 매도가 있는데 거래세가 0 인 종목 4 개
    // (한 ETF·한 ETF·한 ETF·
    // 한 ETF)는 전부 ETF 다. 오분류 0.
    //
    // 그렇게 가른 개별 주식의 배당 36 건 중 35 건이 15.34~15.40% 로 원천징수돼 있었고, 남은 한 건이
    // 이 규칙이 잡는 것이다 - 한 종목 2022-04-22 세전 N 원에 세금 0(15.4% 면 N 원).
    //
    // 한 번도 판 적이 없는 종목은 이 방법으로 가릴 수 없어 대상에서 빠진다(한 종목이 그렇고,
    // 그 건은 DIVIDEND_WITHOUT_TRADE 가 이미 잡는다).
    Set<UUID> individualStockItemIds = new HashSet<>();
    for (Trade trade : trades) {
      if (trade.getType() == TradeType.SELL
          && trade.getStockItemId() != null
          && positive(trade.getTax())) {
        individualStockItemIds.add(trade.getStockItemId());
      }
    }
    // 원장에서 실제로 징수된 가장 작은 세액. 이보다 작은 예상 세액은 "안 뗀 것" 이 정상이다.
    //
    // 세액이 아주 작으면 원천징수를 하지 않는다. 그 경계를 바깥 지식으로 박지 않고 원장에서 스스로 잡는다
    // (수수료·거래세 규칙과 같은 방식).
    //
    // 실측 2026-08-24: 개별주식 배당 36 건 중 세금이 0 인 것은 한 종목 2022-04-22 한 건뿐인데, 그 건이
    // 곧 <b>예상 세액이 가장 작은 한 건</b>(N 원)이었다. 나머지 35 건은 예상 세액이 N 원 이상이고
    // 전부 15.34~15.40% 로 징수됐다. 과세 계좌 전체로 넓혀도 예상 세액 1,000 원 미만인 9 건이 예외 없이
    // 세금 0 이다. 즉 이 건은 누락이 아니라 소액이라 떼지 않은 것이다.
    BigDecimal smallestWithheldTax = null;
    for (Dividend dividend : dividends) {
      if (positive(dividend.getTax())
          && (smallestWithheldTax == null
              || dividend.getTax().compareTo(smallestWithheldTax) < 0)) {
        smallestWithheldTax = dividend.getTax();
      }
    }
    BigDecimal withholdingFloor = smallestWithheldTax;
    dividendRule(
        ctx,
        dividends,
        "STOCK_DIVIDEND_WITHOUT_WITHHOLDING",
        d ->
            d.getAccountId() != null
                && !taxDeferredAccountIds.contains(d.getAccountId())
                && d.getStockItemId() != null
                && individualStockItemIds.contains(d.getStockItemId())
                && positive(d.getGrossAmount())
                && !positive(d.getTax())
                // 예상 세액이 원장에서 관측된 최소 징수액보다 작으면 소액이라 떼지 않은 것이다.
                && (withholdingFloor == null
                    || nz(d.getGrossAmount()).multiply(WITHHOLDING_RATE).compareTo(withholdingFloor)
                        >= 0),
        // 다른 예시처럼 key=value 로 - 이 한 줄만 한국어("15.4% 기준 예상 세금=")라 영어 화면 관리 탭에 그대로 보였다(2026-10-03).
        d ->
            "gross="
                + nz(d.getGrossAmount())
                + ", tax=0, expectedTax@"
                + WITHHOLDING_RATE.multiply(BigDecimal.valueOf(100)).stripTrailingZeros()
                + "%="
                + nz(d.getGrossAmount())
                    .multiply(WITHHOLDING_RATE)
                    .setScale(0, RoundingMode.HALF_UP));
  }

  /**
   * 배당을 받았는데 그 달의 참조 지급 이력이 없다(MONTHLY_DIVIDEND_REFERENCE_MISSING_MONTH) - (종목, 달)로 묶어 세고 걸린 계좌는
   * 상세에 적는다. 판정 근거와 실측은 아래 주석. 2026-10-22 까지 checkInternal 안에 그대로 적혀 있었다(규칙 헬퍼로 못 쓰는 묶음 규칙이라 따로
   * 둔다).
   */
  private void checkReferenceMissingMonths(RuleContext ctx, List<Dividend> dividends) {
    List<LedgerIntegrityFinding> findings = ctx.findings();
    Map<UUID, String> names = ctx.names();
    int maxExamples = ctx.maxExamples();
    RowIndex distinctRows = ctx.distinctRows();
    Map<UUID, String> accountNames = ctx.accountNames();
    // 월배당 참조(지급 이력)는 사람이 발행사 사이트에서 가져와야 하는 자료다. 그게 밀리면 예상 월배당의
    // 기준(최신 1개월)·12 개월 평균의 창·"다가올 배당"의 예상 지급일이 함께 어긋난다.
    //
    // 데이터 상태 화면에 이미 "밀림" 표시가 있지만 그건 <b>주기 추정</b>이다(경과일 > 그 종목의 과거 최대
    // 간격). 이 규칙은 <b>증거</b>로 판정한다 - 사용자 원장에 그 달 배당이 실제로 들어와 있으면 그 달의 참조
    // 행은 반드시 있어야 한다. 펀드가 한 달 거른 경우를 밀림으로 오판하지 않고, 주기 안이라 조용히 넘어가는
    // 누락도 잡는다.
    //
    // 실측 2026-08-23: 4 건이며 주기 추정이 짚은 4 종목과 정확히 같다 - 네 ETF 의
    // 2026-08 이다(넷 다 참조 마지막이 2026-07-20). 참조가 있는 8 종목 중 나머지 4 종목은 빠진 달이 없다.
    Set<String> referencedMonths = new HashSet<>();
    Set<UUID> referencedStockItemIds = new HashSet<>();
    for (var payout : monthlyDividendPayoutQuery.findAllByOrderByPayDateDescRecordDateDesc()) {
      if (payout.getStockItemId() == null || payout.getPayDate() == null) {
        continue;
      }
      referencedStockItemIds.add(payout.getStockItemId());
      referencedMonths.add(payout.getStockItemId() + "@" + YearMonth.from(payout.getPayDate()));
    }
    // 이 규칙의 주어는 "이 종목의 이 달 참조가 없다" 이지 개별 배당 행이 아니다. 원장 행으로 세면 같은
    // (종목, 달)이 계좌 수만큼 부풀어 할 일이 실제보다 많아 보인다 - 실측 2026-08-23: 원장 행으로는
    // 9 건인데 자동 가져오기는 4 번이면 끝난다(종목마다 걸린 계좌 수가 4 · 3 · 1 · 1).
    // 그래서 (종목, 달)로 묶어 세고, 어느 계좌들이 걸려 있는지는 상세에 적는다.
    Map<String, TreeSet<String>> missingReferenceAccounts = new LinkedHashMap<>();
    Map<String, Dividend> missingReferenceSample = new LinkedHashMap<>();
    for (Dividend dividend : dividends) {
      if (dividend.getStockItemId() == null || dividend.getPayDate() == null) {
        continue;
      }
      if (!referencedStockItemIds.contains(dividend.getStockItemId())) {
        continue;
      }
      YearMonth month = YearMonth.from(dividend.getPayDate().atZone(MARKET_ZONE_ID).toLocalDate());
      if (referencedMonths.contains(dividend.getStockItemId() + "@" + month)) {
        continue;
      }
      String key = dividend.getStockItemId() + "@" + month;
      missingReferenceSample.putIfAbsent(key, dividend);
      String accountName = accountNames.get(dividend.getAccountId());
      if (accountName != null) {
        missingReferenceAccounts.computeIfAbsent(key, ignored -> new TreeSet<>()).add(accountName);
      } else {
        missingReferenceAccounts.computeIfAbsent(key, ignored -> new TreeSet<>());
      }
    }
    if (!missingReferenceSample.isEmpty()) {
      List<LedgerIntegrityFinding.Example> missingReferenceExamples = new ArrayList<>();
      for (var entry : missingReferenceSample.entrySet()) {
        Dividend sample = entry.getValue();
        String rowKey = day(sample.getPayDate()) + "|" + names.get(sample.getStockItemId());
        distinctRows.add(rowKey, "MONTHLY_DIVIDEND_REFERENCE_MISSING_MONTH", null);
        if (missingReferenceExamples.size() >= maxExamples) {
          continue;
        }
        TreeSet<String> accounts = missingReferenceAccounts.get(entry.getKey());
        missingReferenceExamples.add(
            new LedgerIntegrityFinding.Example(
                day(sample.getPayDate()),
                names.get(sample.getStockItemId()),
                "원장에는 "
                    + YearMonth.from(sample.getPayDate().atZone(MARKET_ZONE_ID).toLocalDate())
                    + " 배당이 있는데 참조 지급 이력에 그 달이 없다 (자동 가져오기 필요"
                    // 계좌를 모르는 행만 있으면 "계좌 0곳: " 같은 빈 꼬리가 남는다.
                    + (accounts.isEmpty()
                        ? ""
                        : ", 계좌 " + accounts.size() + "곳: " + String.join(", ", accounts))
                    + ")"));
      }
      findings.add(
          new LedgerIntegrityFinding(
              "MONTHLY_DIVIDEND_REFERENCE_MISSING_MONTH",
              missingReferenceSample.size(),
              missingReferenceExamples));
    }
  }

  /**
   * 배당을 매매 원장과 맞춰 보는 규칙 셋 - 매매 기록이 없는 종목의 배당(DIVIDEND_WITHOUT_TRADE) · 기준일에 보유가 없는 배당 · 그때까지 보유한 최대
   * 수량을 넘는 배당. 셋이 매매가 있는 종목 집합을, 뒤의 둘이 종목별 매매 목록을 함께 쓴다. 판정 근거와 실측은 아래 주석, 2026-10-22 까지
   * checkInternal 안에 그대로 적혀 있었다.
   */
  private void checkDividendsAgainstTrades(
      RuleContext ctx, List<Trade> trades, List<Dividend> dividends) {
    // 원장상 취득한 적이 없는 주식으로 배당을 받을 수는 없다. 도메인 지식이 필요 없는 판정이고,
    // 실제로 한 건 있다(실측 2026-08-22: 한 종목 배당 2건, 매매 원장 0건).
    //
    // 조용히 어긋나는 곳: 손익 집계는 매매에서 파생되므로 그 종목이 아예 빠진다. 그래서 종목별
    // 시계열을 전부 더해도 전체와 배당이 N원 어긋난다 - 화면에서는 원인을 알 수 없다.
    Set<UUID> tradedStockItemIds = new HashSet<>();
    for (Trade trade : trades) {
      if (trade.getStockItemId() != null) {
        tradedStockItemIds.add(trade.getStockItemId());
      }
    }
    dividendRule(
        ctx,
        dividends,
        "DIVIDEND_WITHOUT_TRADE",
        d -> d.getStockItemId() != null && !tradedStockItemIds.contains(d.getStockItemId()),
        d -> "gross=" + nz(d.getGrossAmount()) + ", quantity=" + d.getQuantity());

    // 배당 기준일에 그 종목을 하나도 들고 있지 않았던 배당.
    //
    // 다만 <b>기준일이 실제로 적혀 있을 때만</b> 판정한다. 이 원장에는 기준일 칸이 따로 없어서 지급일이 그대로
    // 복사돼 들어온다(실측 2026-08-24: 배당 193 건 전부 recordDate == payDate). 그 상태에서 "기준일 보유" 를
    // 따지면 사실은 "지급일 보유" 를 따지는 것이고, 결산배당은 거의 언제나 걸린다 - 기준일이 전년 12-31 이라
    // 그 뒤에 팔아도 배당은 나오기 때문이다.
    //
    // 실측 2026-08-24, 걸려 있던 3 건이 모두 그런 경우였다.
    //
    //   한 종목   2021-08-09 매수 -> 2021 결산배당 -> 2022-04-22 지급 + 같은 날 매도
    //   한 종목     2020-01-30 매수 -> 2020 결산배당 -> 2021-01-18 매도 -> 2021-04-08 지급
    //   한 종목    2019-12-13 매수 -> 2019 결산배당 -> 2020-01-28 매도 -> 2020-04-17 지급
    //
    // 셋 다 기준일에는 들고 있었으므로 정상이다. 기준일을 모르는 자료로 "보유가 없다" 고 말할 수는 없다.
    //
    // 기준일이 지급일과 다르게 적히기 시작하면 이 규칙이 다시 살아난다. 그때는 진짜로 "기준일에 보유 0" 인
    // 배당만 걸린다.
    //
    // 거래가 아예 없는 종목은 DIVIDEND_WITHOUT_TRADE 가 이미 알리므로 여기서는 제외한다.
    Map<UUID, List<Trade>> tradesByStockItem = new HashMap<>();
    for (Trade trade : trades) {
      if (trade.getStockItemId() != null && trade.getTradeDate() != null) {
        tradesByStockItem
            .computeIfAbsent(trade.getStockItemId(), key -> new ArrayList<>())
            .add(trade);
      }
    }
    dividendRule(
        ctx,
        dividends,
        "DIVIDEND_WITHOUT_HOLDING_ON_BASIS_DATE",
        d ->
            d.getStockItemId() != null
                && tradedStockItemIds.contains(d.getStockItemId())
                && hasOwnRecordDate(d)
                && holdingQuantityAt(tradesByStockItem.get(d.getStockItemId()), basisDate(d)) <= 0,
        d ->
            "기준일="
                + day(basisDate(d))
                + ", 배당수량="
                + d.getQuantity()
                + ", 그 날 보유="
                + holdingQuantityAt(tradesByStockItem.get(d.getStockItemId()), basisDate(d))
                + lastHeldHint(
                    tradesByStockItem.get(d.getStockItemId()), d.getQuantity(), basisDate(d)));

    // 배당 수량이 그때까지 한 번이라도 보유했던 최대 수량을 넘는 배당.
    //
    // 위 두 규칙은 "거래가 아예 없다"와 "그 날 보유가 0"만 본다. 보유가 있는데 <b>수량이 과하게</b> 적힌
    // 경우는 어느 쪽에도 걸리지 않는다. 그러면 그 배당의 주당 배당금과 수익률 분모가 함께 틀어진다.
    //
    // 기준일이 비어 있어 지급일로 대신하는 자료가 많으므로, "그 날 보유"가 아니라 "그때까지의 최대 보유"와
    // 견준다 - 기말배당의 기준일·지급일 시차(서너 달)를 오탐으로 만들지 않으려는 것이다.
    //
    // 실측 2026-08-24: 배당 193 건을 (계좌·종목·지급일)로 묶은 188 묶음 중, 합계 수량이 직전 400 일의
    // 어느 보유 수량과도 맞지 않는 것은 한 종목 2 건뿐이고 그건 DIVIDEND_WITHOUT_TRADE 가 이미
    // 잡는다. 즉 지금 이 규칙의 발견은 0 이며, 앞으로 배당을 넣을 때를 위한 그물이다.
    dividendRule(
        ctx,
        dividends,
        "DIVIDEND_QUANTITY_ABOVE_EVER_HELD",
        d ->
            d.getStockItemId() != null
                && tradedStockItemIds.contains(d.getStockItemId())
                && d.getQuantity() > 0
                && d.getQuantity()
                    > maxHoldingQuantityUntil(
                        tradesByStockItem.get(d.getStockItemId()), basisDate(d)),
        d ->
            "배당수량="
                + d.getQuantity()
                + ", 그때까지 최대 보유="
                + maxHoldingQuantityUntil(tradesByStockItem.get(d.getStockItemId()), basisDate(d)));
  }

  /**
   * 수수료 · 거래세가 빠진 기록을 보는 규칙 둘 - 수수료와 거래세가 둘 다 0 인 매도(SELL_WITHOUT_FEE_AND_TAX) · 거래가 충분한데 수수료가 한 건도
   * 없는 계좌(ACCOUNT_WITHOUT_ANY_FEE). 둘이 원장에서 뽑은 해마다의 거래세율 · 하한을 함께 쓴다. 판정 근거와 실측은 아래 주석, 2026-10-22
   * 까지 checkInternal 안에 그대로 적혀 있었다.
   */
  private void checkMissingFeesAndTaxes(
      RuleContext ctx, List<Trade> trades, Set<UUID> feeRecordsUnavailableAccountIds) {
    List<LedgerIntegrityFinding> findings = ctx.findings();
    Map<UUID, String> accountNames = ctx.accountNames();
    int maxExamples = ctx.maxExamples();
    RowIndex distinctRows = ctx.distinctRows();
    // 조용히 어긋나는 곳: 매도 원가와 실현손익이 그만큼 부풀어 오른다. 화면은 그 값을 그대로 쓰므로
    // 수익이 실제보다 좋아 보인다(실측 2026-08-23: 12 건).
    //
    // ETF 매도는 증권거래세가 면제라 세금만 0 인 것은 정상이다. 그래서 세금 하나만 보면 ETF 인지를
    // 알아야 하고 종목 태그는 빠진 것이 있어 오탐이 난다. 반면 <b>수수료는 ETF 에도 붙는다</b> &mdash;
    // 실측으로 세금만 0 인 매도 13 건은 전부 수수료가 있었고(최소 1 원), 둘 다 0 인 12 건은 전부
    // 개별주식이었다. 즉 "둘 다 0" 은 종목 종류를 몰라도 판정할 수 있다.
    //
    // 초소액 매도는 수수료가 반올림으로 0 이 될 수 있으므로, 이 원장에서 수수료가 실제로 붙은 가장 작은
    // 그 이상치 거래보다 작은 매도는 제외한다. 상수를 박지 않고 원장에서 스스로 보정한다.
    BigDecimal minFeeBearingAmount = null;
    for (Trade trade : trades) {
      if (positive(trade.getFee())) {
        BigDecimal amount = tradeAmount(trade);
        if (amount != null
            && (minFeeBearingAmount == null || amount.compareTo(minFeeBearingAmount) < 0)) {
          minFeeBearingAmount = amount;
        }
      }
    }
    // 같은 해에 실제로 관측된 거래세율. 원장 자신에서만 뽑는다(세법 연혁 같은 바깥 지식을 쓰지 않는다).
    //
    // 실측 2026-08-23: 세금이 기록된 매도 29 건의 연도별 중앙값은 2020년 0.2500% · 2021년 0.2300% ·
    // 2022년 0.2299% · 2023년 0.1997% · 2025년 0.1500% · 2026년 0.2000% 로 해마다 좁게 모인다.
    // 그래서 "그 해 다른 계좌는 이만큼 냈다"는 근거로 쓸 수 있다.
    Map<Integer, BigDecimal> observedTaxRateByYear = observedSellTaxRateByYear(trades);

    // 이 하한도 전체 이력에서 뽑는다. 실측 2026-08-23: 전체 최소 거래대금은 2025-09-03 의 그 이상치 거래이고
    // 최근 12 건 기준은 N 원인데, 대상이 되는 매도 12 건의 최소 거래대금이 N 원이라 어느 쪽을 써도
    // 판정이 같다. 지급 지연 문턱과 달리 여기서는 창을 좁힐 이유가 없다.
    // 수수료가 <b>한 건도</b> 없는 계좌. 아래 두 규칙이 함께 쓴다.
    //
    // 그런 계좌는 계좌 단위로 한 번만 알린다. 거래마다 또 알리면 같은 사정이 열몇 번 반복돼, 고칠 수 없는
    // 지적이 화면을 덮는다(실측 2026-08-24: 옛 계좌 하나가 매도 12 건 + 계좌 1 건 = 13 건이었다.
    // 그 계좌는 증권사에서 기록을 되받을 수 없어 채울 방법이 없다).
    Set<UUID> feelessAccountIds = new HashSet<>();
    Map<UUID, long[]> feeCountByAccount = new HashMap<>();
    for (Trade trade : trades) {
      if (trade.getAccountId() == null) {
        continue;
      }
      long[] counts = feeCountByAccount.computeIfAbsent(trade.getAccountId(), key -> new long[2]);
      counts[0]++;
      if (positive(trade.getFee())) {
        counts[1]++;
      }
    }
    for (Map.Entry<UUID, long[]> entry : feeCountByAccount.entrySet()) {
      if (entry.getValue()[1] == 0 && entry.getValue()[0] >= MIN_TRADES_FOR_FEELESS_ACCOUNT) {
        feelessAccountIds.add(entry.getKey());
      }
    }

    BigDecimal feeThreshold = minFeeBearingAmount;
    if (feeThreshold != null) {
      tradeRule(
          ctx,
          trades,
          "SELL_WITHOUT_FEE_AND_TAX",
          t ->
              t.getType() == TradeType.SELL
                  && !positive(t.getFee())
                  && !positive(t.getTax())
                  // 계좌 전체에 수수료가 없으면 ACCOUNT_WITHOUT_ANY_FEE 가 한 번에 알린다.
                  && !feelessAccountIds.contains(t.getAccountId())
                  && tradeAmount(t) != null
                  && tradeAmount(t).compareTo(feeThreshold) >= 0,
          // 계좌는 tradeRule 이 문장 끝에 붙인다. 여기서 또 붙이면 화면에 두 번 나온다
          // (실측 2026-08-24: "… 거래세=0 [옛 계좌] (…) [옛 계좌]").
          t ->
              "매도금액="
                  + tradeAmount(t).setScale(0, RoundingMode.HALF_UP)
                  + ", 수수료=0, 거래세=0"
                  + missingTaxHint(t, observedTaxRateByYear));
    }

    // 거래가 충분히 많은데 수수료가 <b>한 건도</b> 기록되지 않은 계좌.
    //
    // 조용히 어긋나는 곳: 그 계좌의 매수 원가는 낮게, 매도 실현손익은 높게 잡힌다. 계좌 단위로 전부
    // 빠져 있으면 화면 어디에서도 이상해 보이지 않는다 - 숫자가 그냥 조금씩 좋을 뿐이다.
    //
    // 매수만 보면 판정할 수 없다. 공모주 청약은 수수료가 없는 것이 정상이라(실측 2026-08-23: 증권사
    // 위탁의 수수료 0 매수 14 건은 대부분 2020~2021 공모주 - 한 종목·한 종목·한 종목 등)
    // 건별 규칙은 오탐이 난다. 계좌 전체가 0 이면 그 설명이 성립하지 않는다.
    //
    // 실측 2026-08-23: 옛 계좌 26/26 건이 수수료 0 이다. 나머지 계좌는 88~100% 에
    // 수수료가 붙는다. 건수 하한을 두는 이유는 거래가 한두 건뿐인 계좌라면 우연일 수 있기 때문이다.
    Map<UUID, long[]> tradeCountByAccount = new HashMap<>();
    Map<UUID, BigDecimal> tradeAmountByAccount = new HashMap<>();
    Map<UUID, Instant> firstTradeByAccount = new HashMap<>();
    for (Trade trade : trades) {
      if (trade.getAccountId() == null) {
        continue;
      }
      long[] counts = tradeCountByAccount.computeIfAbsent(trade.getAccountId(), key -> new long[2]);
      counts[0]++;
      if (positive(trade.getFee())) {
        counts[1]++;
      }
      BigDecimal amount = tradeAmount(trade);
      if (amount != null) {
        tradeAmountByAccount.merge(trade.getAccountId(), amount, BigDecimal::add);
      }
      if (trade.getTradeDate() != null) {
        firstTradeByAccount.merge(
            trade.getAccountId(), trade.getTradeDate(), (a, b) -> a.isBefore(b) ? a : b);
      }
    }
    Map<UUID, List<Trade>> tradesByAccount = new HashMap<>();
    for (Trade trade : trades) {
      if (trade.getAccountId() != null) {
        tradesByAccount.computeIfAbsent(trade.getAccountId(), key -> new ArrayList<>()).add(trade);
      }
    }
    Map<Integer, BigDecimal> observedFeeRateFloorByYear = observedFeeRateFloorByYear(trades);
    List<LedgerIntegrityFinding.Example> feelessAccounts = new ArrayList<>();
    int feelessAccountCount = 0;
    for (Map.Entry<UUID, long[]> entry : tradeCountByAccount.entrySet()) {
      long total = entry.getValue()[0];
      long withFee = entry.getValue()[1];
      if (withFee > 0 || total < MIN_TRADES_FOR_FEELESS_ACCOUNT) {
        continue;
      }
      // 계좌 설정에서 "기록을 되받을 수 없다" 고 밝힌 계좌는 지적하지 않는다.
      if (feeRecordsUnavailableAccountIds.contains(entry.getKey())) {
        continue;
      }
      feelessAccountCount++;
      distinctRows.add(
          day(firstTradeByAccount.get(entry.getKey())) + "|" + accountNames.get(entry.getKey()),
          "ACCOUNT_WITHOUT_ANY_FEE",
          accountNames.get(entry.getKey()));
      if (feelessAccounts.size() < maxExamples) {
        BigDecimal amount =
            tradeAmountByAccount
                .getOrDefault(entry.getKey(), BigDecimal.ZERO)
                .setScale(0, RoundingMode.HALF_UP);
        feelessAccounts.add(
            new LedgerIntegrityFinding.Example(
                day(firstTradeByAccount.get(entry.getKey())),
                accountNames.get(entry.getKey()),
                "거래="
                    + total
                    + "건, 수수료 기록=0건, 거래대금="
                    + amount
                    + missingFeeHint(
                        tradesByAccount.getOrDefault(entry.getKey(), List.of()),
                        observedFeeRateFloorByYear)
                    + feelessSellTaxHint(
                        tradesByAccount.getOrDefault(entry.getKey(), List.of()),
                        observedTaxRateByYear)));
      }
    }
    if (feelessAccountCount > 0) {
      findings.add(
          new LedgerIntegrityFinding(
              "ACCOUNT_WITHOUT_ANY_FEE", feelessAccountCount, feelessAccounts));
    }
  }

  /**
   * 그 계좌의 평소 수수료율에서 크게 벗어난 거래(TRADE_FEE_RATE_FAR_ABOVE_ACCOUNT_MEDIAN) - 계좌별 중앙 수수료율과 최소 수수료로 가른다.
   * 판정 근거와 실측은 아래 주석, 2026-10-22 까지 checkInternal 안에 그대로 적혀 있었다.
   */
  private void checkFeeRateOutliers(RuleContext ctx, List<Trade> trades) {
    // 수수료율은 계좌(증권사·약정)마다 정해져 있어 거의 일정하다. 한 건만 몇십 배로 튀면 입력이 잘못된
    // 것이다. 기준은 바깥에서 가져오지 않고 <b>그 계좌 자신의 중앙값</b>으로 잡는다.
    //
    // 실측 2026-08-23: 5 개 계좌 중 4 개는 최대치가 중앙값의 1.0~1.2 배에 머무는데, 위탁 계좌만
    // 152.5 배인 거래가 하나 있다(2025-09-03 한 ETF 1 주, 수수료율 0.6375%,
    // 계좌 중앙값 0.0042%).
    //
    // "소액이라 최소수수료가 붙었다" 로는 설명되지 않는다 - 같은 계좌에 거래대금이 15 배인데 수수료는
    // 1/13 인 건이 있어, 그런 하한은 존재할 수 없다. 그래서 그 계좌의 최저 수수료를 함께 적어 판단 근거를 남긴다.
    Map<UUID, List<BigDecimal>> feeRatesByAccount = new HashMap<>();
    Map<UUID, BigDecimal> minFeeByAccount = new HashMap<>();
    for (Trade trade : trades) {
      BigDecimal amount = tradeAmount(trade);
      if (trade.getAccountId() == null
          || amount == null
          || amount.signum() <= 0
          || !positive(trade.getFee())) {
        continue;
      }
      feeRatesByAccount
          .computeIfAbsent(trade.getAccountId(), key -> new ArrayList<>())
          .add(
              trade
                  .getFee()
                  .multiply(BigDecimal.valueOf(100))
                  .divide(amount, 6, RoundingMode.HALF_UP));
      minFeeByAccount.merge(trade.getAccountId(), trade.getFee(), BigDecimal::min);
    }
    Map<UUID, BigDecimal> medianFeeRate = new HashMap<>();
    for (var entry : feeRatesByAccount.entrySet()) {
      if (entry.getValue().size() < MIN_TRADES_FOR_FEE_RATE_MEDIAN) {
        continue;
      }
      List<BigDecimal> sortedRates = new ArrayList<>(entry.getValue());
      sortedRates.sort(Comparator.naturalOrder());
      BigDecimal median = sortedRates.get(sortedRates.size() / 2);
      if (median.signum() > 0) {
        medianFeeRate.put(entry.getKey(), median);
      }
    }
    tradeRule(
        ctx,
        trades,
        "TRADE_FEE_RATE_FAR_ABOVE_ACCOUNT_MEDIAN",
        t ->
            feeRateMultiple(t, medianFeeRate) != null
                && feeRateMultiple(t, medianFeeRate).compareTo(FEE_RATE_OUTLIER_MULTIPLE) > 0,
        t ->
            "수수료율="
                + feeRate(t).setScale(4, RoundingMode.HALF_UP)
                + "%(거래대금 "
                + tradeAmount(t).setScale(0, RoundingMode.HALF_UP)
                + " · 수수료 "
                + nz(t.getFee()).setScale(0, RoundingMode.HALF_UP)
                + "), 이 계좌 중앙값 "
                + medianFeeRate.get(t.getAccountId()).setScale(4, RoundingMode.HALF_UP)
                + "% 의 "
                + feeRateMultiple(t, medianFeeRate).setScale(1, RoundingMode.HALF_UP)
                + "배. 이 계좌의 최저 수수료는 "
                + nz(minFeeByAccount.get(t.getAccountId())).setScale(0, RoundingMode.HALF_UP)
                + "원이라 최소수수료로는 설명되지 않는다");
  }

  /**
   * 다 판 계좌 x 종목의 저장된 실현손익 합이 판 금액 - 산 금액과 다르다(TRADE_REALIZED_PROFIT_MISMATCH). 실현손익은 원장 시트의 값인데,
   * 시트가 여러 계좌를 합친 평균 단가로 계산해 같은 종목을 두 계좌 이상에서 팔면 계좌별 손익과 어긋난다(실측 2026-12-24: 매도 56 건이 모두 합친 평균 단가와
   * 같았고 13 건이 계좌별 값과 달랐다). 마지막 매도를 예시로 든다.
   */
  private void checkRealizedProfitAgainstTrades(RuleContext ctx, List<Trade> trades) {
    Map<List<UUID>, List<Trade>> byPosition =
        trades.stream()
            .filter(t ->
                t.getAccountId() != null
                    && t.getStockItemId() != null
                    && t.getTradeDate() != null
                    && t.getType() != null
                    && tradeAmount(t) != null)
            .collect(Collectors.groupingBy(t -> List.of(t.getAccountId(), t.getStockItemId())));
    Map<Trade, String> mismatches = new IdentityHashMap<>();
    for (List<Trade> position : byPosition.values()) {
      long quantity = 0;
      BigDecimal bought = BigDecimal.ZERO;
      BigDecimal sold = BigDecimal.ZERO;
      BigDecimal realized = BigDecimal.ZERO;
      BigDecimal cost = BigDecimal.ZERO;
      for (Trade trade : position) {
        cost = cost.add(nz(trade.getFee())).add(nz(trade.getTax()));
        if (trade.getType() == TradeType.BUY) {
          quantity += trade.getQuantity();
          bought = bought.add(tradeAmount(trade));
        } else {
          quantity -= trade.getQuantity();
          sold = sold.add(tradeAmount(trade));
          realized = realized.add(nz(trade.getRealizedProfit()));
        }
      }
      BigDecimal expected = sold.subtract(bought);
      BigDecimal tolerance = cost.add(bought.multiply(REALIZED_PROFIT_TOLERANCE));
      if (quantity != 0 || expected.subtract(realized).abs().compareTo(tolerance) <= 0) {
        continue;
      }
      String detail =
          "판 금액 - 산 금액=" + expected.toBigInteger() + ", 저장된 실현손익 합=" + realized.toBigInteger();
      position.stream()
          .filter(t -> t.getType() == TradeType.SELL)
          .max(Comparator.comparing(Trade::getTradeDate))
          .ifPresent(last -> mismatches.put(last, detail));
    }
    tradeRule(
        ctx, trades, "TRADE_REALIZED_PROFIT_MISMATCH", mismatches::containsKey, mismatches::get);
  }

  /** 규칙 18 곳이 함께 채우는 것(발견 목록 · 종목 이름 · 예시 수 · 행 색인 · 계좌 집계). */
  private record RuleContext(
      List<LedgerIntegrityFinding> findings,
      Map<UUID, String> names,
      int maxExamples,
      RowIndex distinctRows,
      Map<UUID, String> accountNames,
      Map<String, long[]> accountFindingCounts,
      Map<String, Set<String>> accountDistinctRows) {}

  /**
   * 규칙 하나의 결과: 걸린 행을 모두 행 색인 · 계좌 집계에 넣고, 앞에서부터 maxExamples 개를 예시(날짜 · 종목 · 설명 + 계좌)로 담아 발견을 더한다.
   * 배당 · 매매 규칙이 같은 꼬리를 한 벌씩 들고 있었다(2026-10-22 정리) - 다른 것은 행의 날짜와 예시 순서(매매만 최신순으로 정렬해 넘긴다)뿐이다.
   */
  private static <T> void addFinding(
      RuleContext ctx,
      String code,
      List<T> hits,
      Function<T, Instant> date,
      Function<T, UUID> stockItemId,
      Function<T, UUID> accountId,
      Function<T, String> detail) {
    if (hits.isEmpty()) {
      return;
    }
    for (T hit : hits) {
      String rowKey = day(date.apply(hit)) + "|" + ctx.names().get(stockItemId.apply(hit));
      ctx.distinctRows().add(rowKey, code, ctx.accountNames().get(accountId.apply(hit)));
      recordAccount(
          accountId.apply(hit),
          ctx.accountNames(),
          rowKey,
          ctx.accountFindingCounts(),
          ctx.accountDistinctRows());
    }
    List<LedgerIntegrityFinding.Example> examples = new ArrayList<>();
    for (T hit : hits.stream().limit(ctx.maxExamples()).toList()) {
      examples.add(
          new LedgerIntegrityFinding.Example(
              day(date.apply(hit)),
              ctx.names().get(stockItemId.apply(hit)),
              detail.apply(hit) + accountSuffix(accountId.apply(hit), ctx.accountNames())));
    }
    ctx.findings().add(new LedgerIntegrityFinding(code, hits.size(), examples));
  }
}
