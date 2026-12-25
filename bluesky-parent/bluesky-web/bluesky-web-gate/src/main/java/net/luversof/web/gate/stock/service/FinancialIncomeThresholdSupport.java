package net.luversof.web.gate.stock.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;

import net.luversof.web.gate.stock.domain.Account;
import net.luversof.web.gate.stock.domain.TradeProfit;
import net.luversof.web.gate.stock.dto.request.TradeProfitRequestGroup;
import net.luversof.web.gate.stock.dto.response.DividendResponse;
import net.luversof.web.gate.stock.dto.response.DividendTaxReport;
import net.luversof.web.gate.stock.dto.view.FinancialIncomeThresholdView;
import net.luversof.web.gate.stock.httpexchange.AccountClient;
import net.luversof.web.gate.stock.httpexchange.DividendClient;
import net.luversof.web.gate.stock.httpexchange.DividendTaxReportClient;
import net.luversof.web.gate.stock.httpexchange.TradeProfitClient;
import net.luversof.web.gate.stock.util.StockZoneUtil;

/**
 * 올해 과세 대상 배당이 금융소득 종합과세 기준(2,000 만 원)에 얼마나 다가갔는지(2026-10-20 자율 개선).
 *
 * <p>실측 2026-10-20: 위탁 계좌 둘의 과세표준이 2024 년 N 만 원 &rarr; 2025 년 N 만 원 &rarr; 2026 년 10 월 20 일까지 N 만
 * 원이다. 월배당을 늘려 가는 중이라 기준에 다가가는지를 한 해 내내 볼 곳이 필요하다 &mdash; 배당 내역의 기간 합계는 고른 기간만 말하고, 과세이연 계좌까지 섞인다.
 *
 * <p>계산은 {@link #compute} 에 있는 순수 함수다(조회 없이 시험한다). 조회가 실패하면 null &mdash; 구역을 숨긴다(없는 합을 0 으로 보이면
 * "여유가 2,000 만 원" 으로 읽힌다).
 */
@Component
public class FinancialIncomeThresholdSupport {

  private static final org.slf4j.Logger log =
      org.slf4j.LoggerFactory.getLogger(FinancialIncomeThresholdSupport.class);

  /** 연말 예상에 쓰는 최근 기간(일). 석 달이면 월배당 세 번 · 분기 배당 한 번이 들어온다. */
  public static final int RECENT_WINDOW_DAYS = 90;

  /** 지급 간격 중앙값이 이 날 수 이하면 달마다 나오는 종목(월배당 · 월말 묶음 지급 차이를 넉넉히). */
  static final int MONTHLY_MEDIAN_GAP_DAYS = 45;

  @Autowired private AccountClient accountClient;

  @Autowired private DividendClient dividendClient;

  /** 과세 계좌에 지금 들고 있는 종목(연말 예상에서 판 종목을 빼려고). */
  @Autowired private TradeProfitClient tradeProfitClient;

  /** 판정 금액을 신고 자료와 맞추려고(없으면 직접 더한 값을 쓴다). */
  @Autowired(required = false)
  private DividendTaxReportClient dividendTaxReportClient;

  public void setDividendTaxReportClient(DividendTaxReportClient dividendTaxReportClient) {
    this.dividendTaxReportClient = dividendTaxReportClient;
  }

  public void setTradeProfitClient(TradeProfitClient tradeProfitClient) {
    this.tradeProfitClient = tradeProfitClient;
  }

  public void setAccountClient(AccountClient accountClient) {
    this.accountClient = accountClient;
  }

  public void setDividendClient(DividendClient dividendClient) {
    this.dividendClient = dividendClient;
  }

  /** 작년 1 월 1 일부터 오늘까지의 배당을 한 번에 읽어 계산한다. 실패하면 null. */
  public FinancialIncomeThresholdView load(UUID userId, LocalDate today, ZoneId zone) {
    if (userId == null || today == null || zone == null) {
      return null;
    }
    try {
      Set<UUID> deferredAccountIds = new HashSet<>();
      List<Account> accounts = accountClient.getAccountsByUserId(userId);
      if (accounts != null) {
        for (Account account : accounts) {
          if (account != null && account.isTaxDeferred()) {
            deferredAccountIds.add(account.id());
          }
        }
      }
      LinkedMultiValueMap<String, String> params = new LinkedMultiValueMap<>();
      params.add("userId", userId.toString());
      params.add(
          "startDate",
          LocalDate.of(today.getYear() - 1, 1, 1).atStartOfDay(zone).toInstant().toString());
      params.add("endDate", today.plusDays(1).atStartOfDay(zone).toInstant().toString());
      List<DividendResponse> dividends = dividendClient.findDividends(params);
      Set<UUID> held = loadHeldTaxableItemsQuietly(userId, deferredAccountIds);
      DividendTaxReport thisYear = loadReportQuietly(userId, today.getYear());
      DividendTaxReport lastYear = loadReportQuietly(userId, today.getYear() - 1);
      Set<UUID> highDividendItems = highDividendItems(thisYear, lastYear);
      return applyJudgement(
          compute(dividends, deferredAccountIds, today, zone, held),
          highDividendItems.isEmpty()
              ? null
              : compute(dividends, deferredAccountIds, today, zone, held, highDividendItems),
          thisYear,
          lastYear);
    } catch (RuntimeException ex) {
      log.warn("금융소득 종합과세 기준 계산용 배당 조회 실패: userId={}", userId, ex);
      return null;
    }
  }

  /**
   * 과세 계좌(과세이연 제외)에 지금 1 주라도 있는 종목. 못 읽으면 null - 그때는 아무 종목도 빼지 않는다(예상이 조금 클 수는 있어도 없는 걸 지어내지는 않는다).
   */
  private Set<UUID> loadHeldTaxableItemsQuietly(UUID userId, Set<UUID> deferredAccountIds) {
    try {
      LinkedMultiValueMap<String, String> params = new LinkedMultiValueMap<>();
      params.add("userId", userId.toString());
      params.add("groupBy", TradeProfitRequestGroup.ACCOUNT_AND_STOCKITEM.name());
      Set<UUID> held = new HashSet<>();
      List<TradeProfit> rows = tradeProfitClient.calculateProfit(params);
      if (rows != null) {
        for (TradeProfit row : rows) {
          if (row != null
              && row.stockItemId() != null
              && row.holdingQuantity() > 0
              && !deferredAccountIds.contains(row.accountId())) {
            held.add(row.stockItemId());
          }
        }
      }
      return held;
    } catch (RuntimeException ex) {
      log.warn("과세 계좌 보유 종목 조회 실패 - 연말 예상에서 판 종목을 빼지 못한다: userId={}", userId, ex);
      return null;
    }
  }

  private DividendTaxReport loadReportQuietly(UUID userId, int year) {
    if (dividendTaxReportClient == null) {
      return null;
    }
    try {
      return dividendTaxReportClient.report(userId, year);
    } catch (RuntimeException ex) {
      log.warn("종소세 신고 자료 조회 실패 - 직접 더한 합을 쓴다: userId={}, year={}", userId, year, ex);
      return null;
    }
  }

  /** 고배당기업 배당을 준 종목. 올해 아직 받은 것이 없을 때(연초)를 위해 작년 자료도 본다. 분리과세 규칙이 없는 해면 비운다. */
  static Set<UUID> highDividendItems(DividendTaxReport thisYear, DividendTaxReport lastYear) {
    if (thisYear == null || !thisYear.highDividendRule()) {
      return Set.of();
    }
    Set<UUID> items = new HashSet<>();
    for (DividendTaxReport report : Arrays.asList(thisYear, lastYear)) {
      if (report != null && report.rows() != null) {
        report.rows().stream()
            .filter(row -> "HIGH_DIVIDEND".equals(row.category()) && row.stockItemId() != null)
            .forEach(row -> items.add(row.stockItemId()));
      }
    }
    return items;
  }

  /**
   * 지금까지 합 · 작년 합을 종소세 신고 자료의 판정 금액으로 바꾼다(2026-11-28) - 신고 자료 화면과 같은 수를 보이려고. 신고 자료를 못 읽으면 직접 더한 값을
   * 그대로 둔다.
   *
   * <p>더 받을 예상도 같은 기준이어야 더할 수 있다(2026-12-24): 분리과세 신청 기준이면 고배당기업 종목을 뺀 예상을 쓴다. 아직 신청 기준이 아니면 신청했을
   * 때의 연말 예상을 따로 싣는다.
   *
   * @param separated 고배당기업 종목을 뺀 예상. 그런 종목이 없으면 null
   */
  static FinancialIncomeThresholdView applyJudgement(
      FinancialIncomeThresholdView view,
      FinancialIncomeThresholdView separated,
      DividendTaxReport thisYear,
      DividendTaxReport lastYear) {
    if (thisYear == null || thisYear.chosen() == null) {
      return view;
    }
    BigDecimal last =
        lastYear != null && lastYear.chosen() != null
            ? lastYear.chosen().financialIncome()
            : view.lastYearTaxable();
    boolean separation = thisYear.chosen() == thisYear.withSeparation();
    BigDecimal projectedIfSeparated = null;
    if (!separation && separated != null) {
      DividendTaxReport.Scenario scenario =
          thisYear.withSeparation() != null ? thisYear.withSeparation() : thisYear.chosen();
      projectedIfSeparated = scenario.financialIncome().add(separated.projectedRest());
    }
    return (separation && separated != null ? separated : view)
        .withJudgement(
            thisYear.chosen().financialIncome(),
            thisYear.unknownTaxableCount(),
            last,
            separation,
            projectedIfSeparated,
            ifNotSeparated(thisYear),
            ifNotSeparated(lastYear),
            thisYear.otherFinancialIncome());
  }

  /** 신청 기준으로 센 해의, 신청하지 않았다면의 합. 신청 기준이 아니거나 자료가 없으면 null. */
  private static BigDecimal ifNotSeparated(DividendTaxReport report) {
    return report != null
            && report.withoutSeparation() != null
            && report.chosen() == report.withSeparation()
        ? report.withoutSeparation().financialIncome()
        : null;
  }

  /** 보유 종목을 모를 때(시험 · 조회 실패) - 아무 종목도 빼지 않는다. */
  public static FinancialIncomeThresholdView compute(
      List<DividendResponse> dividends,
      Set<UUID> deferredAccountIds,
      LocalDate today,
      ZoneId zone) {
    return compute(dividends, deferredAccountIds, today, zone, null);
  }

  /**
   * 과세 계좌의 과세표준을 올해 · 작년 · 최근 {@value #RECENT_WINDOW_DAYS} 일로 나눠 더한다.
   *
   * <p>날짜는 지급일(서버 존)이다. 과세표준이 빈 행은 0 으로 세지 않고 건수만 센다 &mdash; 0 으로 세면 기준까지 여유가 실제보다 커 보인다. 오늘 뒤에
   * 지급일이 찍힌 행(미리 넣은 예정)은 넣지 않는다.
   */
  public static FinancialIncomeThresholdView compute(
      List<DividendResponse> dividends,
      Set<UUID> deferredAccountIds,
      LocalDate today,
      ZoneId zone,
      Set<UUID> heldTaxableItems) {
    return compute(dividends, deferredAccountIds, today, zone, heldTaxableItems, Set.of());
  }

  /**
   * @param excludedFromRest 더 받을 예상에서 뺄 종목(분리과세를 신청할 고배당기업)
   */
  static FinancialIncomeThresholdView compute(
      List<DividendResponse> dividends,
      Set<UUID> deferredAccountIds,
      LocalDate today,
      ZoneId zone,
      Set<UUID> heldTaxableItems,
      Set<UUID> excludedFromRest) {
    int year = today.getYear();
    LocalDate recentStart = today.minusDays(RECENT_WINDOW_DAYS - 1L);
    BigDecimal ytd = BigDecimal.ZERO;
    BigDecimal lastYear = BigDecimal.ZERO;
    long unknown = 0;
    // 종목 -> 지급일 -> 그날 과세표준 합(한 종목이 한 날 여러 줄일 수 있다 - 계좌 · 매수 묶음). 연말 예상을 종목마다 나눠 세려고 모은다.
    Map<UUID, TreeMap<LocalDate, BigDecimal>> payDaysByItem = new HashMap<>();
    Map<UUID, Map<LocalDate, Integer>> quantitiesByItem = new HashMap<>();
    if (dividends != null) {
      for (DividendResponse dividend : dividends) {
        if (dividend == null || dividend.payDate() == null) {
          continue;
        }
        if (deferredAccountIds != null && deferredAccountIds.contains(dividend.accountId())) {
          continue;
        }
        LocalDate payDay = StockZoneUtil.recordedDate(dividend.payDate(), zone);
        if (payDay.isAfter(today)) {
          continue;
        }
        BigDecimal taxable = dividend.taxableAmount();
        if (payDay.getYear() == year) {
          if (taxable == null) {
            unknown++;
          } else {
            ytd = ytd.add(taxable);
          }
        } else if (payDay.getYear() == year - 1 && taxable != null) {
          lastYear = lastYear.add(taxable);
        }
        if (taxable != null && taxable.signum() > 0 && dividend.stockItemId() != null) {
          payDaysByItem
              .computeIfAbsent(dividend.stockItemId(), key -> new TreeMap<>())
              .merge(payDay, taxable, BigDecimal::add);
          quantitiesByItem
              .computeIfAbsent(dividend.stockItemId(), key -> new HashMap<>())
              .merge(payDay, dividend.quantity() == null ? 0 : dividend.quantity(), Integer::sum);
        }
      }
    }

    BigDecimal monthlyRest = BigDecimal.ZERO;
    int monthlyCount = 0;
    BigDecimal periodicRest = BigDecimal.ZERO;
    int periodicCount = 0;
    for (Map.Entry<UUID, TreeMap<LocalDate, BigDecimal>> item : payDaysByItem.entrySet()) {
      // 과세 계좌에서 판 종목은 앞으로 안 나온다(보유를 모르면 빼지 않는다).
      if ((heldTaxableItems != null && !heldTaxableItems.contains(item.getKey()))
          || excludedFromRest.contains(item.getKey())) {
        continue;
      }
      TreeMap<LocalDate, BigDecimal> payDays = item.getValue();
      // 과세 지급이 아직 한 번뿐인데 최근 90 일 안이면(새로 산 종목 - 2026-10-20 검토) 주기를 모른다. 달마다로 본다 -
      // 빼면 0 이 되고, 기준 경고에는 모자라게 잡는 것보다 넉넉하게 잡는 쪽이 낫다.
      boolean freshSingle = payDays.size() == 1 && !payDays.firstKey().isBefore(recentStart);
      if (freshSingle || isMonthlyPayer(payDays)) {
        SortedMap<LocalDate, BigDecimal> recent = payDays.tailMap(recentStart, true);
        int times = recent.isEmpty() ? 0 : pendingMonthsThisYear(payDays.lastKey(), today);
        if (times > 0) {
          long months = recent.keySet().stream().map(YearMonth::from).distinct().count();
          BigDecimal sum = recent.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
          monthlyRest =
              monthlyRest.add(
                  sum.multiply(BigDecimal.valueOf(times))
                      .divide(BigDecimal.valueOf(months), 0, RoundingMode.HALF_UP));
          monthlyCount += times;
        }
        continue;
      }
      // 분기 · 연 배당: 작년 같은 차례에 받은 금액을 요즘 수량으로 바꿔 더한다. 가장 최근 1 회 금액을 횟수만큼 곱하면 평소보다 큰 결산 · 특별배당이
      // 남은 차례마다 들어간다(2026-12-24: 새해 첫날 예상이 기준의 다섯 배로 나왔다).
      // 12 월 31 일엔 늦는 차례도 올해 안에 더 들어올 날이 없다(검토 2026-10-20: "더 받을 예상 0" 아래 "분기 1 회 = X" 가 함께 나왔다).
      if (today.equals(LocalDate.of(year, 12, 31))) {
        continue;
      }
      Map<LocalDate, Integer> quantities = quantitiesByItem.get(item.getKey());
      int latestQuantity = quantities.get(payDays.lastKey());
      for (LocalDate cycle : pendingCyclesThisYear(payDays, today)) {
        BigDecimal amount = payDays.get(cycle);
        int quantity = quantities.get(cycle);
        if (quantity > 0 && latestQuantity > 0) {
          amount =
              amount
                  .multiply(BigDecimal.valueOf(latestQuantity))
                  .divide(BigDecimal.valueOf(quantity), 0, RoundingMode.HALF_UP);
        }
        periodicRest = periodicRest.add(amount);
        periodicCount++;
      }
    }
    long remainingDays = ChronoUnit.DAYS.between(today, LocalDate.of(year, 12, 31));
    return new FinancialIncomeThresholdView(
        year,
        today,
        ytd,
        unknown,
        lastYear,
        FinancialIncomeThresholdView.THRESHOLD,
        RECENT_WINDOW_DAYS,
        monthlyRest,
        monthlyCount,
        remainingDays,
        periodicRest.setScale(0, RoundingMode.HALF_UP),
        periodicCount,
        false,
        null,
        null,
        null,
        null);
  }

  /** 달마다 나오는 종목이 올해 더 줄 횟수. 이번 달에 아직 안 들어왔으면 이번 달도 센다(12 월 31 일은 더 들어올 날이 없다). */
  static int pendingMonthsThisYear(LocalDate lastPaid, LocalDate today) {
    int afterThisMonth = 12 - today.getMonthValue();
    boolean pendingThisMonth =
        !YearMonth.from(lastPaid).equals(YearMonth.from(today))
            && !today.equals(LocalDate.of(today.getYear(), 12, 31));
    return pendingThisMonth ? afterThisMonth + 1 : afterThisMonth;
  }

  /** 작년 지급일과 올해 같은 차례 지급을 짝짓는 폭(일). 분기 · 연 배당 지급일은 해마다 하루 이틀 ~ 몇 주 움직인다. */
  static final int CYCLE_MATCH_DAYS = 20;

  /**
   * 분기 · 연 배당 종목이 올해 남은 기간에 더 받을 차례(작년 지급일로 돌려준다). 작년 지급일 L 마다 올해 같은 차례(L + 1 년 앞뒤 {@value
   * #CYCLE_MATCH_DAYS} 일)를 본다:
   *
   * <ul>
   *   <li>그 차례를 올해 이미 받았으면(오늘까지 짝이 있으면) 세지 않는다 - 지금까지 합에 이미 들어 있다(2026-10-20 검토: 작년 11-20 · 올해
   *       11-19 이면 11-19 에 두 번 셌다).
   *   <li>짝이 없고 L + 1 년이 올해 안이며 {@value #CYCLE_MATCH_DAYS} 일이 다 지나지 않았으면(그날부터는 안 센다) 센다 - 늦어지는 지급도
   *       아직 올 것으로 본다.
   * </ul>
   */
  static List<LocalDate> pendingCyclesThisYear(
      TreeMap<LocalDate, BigDecimal> payDays, LocalDate today) {
    int year = today.getYear();
    List<LocalDate> pending = new ArrayList<>();
    for (LocalDate last :
        payDays
            .subMap(
                today.minusYears(1).minusDays(CYCLE_MATCH_DAYS),
                false,
                LocalDate.of(year - 1, 12, 31),
                true)
            .keySet()) {
      LocalDate due = last.plusYears(1);
      LocalDate matchFrom = due.minusDays(CYCLE_MATCH_DAYS);
      LocalDate matchTo =
          due.plusDays(CYCLE_MATCH_DAYS).isAfter(today) ? today : due.plusDays(CYCLE_MATCH_DAYS);
      // 짝을 찾을 구간이 아직 오지 않았으면(matchFrom > 오늘) 받았을 리 없다 - subMap 은 거꾸로 된 구간에 예외를 던진다.
      boolean paidThisYear =
          !matchFrom.isAfter(matchTo) && !payDays.subMap(matchFrom, true, matchTo, true).isEmpty();
      if (!paidThisYear && due.getYear() == year) {
        pending.add(last);
      }
    }
    return pending;
  }

  /** 지급 간격(이웃한 지급일 사이 날 수)의 중앙값이 {@value #MONTHLY_MEDIAN_GAP_DAYS} 일 이하면 달마다 나오는 종목. 한 번뿐이면 아니다. */
  static boolean isMonthlyPayer(TreeMap<LocalDate, BigDecimal> payDays) {
    if (payDays == null || payDays.size() < 2) {
      return false;
    }
    List<Long> gaps = new ArrayList<>();
    LocalDate previous = null;
    for (LocalDate day : payDays.keySet()) {
      if (previous != null) {
        gaps.add(ChronoUnit.DAYS.between(previous, day));
      }
      previous = day;
    }
    Collections.sort(gaps);
    long median = gaps.get(gaps.size() / 2);
    return median <= MONTHLY_MEDIAN_GAP_DAYS;
  }
}
