package net.luversof.api.stock.service.tax;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** 직장가입자 소득월액보험료 셈. 금액은 지어낸 값. */
class HealthInsuranceRuleTest {

  @Test
  void 보수_외_소득이_2천만_원을_넘으면_넘는_몫에_요율을_곱한다() {
    // 2025 귀속 -> 2026 11 월부터, 2026 요율 7.19% · 장기요양 13.14%
    var h =
        HealthInsuranceRule.compute(
            2025,
            new BigDecimal("32000000"),
            new BigDecimal("12000000"),
            new BigDecimal("3000000"));

    assertThat(h.chargeFromYear()).isEqualTo(2026);
    assertThat(h.rateEstimated()).isFalse();
    var all = h.withHigh();
    assertThat(all.financialCounted()).isTrue();
    assertThat(all.nonWageIncome()).isEqualByComparingTo("35000000");
    assertThat(all.excess()).isEqualByComparingTo("15000000");
    // 15,000,000 x 0.0719 / 12 = 89,875
    assertThat(all.monthlyPremium()).isEqualByComparingTo("89875");
    // 89,875 x 0.1314 = 11,809.575 -> 11,809
    assertThat(all.monthlyLongTermCare()).isEqualByComparingTo("11809");
    assertThat(all.annualTotal()).isEqualByComparingTo(String.valueOf((89875 + 11809) * 12));

    var separated = h.withoutHigh();
    assertThat(separated.nonWageIncome()).isEqualByComparingTo("15000000");
    assertThat(separated.monthlyPremium()).isEqualByComparingTo("0");
  }

  @Test
  void 이자_배당이_1천만_원_이하면_보수_외_소득에서_뺀다() {
    var p =
        HealthInsuranceRule.compute(
                2025, new BigDecimal("10000000"), null, new BigDecimal("25000000"))
            .withHigh();

    assertThat(p.financialCounted()).isFalse();
    assertThat(p.nonWageIncome()).isEqualByComparingTo("25000000");
    assertThat(p.excess()).isEqualByComparingTo("5000000");
  }

  @Test
  void 부과가_2027년에_시작되면_건강보험료율은_그대로고_장기요양만_오른다() {
    var h = HealthInsuranceRule.compute(2026, new BigDecimal("32000000"), null, null);

    assertThat(h.chargeFromYear()).isEqualTo(2027);
    assertThat(h.rateEstimated()).isFalse();
    // 12,000,000 x 0.0719 / 12 = 71,900 · 71,900 x 0.1390 = 9,994.1 -> 9,994
    assertThat(h.withHigh().monthlyPremium()).isEqualByComparingTo("71900");
    assertThat(h.withHigh().monthlyLongTermCare()).isEqualByComparingTo("9994");
  }

  @Test
  void 요율이_아직_없는_해는_최근_요율로_어림하고_분리과세분이_없으면_한_경우만_낸다() {
    var h = HealthInsuranceRule.compute(2027, new BigDecimal("1000"), null, null);

    assertThat(h.chargeFromYear()).isEqualTo(2028);
    assertThat(h.rateEstimated()).isTrue();
    assertThat(h.rate()).isEqualByComparingTo("0.0719");
    assertThat(h.withoutHigh()).isNull();
    assertThat(h.withHigh().otherNonWageIncome()).isEqualByComparingTo("0");
    assertThat(HealthInsuranceRule.compute(2021, BigDecimal.ONE, null, null)).isNull();
  }
}
