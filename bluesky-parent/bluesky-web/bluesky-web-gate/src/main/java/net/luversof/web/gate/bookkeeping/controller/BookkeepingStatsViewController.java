package net.luversof.web.gate.bookkeeping.controller;

import java.math.BigDecimal;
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
import net.luversof.web.gate.bookkeeping.support.NetWorthView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.StatsView;
import net.luversof.web.gate.bookkeeping.support.StatsView.FlowRow;
import net.luversof.web.gate.bookkeeping.support.StatsView.Slice;
import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 분석 화면: 수입 · 지출(현금흐름)과 분류별. 둘 다 공통 기간(Period)을 쓰고 한 통화씩(또는 기준통화 환산) 본다.
 *
 * <p>분류별은 바로 앞 같은 길이 기간과 비교하고, 여러 달이면 분류 × 칸 표를 더한다. 수입 · 지출은 전년 같은 기간과 비교할 수 있다.
 */
@Controller
@RequestMapping(value = "/bookkeeping", produces = MediaType.TEXT_HTML_VALUE)
public class BookkeepingStatsViewController {

  private static final Logger log = LoggerFactory.getLogger(BookkeepingStatsViewController.class);

  /**
   * 분류별 화면 한 장: 지출 · 수입을 함께(PC 는 나란히 - 넓은 화면에서 탭으로 나눌 까닭이 없다, 2026-12-01).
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

    /** 펼친 대분류(어느 종류든 하나). 없으면 null. */
    public Category parent() {
      return kinds.stream().map(KindView::parent).filter(c -> c != null).findFirst().orElse(null);
    }
  }

  /**
   * 분류별 한 종류. parent 가 있으면 그 대분류를 펼친 상태. budgets 는 한 달 · 지출 · 대분류 · 기준통화일 때만.
   *
   * @param prior 바로 앞 같은 길이 기간의 조각별 금액
   * @param heat 여러 달일 때 분류 × 칸 표, 한 달이면 null
   */
  public record KindView(
      CategoryKind kind,
      Category parent,
      List<Slice> slices,
      Map<UUID, BigDecimal> prior,
      StatsView.Heat heat,
      StatsView.Budgets budgets) {

    public BigDecimal priorTotal() {
      return prior.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }

  /**
   * 수입 · 지출 화면 한 장.
   *
   * @param priorRows compare 면 전년 같은 기간의 칸들(rows 와 같은 순서), 아니면 null
   */
  public record CashflowPage(
      Book book,
      Period period,
      String currency,
      List<String> currencies,
      List<FlowRow> rows,
      FlowRow total,
      boolean compare,
      List<FlowRow> priorRows,
      FlowRow priorTotal,
      List<String> fxMissing) {

    public boolean converted() {
      return StatsView.CONVERTED.equals(currency);
    }

    public String displayCurrency() {
      return converted() ? book.baseCurrency() : currency;
    }
  }

  private final BookClient bookClient;
  private final CategoryClient categoryClient;
  private final BudgetClient budgetClient;
  private final BookkeepingStatsLoader loader;
  private final AssetClient assetClient;
  private final EntryClient entryClient;

  public BookkeepingStatsViewController(
      BookClient bookClient,
      CategoryClient categoryClient,
      BudgetClient budgetClient,
      BookkeepingStatsLoader loader,
      AssetClient assetClient,
      EntryClient entryClient) {
    this.entryClient = entryClient;
    this.assetClient = assetClient;
    this.bookClient = bookClient;
    this.categoryClient = categoryClient;
    this.budgetClient = budgetClient;
    this.loader = loader;
  }

  @GetMapping("/{bookId}/stats")
  public String stats(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String preset,
      @RequestParam(required = false) String start,
      @RequestParam(required = false) String end,
      @RequestParam(required = false) String unit,
      @RequestParam(required = false) String currency,
      @RequestParam(required = false) UUID parent,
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
    var asked =
        Period.of(preset, start, end, unit, Period.currentMonth(book.monthStartDay()), "thisMonth");
    // 전체는 전기 대비를 받지 않는다(같은 길이 앞이면 api 상한을 넘는다) - 증감 칸은 "-"
    var data =
        loader.categories(
            bookId,
            userId,
            book,
            asked.isAll() ? asked.start() : asked.previous().start(),
            asked.end(),
            currency);
    var period =
        asked.startingAt(
            data.rows().stream()
                .map(StatsClient.MonthCategoryTotal::month)
                .filter(asked::contains)
                .min(Comparator.naturalOrder())
                .orElse(null));
    var previous = period.previous();
    var categories = categoryClient.list(bookId, userId);
    var kinds = kindViews(bookId, userId, book, data, categories, period, previous, parent);
    model.addAttribute(
        "page",
        new StatsPage(book, period, data.currency(), data.currencies(), kinds, data.fxMissing()));
    return "bookkeeping/stats";
  }

  /** 지출 · 수입 한 종류씩: 기간 조각, 바로 앞 같은 길이 기간 금액, 여러 달이면 칸 표, 한 달 · 지출 · 대분류 · 기준통화면 예산. */
  private List<KindView> kindViews(
      UUID bookId,
      UUID userId,
      Book book,
      BookkeepingStatsLoader.Picked<StatsClient.MonthCategoryTotal> data,
      List<Category> categories,
      Period period,
      Period previous,
      UUID parent) {
    var display = data.displayCurrency();
    var kinds = new java.util.ArrayList<KindView>();
    for (var kind : List.of(CategoryKind.EXPENSE, CategoryKind.INCOME)) {
      var parentCategory =
          parent == null
              ? null
              : categories.stream()
                  .filter(c -> c.id().equals(parent) && c.parentId() == null && c.kind() == kind)
                  .findFirst()
                  .orElse(null);
      var parentId = parentCategory == null ? null : parentCategory.id();
      kinds.add(
          new KindView(
              kind,
              parentCategory,
              StatsView.slices(
                  StatsView.sumCategories(data.rows(), period),
                  categories,
                  display,
                  kind,
                  parentId),
              StatsView.amounts(
                  StatsView.slices(
                      StatsView.sumCategories(data.rows(), previous),
                      categories,
                      display,
                      kind,
                      parentId)),
              period.months() > 1
                  ? StatsView.heat(data.rows(), categories, display, kind, parentId, period)
                  : null,
              period.months() == 1
                      && kind == CategoryKind.EXPENSE
                      && parentCategory == null
                      && display.equals(book.baseCurrency())
                  ? budgets(bookId, userId)
                  : null));
    }
    return List.copyOf(kinds);
  }

  /**
   * 월간 리포트 한 장: 한 달의 핵심 숫자 · 분류별(전월 대비 · 예산) · 가장 큰 지출. 금액은 기준통화 환산.
   *
   * @param stats 그 달 하나를 기간으로 한 분류별(지출 · 수입)
   */
  public record ReportPage(
      Book book,
      StatsClient.MonthRange range,
      StatsPage stats,
      FlowRow now,
      FlowRow before,
      BigDecimal netWorth,
      BigDecimal netWorthBefore,
      List<EntryClient.Entry> topExpenses,
      Map<UUID, AssetBalance> assetsById,
      Map<UUID, Category> categoriesById,
      List<String> fxMissing) {}

  static final int REPORT_TOP = 5;

  @GetMapping("/{bookId}/report")
  public String report(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String month,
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
    var parsed = BookkeepingView.parseMonth(month);
    var target = parsed == null ? Period.currentMonth(book.monthStartDay()) : parsed;
    var range = loader.monthRange(bookId, userId, target);
    var period = new Period(Period.CUSTOM, target, target, Period.Unit.MONTH);
    var previous = period.previous();
    var base = book.baseCurrency();
    var categories = categoryClient.list(bookId, userId);
    var data =
        loader.categories(bookId, userId, book, previous.start(), target, StatsView.CONVERTED);
    var stats =
        new StatsPage(
            book,
            period,
            data.currency(),
            data.currencies(),
            kindViews(bookId, userId, book, data, categories, period, previous, null),
            data.fxMissing());
    var flow = loader.flow(bookId, userId, book, previous.start(), target, StatsView.CONVERTED);
    var rows =
        StatsView.flowRows(
            flow.rows(), new Period(Period.CUSTOM, previous.start(), target, Period.Unit.MONTH));
    var assetList = assetClient.list(bookId, userId);
    var assets = assetList.stream().map(AssetBalance::asset).toList();
    var worth =
        NetWorthView.of(
            loader.balances(bookId, userId, previous.start(), target),
            assets,
            base,
            assets.stream().anyMatch(a -> !a.currency().equals(base))
                ? loader.rates(bookId, userId, previous.start(), target)
                : Map.of(),
            period);
    var top =
        entryClient
            .search(
                bookId, userId, range.from().toString(), range.to().toString(), null, null, null)
            .stream()
            .filter(e -> e.type() == net.luversof.web.gate.bookkeeping.constant.EntryType.EXPENSE)
            .sorted(java.util.Comparator.comparing(EntryClient.Entry::amount).reversed())
            .limit(REPORT_TOP)
            .toList();
    var missing = new java.util.TreeSet<String>(worth.missing());
    if (data.fxMissing() != null) {
      missing.addAll(data.fxMissing());
    }
    if (flow.fxMissing() != null) {
      missing.addAll(flow.fxMissing());
    }
    model.addAttribute(
        "page",
        new ReportPage(
            book,
            range,
            stats,
            rows.get(1),
            rows.get(0),
            worth.net(),
            worth.netStart(),
            top,
            BookkeepingView.assetsById(assetList),
            BookkeepingView.categoriesById(categories),
            List.copyOf(missing)));
    return "bookkeeping/report";
  }

  @GetMapping("/{bookId}/cashflow")
  public String cashflow(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String preset,
      @RequestParam(required = false) String start,
      @RequestParam(required = false) String end,
      @RequestParam(required = false) String unit,
      @RequestParam(required = false) String currency,
      @RequestParam(required = false) boolean compare,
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
    var asked =
        Period.of(preset, start, end, unit, Period.currentMonth(book.monthStartDay()), "last12");
    var data =
        loader.flow(
            bookId,
            userId,
            book,
            compare ? asked.yearAgo().start() : asked.start(),
            asked.end(),
            currency);
    var period =
        asked.startingAt(
            data.rows().stream()
                .filter(m -> asked.contains(m.month()))
                .filter(m -> m.income().signum() != 0 || m.expense().signum() != 0)
                .map(StatsClient.MonthTotal::month)
                .min(Comparator.naturalOrder())
                .orElse(null));
    var yearAgo = period.yearAgo();
    var totalLabel = BookkeepingView.msg("bookkeeping.stats.total");
    var rows = StatsView.flowRows(data.rows(), period);
    var priorRows = compare ? StatsView.flowRows(data.rows(), yearAgo) : null;
    model.addAttribute(
        "page",
        new CashflowPage(
            book,
            period,
            data.currency(),
            data.currencies(),
            rows,
            StatsView.flowTotal(rows, totalLabel),
            compare,
            priorRows,
            priorRows == null ? null : StatsView.flowTotal(priorRows, totalLabel),
            data.fxMissing()));
    return "bookkeeping/cashflow";
  }

  /** 자산 추이 화면 한 장. 금액은 기준통화 환산(자산별 표만 자산 통화). */
  public record NetWorthPage(
      Book book,
      Period period,
      NetWorthView.Result result,
      AssetClient.Asset selected,
      List<NetWorthView.Point> selectedPoints) {

    public NetWorthPage(Book book, Period period, NetWorthView.Result result) {
      this(book, period, result, null, List.of());
    }
  }

  @GetMapping("/{bookId}/networth")
  public String networth(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String preset,
      @RequestParam(required = false) String start,
      @RequestParam(required = false) String end,
      @RequestParam(required = false) String unit,
      @RequestParam(required = false) UUID asset,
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
    var asked =
        Period.of(preset, start, end, unit, Period.currentMonth(book.monthStartDay()), "last12");
    var from = asked.start().minusMonths(1); // 시작 잔액 = 시작 달 바로 앞 달 끝
    var assets = assetClient.list(bookId, userId).stream().map(AssetBalance::asset).toList();
    var balances = loader.balances(bookId, userId, from, asked.end());
    var period = asked.startingAt(NetWorthView.firstChange(balances));
    var result =
        NetWorthView.of(
            balances,
            assets,
            book.baseCurrency(),
            assets.stream().anyMatch(a -> !a.currency().equals(book.baseCurrency()))
                ? loader.rates(bookId, userId, from, period.end())
                : Map.of(),
            period);
    var selected =
        asset == null
            ? null
            : assets.stream().filter(a -> a.id().equals(asset)).findFirst().orElse(null);
    model.addAttribute(
        "page",
        new NetWorthPage(
            book,
            period,
            result,
            selected,
            selected == null
                ? List.of()
                : NetWorthView.assetPoints(balances, selected.id(), period)));
    return "bookkeeping/networth";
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
