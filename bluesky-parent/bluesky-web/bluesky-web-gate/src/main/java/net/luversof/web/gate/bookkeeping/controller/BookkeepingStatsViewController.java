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
 * 분석 화면(수입 · 지출 · 분류별 · 월간 리포트를 하나로)과 자산 추이. 공통 기간(Period)을 쓰고 한 통화씩(또는 기준통화 환산) 본다.
 *
 * <p>분류별은 바로 앞 같은 길이 기간과 비교하고, 여러 달이면 분류 × 칸 표를 더한다. 추이는 전년 같은 기간과 비교할 수 있다.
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

  /**
   * 분석 화면 한 장(2026-12-03 - 수입 · 지출, 분류별, 월간 리포트를 합쳤다). 조건(자산 · 분류 · 검색어)을 걸면 요약 · 추이 · 분류별 · 큰 지출이
   * 모두 그 조건의 내역만 센다.
   *
   * @param prior 요약 줄 비교: compare 면 전년 같은 기간, 아니면 바로 앞 같은 길이 기간. 전체 · 받지 못했으면 null
   * @param priorRows compare 면 전년 같은 기간의 칸들(rows 와 같은 순서), 아니면 null
   * @param netWorth 한 달 · 조건 없음일 때 그 달 끝 순자산(기준통화), 아니면 null
   */
  public record AnalysisPage(
      StatsPage stats,
      Filter filter,
      List<AssetClient.Asset> assets,
      List<Category> categories,
      List<FlowRow> rows,
      FlowRow total,
      boolean compare,
      FlowRow prior,
      List<FlowRow> priorRows,
      BigDecimal netWorth,
      BigDecimal netWorthBefore,
      List<EntryClient.Entry> topExpenses,
      Map<UUID, AssetBalance> assetsById,
      Map<UUID, Category> categoriesById) {

    public Book book() {
      return stats.book();
    }

    public Period period() {
      return stats.period();
    }

    /** 기간 · 분류를 바꾸는 주소에 지켜 둘 파라미터(분류 빼고). */
    public String[] keep() {
      return keep(compare);
    }

    /** 전년 비교만 뒤집은 keepAll(비교 단추). */
    public String[] toggledCompare() {
      return withCategory(keep(!compare));
    }

    private String[] keep(boolean compare) {
      return new String[] {
        "currency",
        stats.currency(),
        "assetId",
        filter.assetId() == null ? null : filter.assetId().toString(),
        "q",
        filter.q(),
        "compare",
        compare ? "true" : null
      };
    }

    /** keep 에 고른 분류까지. */
    public String[] keepAll() {
      return withCategory(keep());
    }

    private String[] withCategory(String[] pairs) {
      return Period.with(
          pairs, "categoryId", filter.categoryId() == null ? null : filter.categoryId().toString());
    }
  }

  /** 분석 조건. 모두 null 이면 조건 없음. */
  public record Filter(UUID assetId, UUID categoryId, String q) {

    public boolean any() {
      return assetId != null || categoryId != null || q != null;
    }
  }

  static final int TOP_EXPENSES = 5;

  @GetMapping("/{bookId}/analysis")
  public String analysis(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String preset,
      @RequestParam(required = false) String start,
      @RequestParam(required = false) String end,
      @RequestParam(required = false) String unit,
      @RequestParam(required = false) String currency,
      @RequestParam(required = false) boolean compare,
      @RequestParam(required = false) UUID assetId,
      @RequestParam(required = false) UUID categoryId,
      @RequestParam(required = false) String q,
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
    var categories = categoryClient.list(bookId, userId);
    var assetList = assetClient.list(bookId, userId);
    var assets = assetList.stream().map(AssetBalance::asset).toList();
    // 이 가계부에 없는 자산 · 분류는 조건에서 뺀다
    var asset = assets.stream().filter(a -> a.id().equals(assetId)).findFirst().orElse(null);
    var category =
        categories.stream().filter(c -> c.id().equals(categoryId)).findFirst().orElse(null);
    var filter =
        new Filter(
            asset == null ? null : asset.id(),
            category == null ? null : category.id(),
            q == null || q.isBlank() ? null : q.strip());

    var asked =
        Period.of(preset, start, end, unit, Period.currentMonth(book.monthStartDay()), "thisMonth");
    // 비교 기간까지 한 번에 받는다(api 상한을 넘으면 비교 없이)
    var from = asked.previous().start();
    if (compare && asked.yearAgo().start().isBefore(from)) {
      from = asked.yearAgo().start();
    }
    if (asked.isAll()
        || java.time.temporal.ChronoUnit.MONTHS.between(from, asked.end()) + 1
            > Period.MAX_MONTHS) {
      from = asked.start();
    }
    var loaded =
        loader.categories(
            bookId, userId, book, from, asked.end(), currency, filter.assetId(), filter.q());
    var data = category == null ? loaded : onlyCategory(loaded, category, categories);
    var period =
        asked.startingAt(
            data.rows().stream()
                .map(StatsClient.MonthCategoryTotal::month)
                .filter(asked::contains)
                .min(Comparator.naturalOrder())
                .orElse(null));
    var previous = period.previous();

    var monthly = StatsView.monthTotals(data.rows());
    var totalLabel = BookkeepingView.msg("bookkeeping.stats.total");
    var rows = StatsView.flowRows(monthly, period);
    var priorPeriod = compare ? period.yearAgo() : previous;
    var priorRows =
        period.isAll() || priorPeriod.start().isBefore(from)
            ? null
            : StatsView.flowRows(monthly, priorPeriod);

    var missing = new java.util.TreeSet<String>();
    if (data.fxMissing() != null) {
      missing.addAll(data.fxMissing());
    }
    BigDecimal netWorth = null;
    BigDecimal netWorthBefore = null;
    if (period.months() == 1 && !filter.any()) {
      var base = book.baseCurrency();
      var worth =
          NetWorthView.of(
              loader.balances(bookId, userId, previous.start(), period.end()),
              assets,
              base,
              assets.stream().anyMatch(a -> !a.currency().equals(base))
                  ? loader.rates(bookId, userId, previous.start(), period.end())
                  : Map.of(),
              period);
      netWorth = worth.net();
      netWorthBefore = worth.netStart();
      missing.addAll(worth.missing());
    }

    var parentId =
        category == null ? null : category.parentId() == null ? category.id() : category.parentId();
    var stats =
        new StatsPage(
            book,
            period,
            data.currency(),
            data.currencies(),
            kindViews(
                bookId, userId, book, data, categories, period, previous, parentId, !filter.any()),
            List.copyOf(missing));
    model.addAttribute(
        "page",
        new AnalysisPage(
            stats,
            filter,
            assets,
            categories,
            rows,
            StatsView.flowTotal(rows, totalLabel),
            compare,
            priorRows == null ? null : StatsView.flowTotal(priorRows, totalLabel),
            compare ? priorRows : null,
            netWorth,
            netWorthBefore,
            topExpenses(bookId, userId, period, filter, asset, assets),
            BookkeepingView.assetsById(assetList),
            BookkeepingView.categoriesById(categories)));
    return "bookkeeping/analysis";
  }

  /** 고른 분류(대분류면 소분류까지)의 행만. */
  private static BookkeepingStatsLoader.Picked<StatsClient.MonthCategoryTotal> onlyCategory(
      BookkeepingStatsLoader.Picked<StatsClient.MonthCategoryTotal> data,
      Category category,
      List<Category> categories) {
    var ids = new java.util.HashSet<UUID>();
    ids.add(category.id());
    categories.stream()
        .filter(c -> category.id().equals(c.parentId()))
        .forEach(c -> ids.add(c.id()));
    return new BookkeepingStatsLoader.Picked<>(
        data.currencies(),
        data.currency(),
        data.displayCurrency(),
        data.rows().stream().filter(t -> ids.contains(t.categoryId())).toList(),
        data.fxMissing());
  }

  /**
   * 기간에서 금액이 큰 지출. 자산 조건은 합계와 같은 규칙(은행이면 연결된 체크카드까지)으로 화면에서 거른다.
   *
   * <p>shortcut: 검색 api 가 최근 2000건까지만 주어 그보다 긴 기간은 최근 2000건 안에서 고른다. 긴 기간에서 틀리면 api 에 금액순을 더한다.
   */
  private List<EntryClient.Entry> topExpenses(
      UUID bookId,
      UUID userId,
      Period period,
      Filter filter,
      AssetClient.Asset asset,
      List<AssetClient.Asset> assets) {
    var from = loader.monthRange(bookId, userId, period.start()).from();
    var to = loader.monthRange(bookId, userId, period.end()).to();
    var assetIds =
        asset == null
            ? null
            : assets.stream()
                .filter(a ->
                    a.id().equals(asset.id())
                        || (a.kind()
                                == net.luversof.web.gate.bookkeeping.constant.AssetKind.DEBIT_CARD
                            && asset.id().equals(a.linkedAssetId())))
                .map(AssetClient.Asset::id)
                .collect(java.util.stream.Collectors.toSet());
    return entryClient
        .search(
            bookId, userId, from.toString(), to.toString(), filter.q(), filter.categoryId(), null)
        .stream()
        .filter(e -> e.type() == net.luversof.web.gate.bookkeeping.constant.EntryType.EXPENSE)
        .filter(e -> assetIds == null || assetIds.contains(e.assetId()))
        .sorted(Comparator.comparing(EntryClient.Entry::amount).reversed())
        .limit(TOP_EXPENSES)
        .toList();
  }

  /** 옛 수입 · 지출 · 분류별 주소는 분석으로(파라미터 그대로). */
  @GetMapping({"/{bookId}/stats", "/{bookId}/cashflow"})
  public String oldAnalysis(@PathVariable UUID bookId, HttpServletRequest request) {
    var query = request.getQueryString();
    return "redirect:/bookkeeping/" + bookId + "/analysis" + (query == null ? "" : "?" + query);
  }

  /** 옛 월간 리포트 주소는 그 달 하나를 고른 분석으로. */
  @GetMapping("/{bookId}/report")
  public String oldReport(@PathVariable UUID bookId, @RequestParam(required = false) String month) {
    var m = BookkeepingView.parseMonth(month);
    return "redirect:/bookkeeping/"
        + bookId
        + "/analysis"
        + (m == null ? "" : "?preset=custom&start=" + m + "&end=" + m);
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
      UUID parent,
      boolean withBudgets) {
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
              withBudgets
                      && period.months() == 1
                      && kind == CategoryKind.EXPENSE
                      && parentCategory == null
                      && display.equals(book.baseCurrency())
                  ? budgets(bookId, userId)
                  : null));
    }
    return List.copyOf(kinds);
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
