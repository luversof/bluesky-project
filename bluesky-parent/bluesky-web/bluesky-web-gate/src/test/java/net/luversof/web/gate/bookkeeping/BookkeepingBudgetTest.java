package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.BookRole;
import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient.Budget;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.CategoryTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthCategoryTotal;
import net.luversof.web.gate.bookkeeping.support.BudgetView;

/** 예산: 대분류에 소분류 지출 합치기 · 기준통화만 · 넘침 · 월 화면 · 설정 입력 렌더. */
class BookkeepingBudgetTest {

  static final UUID BOOK = BookkeepingScreenTest.BOOK;
  static final List<Budget> BUDGETS =
      List.of(
          new Budget(UUID.randomUUID(), BOOK, null, new BigDecimal("100000")),
          new Budget(
              UUID.randomUUID(), BOOK, BookkeepingScreenTest.FOOD.id(), new BigDecimal("30000")));
  static final List<CategoryTotal> TOTALS =
      List.of(
          new CategoryTotal(
              BookkeepingScreenTest.FOOD.id(),
              CategoryKind.EXPENSE,
              "KRW",
              new BigDecimal("20000")),
          new CategoryTotal(
              BookkeepingScreenTest.COFFEE.id(),
              CategoryKind.EXPENSE,
              "KRW",
              new BigDecimal("15000")),
          new CategoryTotal(
              BookkeepingScreenTest.COFFEE.id(), CategoryKind.EXPENSE, "USD", new BigDecimal("9")),
          new CategoryTotal(
              BookkeepingScreenTest.SALARY.id(),
              CategoryKind.INCOME,
              "KRW",
              new BigDecimal("3000000")));
  static final List<net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category> CATS =
      List.of(
          BookkeepingScreenTest.FOOD, BookkeepingScreenTest.COFFEE, BookkeepingScreenTest.SALARY);

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  @Test
  void inputShowsPlainAmountOrBlank() {
    assertThat(BudgetView.input(BUDGETS, null)).isEqualTo("100000");
    assertThat(BudgetView.input(BUDGETS, BookkeepingScreenTest.SALARY.id())).isEmpty();
  }

  /** 예산 칸 아래 참고값: 지난 3달 평균 - 소분류는 대분류에, 기준통화 지출만. */
  /** 마지막 내역이 지난달 초에 멈췄으면 그 달도 평균에서 뺀다. 기준일(25일)로 달을 가른다. */
  @Test
  void averageLeavesOutTheMonthStillBeingFilled() {
    var current = java.time.YearMonth.of(2027, 1);
    assertThat(
            net.luversof.web.gate.bookkeeping.support.Period.filling(
                current, java.time.LocalDate.of(2026, 12, 2), 25))
        .isEqualTo(java.time.YearMonth.of(2026, 12));
    assertThat(
            net.luversof.web.gate.bookkeeping.support.Period.filling(
                current, java.time.LocalDate.of(2026, 12, 25), 25))
        .isEqualTo(current);
    assertThat(net.luversof.web.gate.bookkeeping.support.Period.filling(current, null, 25))
        .isEqualTo(current);
  }

  @Test
  void recentAveragesMergeChildrenAndKeepBaseCurrencyExpenses() {
    var food = BookkeepingSettingsScreenTest.FOOD;
    var coffee = BookkeepingSettingsScreenTest.COFFEE;
    var totals =
        List.of(
            monthTotal("2026-08", food.id(), CategoryKind.EXPENSE, "KRW", "30000"),
            monthTotal("2026-09", coffee.id(), CategoryKind.EXPENSE, "KRW", "15000"),
            monthTotal("2026-09", coffee.id(), CategoryKind.EXPENSE, "USD", "9"),
            monthTotal("2026-10", null, CategoryKind.EXPENSE, "KRW", "3000"),
            monthTotal("2026-10", food.id(), CategoryKind.INCOME, "KRW", "999999"));
    var averages =
        BudgetView.recentAverages(
            totals,
            net.luversof.web.gate.bookkeeping.support.BookkeepingView.categoriesById(
                List.of(food, coffee)),
            "KRW",
            3);
    assertThat(averages.get(food.id().toString())).isEqualByComparingTo("15000");
    assertThat(averages.get(BudgetView.TOTAL)).isEqualByComparingTo("16000");
    assertThat(averages).doesNotContainKey(coffee.id().toString());
  }

  @Test
  void settingsBudgetFormShowsRecentAverageUnderInputs() {
    var page = BookkeepingSettingsScreenTest.page("plan", BookRole.MEMBER, null, null, null);
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/settings.jte",
            java.util.Map.of(
                "page",
                page,
                "currencies",
                net.luversof.web.gate.bookkeeping.support.BookkeepingView.CURRENCIES,
                "budgetHints",
                java.util.Map.of(
                    BudgetView.TOTAL,
                    new BigDecimal("16000"),
                    BookkeepingSettingsScreenTest.FOOD.id().toString(),
                    new BigDecimal("15000.6"))));
    assertThat(html)
        .contains(
            "지난 3달 평균 <span data-bk-average class=\"amount-value tabular-nums\">16,000</span>")
        .contains("data-bk-fill-average class")
        .contains("<span data-bk-average class=\"amount-value tabular-nums\">15,001</span>");
    // 참고값을 못 불러오면 줄이 없다
    assertThat(BookkeepingSettingsScreenTest.render(page))
        .doesNotContain("지난 3달 평균", "data-bk-fill-average class");
  }

  static MonthCategoryTotal monthTotal(
      String month, UUID categoryId, CategoryKind kind, String currency, String amount) {
    return new MonthCategoryTotal(
        java.time.YearMonth.parse(month), categoryId, kind, currency, new BigDecimal(amount));
  }

  @Test
  void settingsBudgetFormListsTotalAndExpenseParents() {
    var page = BookkeepingSettingsScreenTest.page("plan", BookRole.MEMBER, null, null, null);
    // 숨긴 분류: 예산이 남아 있으면 칸을 보여 지울 수 있게 하고, 없으면 두지 않는다
    var hidden = hiddenCategory("옛 분류");
    var hiddenWithout = hiddenCategory("예산 없는 옛 분류");
    var categories = new java.util.ArrayList<>(page.categories());
    categories.add(hidden);
    categories.add(hiddenWithout);
    var html =
        BookkeepingSettingsScreenTest.render(
            new SettingsPage(
                page.tab(),
                page.book(),
                page.myRole(),
                categories,
                page.assets(),
                page.members(),
                null,
                null,
                null,
                List.of(
                    BUDGETS.get(0),
                    new Budget(
                        UUID.randomUUID(),
                        BOOK,
                        BookkeepingSettingsScreenTest.FOOD.id(),
                        new BigDecimal("30000")),
                    new Budget(UUID.randomUUID(), BOOK, hidden.id(), new BigDecimal("7000"))),
                List.of(),
                List.of(),
                null,
                List.of(),
                List.of()));
    assertThat(html).contains("action=\"/bookkeeping/" + BOOK + "/settings/budgets\"");
    assertThat(html).contains("name=\"budget.total\" value=\"100,000\"");
    assertThat(html)
        .contains(
            "name=\"budget." + BookkeepingSettingsScreenTest.FOOD.id() + "\" value=\"30,000\"");
    assertThat(html)
        .doesNotContain("name=\"budget." + BookkeepingSettingsScreenTest.COFFEE.id() + "\"");

    assertThat(html)
        .contains("name=\"budget." + hidden.id() + "\" value=\"7,000\"")
        .doesNotContain("name=\"budget." + hiddenWithout.id() + "\"");

    var failed =
        BookkeepingSettingsScreenTest.render(
            new SettingsPage(
                page.tab(),
                page.book(),
                page.myRole(),
                page.categories(),
                page.assets(),
                page.members(),
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                List.of(),
                List.of()));
    assertThat(failed).contains("예산을 불러오지 못했습니다.").doesNotContain("/settings/budgets\"");
  }

  private static net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category
      hiddenCategory(String name) {
    return new net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category(
        UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, name, 0, true, false);
  }
}
