package net.luversof.web.gate.stock.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.dto.response.DividendTaxReport;
import net.luversof.web.gate.stock.dto.response.DividendTaxReport.Scenario;
import net.luversof.web.gate.stock.dto.view.FinancialIncomeThresholdView;

/** 종소세 신고 자료 구역의 귀속연도 선택과, 금융소득 기준 카드가 신고 자료의 판정 금액을 쓰는지. 수치는 지어낸 값. */
class DividendTaxReportViewTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 28);

  @Test
  void 귀속연도를_안_고르면_신고철까지는_직전_해_유월부터는_올해다() {
    assertThat(DividendTaxReportSupport.resolveYear(null, LocalDate.of(2027, 1, 1)))
        .isEqualTo(2026);
    assertThat(DividendTaxReportSupport.resolveYear(null, LocalDate.of(2027, 5, 31)))
        .isEqualTo(2026);
    assertThat(DividendTaxReportSupport.resolveYear(null, LocalDate.of(2027, 6, 1)))
        .isEqualTo(2027);
    assertThat(DividendTaxReportSupport.resolveYear(null, TODAY)).isEqualTo(2026);
  }

  @Test
  void 고른_귀속연도는_그대로이고_범위_밖이면_지금_볼_해다() {
    assertThat(DividendTaxReportSupport.resolveYear(2025, TODAY)).isEqualTo(2025);
    assertThat(DividendTaxReportSupport.resolveYear(2023, TODAY)).isEqualTo(2023);
    assertThat(DividendTaxReportSupport.resolveYear(2022, TODAY)).isEqualTo(2026);
    assertThat(DividendTaxReportSupport.resolveYear(2027, TODAY)).isEqualTo(2026);
  }

  private static Scenario scenario(String financial) {
    return new Scenario(
        new BigDecimal(financial),
        false,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        null,
        null,
        null,
        false,
        null);
  }

  private static DividendTaxReport report(String recommendation, Scenario without, Scenario with) {
    return new DividendTaxReport(
        2026,
        true,
        true,
        true,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        null,
        null,
        2,
        without,
        with,
        recommendation,
        List.of(),
        null,
        null);
  }

  private static FinancialIncomeThresholdView view() {
    return new FinancialIncomeThresholdView(
        2026,
        TODAY,
        new BigDecimal("100"),
        0,
        new BigDecimal("200"),
        FinancialIncomeThresholdView.THRESHOLD,
        90,
        BigDecimal.ZERO,
        0,
        33,
        BigDecimal.ZERO,
        0,
        false,
        null,
        null,
        null,
        null);
  }

  @Test
  void 분리과세가_유리하면_카드는_신청_기준_판정_금액을_쓴다() {
    FinancialIncomeThresholdView result =
        FinancialIncomeThresholdSupport.applyJudgement(
            view(),
            null,
            report("WITH", scenario("30000000"), scenario("12000000")),
            report("WITHOUT", scenario("9000000"), null));

    assertThat(result.ytdTaxable()).isEqualByComparingTo("12000000");
    assertThat(result.lastYearTaxable()).isEqualByComparingTo("9000000");
    assertThat(result.unknownTaxableCount()).isEqualTo(2);
    assertThat(result.separationApplied()).isTrue();
    assertThat(result.ytdIfNotSeparated()).isEqualByComparingTo("30000000");
    assertThat(result.exceededIfNotSeparated()).as("신청을 잊으면 기준을 넘는다").isTrue();
  }

  @Test
  void 작년에_신청_기준이었으면_신청하지_않았을_때의_작년_합도_싣는다() {
    FinancialIncomeThresholdView result =
        FinancialIncomeThresholdSupport.applyJudgement(
            view(),
            null,
            report("NONE_NEEDED", scenario("100"), null),
            report("WITH", scenario("31000000"), scenario("9000000")));

    assertThat(result.lastYearTaxable()).isEqualByComparingTo("9000000");
    assertThat(result.lastYearIfNotSeparated()).isEqualByComparingTo("31000000");
    assertThat(result.lastYearFilingDue()).as("11월에는 작년 신고가 끝났다").isFalse();
  }

  private static Scenario taxed(String additionalTotalTax) {
    return new Scenario(
        new BigDecimal("30000000"),
        true,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        null,
        null,
        additionalTotalTax == null ? null : new BigDecimal(additionalTotalTax),
        false,
        null);
  }

  @Test
  void 신청이_유리할_때만_덜_내는_세금을_센다() {
    assertThat(report("WITH", taxed("1500000"), taxed("400000")).separationSaving())
        .isEqualByComparingTo("1100000");
    assertThat(report("WITH", taxed(null), taxed("400000")).separationSaving())
        .as("다른 소득을 몰라 계산할 수 없다")
        .isNull();
    assertThat(report("WITHOUT", taxed("400000"), taxed("1500000")).separationSaving()).isNull();
    assertThat(report("NONE_NEEDED", taxed("0"), null).separationSaving()).isNull();
  }

  @Test
  void 신청하지_않아도_기준_아래면_넘는다고_하지_않는다() {
    FinancialIncomeThresholdView result =
        FinancialIncomeThresholdSupport.applyJudgement(
            view(), null, report("WITH", scenario("15000000"), scenario("9000000")), null);

    assertThat(result.exceededIfNotSeparated()).isFalse();
  }

  /** 지금까지는 분리과세 신청 기준인데 더 받을 예상에는 고배당기업 배당이 들어 있어 더할 수 없는 두 수였다(2026-12-24). */
  @Test
  void 더_받을_예상도_지금까지와_같은_기준이다() {
    FinancialIncomeThresholdView all = rest("21000000");
    FinancialIncomeThresholdView separated = rest("1000000");

    FinancialIncomeThresholdView applied =
        FinancialIncomeThresholdSupport.applyJudgement(
            all, separated, report("WITH", scenario("30000000"), scenario("12000000")), null);
    assertThat(applied.projectedYearEnd()).isEqualByComparingTo("13000000");
    assertThat(applied.projectedIfSeparated()).isNull();

    FinancialIncomeThresholdView notYet =
        FinancialIncomeThresholdSupport.applyJudgement(
            all, separated, report("NONE_NEEDED", scenario("3000000"), scenario("500000")), null);
    assertThat(notYet.projectedYearEnd()).isEqualByComparingTo("24000000");
    assertThat(notYet.projectedIfSeparated()).isEqualByComparingTo("1500000");
  }

  private static FinancialIncomeThresholdView rest(String periodicRest) {
    return new FinancialIncomeThresholdView(
        2026,
        TODAY,
        BigDecimal.ZERO,
        0,
        BigDecimal.ZERO,
        FinancialIncomeThresholdView.THRESHOLD,
        90,
        BigDecimal.ZERO,
        0,
        33,
        new BigDecimal(periodicRest),
        1,
        false,
        null,
        null,
        null,
        null);
  }

  @Test
  void 종목별_구성은_계좌를_합치고_과세이연은_빼고_대상_먼저_큰_차례다() {
    java.util.UUID a1 = java.util.UUID.randomUUID();
    java.util.UUID a2 = java.util.UUID.randomUUID();
    java.util.UUID etf = java.util.UUID.randomUUID();
    java.util.UUID stock = java.util.UUID.randomUUID();
    var rows =
        List.of(
            new DividendTaxReport.Row(
                a1,
                etf,
                "가상 ETF",
                "GENERAL",
                BigDecimal.TEN,
                new BigDecimal("500"),
                null,
                1,
                false),
            new DividendTaxReport.Row(
                a1,
                stock,
                "가상전자",
                "HIGH_DIVIDEND",
                BigDecimal.TEN,
                new BigDecimal("100"),
                null,
                1,
                true),
            new DividendTaxReport.Row(
                a2,
                stock,
                "가상전자",
                "HIGH_DIVIDEND",
                BigDecimal.TEN,
                new BigDecimal("50"),
                null,
                1,
                true),
            new DividendTaxReport.Row(
                a2, etf, "가상 ETF", "DEFERRED", BigDecimal.TEN, null, null, 1, false));
    var report =
        new DividendTaxReport(
            2026,
            false,
            true,
            true,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            null,
            null,
            0,
            scenario("0"),
            null,
            null,
            rows,
            null,
            null);

    assertThat(report.taxableStocks())
        .extracting(
            DividendTaxReport.StockTotal::stockItemName,
            s -> s.taxableAmount().intValue(),
            DividendTaxReport.StockTotal::grossUpEligible)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("가상전자", 150, true),
            org.assertj.core.groups.Tuple.tuple("가상 ETF", 500, false));
  }

  @Test
  void 신고_자료가_없으면_직접_더한_값을_그대로_둔다() {
    FinancialIncomeThresholdView result =
        FinancialIncomeThresholdSupport.applyJudgement(view(), null, null, null);

    assertThat(result.ytdTaxable()).isEqualByComparingTo("100");
    assertThat(result.separationApplied()).isFalse();
  }

  @Test
  void 신청_안_함이면_신청_안_함_기준이고_작년_자료가_없으면_작년_값을_둔다() {
    FinancialIncomeThresholdView result =
        FinancialIncomeThresholdSupport.applyJudgement(
            view(), null, report("WITHOUT", scenario("25000000"), scenario("10000000")), null);

    assertThat(result.ytdTaxable()).isEqualByComparingTo("25000000");
    assertThat(result.lastYearTaxable()).isEqualByComparingTo("200");
    assertThat(result.separationApplied()).isFalse();
  }
}
