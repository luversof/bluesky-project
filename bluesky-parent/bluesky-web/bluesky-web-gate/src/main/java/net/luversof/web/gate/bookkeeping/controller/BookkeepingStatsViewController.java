package net.luversof.web.gate.bookkeeping.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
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
import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.FxView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.StatsView;
import net.luversof.web.gate.bookkeeping.support.StatsView.FlowRow;
import net.luversof.web.gate.bookkeeping.support.StatsView.Slice;
import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 통계 화면: 한 달(월) 또는 한 해(연)의 수입 · 지출. 임의 기간 · 필터는 없다 - 좁혀 보는 것은 내역이 맡고, 통계에서 무언가를 누르면 필터가 걸린 내역으로
 * 간다(docs/design/bookkeeping-ui-v3.md).
 *
 * <p>월: 요약(전월 대비) → 분류별(지출 | 수입, 예산 열) → 일별 지출 → 큰 지출 5건. 연: 요약(전년 대비) → 월별 막대 → 1~12월 표 → 분류 × 월
 * 표.
 */
@Controller
@RequestMapping(value = "/bookkeeping", produces = MediaType.TEXT_HTML_VALUE)
public class BookkeepingStatsViewController {

  private static final Logger log = LoggerFactory.getLogger(BookkeepingStatsViewController.class);

  static final int TOP_EXPENSES = 5;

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
   * 분류별 한 종류(대분류). budgets 는 월 · 지출 · 기준통화일 때만.
   *
   * @param prior 바로 앞 기간(전월 · 전년)의 조각별 금액
   * @param heat 연이면 분류 × 월 표, 월이면 null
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
   * @param year 연 보기인가(아니면 월)
   * @param month 월 보기의 달(연 보기면 그해 1월)
   * @param rows 월 보기면 그 달 한 칸, 연 보기면 1~12월
   * @param prior 바로 앞 기간(전월 · 전년) 합, 받지 못했으면 null
   * @param days 월 보기의 일별 지출(그 달 날짜마다), 연 보기면 빈 목록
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
      List<DayAmount> days,
      CategoryKind kind,
      List<EntryClient.Entry> topExpenses,
      Map<UUID, AssetBalance> assetsById,
      Map<UUID, Category> categoriesById) {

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

    /** 통계 주소(같은 통화 · 탭). */
    public String href(boolean yearMode, YearMonth m, CategoryKind k) {
      var b =
          org.springframework.web.util.UriComponentsBuilder.fromPath(
              "/bookkeeping/" + book().id() + "/stats");
      if (yearMode) {
        b.queryParam("mode", "year").queryParam("year", m.getYear());
      } else {
        b.queryParam("month", m.toString());
      }
      if (stats.currencies().size() > 1) {
        b.queryParam("currency", stats.currency());
      }
      if (k == CategoryKind.INCOME) {
        b.queryParam("kind", k.name());
      }
      return b.encode().toUriString();
    }

    /** 이전 · 다음(월 보기는 한 달, 연 보기는 한 해). */
    public String shiftHref(int direction) {
      return href(year, year ? month.plusYears(direction) : month.plusMonths(direction), kind);
    }
  }

  /** 하루의 지출(표시 통화). */
  public record DayAmount(LocalDate date, BigDecimal amount) {}

  private final BookClient bookClient;
  private final CategoryClient categoryClient;
  private final BudgetClient budgetClient;
  private final BookkeepingStatsLoader loader;
  private final AssetClient assetClient;
  private final EntryClient entryClient;
  private final StatsClient statsClient;

  public BookkeepingStatsViewController(
      BookClient bookClient,
      CategoryClient categoryClient,
      BudgetClient budgetClient,
      BookkeepingStatsLoader loader,
      AssetClient assetClient,
      EntryClient entryClient,
      StatsClient statsClient) {
    this.bookClient = bookClient;
    this.categoryClient = categoryClient;
    this.budgetClient = budgetClient;
    this.loader = loader;
    this.assetClient = assetClient;
    this.entryClient = entryClient;
    this.statsClient = statsClient;
  }

  @GetMapping("/{bookId}/stats")
  public String stats(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String mode,
      @RequestParam(required = false) String month,
      @RequestParam(required = false) Integer year,
      @RequestParam(required = false) Integer y,
      @RequestParam(required = false) Integer m,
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
    var parsed =
        month == null && y != null && m != null && m >= 1 && m <= 12
            ? YearMonth.of(y, m)
            : BookkeepingView.parseMonth(month);
    var shown =
        yearMode
            ? YearMonth.of(year == null ? current.getYear() : year, 1)
            : parsed == null ? current : parsed;
    var period =
        yearMode
            ? new Period(Period.CUSTOM, shown, shown.plusMonths(11), Period.Unit.MONTH)
            : new Period(Period.CUSTOM, shown, shown, Period.Unit.MONTH);
    var previous = period.previous();
    var categories = categoryClient.list(bookId, userId);
    var assetList = assetClient.list(bookId, userId);

    var data = loader.categories(bookId, userId, book, previous.start(), period.end(), currency);
    var monthly = StatsView.monthTotals(data.rows());
    var totalLabel = BookkeepingView.msg("bookkeeping.stats.total");
    var rows = StatsView.flowRows(monthly, period);
    var priorRows = StatsView.flowRows(monthly, previous);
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
              StatsView.amounts(
                  StatsView.slices(
                      StatsView.sumCategories(data.rows(), previous),
                      categories,
                      display,
                      k,
                      null)),
              yearMode ? StatsView.heat(data.rows(), categories, display, k, null, period) : null,
              !yearMode && k == CategoryKind.EXPENSE && display.equals(book.baseCurrency())
                  ? budgets(bookId, userId)
                  : null));
    }
    var days =
        yearMode
            ? List.<DayAmount>of()
            : days(bookId, userId, book, shown, data.converted(), display, missing);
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
            BookkeepingViewController.years(entryClient, bookId, userId, shown),
            rows,
            StatsView.flowTotal(rows, totalLabel),
            StatsView.flowTotal(priorRows, totalLabel),
            days,
            kind == CategoryKind.INCOME ? CategoryKind.INCOME : CategoryKind.EXPENSE,
            yearMode ? List.of() : topExpenses(bookId, userId, shown),
            BookkeepingView.assetsById(assetList),
            BookkeepingView.categoriesById(categories)));
    return "bookkeeping/stats";
  }

  /** 한 달의 일별 지출(그 달 날짜마다, 없는 날은 0). 환산 보기면 그 달 환율로 기준통화로 바꾸고, 환율이 없는 통화는 빼고 missing 에 남긴다. */
  private List<DayAmount> days(
      UUID bookId,
      UUID userId,
      Book book,
      YearMonth month,
      boolean converted,
      String display,
      java.util.Set<String> missing) {
    var stats = statsClient.month(bookId, userId, month.toString());
    var rates =
        converted
            ? loader.rates(bookId, userId, month, month).getOrDefault(month, Map.of())
            : Map.<String, BigDecimal>of();
    var byDay = new java.util.TreeMap<LocalDate, BigDecimal>();
    for (var d = stats.range().from(); !d.isAfter(stats.range().to()); d = d.plusDays(1)) {
      byDay.put(d, BigDecimal.ZERO);
    }
    for (var t : stats.daily()) {
      BigDecimal amount;
      if (converted) {
        amount = FxView.toBase(t.expense(), t.currency(), book.baseCurrency(), rates);
        if (amount == null) {
          missing.add(t.currency() + " " + month);
          continue;
        }
      } else if (t.currency().equals(display)) {
        amount = t.expense();
      } else {
        continue;
      }
      byDay.merge(t.date(), amount, BigDecimal::add);
    }
    return byDay.entrySet().stream().map(e -> new DayAmount(e.getKey(), e.getValue())).toList();
  }

  /**
   * 그 달 금액이 큰 지출 5건.
   *
   * <p>shortcut: 검색 api 가 최근 2000건까지만 주어 한 달 2000건을 넘으면 최근 2000건 안에서 고른다. 그럴 일이 생기면 api 에 금액순을 더한다.
   */
  private List<EntryClient.Entry> topExpenses(UUID bookId, UUID userId, YearMonth month) {
    var range = loader.monthRange(bookId, userId, month);
    return entryClient
        .search(bookId, userId, range.from().toString(), range.to().toString(), null, null, null)
        .stream()
        .filter(e -> e.type() == EntryType.EXPENSE)
        .sorted(Comparator.comparing(EntryClient.Entry::amount).reversed())
        .limit(TOP_EXPENSES)
        .toList();
  }

  /** 곁가지 - 예산이 없거나 못 불러오면 열을 빼고 그린다. */
  private StatsView.Budgets budgets(UUID bookId, UUID userId) {
    try {
      var list = budgetClient.list(bookId, userId);
      return list.isEmpty() ? null : StatsView.Budgets.of(list);
    } catch (RuntimeException e) {
      log.warn("bookkeeping budgets unavailable", e);
      return null;
    }
  }
}
