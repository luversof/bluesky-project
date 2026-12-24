package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthTotal;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.StatsView;

/** 통계 · 자산의 기간 · 현금흐름 칸 · 순자산 계산 · 표시 도우미. 금액은 지어낸 값. */
class BookkeepingAnalysisTest {

  static final YearMonth NOV = YearMonth.of(2026, 11);

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  @Test
  void currentMonthFollowsMonthStartDay() {
    assertThat(Period.monthOf(LocalDate.of(2026, 10, 25), 25)).isEqualTo(NOV);
    assertThat(Period.monthOf(LocalDate.of(2026, 10, 24), 25)).isEqualTo(YearMonth.of(2026, 10));
    assertThat(Period.monthOf(LocalDate.of(2026, 10, 31), 1)).isEqualTo(YearMonth.of(2026, 10));
  }

  @Test
  void bucketsGroupByUnitAndShiftKeepsLength() {
    var p =
        new Period("custom", YearMonth.of(2025, 11), YearMonth.of(2026, 4), Period.Unit.QUARTER);
    assertThat(p.buckets()).containsExactly("2025 Q4", "2026 Q1", "2026 Q2");
    assertThat(range(p.previous())).isEqualTo("2025-05~2025-10 QUARTER");
  }

  @Test
  void flowRowsSumPerBucketWithCumulativeNet() {
    var p = new Period("custom", YearMonth.of(2025, 12), YearMonth.of(2026, 2), Period.Unit.YEAR);
    var rows =
        StatsView.flowRows(
            List.of(
                total(YearMonth.of(2025, 11), "999", "0"), // 기간 밖
                total(YearMonth.of(2025, 12), "100", "40"),
                total(YearMonth.of(2026, 1), "100", "150"),
                total(YearMonth.of(2026, 2), "0", "10")),
            p);
    assertThat(rows)
        .extracting(r -> r.label() + " " + r.income() + "/" + r.expense() + " " + r.cumulative())
        .containsExactly("2025 100/40 60", "2026 100/160 0");
    assertThat(rows.get(0).savingsRate()).isEqualByComparingTo("60.0");
    var sum = StatsView.flowTotal(rows, "합계");
    assertThat(sum.net()).isEqualByComparingTo("0");
    assertThat(StatsView.change(new BigDecimal("150"), new BigDecimal("100")))
        .isEqualByComparingTo("50.0");
    assertThat(StatsView.change(BigDecimal.ONE, BigDecimal.ZERO)).isNull();
  }

  @Test
  void shortAmountKeepsCentsOfSmallAmounts() {
    var texts =
        java.util.stream.Stream.of("0.01", "3.50", "99.99", "0", "-7")
            .map(v ->
                net.luversof.web.gate.bookkeeping.support.BookkeepingView.shortAmount(
                    new java.math.BigDecimal(v)));
    assertThat(texts).containsExactly("0.01", "3.5", "99.99", "0", "-7");
  }

  @Test
  void shortAmountForNarrowCalendarCells() {
    org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.KOREAN);
    assertThat(
            net.luversof.web.gate.bookkeeping.support.BookkeepingView.shortAmount(
                new BigDecimal("3456789")))
        .isEqualTo("346만");
    assertThat(
            net.luversof.web.gate.bookkeeping.support.BookkeepingView.shortAmount(
                new BigDecimal("123456789")))
        .isEqualTo("1억");
    assertThat(
            net.luversof.web.gate.bookkeeping.support.BookkeepingView.shortAmount(
                new BigDecimal("217")))
        .isEqualTo("217");
    // 반올림이 다음 단위에 닿으면 그 단위로 적는다("10천" 이 아니라 "1만")
    for (var c :
        java.util.Map.of("9800", "1만", "-9800", "-1만", "99996000", "1억", "0", "0").entrySet()) {
      assertThat(
              net.luversof.web.gate.bookkeeping.support.BookkeepingView.shortAmount(
                  new BigDecimal(c.getKey())))
          .isEqualTo(c.getValue());
    }
  }

  @Test
  void netWorthLeavesCardsOut() {
    var cash = asset("현금", net.luversof.web.gate.bookkeeping.constant.AssetKind.CASH, "KRW");
    var check = asset("체크", net.luversof.web.gate.bookkeeping.constant.AssetKind.DEBIT_CARD, "KRW");
    // 신용카드 잔액은 결제일 전 사용분 - 월말 · 연말 칸에 다음 달 결제분이 부채로 끼지 않게 뺀다
    var credit =
        asset("신용", net.luversof.web.gate.bookkeeping.constant.AssetKind.CREDIT_CARD, "KRW");
    var r =
        net.luversof.web.gate.bookkeeping.support.NetWorthView.of(
            List.of(bal(NOV, cash, "200"), bal(NOV, check, "-80"), bal(NOV, credit, "-50")),
            List.of(cash, check, credit),
            "KRW",
            Map.of(),
            new Period("custom", NOV, NOV, Period.Unit.MONTH));
    assertThat(r.net()).isEqualByComparingTo("200");
    assertThat(r.liabilities()).isZero();
    assertThat(r.rows()).extracting(row -> row.asset().name()).containsExactly("현금");
  }

  @Test
  void netWorthStacksKindsAndConvertsPerMonth() {
    var cash = asset("현금", net.luversof.web.gate.bookkeeping.constant.AssetKind.CASH, "KRW");
    var card = asset("대출", net.luversof.web.gate.bookkeeping.constant.AssetKind.LOAN, "KRW");
    var usd = asset("달러", net.luversof.web.gate.bookkeeping.constant.AssetKind.BANK, "USD");
    var sep = YearMonth.of(2026, 9);
    var oct = YearMonth.of(2026, 10);
    var balances =
        List.of(
            bal(sep, cash, "100"),
            bal(oct, cash, "150"),
            bal(NOV, cash, "200"),
            bal(sep, card, "0"),
            bal(oct, card, "-30"),
            bal(NOV, card, "-50"),
            bal(sep, usd, "1"),
            bal(oct, usd, "1"),
            bal(NOV, usd, "2"));
    var rates =
        Map.of(
            sep, Map.of("USD", new BigDecimal("1000")), NOV, Map.of("USD", new BigDecimal("1000")));
    var period = new Period("custom", oct, NOV, Period.Unit.MONTH);
    var r =
        net.luversof.web.gate.bookkeeping.support.NetWorthView.of(
            balances, List.of(cash, card, usd), "KRW", rates, period);
    assertThat(r.points())
        .extracting(p -> p.label() + " " + p.net().stripTrailingZeros().toPlainString())
        .containsExactly("2026-10 120", "2026-11 2150"); // 10월은 USD 환율이 없어 빠짐
    assertThat(r.missing()).containsExactly("USD 2026-10");
    assertThat(r.assets()).isEqualByComparingTo("2200");
    assertThat(r.liabilities()).isEqualByComparingTo("-50");
    assertThat(r.netChange()).isEqualByComparingTo("1050"); // 시작 = 9월 끝 1100
    assertThat(r.rows())
        .extracting(row ->
            row.asset().name()
                + " "
                + row.start().toPlainString()
                + "->"
                + row.end().toPlainString())
        .containsExactly("현금 100->200", "대출 0->-50", "달러 1->2");
  }

  static net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset asset(
      String name, net.luversof.web.gate.bookkeeping.constant.AssetKind kind, String currency) {
    return new net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset(
        java.util.UUID.randomUUID(),
        BookkeepingScreenTest.BOOK,
        kind,
        name,
        currency,
        BigDecimal.ZERO,
        null,
        null,
        0,
        false);
  }

  static net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.AssetMonthBalance bal(
      YearMonth m, net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset a, String v) {
    return new net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.AssetMonthBalance(
        m, a.id(), new BigDecimal(v));
  }

  @Test
  void sparklineSkipsShortSeriesAndDrawsFlatInTheMiddle() {
    assertThat(net.luversof.web.gate.util.Sparkline.points(List.of(BigDecimal.ONE))).isNull();
    assertThat(net.luversof.web.gate.util.Sparkline.points(List.of(BigDecimal.ONE, BigDecimal.ONE)))
        .isEqualTo("0.0,9.0 64.0,9.0");
    assertThat(
            net.luversof.web.gate.util.Sparkline.points(
                List.of(new BigDecimal("2"), BigDecimal.ZERO)))
        .isEqualTo("0.0,1.0 64.0,17.0");
    assertThat(
            net.luversof.web.gate.util.Sparkline.direction(
                List.of(new BigDecimal("2"), BigDecimal.ZERO)))
        .isNegative();
  }

  static MonthTotal total(YearMonth m, String income, String expense) {
    return new MonthTotal(m, "KRW", new BigDecimal(income), new BigDecimal(expense));
  }

  static String range(Period p) {
    return p.start() + "~" + p.end() + " " + p.unit();
  }
}
