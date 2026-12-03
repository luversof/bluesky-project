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
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.AnalysisPage;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.Filter;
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
  void analysisPageRendersCardsChartAndPriorColumns() {
    var p = new Period("last3", YearMonth.of(2026, 9), NOV, Period.Unit.MONTH);
    var rows =
        StatsView.flowRows(
            List.of(total(YearMonth.of(2026, 9), "1000", "400"), total(NOV, "500", "700")), p);
    var prior =
        StatsView.flowRows(List.of(total(YearMonth.of(2025, 9), "800", "300")), p.yearAgo());
    var page =
        analysis(
            p,
            new Filter(BookkeepingScreenTest.CASH.id(), null, "점심"),
            rows,
            true,
            prior,
            null,
            List.of());
    var html = BookkeepingScreenTest.render("bookkeeping/analysis.jte", Map.of("page", page));
    assertThat(html).contains("<title>우리집 분석 · Bluesky 가계부</title>");
    assertThat(html).contains("저축률").contains("26.7%"); // (1500-1100)/1500
    // 월 칸 → 같은 조건으로 그 달 하나
    assertThat(html).contains("전년 수입").contains("start=2026-10").contains(">2026-10</a>");
    assertThat(html).contains("data-bk-chart=\"bar\"").contains("dashed");
    assertThat(html).contains("compare=true"); // 기간을 바꿔도 비교를 유지
    // 조건이 기간 줄 주소에 남고, 고른 자산이 선택돼 있다
    assertThat(html).contains("assetId=" + BookkeepingScreenTest.CASH.id()).contains("q=");
    assertThat(html).contains("value=\"" + BookkeepingScreenTest.CASH.id() + "\" selected");
    // 모바일(좌측 메뉴 없음)용 분석 묶음 이동 줄
    assertThat(html).contains("lg:hidden -mx-4").contains("/analysis\"").contains("/networth\"");
    assertThat(html).doesNotContain("/cashflow").doesNotContain("/report");
    assertThat(html).contains("/js/vendor/chart.umd.min.js").contains("/js/stock-charts.js");
  }

  /** 분류별만 채운 분석 화면(추이 · 큰 지출 없음). */
  static AnalysisPage wrap(
      net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsPage stats) {
    var rows = StatsView.flowRows(List.of(), stats.period());
    var screen = BookkeepingScreenTest.page(List.of(), List.of(), EntryForm.closed());
    return new AnalysisPage(
        stats,
        new Filter(null, null, null),
        List.of(BookkeepingScreenTest.CASH),
        List.of(BookkeepingScreenTest.FOOD),
        rows,
        StatsView.flowTotal(rows, "합계"),
        false,
        null,
        null,
        null,
        null,
        List.of(),
        screen.assetsById(),
        screen.categoriesById());
  }

  /** 분석 화면 한 장(분류별은 비어 있음). */
  static AnalysisPage analysis(
      Period p,
      Filter filter,
      List<StatsView.FlowRow> rows,
      boolean compare,
      List<StatsView.FlowRow> prior,
      BigDecimal[] netWorth,
      List<net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.KindView>
          kinds) {
    var screen = BookkeepingScreenTest.page(List.of(), List.of(), EntryForm.closed());
    return new AnalysisPage(
        new net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsPage(
            BookkeepingScreenTest.book(), p, "KRW", List.of("KRW"), kinds, null),
        filter,
        List.of(BookkeepingScreenTest.CASH),
        List.of(BookkeepingScreenTest.FOOD),
        rows,
        StatsView.flowTotal(rows, "합계"),
        compare,
        prior == null ? null : StatsView.flowTotal(prior, "합계"),
        compare ? prior : null,
        netWorth == null ? null : netWorth[0],
        netWorth == null ? null : netWorth[1],
        List.of(),
        screen.assetsById(),
        screen.categoriesById());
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
            new BigDecimal("50000"),
            new BigDecimal("40000"),
            List.of(
                new net.luversof.web.gate.bookkeeping.support.NetWorthView.Point(
                    "2026-10", Map.of(), BigDecimal.ZERO, new BigDecimal("40000")),
                new net.luversof.web.gate.bookkeeping.support.NetWorthView.Point(
                    "2026-11", Map.of(), BigDecimal.ZERO, new BigDecimal("50000"))),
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
    assertThat(html).contains("50,000").contains("/networth"); // 순자산 카드
    assertThat(html).contains("+100.0%"); // 식비 지난달 1000 → 2000
    assertThat(html).contains("점심").contains("11.3");
    assertThat(html).contains("edit=" + entry.id()); // 최근 내역 줄 → 고치기 창
    assertThat(html).contains("categoryId=" + food.id()); // 지출 많은 분류 → 그 달 그 분류 내역
    assertThat(html).contains("/settings#bk-set-budgets"); // 예산이 없으면 정하기 안내
    assertThat(html).contains("aria-current=\"page\"").contains("/analysis");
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
        .contains("href=\"/bookkeeping/" + BookkeepingScreenTest.BOOK + "/analysis\"");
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

  @Test
  void netWorthLeavesDebitCardOut() {
    var cash = asset("현금", net.luversof.web.gate.bookkeeping.constant.AssetKind.CASH, "KRW");
    var check = asset("체크", net.luversof.web.gate.bookkeeping.constant.AssetKind.DEBIT_CARD, "KRW");
    var r =
        net.luversof.web.gate.bookkeeping.support.NetWorthView.of(
            List.of(bal(NOV, cash, "200"), bal(NOV, check, "-80")),
            List.of(cash, check),
            "KRW",
            Map.of(),
            new Period("custom", NOV, NOV, Period.Unit.MONTH));
    assertThat(r.net()).isEqualByComparingTo("200");
    assertThat(r.liabilities()).isZero();
    assertThat(r.rows()).extracting(row -> row.asset().name()).containsExactly("현금");
  }

  @Test
  void firstChangeIsTheFirstMonthABalanceMoved() {
    var cash = asset("현금", net.luversof.web.gate.bookkeeping.constant.AssetKind.CASH, "KRW");
    var bank = asset("통장", net.luversof.web.gate.bookkeeping.constant.AssetKind.BANK, "KRW");
    var sep = YearMonth.of(2026, 9);
    var oct = YearMonth.of(2026, 10);
    // 통장은 시작 잔액만(늘 500), 현금은 10월에 처음 바뀐다
    var balances =
        List.of(
            bal(sep, bank, "500"),
            bal(oct, bank, "500"),
            bal(NOV, bank, "500"),
            bal(sep, cash, "0"),
            bal(oct, cash, "30"),
            bal(NOV, cash, "30"));
    assertThat(net.luversof.web.gate.bookkeeping.support.NetWorthView.firstChange(balances))
        .isEqualTo(oct);
    assertThat(
            net.luversof.web.gate.bookkeeping.support.NetWorthView.firstChange(
                List.of(bal(sep, bank, "500"), bal(oct, bank, "500"))))
        .isNull();
  }

  @Test
  void allPeriodStartsAtTheFirstMonthWithDataAndShiftsByItsLength() {
    var all = Period.of("all", null, null, null, NOV, "last12");
    assertThat(all.isAll()).isTrue();
    assertThat(all.months()).isEqualTo(Period.ALL_MONTHS);
    var trimmed = all.startingAt(YearMonth.of(2024, 3));
    assertThat(trimmed.start()).isEqualTo(YearMonth.of(2024, 3));
    assertThat(trimmed.end()).isEqualTo(NOV);
    assertThat(trimmed.href("/p")).contains("preset=all").doesNotContain("start=");
    assertThat(all.startingAt(null)).isEqualTo(all);
    assertThat(
            Period.of("last3", null, null, null, NOV, "last12")
                .startingAt(YearMonth.of(2026, 10))
                .start())
        .as("전체가 아니면 그대로")
        .isEqualTo(YearMonth.of(2026, 9));
    var last3 = Period.of("last3", null, null, null, NOV, "last12");
    assertThat(last3.shiftHref("/p", -1)).contains("start=2026-06").contains("end=2026-08");
    assertThat(last3.shiftHref("/p", 1)).contains("start=2026-12").contains("end=2027-02");
  }

  @Test
  void netWorthStacksKindsAndConvertsPerMonth() {
    var cash = asset("현금", net.luversof.web.gate.bookkeeping.constant.AssetKind.CASH, "KRW");
    var card = asset("카드", net.luversof.web.gate.bookkeeping.constant.AssetKind.CREDIT_CARD, "KRW");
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
        .containsExactly("현금 100->200", "카드 0->-50", "달러 1->2");
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/networth.jte",
            Map.of(
                "page",
                new net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController
                    .NetWorthPage(BookkeepingScreenTest.book(), period, r)));
    assertThat(html).contains("<title>우리집 자산 추이 · Bluesky 가계부</title>");
    assertThat(html).contains("+1,050").contains("&#34;stacked&#34;").contains("USD 2026-10");
    assertThat(html).contains("aria-current=\"page\"");
    // 자산 하나 고르기: 칸별 잔액 선, 표 이름은 이 화면의 자산 고르기
    var points =
        net.luversof.web.gate.bookkeeping.support.NetWorthView.assetPoints(
            balances, cash.id(), period);
    assertThat(points).extracting(p -> p.net().toPlainString()).containsExactly("150", "200");
    var selectedHtml =
        BookkeepingScreenTest.render(
            "bookkeeping/networth.jte",
            Map.of(
                "page",
                new net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController
                    .NetWorthPage(BookkeepingScreenTest.book(), period, r, cash, points)));
    assertThat(selectedHtml)
        .contains("현금 잔액 추이")
        .contains("asset=" + cash.id())
        .contains("assetId=" + cash.id());
  }

  @Test
  void monthlyReportRendersKpiCategoriesAndTopExpenses() {
    var food = BookkeepingScreenTest.FOOD;
    var period = new Period("custom", NOV, NOV, Period.Unit.MONTH);
    var slices =
        StatsView.slices(
            List.of(
                new net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.CategoryTotal(
                    food.id(), food.kind(), "KRW", new BigDecimal("2000"))),
            List.of(food),
            "KRW",
            food.kind(),
            null);
    var stats =
        new net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsPage(
            BookkeepingScreenTest.book(),
            period,
            "KRW",
            List.of("KRW"),
            List.of(
                new net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController
                    .KindView(
                    food.kind(),
                    null,
                    slices,
                    Map.of(food.id(), new BigDecimal("1000")),
                    null,
                    null),
                new net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController
                    .KindView(
                    net.luversof.web.gate.bookkeeping.constant.CategoryKind.INCOME,
                    null,
                    List.of(),
                    Map.of(),
                    null,
                    null)),
            null);
    var rows =
        StatsView.flowRows(
            List.of(total(NOV.minusMonths(1), "3000", "1000"), total(NOV, "3000", "2000")),
            new Period("custom", NOV.minusMonths(1), NOV, Period.Unit.MONTH));
    var entry =
        BookkeepingScreenTest.entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "2000",
            null,
            BookkeepingScreenTest.CASH.id(),
            null,
            food.id(),
            "장보기");
    var page = BookkeepingScreenTest.page(List.of(entry), List.of(), EntryForm.closed());
    var one = rows.subList(1, 2);
    var report =
        new AnalysisPage(
            stats,
            new Filter(null, null, null),
            List.of(BookkeepingScreenTest.CASH),
            List.of(food),
            one,
            StatsView.flowTotal(one, "합계"),
            false,
            StatsView.flowTotal(rows.subList(0, 1), "합계"),
            null,
            new BigDecimal("50000"),
            new BigDecimal("40000"),
            List.of(entry),
            page.assetsById(),
            page.categoriesById());
    var html = BookkeepingScreenTest.render("bookkeeping/analysis.jte", Map.of("page", report));
    assertThat(html).contains("<title>우리집 분석 · Bluesky 가계부</title>");
    assertThat(html).contains("+10,000"); // 순자산 변화(한 달 · 조건 없음)
    assertThat(html).contains("가장 큰 지출").contains("장보기");
    assertThat(html).contains("+100.0%"); // 식비 지난달 1000 → 2000
    assertThat(html).contains("전기").contains("aria-current=\"page\"");
    assertThat(html).doesNotContain("data-bk-chart=\"bar\""); // 한 칸이면 추이 그래프 없음
    assertThat(html)
        .contains("이 조건의 내역")
        .contains("/bookkeeping/" + BookkeepingScreenTest.BOOK + "?month=2026-11");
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
