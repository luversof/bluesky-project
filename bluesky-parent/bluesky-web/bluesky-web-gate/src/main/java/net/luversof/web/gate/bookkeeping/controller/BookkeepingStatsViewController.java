package net.luversof.web.gate.bookkeeping.controller;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.luversof.boot.exception.BlueskyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.StatsView;
import net.luversof.web.gate.bookkeeping.support.StatsView.FlowRow;
import net.luversof.web.gate.bookkeeping.support.StatsView.Slice;
import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 통계 화면: 월별(고른 해의 1~12월, 한 칸 = 한 달) 또는 연별(첫 내역의 해부터 올해까지, 한 칸 = 한 해)의 수입 · 지출. 임의 기간 · 필터는 없다 - 좁혀
 * 보는 것은 내역이 맡는다(docs/design/bookkeeping-ui-v3.md).
 *
 * <p>요약 → 칸별 막대 → 칸별 표 → 분류별(지출 | 수입) → 분류 × 칸 표. 월별은 전년 대비와 예산(월 예산 × 지난 달 수)을 붙인다.
 */
@Controller
@RequestMapping(value = "/bookkeeping", produces = MediaType.TEXT_HTML_VALUE)
public class BookkeepingStatsViewController {

  private static final Logger log = LoggerFactory.getLogger(BookkeepingStatsViewController.class);

  /**
   * 분류별 한 장에 쓰는 것(통화 · 기간 · 종류별 조각).
   *
   * @param kinds 지출 다음 수입
   */
  public record StatsPage(
      Book book,
      Period period,
      String currency,
      List<String> currencies,
      List<KindView> kinds,
      List<String> fxMissing) {

    /** 기준통화 환산 보기인가. */
    public boolean converted() {
      return StatsView.CONVERTED.equals(currency);
    }

    /** 금액을 적을 통화(환산 보기면 기준통화). */
    public String displayCurrency() {
      return converted() ? book.baseCurrency() : currency;
    }
  }

  /**
   * 분류별 한 종류(대분류). budgets 는 월별 · 지출 · 기준통화일 때만.
   *
   * @param prior 전년의 조각별 금액(연별은 빈 맵)
   * @param heat 분류 × 칸(달 · 해) 표
   */
  public record KindView(
      CategoryKind kind,
      List<Slice> slices,
      Map<UUID, BigDecimal> prior,
      StatsView.Heat heat,
      StatsView.Budgets budgets) {

    public BigDecimal priorTotal() {
      return prior.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }

  /**
   * 통계 화면 한 장.
   *
   * @param year 연별인가(아니면 월별)
   * @param month 월별이면 고른 해의 1월, 연별이면 올해 1월
   * @param rows 월별이면 1~12월, 연별이면 해마다
   * @param prior 월별의 전년 합, 연별이거나 받지 못했으면 null
   * @param kind 분류별 탭(지출 · 수입)
   */
  public record StatsScreen(
      StatsPage stats,
      boolean year,
      YearMonth month,
      List<Integer> years,
      List<FlowRow> rows,
      FlowRow total,
      FlowRow prior,
      CategoryKind kind) {

    public Book book() {
      return stats.book();
    }

    public Period period() {
      return stats.period();
    }

    /** 고른 탭의 분류별. */
    public KindView kindView() {
      return stats.kinds().stream().filter(k -> k.kind() == kind).findFirst().orElseThrow();
    }

    /** 통계 주소(같은 통화 · 탭). 월별은 그 해, 연별은 해가 없다. */
    public String href(boolean yearMode, YearMonth m, CategoryKind k) {
      var b =
          org.springframework.web.util.UriComponentsBuilder.fromPath(
              "/bookkeeping/" + book().id() + "/stats");
      if (yearMode) {
        b.queryParam("mode", "year");
      } else {
        b.queryParam("year", m.getYear());
      }
      if (stats.currencies().size() > 1) {
        b.queryParam("currency", stats.currency());
      }
      if (k == CategoryKind.INCOME) {
        b.queryParam("kind", k.name());
      }
      return b.encode().toUriString();
    }

    /** 월별의 이전 · 다음 해. */
    public String shiftHref(int direction) {
      return href(false, month.plusYears(direction), kind);
    }
  }

  private final BookClient bookClient;
  private final CategoryClient categoryClient;
  private final BudgetClient budgetClient;
  private final BookkeepingStatsLoader loader;
  private final EntryClient entryClient;

  public BookkeepingStatsViewController(
      BookClient bookClient,
      CategoryClient categoryClient,
      BudgetClient budgetClient,
      BookkeepingStatsLoader loader,
      EntryClient entryClient) {
    this.bookClient = bookClient;
    this.categoryClient = categoryClient;
    this.budgetClient = budgetClient;
    this.loader = loader;
    this.entryClient = entryClient;
  }

  @GetMapping("/{bookId}/stats")
  public String stats(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String mode,
      @RequestParam(required = false) Integer year,
      @RequestParam(required = false) String month,
      @RequestParam(required = false) String currency,
      @RequestParam(required = false) CategoryKind kind,
      HttpServletRequest request,
      HttpServletResponse response,
      Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    var userId = UserUtil.requireUserId();
    Book book;
    try {
      book = bookClient.get(bookId, userId);
    } catch (BlueskyException e) {
      return BookkeepingViewController.forbidden(e, response, model);
    }
    var current = Period.currentMonth(book.monthStartDay());
    var yearMode = "year".equals(mode);
    // month=yyyy-MM 은 내역 · 옛 링크에서 온다 - 그 달의 해로 본다.
    var parsed = BookkeepingView.parseMonth(month);
    var shownYear = year != null ? year : parsed != null ? parsed.getYear() : current.getYear();
    var shown = YearMonth.of(yearMode ? current.getYear() : shownYear, 1);
    var years = BookkeepingViewController.years(entryClient, bookId, userId, shown);
    var period =
        yearMode
            ? new Period(
                Period.CUSTOM,
                YearMonth.of(years.stream().min(Integer::compare).orElse(current.getYear()), 1),
                YearMonth.of(current.getYear(), 12),
                Period.Unit.YEAR)
            : new Period(Period.CUSTOM, shown, shown.plusMonths(11), Period.Unit.MONTH);
    var previous = yearMode ? null : period.previous();
    var categories = categoryClient.list(bookId, userId);

    var data =
        loader.categories(
            bookId,
            userId,
            book,
            previous == null ? period.start() : previous.start(),
            period.end(),
            currency);
    var monthly = StatsView.monthTotals(data.rows());
    var totalLabel = BookkeepingView.msg("bookkeeping.stats.total");
    var rows = StatsView.flowRows(monthly, period);
    var display = data.displayCurrency();

    var missing = new java.util.TreeSet<String>();
    if (data.fxMissing() != null) {
      missing.addAll(data.fxMissing());
    }
    var kinds = new ArrayList<KindView>();
    for (var k : List.of(CategoryKind.EXPENSE, CategoryKind.INCOME)) {
      kinds.add(
          new KindView(
              k,
              StatsView.slices(
                  StatsView.sumCategories(data.rows(), period), categories, display, k, null),
              previous == null
                  ? Map.of()
                  : StatsView.amounts(
                      StatsView.slices(
                          StatsView.sumCategories(data.rows(), previous),
                          categories,
                          display,
                          k,
                          null)),
              StatsView.heat(data.rows(), categories, display, k, null, period),
              !yearMode && k == CategoryKind.EXPENSE && display.equals(book.baseCurrency())
                  ? budgets(bookId, userId, budgetMonths(period, current))
                  : null));
    }
    model.addAttribute(
        "page",
        new StatsScreen(
            new StatsPage(
                book,
                period,
                data.currency(),
                data.currencies(),
                List.copyOf(kinds),
                List.copyOf(missing)),
            yearMode,
            shown,
            years,
            rows,
            StatsView.flowTotal(rows, totalLabel),
            previous == null
                ? null
                : StatsView.flowTotal(StatsView.flowRows(monthly, previous), totalLabel),
            kind == CategoryKind.INCOME ? CategoryKind.INCOME : CategoryKind.EXPENSE));
    return "bookkeeping/stats";
  }

  /** 예산과 견줄 달 수: 올해면 이번 달까지, 지난 해 · 앞으로의 해는 12. */
  public static int budgetMonths(Period period, YearMonth current) {
    return period.contains(current)
        ? (int) ChronoUnit.MONTHS.between(period.start(), current) + 1
        : (int) period.months();
  }

  /** 곁가지 - 예산이 없거나 못 불러오면 열을 빼고 그린다. 월 예산을 months 배로 늘려 한 해 합과 견준다. */
  private StatsView.Budgets budgets(UUID bookId, UUID userId, int months) {
    try {
      var list = budgetClient.list(bookId, userId);
      return list.isEmpty() ? null : StatsView.Budgets.of(list).times(months);
    } catch (RuntimeException e) {
      log.warn("bookkeeping budgets unavailable", e);
      return null;
    }
  }
}
