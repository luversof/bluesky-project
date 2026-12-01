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

import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.CashflowPage;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.EntryForm;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.OverviewPage;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthTotal;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.StatsView;

/** 분석 화면 공통 기간 · 현금흐름 칸 · 수입 · 지출 / 개요 렌더. 금액은 지어낸 값. */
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
  void presetsResolveFromCurrentBookMonth() {
    assertThat(range(Period.of("last3", null, null, null, NOV, "thisMonth")))
        .isEqualTo("2026-09~2026-11 MONTH");
    assertThat(range(Period.of("thisYear", null, null, "QUARTER", NOV, "thisMonth")))
        .isEqualTo("2026-01~2026-11 QUARTER");
    assertThat(range(Period.of("lastYear", null, null, null, NOV, "thisMonth")))
        .isEqualTo("2025-01~2025-12 MONTH");
    assertThat(range(Period.of(null, null, null, null, NOV, "last12"))) // 파라미터 없음
        .isEqualTo("2025-12~2026-11 MONTH");
    assertThat(range(Period.of("nope", null, null, "nope", NOV, "last12")))
        .isEqualTo("2025-12~2026-11 MONTH");
    // 직접: 거꾸로 넣으면 뒤집고, 240개월을 넘으면 끝에서 자른다
    assertThat(range(Period.of("custom", "2026-03", "2025-01", "YEAR", NOV, "thisMonth")))
        .isEqualTo("2025-01~2026-03 YEAR");
    assertThat(Period.of("custom", "1990-01", "2026-11", null, NOV, "thisMonth").months())
        .isEqualTo(240);
    // 직접인데 값이 틀리면 fallback
    assertThat(Period.of("custom", "x", null, null, NOV, "thisMonth").preset())
        .isEqualTo("thisMonth");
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
    assertThat(range(p.yearAgo())).isEqualTo("2024-11~2025-04 QUARTER");
    assertThat(p.href("/x", "currency", "FX", "parent", null))
        .isEqualTo("/x?preset=custom&start=2025-11&end=2026-04&unit=QUARTER&currency=FX");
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
  void cashflowPageRendersCardsChartAndPriorColumns() {
    var p = new Period("last3", YearMonth.of(2026, 9), NOV, Period.Unit.MONTH);
    var rows =
        StatsView.flowRows(
            List.of(total(YearMonth.of(2026, 9), "1000", "400"), total(NOV, "500", "700")), p);
    var prior =
        StatsView.flowRows(List.of(total(YearMonth.of(2025, 9), "800", "300")), p.yearAgo());
    var page =
        new CashflowPage(
            BookkeepingScreenTest.book(),
            p,
            "KRW",
            List.of("KRW"),
            rows,
            StatsView.flowTotal(rows, "합계"),
            true,
            prior,
            StatsView.flowTotal(prior, "합계"),
            null);
    var html = BookkeepingScreenTest.render("bookkeeping/cashflow.jte", Map.of("page", page));
    assertThat(html).contains("<title>우리집 수입 · 지출 · Bluesky 가계부</title>");
    assertThat(html).contains("저축률").contains("26.7%"); // (1500-1100)/1500
    assertThat(html).contains("전년 수입").contains(">2026-10</th>");
    assertThat(html).contains("data-bk-chart=\"bar\"").contains("dashed");
    assertThat(html).contains("compare=true"); // 기간을 바꿔도 비교를 유지
    assertThat(html).contains("/js/vendor/chart.umd.min.js").contains("/js/stock-charts.js");
  }

  @Test
  void overviewRendersKpiTopAndRecent() {
    var p = new Period("last12", NOV.minusMonths(11), NOV, Period.Unit.MONTH);
    var trend =
        StatsView.flowRows(
            List.of(total(NOV.minusMonths(1), "3000", "1000"), total(NOV, "3000", "2000")), p);
    var food = BookkeepingScreenTest.FOOD;
    var top =
        StatsView.slices(
            List.of(
                new net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.CategoryTotal(
                    food.id(), food.kind(), "KRW", new BigDecimal("2000"))),
            List.of(food),
            "KRW",
            food.kind(),
            null);
    var entry =
        BookkeepingScreenTest.entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "2000",
            null,
            BookkeepingScreenTest.CASH.id(),
            null,
            food.id(),
            "점심");
    var page = BookkeepingScreenTest.page(List.of(entry), List.of(), EntryForm.closed());
    var overview =
        new OverviewPage(
            "KRW",
            trend.get(trend.size() - 1),
            trend.get(trend.size() - 2),
            trend,
            "KRW",
            top,
            Map.of(food.id(), new BigDecimal("1000")),
            false,
            List.of(entry),
            List.of());
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/overview.jte", Map.of("page", page, "overview", overview));
    assertThat(html).contains("<title>우리집 개요 · Bluesky 가계부</title>");
    assertThat(html).contains("33.3%"); // 저축률 (3000-2000)/3000
    assertThat(html).contains("+100.0%"); // 식비 지난달 1000 → 2000
    assertThat(html).contains("점심").contains("11.3");
    assertThat(html).contains("aria-current=\"page\"").contains("/cashflow");
  }

  @Test
  void bookListHasSidebarWithBooks() {
    var summary =
        new net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary(
            BookkeepingScreenTest.book(),
            net.luversof.web.gate.bookkeeping.constant.BookRole.OWNER);
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/index.jte",
            Map.of("books", List.of(summary), "currencies", List.of("KRW")));
    assertThat(html).contains("stock-sidebar").contains("nav class=\"dock");
    // 가계부 안과 같은 전체 메뉴(첫 가계부 기준)
    assertThat(html)
        .contains("href=\"/bookkeeping/" + BookkeepingScreenTest.BOOK + "/overview\"")
        .contains("href=\"/bookkeeping/" + BookkeepingScreenTest.BOOK + "/cashflow\"");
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
  }

  static MonthTotal total(YearMonth m, String income, String expense) {
    return new MonthTotal(m, "KRW", new BigDecimal(income), new BigDecimal(expense));
  }

  static String range(Period p) {
    return p.start() + "~" + p.end() + " " + p.unit();
  }
}
