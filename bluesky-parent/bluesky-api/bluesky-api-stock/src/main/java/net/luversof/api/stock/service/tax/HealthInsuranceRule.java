package net.luversof.api.stock.service.tax;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.TreeMap;

import net.luversof.api.stock.web.dto.response.DividendTaxReport.HealthInsurance;
import net.luversof.api.stock.web.dto.response.DividendTaxReport.Premium;

/**
 * 직장가입자 소득월액보험료(보수 외 소득에 붙는 건강보험료) 셈.
 *
 * <ul>
 *   <li>보수 외 소득이 연 2천만 원을 넘으면 넘는 몫 &divide; 12 x 건강보험료율, 전액 본인 부담.
 *   <li>이자 · 배당 합이 1천만 원 이하면 보수 외 소득에 넣지 않는다(넘으면 전액).
 *   <li>귀속연도 소득은 다음 해 11 월부터 1 년 동안 부과된다. 요율은 부과가 시작되는 해의 것을 쓰고, 아직 고시 전이면 가장 최근 요율로 어림한다.
 *   <li>장기요양보험료는 건강보험료 x 장기요양 비율.
 * </ul>
 *
 * <p>shortcut: 소득월액보험료 상한(2026 월 4,591,740 원)과 10 원 미만 절사, 근로 · 연금소득 50% 반영은 넣지 않았다 - 배당 위주 입력이라 닿지
 * 않는다. 사업 · 임대 소득이 큰 사용자가 생기면 넣는다.
 */
public final class HealthInsuranceRule {

  public static final BigDecimal THRESHOLD = new BigDecimal("20000000");

  /** 이자 · 배당 합이 이 금액 이하면 보수 외 소득에서 뺀다. */
  public static final BigDecimal FINANCIAL_FLOOR = new BigDecimal("10000000");

  /** 해 -&gt; {건강보험료율, 장기요양 비율}(보건복지부 고시). */
  private static final TreeMap<Integer, BigDecimal[]> RATES =
      new TreeMap<>(
          Map.of(
              2023, new BigDecimal[] {new BigDecimal("0.0709"), new BigDecimal("0.1281")},
              2024, new BigDecimal[] {new BigDecimal("0.0709"), new BigDecimal("0.1295")},
              2025, new BigDecimal[] {new BigDecimal("0.0709"), new BigDecimal("0.1295")},
              2026, new BigDecimal[] {new BigDecimal("0.0719"), new BigDecimal("0.1314")},
              2027, new BigDecimal[] {new BigDecimal("0.0719"), new BigDecimal("0.1390")}));

  private HealthInsuranceRule() {}

  /**
   * 귀속연도 하나의 소득월액보험료.
   *
   * @param financialWithHigh 이자 · 배당 합(고배당기업 배당 포함)
   * @param financialWithoutHigh 고배당기업 분리과세분을 뺀 이자 · 배당 합(분리과세할 고배당 배당이 없으면 null)
   * @param otherNonWageIncome 이자 · 배당 말고 보수 외 소득(사업 · 임대 등, null = 모름 - 0 으로 센다)
   */
  public static HealthInsurance compute(
      int year,
      BigDecimal financialWithHigh,
      BigDecimal financialWithoutHigh,
      BigDecimal otherNonWageIncome) {
    int chargeFrom = year + 1;
    Map.Entry<Integer, BigDecimal[]> rate = RATES.floorEntry(chargeFrom);
    if (rate == null) {
      return null;
    }
    BigDecimal other = otherNonWageIncome == null ? BigDecimal.ZERO : otherNonWageIncome;
    return new HealthInsurance(
        chargeFrom,
        rate.getValue()[0],
        rate.getValue()[1],
        rate.getKey() != chargeFrom,
        premium(financialWithHigh, other, rate.getValue()),
        financialWithoutHigh == null
            ? null
            : premium(financialWithoutHigh, other, rate.getValue()));
  }

  static Premium premium(BigDecimal financial, BigDecimal other, BigDecimal[] rate) {
    boolean counted = financial.compareTo(FINANCIAL_FLOOR) > 0;
    BigDecimal nonWage = (counted ? financial : BigDecimal.ZERO).add(other);
    BigDecimal excess = nonWage.subtract(THRESHOLD).max(BigDecimal.ZERO);
    BigDecimal monthly =
        excess.multiply(rate[0]).divide(BigDecimal.valueOf(12), 0, RoundingMode.FLOOR);
    BigDecimal longTermCare = TaxRuleTable.floor(monthly.multiply(rate[1]));
    return new Premium(
        financial,
        counted,
        other,
        nonWage,
        excess,
        monthly,
        longTermCare,
        monthly.add(longTermCare).multiply(BigDecimal.valueOf(12)));
  }
}
