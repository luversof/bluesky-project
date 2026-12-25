package net.luversof.web.gate.bookkeeping.controller;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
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
import org.springframework.web.util.UriComponentsBuilder;

import io.github.luversof.boot.exception.BlueskyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthCategoryTotal;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.NetWorthView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.SearchFilter;
import net.luversof.web.gate.bookkeeping.support.StatsView;
import net.luversof.web.gate.bookkeeping.support.StatsView.FlowRow;
import net.luversof.web.gate.bookkeeping.support.StatsView.Slice;
import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 통계 화면(docs/design/bookkeeping-ui-v3.md), 탭 셋:
 *
 * <ul>
 *   <li>월별(고른 해의 1~12월, 한 칸 = 한 달) · 연별(첫 내역의 해부터 올해까지, 한 칸 = 한 해)의 수입 · 지출. 요약 → 칸별 막대 → 칸별 표 →
 *       분류별(지출 | 수입) → 분류 × 칸 표. 월별은 전년 대비와 예산(월 예산 × 지난 달 수)을 붙인다.
 *   <li>자산 현황(mode=balance): 월말(고른 해의 달마다, 이번 달까지) 또는 연말(해마다, 올해는 오늘) 총 자산 · 부채 · 순자산과 종류별 잔액.
 * </ul>
 *
 * <p>검색 · 분류 · 자산 필터는 내역과 같은 칸(SearchFilter)으로 걸고 탭 · 해를 옮겨도 주소에 남는다. 조건이 하나라도 걸리면 예산 열은 뺀다(예산은 분류
 * 전체 기준). 자산 현황은 자산 필터만 쓴다.
 */
@Controller
@RequestMapping(value = "/bookkeeping", produces = MediaType.TEXT_HTML_VALUE)
public class BookkeepingStatsViewController {

  private static final Logger log = LoggerFactory.getLogger(BookkeepingStatsViewController.class);

  /** 분류별 지출 추이에 따로 쌓을 대분류 수(나머지는 "그 외 N개" 하나). */
  static final int KIND_TREND_TOP = 8;

  /** 내용별 지출 표의 줄 수. 나머지는 한 줄로 모은다. */
  private static final int CONTENT_TOP = 15;

  /** 한 칸에 보이는 큰 지출 수. API 가 달마다 주는 수(5)를 넘기면 빠지는 줄이 생긴다. */
  private static final int LARGEST_TOP = 5;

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
   * @param gone 견주는 기간에만 있는 조각의 이름. 표에 한 줄로 넣어야 줄마다의 증감이 합계와 맞는다
   */
  public record KindView(
      CategoryKind kind,
      List<Slice> slices,
      Map<UUID, BigDecimal> prior,
      StatsView.Budgets budgets,
      List<String> gone) {

    public KindView(
        CategoryKind kind,
        List<Slice> slices,
        Map<UUID, BigDecimal> prior,
        StatsView.Budgets budgets) {
      this(kind, slices, prior, budgets, List.of());
    }

    /** gone 의 견주는 기간 금액. */
    public BigDecimal goneTotal() {
      return slices.stream()
          .map(s -> prior.getOrDefault(s.categoryId(), BigDecimal.ZERO))
          .reduce(priorTotal(), BigDecimal::subtract);
    }

    public BigDecimal priorTotal() {
      return prior.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }

  /**
   * 통계 화면 한 장.
   *
   * @param year 연별인가(아니면 월별)
   * @param month 월별이면 고른 해의 1월, 연별이면 월별 탭이 갈 해의 1월
   * @param rows 월별이면 1~12월, 연별이면 해마다
   * @param prior 월별의 전년 합, 연별이거나 받지 못했으면 null
   * @param filter 검색 · 필터 칸
   * @param expenseTrend 분류별 지출 추이 차트 JSON(StatsView.kindTrendJson), 지출이 없으면 null
   * @param spending 누적 지출 · 지출 달력(연간 + 지난 달마다), 월별 · 조건 없음이 아니거나 받지 못했으면 null
   * @param columns 분류별 한 벌씩: 첫째는 기간 전체(키 ""), 나머지는 칸(달 "2026-11" · 해 "2025")마다 - 칸을 누르면 화면이 바꿔 보인다
   * @param selected 처음 골라 둘 칸의 키(주소의 &month= · &year=), 없으면 null(기간 전체)
   */
  /**
   * 통계 월별의 누적 지출 · 지출 달력 - 기간 줄에서 고른 칸을 따른다(2026-12-06 사용자). 연간은 달마다 누적 선 | 열두 달 칸, 달은 아래
   * ThisMonth.
   *
   * @param months 고른 해의 달(오늘이 속한 가계부 월까지)마다 한 벌
   * @param yearBurnUp StatsView.yearBurnUpJson, 올해 · 전년 모두 지출이 없으면 null
   * @param entered 내역을 입력한 마지막 가계부 월 - 그 뒤는 지출이 없는 게 아니라 아직 모른다
   */
  public record Spending(List<ThisMonth> months, String yearBurnUp, YearMonth entered) {

    /** 그 달("2026-11") 한 벌, 없으면(오지 않은 달) null. */
    public ThisMonth month(String key) {
      return months.stream()
          .filter(m -> m.range().month().toString().equals(key))
          .findFirst()
          .orElse(null);
    }
  }

  /**
   * 통계 월별의 한 달(가계부 월): 누적 지출 선과 날짜별 지출 달력. 금액은 통계 통화.
   *
   * @param burnUp StatsView.burnUpJson, 그 달 · 전달 모두 지출이 없으면 null
   * @param weeks 달력 칸(totals 는 그날 지출 한 줄)
   * @param noSpendDays until 까지 지출이 없던 날 수
   * @param until 내역을 입력한 마지막 날(오늘까지) - 그 뒤를 무지출로 세면 입력이 밀린 날까지 아낀 날로 보였다(2026-12-17)
   */
  public record ThisMonth(
      StatsClient.MonthRange range,
      String burnUp,
      List<List<BookkeepingView.CalendarDay>> weeks,
      BigDecimal max,
      int noSpendDays,
      java.time.LocalDate until) {

    public static ThisMonth of(
        StatsClient.MonthRange range,
        List<StatsClient.DailyTotal> daily,
        String burnUp,
        java.time.LocalDate until) {
      var max =
          daily.stream()
              .map(StatsClient.DailyTotal::expense)
              .reduce(BigDecimal.ZERO, BigDecimal::max);
      var spent = new HashSet<java.time.LocalDate>();
      daily.stream().filter(t -> t.expense().signum() > 0).forEach(t -> spent.add(t.date()));
      int noSpend = 0;
      for (var d = range.from(); !d.isAfter(range.to()) && !d.isAfter(until); d = d.plusDays(1)) {
        noSpend += spent.contains(d) ? 0 : 1;
      }
      return new ThisMonth(
          range, burnUp, BookkeepingView.calendar(range, daily), max, noSpend, until);
    }

    /** 이 달에 지났지만 아직 입력하지 않은 날이 있나(화면이 마지막 내역 날짜를 밝힌다). */
    public boolean behind() {
      return until.isBefore(range.to()) && until.isBefore(java.time.LocalDate.now());
    }

    /** 그날 지출(없으면 0). */
    public BigDecimal expense(BookkeepingView.CalendarDay day) {
      return day.totals().isEmpty() ? BigDecimal.ZERO : day.totals().get(0).expense();
    }

    /** 칸의 진하기 0~4(StatsView.heatLevel). 오지 않았거나 아직 입력하지 않은 날은 -1. */
    public int level(BookkeepingView.CalendarDay day) {
      return day.date().isAfter(until) ? -1 : StatsView.heatLevel(expense(day), max);
    }
  }

  /**
   * 분류별 한 벌(통계 칸을 누르면 바꿔 보인다).
   *
   * @param key "" 은 기간 전체, 월별은 "2026-11", 연별은 "2025"
   * @param compareLabel 비교 열 이름(전월 · 전년), 비교가 없으면 null
   */
  public record Column(String key, String label, String compareLabel, List<KindView> kinds) {}

  public record StatsScreen(
      StatsPage stats,
      boolean year,
      YearMonth month,
      List<Integer> years,
      List<FlowRow> rows,
      FlowRow total,
      FlowRow prior,
      SearchFilter filter,
      String expenseTrend,
      Spending spending,
      List<Column> columns,
      String selected,
      List<BookkeepingView.CurrencyTotal> currencyTotals,
      Map<String, StatsView.ContentView> contents,
      Map<String, List<StatsClient.LargeExpense>> largest) {

    /** 통화별 합계 없이(통화가 하나뿐인 가계부 · 화면 테스트). */
    public StatsScreen(
        StatsPage stats,
        boolean year,
        YearMonth month,
        List<Integer> years,
        List<FlowRow> rows,
        FlowRow total,
        FlowRow prior,
        SearchFilter filter,
        String expenseTrend,
        Spending spending,
        List<Column> columns,
        String selected) {
      this(
          stats,
          year,
          month,
          years,
          rows,
          total,
          prior,
          filter,
          expenseTrend,
          spending,
          columns,
          selected,
          List.of(),
          Map.of(),
          Map.of());
    }

    /** 같은 화면을 다른 통화로(통화별 합계 줄). */
    public String currencyHref(String currency) {
      return UriComponentsBuilder.fromUriString(href(year, month))
          .replaceQueryParam("currency", currency)
          .build(true)
          .toUriString();
    }

    public Book book() {
      return stats.book();
    }

    public Period period() {
      return stats.period();
    }

    /** 통계 주소(같은 통화). 월별은 그 해, 연별은 해가 없다. */
    public String href(boolean yearMode, YearMonth m) {
      var b = UriComponentsBuilder.fromPath("/bookkeeping/" + book().id() + "/stats");
      if (yearMode) {
        b.queryParam("mode", "year");
      } else {
        b.queryParam("year", m.getYear());
      }
      if (stats.currencies().size() > 1) {
        b.queryParam("currency", stats.currency());
      }
      addPairs(b, conditions());
      return b.encode().toUriString();
    }

    /** 월별의 이전 · 다음 해. */
    public String shiftHref(int direction) {
      return href(false, month.plusYears(direction));
    }

    /** 자산 현황 탭(월말, 보던 해). */
    public String balanceHref() {
      return BookkeepingStatsViewController.balanceHref(
          book().id(), false, month.getYear(), conditions());
    }

    /** 해 이동 폼이 지켜 둘 것: 통화와 조건. filter.keep() 의 첫 쌍(해)은 폼의 해 칸이 대신한다. */
    public String[] navKeep() {
      var keep = filter.keep();
      var conditions = conditions();
      var out = java.util.Arrays.copyOfRange(keep, 2, keep.length + conditions.length);
      System.arraycopy(conditions, 0, out, keep.length - 2, conditions.length);
      return out;
    }

    /** 걸린 조건(검색어 · 분류 · 자산) - 해 이동 폼 · 통화 폼이 지켜 둔다. */
    public String[] conditions() {
      return BookkeepingStatsViewController.conditions(filter);
    }

    /**
     * 분류 줄 · 조각 → 그 분류의 내역(검색어 · 자산 조건은 그대로, 분류는 그것 하나 - 대분류면 소분류까지). 칸이 덮는 기간 전체를 연다 - 달 칸은 그 달, 해
     * 칸은 그 해(기간 안의 달), 기간 전체(key "")는 기간 첫 달 ~ 끝 달(until). 누르기 전 숫자와 내역의 합계가 같다(2026-12-06 사용자).
     * 분류가 없으면 null.
     */
    public String categoryHref(java.util.UUID categoryId, String key) {
      if (categoryId == null) {
        return null; // 분류 없는 내역은 거를 수 없다
      }
      return entriesHref(
          SearchFilter.pairs(filter.q(), List.of(categoryId), filter.assetIds()), key);
    }

    /** 그 내용(가게)의 그 칸 기간 내역. 내용이 없거나 검색 중이면(검색어 자리를 이미 썼다) null. */
    public String contentHref(String content, String key) {
      return content == null || filter.q() != null
          ? null
          : entriesHref(
              SearchFilter.pairs('"' + content + '"', filter.categoryIds(), filter.assetIds()),
              key);
    }

    private String entriesHref(String[] conditions, String key) {
      YearMonth first;
      YearMonth last;
      if (key.isEmpty()) {
        first = period().start();
        last = period().end();
      } else if (year) {
        int y = Integer.parseInt(key);
        var start = YearMonth.of(y, 1);
        var end = YearMonth.of(y, 12);
        first = start.isBefore(period().start()) ? period().start() : start;
        last = end.isAfter(period().end()) ? period().end() : end;
      } else {
        first = YearMonth.parse(key);
        last = first;
      }
      var pairs = Period.with(conditions, currencyPair());
      return monthsHref(first, last, pairs);
    }

    /** 칸을 고른 주소(주소창만 바꾼다). 연별은 &year=. */
    public String selectHref(String key) {
      var b = UriComponentsBuilder.fromUriString(href(year, month));
      if (!key.isEmpty()) {
        b.queryParam(year ? "year" : "month", key);
      }
      return b.encode().toUriString();
    }

    /** 그 달의 내역(같은 조건 · 같은 통화 - 합계가 표와 같다). */
    public String entriesHref(YearMonth m) {
      return monthsHref(m, m, Period.with(conditions(), currencyPair()));
    }

    /** 검색어는 끝 달(until)이 있어야 그 기간만 찾는다(없으면 전체 기간). 한 달이어도 싣는다. */
    private String monthsHref(YearMonth first, YearMonth last, String[] pairs) {
      return BookkeepingView.href(
          book().id(),
          first,
          last.isAfter(first) || List.of(pairs).contains("q")
              ? Period.with(pairs, "until", last.toString())
              : pairs);
    }

    /** 지출 달력의 날짜 칸 → 그날 내역(달력 보기, 같은 통화). */
    public String dayHref(YearMonth m, java.time.LocalDate date) {
      return BookkeepingView.href(
          book().id(), m, Period.with(currencyPair(), "view", "calendar", "day", date.toString()));
    }

    /** 통화가 여럿이면 고른 통화(또는 FX 환산) - 내역이 그 통화로 합계를 낸다. */
    private String[] currencyPair() {
      return stats.currencies().size() > 1
          ? new String[] {"currency", stats.currency()}
          : new String[0];
    }
  }

  /**
   * 자산 현황 한 장.
   *
   * @param yearUnit 연말(해마다 한 칸)인가, 아니면 월말(고른 해의 달마다)
   * @param year 월말이면 고른 해, 연말이면 월말 탭이 갈 해
   * @param result 칸별 잔액(기준통화). 잔액을 못 불러오면 null
   * @param kinds 종류별 표에 둘 종류(어느 칸에든 잔액이 있는 것, 종류 순서)
   * @param kindAssets 종류 → 그 종류의 자산(자산 필터 안) - 종류 칸을 누르면 이 자산들로 거른 내역
   * @param flow 기간 순자산 변화를 수입 · 지출 · 그 밖의 변화로 나눈 것. 수입 · 지출을 기준통화로 못 받으면 null
   */
  public record BalanceScreen(
      Book book,
      SearchFilter filter,
      boolean yearUnit,
      int year,
      List<Integer> years,
      NetWorthView.Result result,
      List<AssetKind> kinds,
      Map<AssetKind, List<UUID>> kindAssets,
      NetWorthView.Flow flow) {

    public String base() {
      return book.baseCurrency();
    }

    /** 자산 현황 주소(같은 조건). */
    public String href(boolean unitYear, int y) {
      return balanceHref(book.id(), unitYear, y, conditions(filter));
    }

    /** 월별 · 연별 탭(같은 조건, 월별은 보던 해). */
    public String flowHref(boolean yearMode) {
      var b = UriComponentsBuilder.fromPath("/bookkeeping/" + book.id() + "/stats");
      if (yearMode) {
        b.queryParam("mode", "year");
      } else {
        b.queryParam("year", year);
      }
      addPairs(b, conditions(filter));
      return b.encode().toUriString();
    }

    /** 해 이동 폼이 지켜 둘 것: 탭과 조건. */
    public String[] navKeep() {
      var conditions = conditions(filter);
      var out = new String[conditions.length + 2];
      out[0] = "mode";
      out[1] = "balance";
      System.arraycopy(conditions, 0, out, 2, conditions.length);
      return out;
    }

    /** 칸 → 월말이면 그 달의 내역(자산 필터만), 연말이면 그 해의 월말 자산 현황. */
    public String cellHref(NetWorthView.Point p) {
      return yearUnit
          ? href(false, p.month().getYear())
          : BookkeepingView.href(
              book.id(), p.month(), SearchFilter.pairs(null, List.of(), filter.assetIds()));
    }

    /** 종류 칸 → 그 종류의 자산으로 거른 그 달의 내역(연말이면 그 해의 월말 자산 현황). */
    public String kindHref(NetWorthView.Point p, AssetKind kind) {
      var ids = kindAssets.getOrDefault(kind, List.of());
      if (yearUnit) {
        return balanceHref(
            book.id(),
            false,
            p.month().getYear(),
            SearchFilter.pairs(filter.q(), filter.categoryIds(), ids));
      }
      return BookkeepingView.href(book.id(), p.month(), SearchFilter.pairs(null, List.of(), ids));
    }

    /** 대비 열 이름: 월말은 전월 대비, 연말은 전년 대비(GLOSSARY.md). */
    public String changeLabel() {
      return BookkeepingView.msg(
          yearUnit
              ? "bookkeeping.stats.balance.change.year"
              : "bookkeeping.stats.balance.change.month");
    }

    /** 칸 i 의 순자산 변화(첫 칸은 기간 바로 앞 달 끝과 견준다). */
    public BigDecimal change(int i) {
      var points = result.points();
      var before = i == 0 ? result.netStart() : points.get(i - 1).net();
      return points.get(i).net().subtract(before);
    }
  }

  static String balanceHref(UUID bookId, boolean unitYear, int year, String[] conditions) {
    var b =
        UriComponentsBuilder.fromPath("/bookkeeping/" + bookId + "/stats")
            .queryParam("mode", "balance");
    if (unitYear) {
      b.queryParam("unit", "year");
    } else {
      b.queryParam("year", year);
    }
    addPairs(b, conditions);
    return b.encode().toUriString();
  }

  static String[] conditions(SearchFilter filter) {
    return SearchFilter.pairs(filter.q(), filter.categoryIds(), filter.assetIds());
  }

  private static void addPairs(UriComponentsBuilder b, String[] pairs) {
    for (int i = 0; i + 1 < pairs.length; i += 2) {
      b.queryParam(pairs[i], pairs[i + 1]);
    }
  }

  private final BookClient bookClient;
  private final CategoryClient categoryClient;
  private final BudgetClient budgetClient;
  private final BookkeepingStatsLoader loader;
  private final EntryClient entryClient;
  private final AssetClient assetClient;
  private final MmbakClient mmbakClient;

  public BookkeepingStatsViewController(
      BookClient bookClient,
      CategoryClient categoryClient,
      BudgetClient budgetClient,
      BookkeepingStatsLoader loader,
      EntryClient entryClient,
      AssetClient assetClient,
      MmbakClient mmbakClient) {
    this.bookClient = bookClient;
    this.categoryClient = categoryClient;
    this.budgetClient = budgetClient;
    this.loader = loader;
    this.entryClient = entryClient;
    this.assetClient = assetClient;
    this.mmbakClient = mmbakClient;
  }

  @GetMapping("/{bookId}/stats")
  public String stats(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String mode,
      @RequestParam(required = false) Integer year,
      @RequestParam(required = false) String month,
      @RequestParam(required = false) String currency,
      @RequestParam(required = false) String unit,
      @RequestParam(name = "categoryId", required = false) List<UUID> categoryIds,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds,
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
    var now = Period.currentMonth(book.monthStartDay());
    var syncedCall = loader.async(() -> mmbakClient.synced(bookId, userId));
    var lastDate = entryClient.enteredUntil(bookId, userId);
    model.addAttribute("enteredUntil", lastDate);
    model.addAttribute("synced", syncedCall.join());
    var entered = lastDate != null ? lastDate : java.time.LocalDate.now();
    // 비교 · 예산 · "진행 중"은 달력의 이번 달이 아니라 내역이 들어온 달까지로 본다
    var current = Period.filling(now, lastDate, book.monthStartDay());
    var cats =
        categoryIds == null ? List.<UUID>of() : List.copyOf(new LinkedHashSet<>(categoryIds));
    var assetFilter =
        assetIds == null ? List.<UUID>of() : List.copyOf(new LinkedHashSet<>(assetIds));
    var query = q == null || q.isBlank() ? null : q.strip();
    var categories = categoryClient.list(bookId, userId);
    var assets = assetClient.list(bookId, userId);
    var parsed = BookkeepingView.parseMonth(month);
    // month=yyyy-MM 은 내역 · 옛 링크에서 온다 - 그 달의 해로 본다. 연별 · 연말에서는 월별 · 월말 탭이 갈 해다
    var yearMode = "year".equals(mode);
    int shownYear =
        BookkeepingView.validYear(year) && !yearMode
            ? year
            : parsed != null && !yearMode
                ? parsed.getYear()
                : openYear(entered, book.monthStartDay());
    if ("balance".equals(mode)) {
      var yearUnit = "year".equals(unit);
      var keep =
          new String[] {
            "mode",
            "balance",
            "unit",
            yearUnit ? "year" : null,
            "year",
            yearUnit ? null : String.valueOf(shownYear)
          };
      var filter = filter(book, keep, query, cats, assetFilter, false, assets, categories);
      model.addAttribute(
          "page", balance(bookId, userId, book, current, yearUnit, shownYear, filter, assets));
      return "bookkeeping/statsBalance";
    }
    var shown = YearMonth.of(shownYear, 1);
    var years =
        BookkeepingViewController.years(entryClient, bookId, userId, book.monthStartDay(), shown);
    var period =
        yearMode
            ? new Period(
                Period.CUSTOM,
                YearMonth.of(years.stream().min(Integer::compare).orElse(current.getYear()), 1),
                // 새해 첫 내역을 넣기 전에는 빈 해가 끝에 붙어 그래프가 0 으로 떨어졌다
                YearMonth.of(shownYear, 12),
                Period.Unit.YEAR)
            : new Period(Period.CUSTOM, shown, shown.plusMonths(11), Period.Unit.MONTH);
    var previous = yearMode ? null : period.previous();
    // 진행 중인 해는 전년의 같은 달까지만 견준다 - 전년 열두 달과 견주면 연초에는 모두 크게 준 것으로 보였다(2026-12-17)
    var compared = previous == null ? null : sameMonths(previous, period, current);
    // 칸(달 · 해)을 누르면 분류별이 그 칸으로 바뀐다(다시 불러오지 않는다). 주소의 &month=(월별) · &year=(연별)이면 그 칸을 골라 연다
    String selected =
        yearMode
            ? (year != null && period.contains(YearMonth.of(year, 1)) ? String.valueOf(year) : null)
            : (parsed != null && period.contains(parsed) ? parsed.toString() : null);

    var data =
        loader.categories(
            bookId,
            userId,
            book,
            previous == null ? period.start() : previous.start(),
            period.end(),
            currency,
            assetFilter,
            query,
            null);
    var picked = byCategory(data.rows(), cats, categories);
    var monthly = StatsView.monthTotals(picked);
    var totalLabel = BookkeepingView.msg("bookkeeping.stats.total");
    var rows = StatsView.flowRows(monthly, period);
    var display = data.displayCurrency();

    var missing = new java.util.TreeSet<String>();
    if (data.fxMissing() != null) {
      missing.addAll(data.fxMissing());
    }
    // 예산은 분류 전체 기준이라 조건(검색 · 필터)이 걸리면 견주지 않는다
    var unconditioned = query == null && cats.isEmpty() && assetFilter.isEmpty();
    var keep =
        new String[] {
          yearMode ? "mode" : "year",
          yearMode ? "year" : String.valueOf(shown.getYear()),
          "currency",
          data.currencies().size() > 1 ? data.currency() : null
        };
    // 예산은 월별 · 기준통화 · 조건 없음일 때만. 한 번 받아 연간은 지난 달 수만큼, 달 칸은 그대로 견준다
    var monthBudgets =
        !yearMode && display.equals(book.baseCurrency()) && unconditioned
            ? budgets(bookId, userId, 1)
            : null;
    var largestCall =
        loader.async(() ->
            loader.largest(
                bookId,
                userId,
                book,
                period.start(),
                period.end(),
                data.currency(),
                assetFilter,
                List.copyOf(withChildren(cats, categories)),
                query));
    var contentRows =
        loader.contents(
            bookId,
            userId,
            book,
            previous == null ? period.start() : previous.start(),
            period.end(),
            data.currency(),
            assetFilter,
            query,
            null);
    var shops =
        contentRows == null
            ? List.<StatsClient.MonthContentTotal>of()
            : byCategory(contentRows, StatsClient.MonthContentTotal::categoryId, cats, categories);
    var contents = new java.util.HashMap<String, StatsView.ContentView>();
    // 진행 중인 달은 전월 · 전년도 같은 날수까지만 센 것과 견준다 - 한 달 전체와 견주면 크게 준 것으로 보였다
    var days =
        period.contains(current) ? Period.filledDays(current, entered, book.monthStartDay()) : null;
    var full = new Rows(picked, shops);
    java.util.function.Function<YearMonth, Rows> clip =
        m ->
            days == null
                ? null
                : sameDays(
                    bookId,
                    userId,
                    book,
                    m,
                    data.currency(),
                    assetFilter,
                    query,
                    days,
                    cats,
                    categories,
                    full);
    var monthCall = loader.async(() -> yearMode ? null : clip.apply(current.minusMonths(1)));
    var yearClip = clip.apply(current.minusYears(1));
    // 연별의 첫 칸(전체)은 작년도 제 금액으로 더하므로 날수를 맞춘 것을 쓰지 않는다
    var yearRows = yearMode || yearClip == null ? full : yearClip;
    var monthClip = monthCall.join(); // 실패는 sameDays 가 null 로 바꾼다
    var kinds =
        kindViews(
            yearRows.categories(),
            categories,
            display,
            period,
            compared,
            monthBudgets == null ? null : monthBudgets.times(budgetMonths(period, current)));
    putContents(contents, "", yearRows.contents(), period, compared);
    var largestRows = largestCall.join(); // 실패는 loader.largest 가 빈 목록으로 바꾼다
    var largest = new java.util.HashMap<String, List<StatsClient.LargeExpense>>();
    largest.put("", StatsView.largest(largestRows, period, LARGEST_TOP));
    var columns = new ArrayList<Column>();
    columns.add(
        new Column(
            "",
            BookkeepingView.msg(
                yearMode ? "bookkeeping.stats.column.all" : "bookkeeping.stats.column.year"),
            yearMode ? null : priorYearLabel(compared, yearClip != null),
            kinds));
    for (var r : rows) {
      Period slice;
      Period prior;
      String label;
      String compareLabel;
      if (yearMode) {
        int y = Integer.parseInt(r.label());
        slice =
            new Period(Period.CUSTOM, YearMonth.of(y, 1), YearMonth.of(y, 12), Period.Unit.YEAR);
        prior = sameMonths(slice.previous(), slice, current);
        label = BookkeepingView.msg("bookkeeping.nav.yearOption", r.label());
        compareLabel = priorYearLabel(prior, yearClip != null && slice.contains(current));
      } else {
        var m = YearMonth.parse(r.label());
        slice = new Period(Period.CUSTOM, m, m, Period.Unit.MONTH);
        prior = new Period(Period.CUSTOM, m.minusMonths(1), m.minusMonths(1), Period.Unit.MONTH);
        label = BookkeepingView.monthLabel(m);
        compareLabel =
            BookkeepingView.msg(
                days == null || !m.equals(current)
                    ? "bookkeeping.stats.vsPrevMonth"
                    : monthClip != null
                        ? "bookkeeping.stats.vsPrevMonth.sameDays"
                        : "bookkeeping.stats.vsPrevMonth.whole");
      }
      var clipped = slice.contains(current) ? (yearMode ? yearClip : monthClip) : null;
      var source = clipped == null ? full : clipped;
      columns.add(
          new Column(
              r.label(),
              slice.contains(current)
                  ? BookkeepingView.msg("bookkeeping.stats.inProgress", label)
                  : label,
              compareLabel,
              kindViews(source.categories(), categories, display, slice, prior, monthBudgets)));
      putContents(contents, r.label(), source.contents(), slice, prior);
      largest.put(r.label(), StatsView.largest(largestRows, slice, LARGEST_TOP));
    }
    // 환율 없음(missing)이 요약 위 배지에 들어가도록 화면을 만들기 전에 받는다
    var spending =
        !yearMode && unconditioned
            ? spending(
                bookId,
                userId,
                book,
                rows,
                previous == null ? List.of() : StatsView.flowRows(monthly, previous),
                now,
                entered,
                data,
                missing)
            : null;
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
                : StatsView.flowTotal(
                    StatsView.flowRows(StatsView.monthTotals(yearRows.categories()), compared),
                    totalLabel),
            filter(book, keep, query, cats, assetFilter, true, assets, categories),
            StatsView.kindTrendJson(
                picked, categories, display, CategoryKind.EXPENSE, period, KIND_TREND_TOP),
            spending,
            List.copyOf(columns),
            selected,
            currencyTotals(data.currencies(), data.all(), cats, categories, period),
            contents,
            largest));
    return "bookkeeping/stats";
  }

  private static SearchFilter filter(
      Book book,
      String[] keep,
      String q,
      List<UUID> categoryIds,
      List<UUID> assetIds,
      boolean flow,
      List<AssetBalance> assets,
      List<Category> categories) {
    return new SearchFilter(
        book.id(),
        "/bookkeeping/" + book.id() + "/stats",
        keep,
        q,
        categoryIds,
        assetIds,
        flow,
        flow,
        assets,
        BookkeepingView.assetsById(assets),
        categories,
        BookkeepingView.categoriesById(categories));
  }

  /** 분류 필터: 고른 분류와 그 소분류(대분류를 고르면 소분류까지). 비면 모두. */
  /**
   * 기간의 통화별 수입 · 지출(같은 조건). 통화가 하나면 비운다 - 통계 요약 아래에 통화를 나란히 보여 준다(고른 통화 하나만 보면 다른 통화가 있는지조차 몰랐다).
   */
  public static List<BookkeepingView.CurrencyTotal> currencyTotals(
      List<String> currencies,
      List<MonthCategoryTotal> all,
      List<UUID> cats,
      List<Category> categories,
      Period period) {
    if (currencies.size() < 2) {
      return List.of();
    }
    return currencies.stream()
        .map(c -> {
          var rows =
              byCategory(
                  all.stream().filter(r -> c.equals(r.currency())).toList(), cats, categories);
          var t = StatsView.flowTotal(StatsView.flowRows(StatsView.monthTotals(rows), period), "");
          return new BookkeepingView.CurrencyTotal(c, t.income(), t.expense());
        })
        .toList();
  }

  public static List<MonthCategoryTotal> byCategory(
      List<MonthCategoryTotal> rows, List<UUID> categoryIds, List<Category> categories) {
    return byCategory(rows, MonthCategoryTotal::categoryId, categoryIds, categories);
  }

  /** 칸(기간 전체 · 달 · 해) 하나의 내용별 지출. 지출이 없는 칸은 싣지 않는다. */
  private static void putContents(
      Map<String, StatsView.ContentView> contents,
      String key,
      List<StatsClient.MonthContentTotal> rows,
      Period slice,
      Period prior) {
    var view = StatsView.contents(rows, slice, prior, CONTENT_TOP);
    if (!view.top().isEmpty()) {
      contents.put(key, view);
    }
  }

  /** 통계가 세는 행: 월 · 분류별 합과 월 · 내용별 지출. */
  private record Rows(
      List<MonthCategoryTotal> categories, List<StatsClient.MonthContentTotal> contents) {}

  /** month 만 앞에서 days 일까지 센 것으로 바꾼 행. 못 받으면 null(달 전체와 견준다). */
  private Rows sameDays(
      UUID bookId,
      UUID userId,
      Book book,
      YearMonth month,
      String currency,
      List<UUID> assetIds,
      String q,
      int days,
      List<UUID> categoryIds,
      List<Category> categories,
      Rows full) {
    try {
      var totals =
          loader.categories(bookId, userId, book, month, month, currency, assetIds, q, days);
      var shops = loader.contents(bookId, userId, book, month, month, currency, assetIds, q, days);
      return shops == null
          ? null
          : new Rows(
              replaceMonth(
                  full.categories(),
                  MonthCategoryTotal::month,
                  month,
                  byCategory(totals.rows(), categoryIds, categories)),
              replaceMonth(
                  full.contents(),
                  StatsClient.MonthContentTotal::month,
                  month,
                  byCategory(
                      shops, StatsClient.MonthContentTotal::categoryId, categoryIds, categories)));
    } catch (RuntimeException e) {
      log.warn("bookkeeping same-day comparison unavailable", e);
      return null;
    }
  }

  /** 한 달의 행만 바꿔 끼운다. */
  public static <T> List<T> replaceMonth(
      List<T> rows,
      java.util.function.Function<T, YearMonth> monthOf,
      YearMonth month,
      List<T> with) {
    return java.util.stream.Stream.concat(
            rows.stream().filter(r -> !month.equals(monthOf.apply(r))), with.stream())
        .toList();
  }

  /** 고른 분류(대분류면 그 소분류까지)의 행만. 고르지 않았으면 전부. */
  private static <T> List<T> byCategory(
      List<T> rows,
      java.util.function.Function<T, UUID> categoryOf,
      List<UUID> categoryIds,
      List<Category> categories) {
    if (categoryIds.isEmpty()) {
      return rows;
    }
    var picked = withChildren(categoryIds, categories);
    return rows.stream().filter(r -> picked.contains(categoryOf.apply(r))).toList();
  }

  /** 고른 분류와 그 소분류. */
  private static java.util.Set<UUID> withChildren(
      List<UUID> categoryIds, List<Category> categories) {
    var picked = new HashSet<>(categoryIds);
    categories.stream()
        .filter(c -> c.parentId() != null && categoryIds.contains(c.parentId()))
        .forEach(c -> picked.add(c.id()));
    return picked;
  }

  /**
   * 자산 현황. 월말 = 고른 해의 1월 ~ 12월(채우는 중인 달까지), 연말 = 첫 내역의 해 ~ 올해(올해 칸은 이번 달 끝). 자산 필터가 있으면 그 자산만 센다.
   */
  private BalanceScreen balance(
      UUID bookId,
      UUID userId,
      Book book,
      YearMonth current,
      boolean yearUnit,
      int shownYear,
      SearchFilter filter,
      List<AssetBalance> assets) {
    var years =
        BookkeepingViewController.years(
            entryClient, bookId, userId, book.monthStartDay(), YearMonth.of(shownYear, 1));
    Period period;
    if (yearUnit) {
      var first = years.stream().min(Integer::compare).orElse(current.getYear());
      period = new Period(Period.CUSTOM, YearMonth.of(first, 1), current, Period.Unit.YEAR);
    } else {
      var start = YearMonth.of(shownYear, 1);
      var end = YearMonth.of(shownYear, 12);
      if (end.isAfter(current)) {
        end = current.isBefore(start) ? start : current;
      }
      period = new Period(Period.CUSTOM, start, end, Period.Unit.MONTH);
    }
    var picked =
        assets.stream()
            .map(AssetBalance::asset)
            .filter(a -> filter.assetIds().isEmpty() || filter.assetIds().contains(a.id()))
            .toList();
    var kindAssets = new EnumMap<AssetKind, List<UUID>>(AssetKind.class);
    picked.stream()
        .filter(a -> a.kind().inNetWorth())
        .forEach(a -> kindAssets.computeIfAbsent(a.kind(), k -> new ArrayList<>()).add(a.id()));
    NetWorthView.Result result = null;
    if (!picked.isEmpty()) {
      try {
        var from = period.start().minusMonths(1);
        result =
            NetWorthView.of(
                loader.balances(bookId, userId, from, period.end()),
                picked,
                book.baseCurrency(),
                loader.rates(bookId, userId, from, period.end()),
                period);
      } catch (RuntimeException e) {
        log.warn("bookkeeping balances unavailable", e);
      }
    }
    var kinds = result == null ? List.<AssetKind>of() : result.kindsWithBalance();
    return new BalanceScreen(
        book,
        filter,
        yearUnit,
        shownYear,
        years,
        result,
        kinds,
        Map.copyOf(kindAssets),
        result == null ? null : flow(bookId, userId, book, period, filter.assetIds(), result));
  }

  /** 곁가지 - 기간 수입 · 지출(같은 자산 필터, 기준통화 환산)을 못 받으면 폭포 차트를 빼고 그린다. */
  private NetWorthView.Flow flow(
      UUID bookId,
      UUID userId,
      Book book,
      Period period,
      List<UUID> assetIds,
      NetWorthView.Result result) {
    try {
      var data =
          loader.categories(
              bookId,
              userId,
              book,
              period.start(),
              period.end(),
              StatsView.CONVERTED,
              assetIds,
              null,
              null);
      if (!data.displayCurrency().equals(book.baseCurrency())) {
        return null;
      }
      var total =
          StatsView.flowTotal(StatsView.flowRows(StatsView.monthTotals(data.rows()), period), "");
      return new NetWorthView.Flow(
          result.netStart(), total.income(), total.expense(), result.net());
    } catch (RuntimeException e) {
      log.warn("bookkeeping balance flow unavailable", e);
      return null;
    }
  }

  /**
   * 곁가지 - 고른 해의 달마다(오늘이 속한 달까지) 날짜별 지출(통계 통화)과 연간 누적을 만든다. 달은 한꺼번에 동시에 받아 둔다(기간 줄로 바꿀 때 다시 읽지 않는다).
   * 못 받으면 구역을 빼고 그린다. 날짜별 합은 조건을 걸 수 없어 조건 없을 때만 부른다. 예산선은 기준통화일 때만.
   */
  private Spending spending(
      UUID bookId,
      UUID userId,
      Book book,
      List<StatsView.FlowRow> rows,
      List<StatsView.FlowRow> priorRows,
      YearMonth current,
      java.time.LocalDate until,
      BookkeepingStatsLoader.Picked<?> data,
      java.util.Set<String> missing) {
    try {
      var display = data.displayCurrency();
      var budget = display.equals(book.baseCurrency()) ? monthBudget(bookId, userId) : null;
      var all = rows.stream().map(r -> YearMonth.parse(r.label())).toList();
      int year = all.get(0).getYear();
      var entered = Period.monthOf(until, book.monthStartDay());
      var yearBurnUp =
          StatsView.yearBurnUpJson(
              all.stream().map(BookkeepingStatsViewController::monthName).toList(),
              rows,
              priorRows,
              budget,
              all.stream().filter(m -> !m.isAfter(entered)).count(),
              BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(year)),
              BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(year - 1)),
              BookkeepingView.msg("bookkeeping.stats.thisMonth.budgetCumulative"));
      var shown = all.stream().filter(m -> !m.isAfter(current)).toList();
      if (shown.isEmpty()) {
        return new Spending(List.of(), yearBurnUp, entered);
      }
      var first = shown.get(0).minusMonths(1);
      var last = shown.get(shown.size() - 1);
      var rates =
          data.converted()
              ? loader.rates(bookId, userId, first, last)
              : Map.<YearMonth, Map<String, BigDecimal>>of();
      var wanted = new ArrayList<YearMonth>();
      for (var m = first; !m.isAfter(last); m = m.plusMonths(1)) {
        wanted.add(m);
      }
      var stats = loader.months(bookId, userId, wanted);
      var months = new ArrayList<ThisMonth>();
      for (var m : shown) {
        var now = stats.get(m);
        var before = stats.get(m.minusMonths(1));
        var daily =
            StatsView.dailyExpense(
                now.daily(),
                display,
                data.converted(),
                m,
                rates.getOrDefault(m, Map.of()),
                missing);
        var previousDaily =
            StatsView.dailyExpense(
                before.daily(),
                display,
                data.converted(),
                m.minusMonths(1),
                rates.getOrDefault(m.minusMonths(1), Map.of()),
                missing);
        var burnUp =
            StatsView.burnUpJson(
                now.range(),
                daily,
                before.range(),
                previousDaily,
                budget,
                until,
                monthName(m),
                monthName(m.minusMonths(1)),
                BookkeepingView.msg("bookkeeping.stats.thisMonth.budget"));
        months.add(ThisMonth.of(now.range(), daily, burnUp, until));
      }
      return new Spending(List.copyOf(months), yearBurnUp, entered);
    } catch (RuntimeException e) {
      log.warn("bookkeeping spending unavailable", e);
      return null;
    }
  }

  /** 해를 고르지 않았을 때 여는 해: 마지막 내역이 든 가계부 해. 새해 첫 내역을 넣기 전에는 통계가 비어 있었다(기준일 25 면 12월 25일부터). */
  public static int openYear(java.time.LocalDate enteredUntil, int monthStartDay) {
    return Period.monthOf(enteredUntil, monthStartDay).getYear();
  }

  private static String monthName(YearMonth m) {
    return BookkeepingView.msg("bookkeeping.nav.monthOption", m.getMonthValue());
  }

  /** 한 달 지출 예산: 전체 예산, 없으면 분류 예산의 합. 예산이 없거나 못 받으면 null. */
  private BigDecimal monthBudget(UUID bookId, UUID userId) {
    var budgets = budgets(bookId, userId, 1);
    if (budgets == null) {
      return null;
    }
    return budgets.total() != null
        ? budgets.total()
        : budgets.byCategory().values().stream().reduce(BigDecimal::add).orElse(null);
  }

  /** 지출 · 수입 분류별 한 벌. prior 가 null 이면 비교 없음, budgets 가 null 이면 예산 열 없음(지출만 싣는다). */
  private static List<KindView> kindViews(
      List<MonthCategoryTotal> picked,
      List<Category> categories,
      String display,
      Period slice,
      Period prior,
      StatsView.Budgets budgets) {
    var out = new ArrayList<KindView>();
    for (var k : List.of(CategoryKind.EXPENSE, CategoryKind.INCOME)) {
      var slices =
          StatsView.slices(StatsView.sumCategories(picked, slice), categories, display, k, null);
      var before =
          prior == null
              ? List.<Slice>of()
              : StatsView.slices(
                  StatsView.sumCategories(picked, prior), categories, display, k, null);
      var shown = new HashSet<UUID>();
      slices.forEach(s -> shown.add(s.categoryId()));
      out.add(
          new KindView(
              k,
              slices,
              StatsView.amounts(before),
              k == CategoryKind.EXPENSE ? budgets : null,
              before.stream()
                  .filter(s -> !shown.contains(s.categoryId()))
                  .map(Slice::name)
                  .toList()));
    }
    return List.copyOf(out);
  }

  /** 견줄 앞 기간. period 가 진행 중이면 앞 기간도 같은 달 수까지만. */
  public static Period sameMonths(Period prior, Period period, YearMonth current) {
    return new Period(
        Period.CUSTOM,
        prior.start(),
        prior.start().plusMonths(budgetMonths(period, current) - 1L),
        prior.unit());
  }

  /** 전년 비교의 이름: 열두 달이면 "전년", 일부면 "전년 1~3월", 마지막 달을 날수까지 맞췄으면 "전년 같은 기간". */
  public static String priorYearLabel(Period prior, boolean sameDays) {
    if (sameDays) {
      return BookkeepingView.msg("bookkeeping.stats.vsPrevYear.sameDays");
    }
    return prior.months() == 12
        ? BookkeepingView.msg("bookkeeping.stats.vsPrevYear")
        : BookkeepingView.msg(
            "bookkeeping.stats.vsPrevYear.until", String.valueOf(prior.end().getMonthValue()));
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
