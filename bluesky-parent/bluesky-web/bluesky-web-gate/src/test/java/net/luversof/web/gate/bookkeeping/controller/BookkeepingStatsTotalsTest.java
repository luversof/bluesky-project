package net.luversof.web.gate.bookkeeping.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.ConcurrentModel;

import net.luversof.client.user.domain.LoginUser;
import net.luversof.client.user.security.LoginUserAuthenticationToken;
import net.luversof.web.gate.bookkeeping.BookkeepingScreenTest;
import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.Column;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.FxRateClient;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthCategoryTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthContentTotal;
import net.luversof.web.gate.bookkeeping.support.StatsView;

/** 채우는 중인 달의 비교를 위해 날수를 맞춘 자료가 합계에 섞이지 않는다. */
class BookkeepingStatsTotalsTest {

  private static final UUID BOOK = new UUID(1, 1);
  private static final UUID USER = new UUID(1, 2);
  private static final UUID FOOD = new UUID(1, 3);

  /** 마지막 내역이 지난달 2일이라 지난달이 채우는 중인 달이다. */
  private static final LocalDate ENTERED = YearMonth.now().minusMonths(1).atDay(2);

  private final ExecutorService executor = Executors.newFixedThreadPool(2);
  private BookkeepingStatsViewController controller;

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @BeforeEach
  void setUp() {
    var bookClient = mock(BookClient.class);
    var categoryClient = mock(CategoryClient.class);
    var statsClient = mock(StatsClient.class);
    var entryClient = mock(EntryClient.class);
    when(bookClient.get(BOOK, USER))
        .thenReturn(new BookClient.Book(BOOK, "시험", "KRW", 1, Instant.EPOCH));
    when(categoryClient.list(BOOK, USER))
        .thenReturn(
            List.of(new Category(FOOD, BOOK, null, CategoryKind.EXPENSE, "식비", 0, false, false)));
    when(entryClient.enteredUntil(BOOK, USER)).thenReturn(ENTERED);
    when(entryClient.firstDate(BOOK, USER))
        .thenReturn(new EntryClient.FirstDate(ENTERED.minusYears(2).withDayOfYear(1)));
    // 달마다 1000, 날수를 맞춰 부르면 10
    when(statsClient.categories(eq(BOOK), eq(USER), any(), any(), any(), any(), any()))
        .thenAnswer(call -> {
          var amount = new BigDecimal(call.getArgument(6) == null ? "1000" : "10");
          return months(call.getArgument(2), call.getArgument(3)).stream()
              .map(m -> new MonthCategoryTotal(m, FOOD, CategoryKind.EXPENSE, "KRW", amount))
              .toList();
        });
    when(statsClient.categories(eq(BOOK), eq(USER), any(), any()))
        .thenAnswer(call ->
            statsClient.categories(
                BOOK, USER, call.getArgument(2), call.getArgument(3), null, null, null));
    when(statsClient.contents(eq(BOOK), eq(USER), any(), any(), any(), any(), any()))
        .thenAnswer(call -> {
          var amount = new BigDecimal(call.getArgument(6) == null ? "1000" : "10");
          return months(call.getArgument(2), call.getArgument(3)).stream()
              .map(m -> new MonthContentTotal(m, "가게", FOOD, "KRW", amount, 1))
              .toList();
        });
    // 달마다 (달 번호 * 100)원 한 건
    when(statsClient.largest(eq(BOOK), eq(USER), any(), any(), any(), any(), any()))
        .thenAnswer(call ->
            months(call.getArgument(2), call.getArgument(3)).stream()
                .map(m ->
                    new StatsClient.LargeExpense(
                        m,
                        m.atDay(1),
                        "큰것",
                        FOOD,
                        "KRW",
                        BigDecimal.valueOf(m.getMonthValue() * 100L)))
                .toList());
    controller =
        new BookkeepingStatsViewController(
            bookClient,
            categoryClient,
            mock(BudgetClient.class),
            new BookkeepingStatsLoader(statsClient, mock(FxRateClient.class), executor),
            entryClient,
            mock(AssetClient.class),
            mock(MmbakClient.class));
    SecurityContextHolder.getContext()
        .setAuthentication(
            new LoginUserAuthenticationToken(
                new LoginUser(USER.toString(), "tester", "github", null, null, List.of())));
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
    executor.shutdownNow();
  }

  /** 마지막 내역이 든 달까지만 있다. */
  private static List<YearMonth> months(String start, String end) {
    var result = new ArrayList<YearMonth>();
    for (var m = YearMonth.parse(start);
        !m.isAfter(YearMonth.parse(end)) && !m.isAfter(YearMonth.from(ENTERED));
        m = m.plusMonths(1)) {
      result.add(m);
    }
    return result;
  }

  @Test
  void firstColumnAddsUpToTheOtherColumnsAndTheTable() {
    for (var mode : new String[] {"month", "year"}) {
      var page = open(mode);
      var parts =
          page.columns().stream()
              .skip(1)
              .map(BookkeepingStatsTotalsTest::expense)
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      assertThat(expense(page.columns().get(0)))
          .as(mode)
          .isPositive()
          .isEqualByComparingTo(parts)
          .isEqualByComparingTo(page.total().expense());
      assertThat(page.contents().get("").total().amount())
          .as(mode)
          .isEqualByComparingTo(page.total().expense());
    }
  }

  /** 큰 지출은 칸마다 그 기간의 것만, 금액이 큰 것부터 다섯 건까지. */
  @Test
  void largestExpensesFollowTheColumn() {
    var page = open("month");
    var all = page.largest().get("");
    assertThat(all).isNotEmpty().hasSizeLessThanOrEqualTo(5);
    assertThat(all)
        .extracting(StatsClient.LargeExpense::amount)
        .isSortedAccordingTo(java.util.Comparator.reverseOrder());
    var month = all.get(0).month();
    assertThat(page.largest().get(month.toString()))
        .extracting(StatsClient.LargeExpense::month)
        .containsExactly(month);
  }

  private static BigDecimal expense(Column column) {
    return StatsView.sum(column.kinds().get(0).slices());
  }

  private StatsScreen open(String mode) {
    var model = new ConcurrentModel();
    controller.stats(
        BOOK,
        mode,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        model);
    return (StatsScreen) model.getAttribute("page");
  }
}
