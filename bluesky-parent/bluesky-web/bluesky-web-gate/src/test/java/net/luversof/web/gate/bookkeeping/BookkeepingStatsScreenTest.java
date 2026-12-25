package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.CategoryTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthCategoryTotal;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.NetWorthView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.SearchFilter;
import net.luversof.web.gate.bookkeeping.support.StatsView;

/** 통계: 대분류로 묶기 · 펼치기 · 통화 고르기 · 차트 JSON · 렌더. */
class BookkeepingStatsScreenTest {

  static final UUID BOOK = BookkeepingScreenTest.BOOK;
  static final Category FOOD =
      new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "식비", 0, false, false);
  static final Category COFFEE =
      new Category(UUID.randomUUID(), BOOK, FOOD.id(), CategoryKind.EXPENSE, "커피", 0, false, false);
  static final Category TAXI =
      new Category(
          UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "교통 \"택시\"", 1, false, false);
  static final Category SALARY =
      new Category(UUID.randomUUID(), BOOK, null, CategoryKind.INCOME, "급여", 0, false, false);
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
  void exactSearchWordIsShownWithOnePairOfQuotes() {
    assertThat(BookkeepingView.searchWord("\"김밥\"")).isEqualTo("김밥");
    assertThat(BookkeepingView.searchWord("김밥")).isEqualTo("김밥");
    assertThat(BookkeepingView.searchWord("\"")).isEqualTo("\"");
    assertThat(BookkeepingView.searchWord(null)).isNull();
  }

  private static StatsClient.MonthContentTotal content(
      String month, String name, String amount, int count) {
    return new StatsClient.MonthContentTotal(
        YearMonth.parse(month), name, FOOD.id(), "KRW", new BigDecimal(amount), count);
  }

  @Test
  void convertedContentsAddUpToTheConvertedCategory() {
    var month = YearMonth.parse("2026-11");
    var rates = java.util.Map.of(month, java.util.Map.of("USD", new BigDecimal("1350")));
    var each = new BigDecimal("0.01"); // 13.5원 - 따로 반올림하면 14 + 14 + 14 = 42
    var rows =
        java.util.stream.Stream.of("가", "나", "다")
            .map(n -> new StatsClient.MonthContentTotal(month, n, FOOD.id(), "USD", each, 1))
            .toList();

    var converted = StatsView.convertContents(rows, "KRW", rates);

    assertThat(converted).hasSize(3);
    assertThat(
            converted.stream()
                .map(StatsClient.MonthContentTotal::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo("41"); // 0.03 USD = 40.5원
    assertThat(StatsView.convertContents(rows, "KRW", java.util.Map.of())).isEmpty();
  }

  /** 견주는 기간에 없던 줄도 얼마가 늘었는지 말한다. 기간이 통째로 비었으면(fresh = false) 말하지 않는다. */
  @Test
  void changeCellTellsNewAmounts() {
    java.util.function.Function<Boolean, String> cell =
        fresh ->
            BookkeepingScreenTest.render(
                "bookkeeping/fragments/changeCell.jte",
                Map.of("now", new BigDecimal("3000"), "currency", "KRW", "fresh", fresh));
    assertThat(cell.apply(true)).containsSubsequence("text-error", "신규", "+3,000");
    assertThat(cell.apply(false)).contains(">-</td>");
    // +41185.0% 는 읽히지 않는다: 열 배 넘게 늘면 배수로
    java.util.function.Function<String, String> grown =
        now ->
            BookkeepingScreenTest.render(
                "bookkeeping/fragments/changeCell.jte",
                Map.of(
                    "now",
                    new BigDecimal(now),
                    "before",
                    new BigDecimal("100"),
                    "currency",
                    "KRW"));
    assertThat(grown.apply("41285")).contains("413배", "+41,185").doesNotContain("%");
    assertThat(grown.apply("1099")).contains("+999.0%");
  }

  /** 평균은 다 찬 칸만 센다: 내역이 시작되기 전의 빈 달과 채우는 중인 달은 뺀다. */
  @Test
  void averageCountsOnlyFullBuckets() {
    var rows =
        List.of(
            flow("2026-08", "0", "0"),
            flow("2026-09", "100", "10"),
            flow("2026-10", "0", "0"),
            flow("2026-11", "200", "20"),
            flow("2026-12", "5", "900"));
    var average = StatsView.average(rows, "2026-12");
    assertThat(average.count()).isEqualTo(3); // 9 ~ 11월, 가운데 빈 달은 센다
    assertThat(average.income()).isEqualByComparingTo("100");
    assertThat(average.expense()).isEqualByComparingTo("10");
    assertThat(average.net()).isEqualByComparingTo("90");
    assertThat(StatsView.average(rows, "2026-10")).isNull(); // 한 달뿐이면 평균이 아니다

    var now = YearMonth.of(2026, 12);
    assertThat(Period.firstOpen(now, LocalDate.of(2026, 10, 30), 1)).hasToString("2026-10");
    assertThat(Period.firstOpen(now, LocalDate.of(2026, 10, 31), 1)).hasToString("2026-11");
    assertThat(Period.firstOpen(now, null, 1)).isEqualTo(now);
  }

  @Test
  void contentsAddUpSameDescriptionAndFoldTheRest() {
    var rows =
        List.of(
            content("2026-10", "김밥", "1000", 1),
            content("2026-11", "김밥", "3000", 2),
            content("2026-11", null, "2000", 1),
            content("2026-11", "빵집", "1000", 1),
            content("2026-11", "\"서점\" 본점", "1000", 1),
            content("2025-11", "작년", "9000", 1),
            content("2025-11", "빵집", "500", 1),
            content("2025-11", "김밥", "1000", 1));
    var year =
        new Period(Period.CUSTOM, YearMonth.of(2026, 1), YearMonth.of(2026, 12), Period.Unit.MONTH);
    var view = StatsView.contents(rows, year, year.previous(), 2);
    assertThat(view.top())
        .extracting(s -> s.name() + " " + s.count() + " " + s.amount() + " " + s.percentText())
        .containsExactly("김밥 3 4000 50.0%", "null 1 2000 25.0%");
    assertThat(view.top().get(0).change()).isEqualByComparingTo("300");
    assertThat(view.top().get(1).change()).isNull();
    assertThat(view.total().change()).isEqualByComparingTo("-23.8"); // 10,500 → 8,000
    assertThat(view.other().before()).isEqualByComparingTo("500"); // 접힌 줄은 그 내용끼리 견준다
    assertThat(view.gone()).isEqualTo(1); // 작년
    assertThat(view.goneTotal()).isEqualByComparingTo("9000");
    assertThat(view.others()).isEqualTo(2);
    assertThat(view.other().amount()).isEqualByComparingTo("2000");
    assertThat(view.total().amount()).isEqualByComparingTo("8000");
    assertThat(view.total().count()).isEqualTo(6);
    assertThat(StatsView.contents(rows, year, null, 9).other()).isNull();
    assertThat(StatsView.contents(List.of(), year, null, 9).top()).isEmpty();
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
  void savingsRateTrendJson() {
    var rows = List.of(flow("2026-01", "100", "60"), flow("2026-02", "0", "10"));
    var json = StatsView.savingsJson(rows, StatsView.flowTotal(rows, "합계"), "저축률", "기간 저축률");
    // 수입 없는 달은 null(선이 끊긴다), 기간 저축률 = (100 - 70) / 100
    assertThat(json)
        .startsWith("{\"percent\":true,")
        .contains("\"label\":\"저축률\",\"type\":\"line\",\"dashed\":false,\"values\":[40,null]")
        .contains("\"label\":\"기간 저축률\",\"type\":\"line\",\"dashed\":true,\"values\":[30,30]");
    var noIncome = List.of(flow("2026-01", "0", "10"));
    assertThat(StatsView.savingsJson(noIncome, StatsView.flowTotal(noIncome, "합계"), "a", "b"))
        .isNull();
  }

  @Test
  void kindTrendStacksTopCategoriesPerColumn() {
    var period =
        new Period(Period.CUSTOM, YearMonth.of(2026, 9), YearMonth.of(2026, 11), Period.Unit.MONTH);
    // 큰 것 하나 + 기타 - 기타가 하나뿐이면 묶지 않고 그 이름 그대로(커피 → 대분류 식비)
    var json = StatsView.kindTrendJson(MONTHLY, CATS, "KRW", CategoryKind.EXPENSE, period, 1);
    assertThat(json)
        .startsWith("{\"stacked\":true,\"labels\":[\"2026-09\",\"2026-10\",\"2026-11\"]")
        .contains(
            "\"label\":\"교통 \\\"택시\\\"\",\"type\":\"bar\",\"dashed\":false,\"values\":[10000,0,50000]")
        .contains("\"label\":\"식비\",\"type\":\"bar\",\"dashed\":false,\"values\":[0,0,5000]")
        .doesNotContain("그 외");
    // 셋 이상이면 나머지를 "그 외 N개"로 - 실제 분류 "기타"와 이름이 겹치지 않게
    var more = new java.util.ArrayList<>(MONTHLY);
    var etc =
        new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "생활", 2, false, false);
    more.add(
        new MonthCategoryTotal(
            YearMonth.of(2026, 10), etc.id(), CategoryKind.EXPENSE, "KRW", new BigDecimal("700")));
    var cats = new java.util.ArrayList<>(CATS);
    cats.add(etc);
    assertThat(StatsView.kindTrendJson(more, cats, "KRW", CategoryKind.EXPENSE, period, 1))
        .contains(
            "\"label\":\"그 외 2개\",\"type\":\"bar\",\"dashed\":false,\"values\":[0,700,5000],\"color\":9}");
    assertThat(StatsView.kindTrendJson(MONTHLY, CATS, "KRW", CategoryKind.INCOME, period, 5))
        .isNull();
  }

  @Test
  void doughnutKeepsColorsOfTheWholePeriodAndGroupsSmallSlices() {
    var a = slice("a", "50", "50");
    var b = slice("b", "47", "47");
    var c = slice("c", "2", "2");
    var d = slice("d", "0.6", "0.6");
    var e = slice("e", "0.4", "0.4");
    var order = List.of(b, a, c, d, e);
    // 색은 기간 전체의 자리(b = 0, a = 1), 2% 미만 둘은 회색 하나로. 표 줄은 모두 색을 받는다
    assertThat(StatsView.doughnutJson(List.of(a, b, c, d, e), order))
        .isEqualTo(
            "{\"labels\":[\"a\",\"b\",\"c\",\"그 외 2개\"],\"values\":[50,47,2,1],"
                + "\"colors\":[1,0,2,9],\"rowColors\":[1,0,2,9,9]}");
    // 묶을 것이 하나뿐이면 그대로 둔다
    assertThat(StatsView.donutShown(List.of(a, b, c, d))).isEqualTo(4);
  }

  @Test
  void statsOpenOnTheBookYearOfTheLastEntry() {
    assertThat(BookkeepingStatsViewController.openYear(LocalDate.of(2026, 12, 24), 25))
        .isEqualTo(2026);
    assertThat(BookkeepingStatsViewController.openYear(LocalDate.of(2026, 12, 25), 25))
        .isEqualTo(2027);
  }

  @Test
  void tinyShareIsNotShownAsZero() {
    assertThat(slice("a", "5", "0.0").percentText()).isEqualTo("<0.1%");
    assertThat(slice("b", "0", "0").percentText()).isEqualTo("0%");
    assertThat(slice("c", "50", "45.9").percentText()).isEqualTo("45.9%");
  }

  private static StatsView.Slice slice(String name, String amount, String percent) {
    return new StatsView.Slice(
        UUID.randomUUID(), name, new BigDecimal(amount), new BigDecimal(percent), null, false);
  }

  /** 진행 중인 달은 들어온 날수까지만 전월과 견준다. 다 찬 달은 달 전체끼리. */
  @Test
  void runningMonthIsComparedWithTheSameDaysOfLastMonth() {
    var dec = YearMonth.of(2026, 12);
    assertThat(Period.filledDays(dec, LocalDate.of(2026, 12, 2), 25)).isEqualTo(8);
    assertThat(Period.filledDays(dec, LocalDate.of(2026, 12, 2), 1)).isEqualTo(2);
    assertThat(Period.filledDays(dec, LocalDate.of(2026, 12, 23), 25)).isEqualTo(29);
    assertThat(Period.filledDays(dec, LocalDate.of(2026, 12, 24), 25)).isNull();
    var nov = YearMonth.of(2026, 11);
    assertThat(
            BookkeepingStatsViewController.replaceMonth(
                List.of("2026-10 a", "2026-11 b", "2026-12 c"),
                r -> YearMonth.parse(r.substring(0, 7)),
                nov,
                List.of("2026-11 d")))
        .containsExactly("2026-10 a", "2026-12 c", "2026-11 d");
  }

  @Test
  void runningYearIsComparedWithTheSameMonthsOfLastYear() {
    var year =
        new Period(Period.CUSTOM, YearMonth.of(2026, 1), YearMonth.of(2026, 12), Period.Unit.MONTH);
    var running =
        BookkeepingStatsViewController.sameMonths(year.previous(), year, YearMonth.of(2026, 3));
    assertThat(running.start()).isEqualTo(YearMonth.of(2025, 1));
    assertThat(running.end()).isEqualTo(YearMonth.of(2025, 3));
    assertThat(BookkeepingStatsViewController.priorYearLabel(running, false)).isEqualTo("전년 1~3월 ");
    assertThat(BookkeepingStatsViewController.priorYearLabel(running, true)).isEqualTo("전년 같은 기간 ");
    var past =
        BookkeepingStatsViewController.sameMonths(year.previous(), year, YearMonth.of(2027, 2));
    assertThat(past).isEqualTo(year.previous());
    assertThat(BookkeepingStatsViewController.priorYearLabel(past, false)).isEqualTo("전년 ");
  }

  @Test
  void daysAfterTheLastEntryAreNotNoSpendDays() {
    var range =
        new StatsClient.MonthRange(
            YearMonth.of(2026, 3),
            java.time.LocalDate.of(2026, 3, 1),
            java.time.LocalDate.of(2026, 3, 31));
    var daily = List.of(day("2026-03-02", "100"));
    var until = java.time.LocalDate.of(2026, 3, 4);
    var month = BookkeepingStatsViewController.ThisMonth.of(range, daily, null, until);
    assertThat(month.noSpendDays()).isEqualTo(3); // 1 · 3 · 4일, 5일부터는 모른다
    assertThat(month.behind()).isTrue();
    var levels = new java.util.HashMap<java.time.LocalDate, Integer>();
    month.weeks().stream()
        .flatMap(List::stream)
        .filter(c -> c.date() != null)
        .forEach(c -> levels.put(c.date(), month.level(c)));
    assertThat(levels.get(until)).isZero();
    assertThat(levels.get(until.plusDays(1))).isEqualTo(-1);
    var full = BookkeepingStatsViewController.ThisMonth.of(range, daily, null, range.to());
    assertThat(full.noSpendDays()).isEqualTo(30);
    assertThat(full.behind()).isFalse();
  }

  @Test
  void netWorthFlowWaterfallJson() {
    var flow =
        new NetWorthView.Flow(
            new BigDecimal("100"),
            new BigDecimal("300"),
            new BigDecimal("180"),
            new BigDecimal("170"));
    assertThat(flow.other()).isEqualByComparingTo("-50");
    assertThat(NetWorthView.flowJson(flow, List.of("a", "b", "c", "d", "e"), "변화"))
        .startsWith("{\"floating\":true,")
        .contains("\"colors\":[9,0,1,2,9]")
        .contains("\"values\":[[0,100],[100,400],[400,220],[220,170],[0,170]]");
  }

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
                    Map.of(
                        TAXI.id(), new BigDecimal("30000"), new UUID(9, 9), new BigDecimal("7000")),
                    BUDGETS.times(11),
                    List.of("교육")),
                new KindView(CategoryKind.INCOME, List.of(), Map.of(), null)),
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
            filter(new String[] {"year", "2026"}, null, List.of(), List.of()),
            "{\"stacked\":true,\"labels\":[],\"series\":[]}",
            new BookkeepingStatsViewController.Spending(
                List.of(
                    BookkeepingStatsViewController.ThisMonth.of(
                        LAST_RANGE,
                        List.of(day("2026-10-26", "9000"), day("2026-10-27", "3000")),
                        "{\"labels\":[],\"series\":[]}",
                        LAST_RANGE.to())),
                "{\"zero\":true,\"labels\":[],\"series\":[]}",
                YearMonth.of(2026, 11)),
            BookkeepingStatsScreenTest.columns(stats, false),
            null,
            List.of(),
            Map.of(
                "",
                StatsView.contents(
                    List.of(
                        content("2026-11", "역 앞 김밥", "3000", 2),
                        content("2026-11", null, "2000", 1),
                        content("2026-11", "빵집", "1000", 1)),
                    stats.period(),
                    null,
                    2)),
            Map.of(
                "",
                List.of(
                    new net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.LargeExpense(
                        YearMonth.of(2026, 11),
                        LocalDate.of(2026, 11, 2),
                        "냉장고",
                        null,
                        "KRW",
                        new BigDecimal("41000")))));
    var html = render(screen);
    // 큰 지출: 날짜를 누르면 그날 내역
    assertThat(html)
        .contains("data-page-section=\"큰 지출\"")
        .containsPattern("month=2026-11[^\"]*day=2026-11-02[^>]*>11월 2일")
        .containsSubsequence("냉장고", "41,000");
    assertThat(html).contains("<title>우리집 통계 2026년 · Bluesky 가계부</title>");
    // 내역이 어디까지 들어왔는지 적는다. 그날이 이 해가 아니면 적지 않는다
    assertThat(
            BookkeepingScreenTest.render(
                "bookkeeping/stats.jte",
                Map.of("page", screen, "enteredUntil", LocalDate.of(2026, 11, 2), "synced", true)))
        .contains("2026년 · 11월 2일 (월)까지 입력")
        .contains("/import/mmbak\"")
        .doesNotContain("최근 내역");
    assertThat(
            BookkeepingScreenTest.render(
                "bookkeeping/stats.jte",
                Map.of("page", screen, "enteredUntil", LocalDate.of(2025, 11, 2))))
        .doesNotContain("까지 입력", "/import/mmbak") // 동기화한 적 없는 가계부에는 단추도 없다
        .containsPattern("year=2025[^>]*>최근 내역</a>"); // 해 단추는 내역이 든 마지막 해로
    // 내용(가게)별: 이름은 따옴표 검색(똑같은 내용만)으로 간다
    assertThat(html)
        .contains("data-page-section=\"내용(가게)별 지출\"")
        .containsPattern("q=%22[^\"]*%22&amp;currency=KRW&amp;until=2026-12\"[^>]*>역 앞 김밥</a>")
        .contains("내용 없음")
        .contains("그 외 1개");
    assertThat(html).contains("합계").contains("전년 ").doesNotContain("순수입");
    assertThat(html).contains("+100.0%", ">+30,000</span>"); // 택시 30,000 → 60,000(전년 대비)
    assertThat(html).containsSubsequence("이번에 없음: 교육", "-100.0%", ">-7,000</span>");
    assertThat(html).contains(">예산</th>").contains("550,000"); // 식비 월 예산 50,000 × 11달
    assertThat(html).contains(">월</th>");
    assertThat(html).contains("month=2026-09"); // 달 막대 · 줄 → 그 달 내역
    assertThat(html).contains("year=2025"); // 이전 해
    assertThat(html).contains("mode=year"); // 월별 | 연별 전환
    assertThat(html).contains("name=\"currency\"").contains("/js/vendor/chart.umd.min.js");
    // 헷갈리는 용어 옆 ⓘ 설명(공용 infoTip): 통화 고르기 · 저축률 · 누적 합계 · 저축률 추이
    assertThat(html)
        .contains("aria-label=\"통화마다 그 통화 자산의 내역만 셉니다. 기준통화(KRW) 환산은")
        .contains("aria-label=\"(수입 - 지출) ÷ 수입.")
        .contains("aria-label=\"첫 칸부터 이 칸까지의 합계를 더한 값입니다.\"")
        .contains("aria-label=\"선은 칸마다의 저축률");
    // 지출 · 수입은 탭(누를 때마다 새로 읽기)이 아니라 둘 다 보인다
    assertThat(html)
        .contains("id=\"bk-st-kind-EXPENSE\"")
        .contains("id=\"bk-st-kind-INCOME\"")
        .doesNotContain("kind=INCOME")
        .contains("chart-box-fill");
    // 분류별은 도넛 | 표(표 줄이 범례), 분류 × 달 표는 없다(2026-12-05)
    assertThat(html)
        .contains("data-bk-chart=\"doughnut\"")
        .contains("data-bk-legend=\"bk-st-kind-EXPENSE-table\"")
        .doesNotContain("bk-st-heat");
    // 분류 이름 · 조각 → 그 분류의 기간 전체 내역(첫 달 ~ until 끝 달, 통화가 여럿이라 고른 통화까지 - 합계가 표와 같다, 분류 조건은 그것 하나)
    assertThat(html)
        .contains(
            "?month=2026-01&amp;categoryId="
                + TAXI.id()
                + "&amp;currency=KRW&amp;until=2026-12\" class=\"link link-hover\">교통")
        .contains("data-bk-links=\"[&#34;/bookkeeping/" + BOOK + "?month=");
    // 저축률 추이(수입이 없어 빈 상태) | 분류별 지출 추이(쌓은 막대)
    assertThat(html)
        .contains("id=\"bk-st-savings\"")
        .contains("id=\"bk-st-expense-trend\"")
        .contains("&#34;stacked&#34;:true");
    // 기간 줄의 연간: 연간 누적 지출 | 열두 달 칸(가장 큰 달 4, 지출 없는 달 0, 칸 → 기간 줄에서 그 달 고르기)
    assertThat(html)
        .contains("id=\"bk-st-burnup\"")
        .contains("id=\"bk-st-calendar-year\"")
        .contains("data-bk-pick=\"2026-11\"")
        .contains("data-heat=\"4\"")
        .contains("data-heat=\"1\"")
        .contains("data-heat=\"0\"")
        .doesNotContain("bk-st-calendar-2026-11"); // 칸(달) 한 벌이 없으면 그 달 달력도 없다
    // 분류별 칸은 분류별 바로 위의 붙는 줄(링크 단추)에서 고른다. 막대 · 표는 고르지 않고 그 달의 내역으로(줄 끝 링크)
    assertThat(html)
        .contains("data-bk-col-picker")
        .contains("class=\"btn btn-xs btn-primary\" aria-current=\"true\">연간</a>")
        .doesNotContain("data-bk-select")
        .doesNotContain("data-bk-col-row")
        .contains(">내역 ›</a>")
        .contains("<div class=\"@container\" data-bk-col=\"\">")
        .doesNotContain("bk-st-breakdown");

    // 칸(11월) 한 벌을 더해 그 칸을 고른 채 열면: 그 칸만 보이고 제목에 그 달, 비교는 전월, 분류 → 그 달의 내역
    var nov =
        new Period(
            Period.CUSTOM, YearMonth.of(2026, 11), YearMonth.of(2026, 11), Period.Unit.MONTH);
    var novKinds =
        List.of(
            new KindView(
                CategoryKind.EXPENSE,
                StatsView.slices(
                    StatsView.sumCategories(MONTHLY, nov), CATS, "KRW", CategoryKind.EXPENSE, null),
                Map.of(),
                null));
    var columns = new java.util.ArrayList<>(screen.columns());
    columns.add(new BookkeepingStatsViewController.Column("2026-11", "2026년 11월", "전월 ", novKinds));
    var november =
        new StatsScreen(
            screen.stats(),
            false,
            screen.month(),
            screen.years(),
            screen.rows(),
            screen.total(),
            screen.prior(),
            screen.filter(),
            screen.expenseTrend(),
            screen.spending(),
            List.copyOf(columns),
            "2026-11");
    var one = render(november);
    assertThat(one)
        .contains("<div class=\"@container\" data-bk-col=\"\" hidden>")
        .contains("<div class=\"@container\" data-bk-col=\"2026-11\">")
        .contains("id=\"bk-st-kind-EXPENSE-2026-11\"")
        .contains("지출 분류별 (2026년 11월)")
        .contains(">전월 </th>")
        .contains("?month=2026-11&amp;categoryId=" + TAXI.id())
        .contains("class=\"btn btn-xs btn-primary\" aria-current=\"true\">11월</a>")
        .contains("<input type=\"hidden\" name=\"month\" value=\"2026-11\"");
    // 누적 지출 · 달력도 그 달: 연간 벌은 숨고 그 달 달력(가장 큰 날 4, 무지출은 0, 칸 → 그날 내역)
    assertThat(one)
        .contains("<div data-bk-col=\"\" hidden>")
        .contains("<div data-bk-col=\"2026-11\">")
        .contains("id=\"bk-st-burnup-2026-11\"")
        .contains("id=\"bk-st-calendar-2026-11\"")
        .contains("data-heat=\"2\"")
        .contains("무지출 29일")
        .contains("currency=KRW&amp;view=calendar&amp;day=2026-10-26"); // 고른 통화 그대로
  }

  /** 기간 전체 한 벌만(칸 고르기 없음). */
  static List<BookkeepingStatsViewController.Column> columns(StatsPage stats, boolean yearly) {
    return List.of(
        new BookkeepingStatsViewController.Column(
            "", yearly ? "전체" : "연간", yearly ? null : "전년 ", stats.kinds()));
  }

  static final StatsClient.MonthRange LAST_RANGE =
      new StatsClient.MonthRange(
          YearMonth.of(2026, 11),
          java.time.LocalDate.of(2026, 10, 25),
          java.time.LocalDate.of(2026, 11, 24));

  static StatsClient.DailyTotal day(String date, String expense) {
    return new StatsClient.DailyTotal(
        java.time.LocalDate.parse(date), "KRW", BigDecimal.ZERO, new BigDecimal(expense));
  }

  @Test
  void yearBurnUpJsonCumulatesPassedMonthsAgainstPriorYearAndBudget() {
    var rows =
        List.of(
            flow("2026-01", "0", "100"), flow("2026-02", "0", "50"), flow("2026-03", "0", "70"));
    var prior =
        List.of(flow("2025-01", "0", "10"), flow("2025-02", "0", "20"), flow("2025-03", "0", "30"));
    var json =
        StatsView.yearBurnUpJson(
            List.of("1월", "2월", "3월"),
            rows,
            prior,
            new BigDecimal("200"),
            2,
            "2026년",
            "2025년",
            "누적 예산");
    assertThat(json)
        .contains("\"zero\":true")
        .contains("[100,150,null]") // 지난 두 달까지만
        .contains("[10,30,60]")
        .contains("[200,400,600]");
    assertThat(
            StatsView.yearBurnUpJson(
                List.of("1월"),
                List.of(flow("2026-01", "0", "0")),
                List.of(),
                null,
                1,
                "a",
                "b",
                "c"))
        .isNull();
  }

  @Test
  void burnUpJsonCumulatesUntilTodayAgainstLastMonthAndBudget() {
    var range =
        new StatsClient.MonthRange(
            YearMonth.of(2026, 12),
            java.time.LocalDate.of(2026, 11, 25),
            java.time.LocalDate.of(2026, 11, 27));
    var previous =
        new StatsClient.MonthRange(
            YearMonth.of(2026, 11),
            java.time.LocalDate.of(2026, 10, 25),
            java.time.LocalDate.of(2026, 10, 26));
    var json =
        StatsView.burnUpJson(
            range,
            List.of(day("2026-11-25", "100"), day("2026-11-26", "50"), day("2026-11-27", "999")),
            previous,
            List.of(day("2026-10-26", "70")),
            new BigDecimal("500"),
            java.time.LocalDate.of(2026, 11, 26),
            "이번 달",
            "지난달",
            "월 예산");
    // 이번 달은 오늘(26일)까지만, 지난달은 같은 순번의 날까지(두 날뿐이라 셋째 칸은 빈다), 예산은 수평선
    assertThat(json)
        .startsWith("{\"zero\":true,\"labels\":[\"11.25\",\"11.26\",\"11.27\"]")
        .contains("\"label\":\"이번 달\",\"type\":\"line\",\"dashed\":false,\"values\":[100,150,null]")
        .contains("\"label\":\"지난달\",\"type\":\"line\",\"dashed\":true,\"values\":[0,70,null]")
        .contains("\"label\":\"월 예산\",\"type\":\"line\",\"dashed\":true,\"values\":[500,500,500]");
    assertThat(
            StatsView.burnUpJson(
                range, List.of(), previous, List.of(), null, range.to(), "a", "b", "c"))
        .as("두 달 모두 지출 없음")
        .isNull();
  }

  @Test
  void dailyExpenseConvertsForeignCurrencyOrSkipsIt() {
    var usd =
        new StatsClient.DailyTotal(
            java.time.LocalDate.of(2026, 11, 25), "USD", BigDecimal.ONE, new BigDecimal("2"));
    var daily = List.of(day("2026-11-25", "100"), usd, day("2026-11-26", "5"));
    var missing = new java.util.TreeSet<String>();
    var converted =
        StatsView.dailyExpense(
            daily,
            "KRW",
            true,
            YearMonth.of(2026, 12),
            Map.of("USD", new BigDecimal("1000")),
            missing);
    assertThat(converted)
        .extracting(StatsClient.DailyTotal::expense)
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(new BigDecimal("2100"), new BigDecimal("5"));
    assertThat(missing).isEmpty();
    StatsView.dailyExpense(daily, "KRW", true, YearMonth.of(2026, 12), Map.of(), missing);
    assertThat(missing).containsExactly("USD 2026-12");
    assertThat(
            StatsView.dailyExpense(daily, "USD", false, YearMonth.of(2026, 12), Map.of(), missing))
        .extracting(StatsClient.DailyTotal::expense)
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(new BigDecimal("2"));
  }

  @Test
  void heatLevelSplitsIntoFourAgainstTheBiggestDay() {
    var max = new BigDecimal("1000");
    assertThat(StatsView.heatLevel(BigDecimal.ZERO, max)).isZero();
    assertThat(StatsView.heatLevel(BigDecimal.ONE, max)).isEqualTo(1);
    assertThat(StatsView.heatLevel(new BigDecimal("500"), max)).isEqualTo(2);
    assertThat(StatsView.heatLevel(new BigDecimal("501"), max)).isEqualTo(3);
    assertThat(StatsView.heatLevel(max, max)).isEqualTo(4);
  }

  @Test
  void yearlyModeShowsOneColumnPerYearWithoutPrior() {
    var period =
        new Period(Period.CUSTOM, YearMonth.of(2024, 1), YearMonth.of(2026, 12), Period.Unit.YEAR);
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
                    null),
                new KindView(CategoryKind.INCOME, List.of(), Map.of(), null)),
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
            filter(new String[] {"mode", "year"}, null, List.of(), List.of()),
            null,
            null,
            BookkeepingStatsScreenTest.columns(stats, true),
            null);
    var html = render(screen);
    assertThat(html).contains("<title>우리집 통계 2024년 ~ 2026년 · Bluesky 가계부</title>");
    assertThat(html).contains(">연</th>").contains(">2025년</a></th>");
    assertThat(html).contains("stats?year=2025").contains(">월별 ›</a>"); // 해 줄 끝 "월별 ›" → 그 해의 월별 통계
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
