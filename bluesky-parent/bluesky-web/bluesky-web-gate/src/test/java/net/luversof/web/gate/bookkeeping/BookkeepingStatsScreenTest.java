package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.KindView;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsPage;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.CategoryTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthCategoryTotal;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.SearchFilter;
import net.luversof.web.gate.bookkeeping.support.StatsView;

/** 통계: 대분류로 묶기 · 펼치기 · 통화 고르기 · 차트 JSON · 렌더. */
class BookkeepingStatsScreenTest {

  static final UUID BOOK = BookkeepingScreenTest.BOOK;
  static final Category FOOD =
      new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "식비", 0, false);
  static final Category COFFEE =
      new Category(UUID.randomUUID(), BOOK, FOOD.id(), CategoryKind.EXPENSE, "커피", 0, false);
  static final Category TAXI =
      new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "교통 \"택시\"", 1, false);
  static final Category SALARY =
      new Category(UUID.randomUUID(), BOOK, null, CategoryKind.INCOME, "급여", 0, false);
  static final List<Category> CATS = List.of(FOOD, COFFEE, TAXI, SALARY);
  static final List<CategoryTotal> TOTALS =
      List.of(
          total(FOOD, "KRW", "30000"),
          total(COFFEE, "KRW", "10000"),
          total(TAXI, "KRW", "60000"),
          total(SALARY, "KRW", "3000000"),
          total(COFFEE, "USD", "3.5"));

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  @Test
  void rollsChildrenUpToParentAndSortsBySize() {
    var slices = StatsView.slices(TOTALS, CATS, "KRW", CategoryKind.EXPENSE, null);
    assertThat(slices)
        .extracting(
            s -> s.name() + " " + s.amount().toPlainString() + " " + s.percent().toPlainString())
        .containsExactly("교통 \"택시\" 60000 60.0", "식비 40000 40.0");
    assertThat(slices.get(1).drillParentId()).isEqualTo(FOOD.id()); // 소분류가 있어 펼칠 수 있다
    assertThat(slices.get(0).drillParentId()).isNull();
  }

  @Test
  void drillDownShowsChildrenAndParentOwnShare() {
    var slices = StatsView.slices(TOTALS, CATS, "KRW", CategoryKind.EXPENSE, FOOD.id());
    assertThat(slices)
        .extracting(
            s -> s.name() + (s.ownOfParent() ? "(own)" : "") + " " + s.amount().toPlainString())
        .containsExactly("식비 (직접)(own) 30000", "커피 10000");
    assertThat(StatsView.slices(TOTALS, CATS, "USD", CategoryKind.EXPENSE, null))
        .extracting(s -> s.name() + " " + s.amount().toPlainString())
        .containsExactly("식비 3.5");
  }

  @Test
  void currencyPickPrefersRequestedThenBase() {
    var currencies = StatsView.currencies(TOTALS, List.of());
    assertThat(currencies).containsExactly("KRW", "USD");
    assertThat(StatsView.pickCurrency("USD", currencies, "KRW")).isEqualTo("USD");
    assertThat(StatsView.pickCurrency("EUR", currencies, "KRW")).isEqualTo("KRW");
    assertThat(StatsView.pickCurrency(null, List.of("USD"), "KRW")).isEqualTo("USD");
    assertThat(StatsView.pickCurrency(null, List.of(), "KRW")).isEqualTo("KRW");
  }

  static final StatsView.Budgets BUDGETS =
      StatsView.Budgets.of(
          List.of(
              new net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient.Budget(
                  UUID.randomUUID(), BookkeepingScreenTest.BOOK, null, new BigDecimal("200000")),
              new net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient.Budget(
                  UUID.randomUUID(),
                  BookkeepingScreenTest.BOOK,
                  FOOD.id(),
                  new BigDecimal("50000"))));

  static final List<MonthCategoryTotal> MONTHLY =
      List.of(
          new MonthCategoryTotal(
              YearMonth.of(2025, 9),
              TAXI.id(),
              CategoryKind.EXPENSE,
              "KRW",
              new BigDecimal("30000")),
          new MonthCategoryTotal(
              YearMonth.of(2026, 9),
              TAXI.id(),
              CategoryKind.EXPENSE,
              "KRW",
              new BigDecimal("10000")),
          new MonthCategoryTotal(
              YearMonth.of(2026, 11),
              TAXI.id(),
              CategoryKind.EXPENSE,
              "KRW",
              new BigDecimal("50000")),
          new MonthCategoryTotal(
              YearMonth.of(2026, 11),
              COFFEE.id(),
              CategoryKind.EXPENSE,
              "KRW",
              new BigDecimal("5000")));

  @Test
  void budgetsScaleToMonthsSoFar() {
    var year =
        new Period(Period.CUSTOM, YearMonth.of(2026, 1), YearMonth.of(2026, 12), Period.Unit.MONTH);
    assertThat(BookkeepingStatsViewController.budgetMonths(year, YearMonth.of(2026, 3)))
        .isEqualTo(3);
    assertThat(BookkeepingStatsViewController.budgetMonths(year, YearMonth.of(2027, 1)))
        .isEqualTo(12);
    var scaled = BUDGETS.times(3);
    assertThat(scaled.total()).isEqualByComparingTo("600000");
    assertThat(scaled.of(FOOD.id())).isEqualByComparingTo("150000");
  }

  @Test
  void monthlyModeShowsMonthsOfTheYearWithPriorYearAndBudget() {
    var period =
        new Period(Period.CUSTOM, YearMonth.of(2026, 1), YearMonth.of(2026, 12), Period.Unit.MONTH);
    var heat = StatsView.heat(MONTHLY, CATS, "KRW", CategoryKind.EXPENSE, null, period);
    assertThat(heat.columns()).hasSize(12).startsWith("2026-01").endsWith("2026-12");
    assertThat(heat.row(TAXI.id()).get(10)).isEqualByComparingTo("50000");
    assertThat(heat.row(FOOD.id()).get(10)).isEqualByComparingTo("5000"); // 커피는 식비로 묶인다
    assertThat(heat.level(new BigDecimal("50000"))).isEqualTo(5);
    assertThat(heat.level(BigDecimal.ZERO)).isZero();
    var stats =
        new StatsPage(
            BookkeepingScreenTest.book(),
            period,
            "KRW",
            List.of("KRW", "USD"),
            List.of(
                new KindView(
                    CategoryKind.EXPENSE,
                    StatsView.slices(
                        StatsView.sumCategories(MONTHLY, period),
                        CATS,
                        "KRW",
                        CategoryKind.EXPENSE,
                        null),
                    Map.of(TAXI.id(), new BigDecimal("30000")),
                    heat,
                    BUDGETS.times(11)),
                new KindView(CategoryKind.INCOME, List.of(), Map.of(), null, null)),
            null);
    var rows =
        List.of(
            flow("2026-09", "0", "10000"),
            flow("2026-10", "0", "0"),
            flow("2026-11", "0", "55000"));
    var screen =
        new StatsScreen(
            stats,
            false,
            YearMonth.of(2026, 1),
            List.of(2025, 2026),
            rows,
            StatsView.flowTotal(rows, "합계"),
            flow("2025", "0", "30000"),
            filter(new String[] {"year", "2026"}, null, List.of(), List.of()));
    var html = render(screen);
    assertThat(html).contains("<title>우리집 통계 2026년 · Bluesky 가계부</title>");
    assertThat(html).contains("합계").contains("전년 ").doesNotContain("순수입").doesNotContain("day=");
    assertThat(html).contains("+100.0%"); // 택시 30,000 → 60,000(전년 대비)
    assertThat(html).contains(">예산</th>").contains("550,000"); // 식비 월 예산 50,000 × 11달
    assertThat(html).contains(">월</th>").contains(">11월</th>").contains("bg-primary/60");
    assertThat(html).contains("?month=2026-11&amp;categoryId=" + TAXI.id()); // 달 칸 → 그 달 그 분류 내역
    assertThat(html).contains("month=2026-09"); // 달 막대 · 줄 → 그 달 내역
    assertThat(html).contains("year=2025"); // 이전 해
    assertThat(html).contains("mode=year"); // 월별 | 연별 전환
    assertThat(html).contains("name=\"currency\"").contains("/js/vendor/chart.umd.min.js");
    // 지출 · 수입은 탭(누를 때마다 새로 읽기)이 아니라 둘 다 보인다
    assertThat(html)
        .contains("id=\"bk-st-kind-EXPENSE\"")
        .contains("id=\"bk-st-kind-INCOME\"")
        .doesNotContain("kind=INCOME")
        .contains("chart-box-fill");
  }

  @Test
  void yearlyModeShowsOneColumnPerYearWithoutPrior() {
    var period =
        new Period(Period.CUSTOM, YearMonth.of(2024, 1), YearMonth.of(2026, 12), Period.Unit.YEAR);
    var heat = StatsView.heat(MONTHLY, CATS, "KRW", CategoryKind.EXPENSE, null, period);
    assertThat(heat.columns()).containsExactly("2024", "2025", "2026");
    assertThat(heat.row(TAXI.id()))
        .extracting(BigDecimal::toPlainString)
        .containsExactly("0", "30000", "60000");
    var stats =
        new StatsPage(
            BookkeepingScreenTest.book(),
            period,
            "KRW",
            List.of("KRW"),
            List.of(
                new KindView(
                    CategoryKind.EXPENSE,
                    StatsView.slices(
                        StatsView.sumCategories(MONTHLY, period),
                        CATS,
                        "KRW",
                        CategoryKind.EXPENSE,
                        null),
                    Map.of(),
                    heat,
                    null),
                new KindView(CategoryKind.INCOME, List.of(), Map.of(), null, null)),
            null);
    var rows =
        List.of(flow("2024", "0", "0"), flow("2025", "0", "30000"), flow("2026", "0", "65000"));
    var screen =
        new StatsScreen(
            stats,
            true,
            YearMonth.of(2026, 1),
            List.of(2024, 2025, 2026),
            rows,
            StatsView.flowTotal(rows, "합계"),
            null,
            filter(new String[] {"mode", "year"}, null, List.of(), List.of()));
    var html = render(screen);
    assertThat(html).contains("<title>우리집 통계 2024년 ~ 2026년 · Bluesky 가계부</title>");
    assertThat(html).contains(">연</th>").contains(">2025년</th>");
    assertThat(html).contains("stats?year=2025"); // 해 줄 · 칸 · 막대 → 그 해의 월별 통계
    assertThat(html).doesNotContain("전년 ").doesNotContain(">예산</th>");
  }

  static SearchFilter filter(String[] keep, String q, List<UUID> cats, List<UUID> assetIds) {
    return filter(keep, q, cats, assetIds, true, List.of());
  }

  static SearchFilter filter(
      String[] keep,
      String q,
      List<UUID> cats,
      List<UUID> assetIds,
      boolean flow,
      List<AssetBalance> assets) {
    return new SearchFilter(
        BOOK,
        "/bookkeeping/" + BOOK + "/stats",
        keep,
        q,
        cats,
        assetIds,
        flow,
        flow,
        assets,
        BookkeepingView.assetsById(assets),
        CATS,
        BookkeepingView.categoriesById(CATS));
  }

  static String render(StatsScreen screen) {
    return BookkeepingScreenTest.render("bookkeeping/stats.jte", Map.of("page", screen));
  }

  static StatsView.FlowRow flow(String label, String income, String expense) {
    var in = new BigDecimal(income);
    var out = new BigDecimal(expense);
    return new StatsView.FlowRow(label, in, out, in.subtract(out), in.subtract(out));
  }

  static CategoryTotal total(Category c, String currency, String amount) {
    return new CategoryTotal(c.id(), c.kind(), currency, new BigDecimal(amount));
  }
}
