package net.luversof.web.gate.stock.dto.view;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import net.luversof.web.gate.stock.util.StockAmountUtil;

/**
 * 배당 내역 위의 '올해 금융소득 종합과세 기준' &mdash; 올해 받은 과세 대상 배당이 2,000 만 원에 얼마나 다가갔는지(2026-10-20 자율 개선).
 *
 * <p>합은 과세 계좌(ISA · 연금 같은 과세이연 계좌 제외)의 <b>과세표준</b>이다 &mdash; 세전 금액이 아니다. 리츠 · 인프라 분배금처럼 9.9% 분리과세로
 * 끝나는 부분과 비과세 분배금은 과세표준에 들지 않아 종합과세 합산에서도 빠진다(실측 2026-10-20: 한 ETF 세전 N 원 중 과세표준 N 원, 세금 N 원 = 세전의
 * 9.8%).
 *
 * <p>연말 예상 = 지금까지 + 앞으로 더 받을 것. 더 받을 것은 종목마다 나눠 셈한다(2026-10-20 검토 반영) &mdash; 과세 계좌의 과세표준은 덩어리다(실측:
 * 한 종목 분기 배당이 4 · 5 · 8 · 11 월에 한 번에 190 ~ N 만 원, 나머지 월배당 ETF 는 달마다 수천 ~ 수십만 원). 최근 90 일 하루 평균 하나로
 * 늘리면 8 월 덩어리를 날마다 받는 돈처럼 키우고 11 월 덩어리는 놓친다.
 *
 * <ul>
 *   <li><b>달마다 나오는 종목</b>(지급 간격 중앙값 45 일 이하): 종목마다 최근 {@code recentWindowDays} 일의 한 달 평균 &times; 올해
 *       남은 지급 횟수. 하루 평균 &times; 남은 날로 세면 12 월분을 다 받은 뒤에도 며칠 치가 붙어, 같은 화면의 "이번 달 남은 예정 0 원" 과
 *       어긋났다(2026-12-24). 그만둔 종목은 최근 합이 0 이라 저절로 빠진다.
 *   <li><b>분기 · 연 배당 종목</b>: 작년 오늘 뒤 ~ 12 월 31 일의 차례마다 그때 받은 금액을 요즘 수량으로 바꿔 더한다.
 * </ul>
 *
 * <p>둘 다 과세 계좌에 지금 들고 있는 종목만 센다(판 종목은 앞으로 안 나온다). 보유를 못 읽으면 빼지 않는다.
 *
 * @param year 올해(서버 존)
 * @param asOf 기준일(오늘)
 * @param ytdTaxable 올해 1 월 1 일 ~ 오늘 지급분의 과세표준 합(과세 계좌)
 * @param unknownTaxableCount 그 기간 과세 계좌 배당 중 과세표준이 비어 합에 못 넣은 건수 &mdash; 0 이 아니면 합이 모자랄 수 있다
 * @param lastYearTaxable 작년 한 해의 같은 합(비교용, 과세표준이 빈 작년 행은 빠진다 - 0 이면 화면에 안 적는다)
 * @param threshold 기준 금액(2,000 만 원)
 * @param recentWindowDays 연말 예상에 쓴 최근 기간(일)
 * @param monthlyRest 달마다 나오는 종목의 올해 남은 예상(원)
 * @param monthlyCount 그 예상에 든 지급 횟수(종목별 남은 달의 합)
 * @param remainingDays 오늘 다음 날부터 12 월 31 일까지 남은 날
 * @param periodicRest 분기 · 연 배당 종목의 올해 남은 예상(원)
 * @param periodicCount 그 예상에 든 지급 횟수(작년 같은 때 기준)
 * @param separationApplied 지금까지 합과 예상이 고배당 분리과세 신청 기준이다(신청이 유리할 때)
 * @param projectedIfSeparated 아직 신청 기준이 아닐 때, 분리과세를 신청했다면의 연말 예상. 고배당기업 종목이 없으면 null
 * @param ytdIfNotSeparated 신청 기준일 때, 신청하지 않았다면의 지금까지 합. 신청 기준이 아니면 null
 * @param lastYearIfNotSeparated 작년 합이 신청 기준일 때, 신청하지 않았다면의 작년 합. 아니면 null
 * @param otherFinancialIncome 지금까지 합에 더한, 신고 자료에 넣은 앱 밖 금융소득. 넣지 않았으면 null
 */
public record FinancialIncomeThresholdView(
    int year,
    LocalDate asOf,
    BigDecimal ytdTaxable,
    long unknownTaxableCount,
    BigDecimal lastYearTaxable,
    BigDecimal threshold,
    int recentWindowDays,
    BigDecimal monthlyRest,
    int monthlyCount,
    long remainingDays,
    BigDecimal periodicRest,
    int periodicCount,
    boolean separationApplied,
    BigDecimal projectedIfSeparated,
    BigDecimal ytdIfNotSeparated,
    BigDecimal lastYearIfNotSeparated,
    BigDecimal otherFinancialIncome) {

  /**
   * 지금까지 합 · 빈 과세금액 수 · 작년 합을 종소세 신고 자료(api-stock)의 판정 금액으로 바꾼 사본(2026-11-28). 판정 금액은 신고 자료 화면과 같은
   * 수다 - 앱 밖 금융소득을 넣었으면 그것까지, 고배당 분리과세가 유리하면 그 기준.
   */
  public FinancialIncomeThresholdView withJudgement(
      BigDecimal ytd,
      long unknown,
      BigDecimal lastYear,
      boolean separation,
      BigDecimal projectedIfSeparated,
      BigDecimal ytdIfNotSeparated,
      BigDecimal lastYearIfNotSeparated,
      BigDecimal otherFinancialIncome) {
    return new FinancialIncomeThresholdView(
        year,
        asOf,
        ytd,
        unknown,
        lastYear,
        threshold,
        recentWindowDays,
        monthlyRest,
        monthlyCount,
        remainingDays,
        periodicRest,
        periodicCount,
        separation,
        projectedIfSeparated,
        ytdIfNotSeparated,
        lastYearIfNotSeparated,
        otherFinancialIncome);
  }

  /** 이 달부터는 작년 몫 종합소득세 신고(5월)가 끝났다. */
  public static final int FILING_DONE_MONTH = 6;

  /**
   * 작년 배당을 올해 5월에 신고해야 하는가. 새해가 되면 올해 합이 0 으로 돌아가 신고 · 신청이 필요하다는 말이 정작 신고철 앞에서 사라졌다(2026-12-25).
   */
  public boolean lastYearFilingDue() {
    return asOf.getMonthValue() < FILING_DONE_MONTH
        && (over(lastYearTaxable) || over(lastYearIfNotSeparated));
  }

  private boolean over(BigDecimal amount) {
    return amount != null && amount.compareTo(threshold) > 0;
  }

  /** 분리과세를 신청하지 않으면 지금까지 받은 것만으로 기준을 넘는가 - 신청을 잊으면 안 되는 해. */
  public boolean exceededIfNotSeparated() {
    return over(ytdIfNotSeparated);
  }

  /** 금융소득 종합과세 기준 금액(이자 · 배당 합 2,000 만 원 초과분이 다른 소득과 합산된다). */
  public static final BigDecimal THRESHOLD = new BigDecimal("20000000");

  /** 기준까지 남은 금액(넘었으면 0). */
  public BigDecimal remaining() {
    BigDecimal left = threshold.subtract(ytdTaxable);
    return left.signum() > 0 ? left : BigDecimal.ZERO;
  }

  /** 기준을 넘은 금액(넘지 않았으면 0). */
  public BigDecimal over() {
    BigDecimal over = ytdTaxable.subtract(threshold);
    return over.signum() > 0 ? over : BigDecimal.ZERO;
  }

  /** 기준을 넘었는가(같으면 넘지 않았다 - 초과분이 합산된다). */
  public boolean exceeded() {
    return ytdTaxable.compareTo(threshold) > 0;
  }

  /** 기준 대비 비율(%), 소수 첫째 자리. */
  public BigDecimal usedPct() {
    return pctOf(ytdTaxable);
  }

  /** 막대 너비(0~100). */
  public int usedBarPct() {
    return Math.max(0, Math.min(100, usedPct().setScale(0, RoundingMode.DOWN).intValue()));
  }

  /** 연말 예상 막대 끝(0~100). 지금까지 막대 뒤에 옅게 이어 그린다(2026-10-28 - 예전엔 예상이 글자로만 있었다). */
  public int projectedBarPct() {
    return Math.max(0, Math.min(100, projectedPct().setScale(0, RoundingMode.DOWN).intValue()));
  }

  /** 연말까지 더 받을 것으로 보는 과세표준 = 달마다 나오는 종목 + 분기 · 연 배당 종목. */
  public BigDecimal projectedRest() {
    if (remainingDays <= 0) {
      return BigDecimal.ZERO;
    }
    return monthlyRest.add(periodicRest == null ? BigDecimal.ZERO : periodicRest);
  }

  /** 연말 예상 합 = 지금까지 + 더 받을 예상. */
  public BigDecimal projectedYearEnd() {
    return ytdTaxable.add(projectedRest());
  }

  /** 연말 예상의 기준 대비 비율(%). */
  public BigDecimal projectedPct() {
    return pctOf(projectedYearEnd());
  }

  /** 지금은 아래인데 연말 예상이 기준을 넘는가. */
  public boolean projectedToExceed() {
    return !exceeded() && projectedYearEnd().compareTo(threshold) > 0;
  }

  private BigDecimal pctOf(BigDecimal value) {
    return StockAmountUtil.nz(StockAmountUtil.percentOrNull(value, threshold, 1));
  }
}
