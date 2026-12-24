package net.luversof.web.gate.bookkeeping.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.luversof.boot.exception.BlueskyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.EntryCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.FavoriteClient;
import net.luversof.web.gate.bookkeeping.httpexchange.FavoriteClient.Favorite;
import net.luversof.web.gate.bookkeeping.httpexchange.FavoriteClient.FavoriteCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.FxRateClient;
import net.luversof.web.gate.bookkeeping.httpexchange.MemberClient;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Due;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.RecurringCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthRange;
import net.luversof.web.gate.bookkeeping.support.AssetLedger;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView.CalendarDay;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView.CurrencyTotal;
import net.luversof.web.gate.bookkeeping.support.FxView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.StatsView;
import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 가계부 화면: 목록 · 만들기 · 초대 수락 · 월 화면(달력 · 내역 · 입력 모달).
 *
 * <p>화면은 서버가 다 그리고, 쓰기는 일반 폼 POST 뒤 다시 월 화면으로 보낸다(PRG). 입력 모달은 {@code ?new=1} · {@code ?edit=} 로 열려
 * JS 가 필요 없다. 권한은 api-bookkeeping 이 판정하고(멤버가 아니면 403), 게이트는 세션 사용자만 넘긴다.
 */
@Controller
@RequestMapping(value = "/bookkeeping", produces = MediaType.TEXT_HTML_VALUE)
public class BookkeepingViewController {

  private static final Logger log = LoggerFactory.getLogger(BookkeepingViewController.class);

  static final String ERROR = "error";

  static final String FORBIDDEN_VIEW = "bookkeeping/error";

  /**
   * 내역 화면 한 장. search 면 검색어가 있어 전체 기간(월 이동 없음), 아니면 range 한 달. 분류 · 자산 필터(categoryIds · assetIds)는
   * 둘 다에 걸린다. totals 는 보이는 내역의 통화별 수입 · 지출(필터가 없으면 그 달 전체). overdue 는 이번 달을 볼 때 지난달에 안 넣은 반복 회차 수.
   * recurringDue 는 필터 · 검색이 없을 때만 채운다(목록 안의 "예정" 줄). span 은 여러 달에 걸쳐 볼 때(통계의 분류 → 내역) 첫 달 시작 ~ 끝 달
   * 끝(month 는 끝 달), 한 달이면 null. currency 는 통계에서 고른 통화(그 통화 자산의 내역만) 또는 FX(기준통화 환산 - totals 가 기준통화 한
   * 줄), 없으면 null. ledger 는 자산 하나만 볼 때의 이체 · 잔액, 아니면 null.
   */
  public record MonthPage(
      Book book,
      MonthRange range,
      boolean search,
      List<CurrencyTotal> totals,
      List<List<CalendarDay>> weeks,
      List<Entry> entries,
      LocalDate day,
      String q,
      List<UUID> categoryIds,
      List<UUID> assetIds,
      String view,
      List<Integer> years,
      List<AssetBalance> assets,
      Map<UUID, AssetBalance> assetsById,
      List<Category> categories,
      Map<UUID, Category> categoriesById,
      EntryForm form,
      QuickForm quick,
      List<Favorite> favorites,
      List<Due> recurringDue,
      MonthRange span,
      String currency,
      List<String> fxMissing,
      boolean truncated,
      AssetLedger ledger,
      int overdue) {

    /** 여러 달에 걸쳐 보나(월 이동 · 달력 · 빠른 입력 없음). */
    public boolean spanned() {
      return span != null;
    }

    /** 분류 · 자산 필터가 걸렸나. */
    public boolean filtered() {
      return !categoryIds.isEmpty() || !assetIds.isEmpty();
    }

    /** 달력 보기(검색 중에는 목록만). */
    public boolean calendar() {
      return "calendar".equals(view) && !search && span == null;
    }

    /** 검색어 · 필터를 지켜 둘 파라미터(이름 · 값 순서, 같은 이름 여러 번). */
    public String[] keep() {
      return Period.with(keep(q, categoryIds, assetIds), currencyPair());
    }

    /** 필터만(검색어 빼고) - 월 이동 · 보기 전환. */
    public String[] keepFilters() {
      return Period.with(keep(null, categoryIds, assetIds), currencyPair());
    }

    /**
     * 저장 · 삭제 폼이 실어 보내는 "돌아갈 자리"({@link Back}) 의 이름 · 값. 자산 필터는 filterAssetId - 내역의 자산(assetId)과
     * 겹치면 서버가 섞어 받는다.
     */
    public String[] back() {
      var pairs = new ArrayList<>(List.of("month", range.month().toString()));
      var keep = keep();
      for (int i = 0; i + 1 < keep.length; i += 2) {
        pairs.add("assetId".equals(keep[i]) ? "filterAssetId" : keep[i]);
        pairs.add(keep[i + 1]);
      }
      if (calendar()) {
        pairs.addAll(List.of("view", "calendar"));
      }
      if (day != null) {
        pairs.addAll(List.of("day", day.toString()));
      }
      pairs.addAll(List.of(until()));
      return pairs.toArray(String[]::new);
    }

    /** 지금 보는 화면(그 달 또는 검색 결과, 고른 날 · 검색어 · 필터 유지)의 주소에 more 를 더한 것. */
    public String here(String... more) {
      var pairs = new java.util.ArrayList<>(List.of(keep()));
      if (calendar()) {
        pairs.add("view");
        pairs.add("calendar");
      }
      if (day != null) {
        pairs.add("day");
        pairs.add(day.toString());
      }
      pairs.addAll(List.of(until()));
      pairs.addAll(List.of(more));
      return BookkeepingView.href(
          book.id(), search ? null : range.month(), pairs.toArray(String[]::new));
    }

    /** 이 칩(분류 · 자산 · 검색어 중 하나)을 뺀 주소. */
    public String without(String name, UUID id) {
      var month = search ? null : range.month();
      var pairs =
          keep(
              "q".equals(name) ? null : q,
              "categoryId".equals(name)
                  ? categoryIds.stream().filter(c -> !c.equals(id)).toList()
                  : categoryIds,
              "assetId".equals(name)
                  ? assetIds.stream().filter(a -> !a.equals(id)).toList()
                  : assetIds);
      return BookkeepingView.href(book.id(), month, Period.with(pairs, extras()));
    }

    /** 통화 조건을 뺀 주소(통화 칩의 ✕). */
    public String withoutCurrency() {
      return BookkeepingView.href(
          book.id(),
          search ? null : range.month(),
          Period.with(keep(q, categoryIds, assetIds), until()));
    }

    /** 조건(검색어 · 분류 · 자산 · 통화)을 모두 푼 주소 - 달 · 끝 달 · 보기는 지킨다. */
    public String cleared() {
      var pairs = new java.util.ArrayList<>(java.util.Arrays.asList(until()));
      if (calendar()) {
        pairs.add("view");
        pairs.add("calendar");
      }
      return BookkeepingView.href(
          book.id(), search ? null : range.month(), pairs.toArray(String[]::new));
    }

    /**
     * 필터에 맞는 내역이 이 달에 없을 때 "전체 기간에서 보기": 필터를 지켜 내역이 있는 첫 해 1월 ~ 이 달을 여러 달로 본다. 자산 화면에서 자주 안 쓰는 자산을
     * 누르면 이번 달만 보여 빈 화면으로 끝났다(2026-12-08). 검색 · 여러 달 · 필터 없음 · 볼 앞 달이 없으면 null.
     */
    public String allTimeHref() {
      var first =
          YearMonth.of(years.stream().min(Integer::compare).orElse(range.month().getYear()), 1);
      if (search || span != null || !filtered() || !first.isBefore(range.month())) {
        return null;
      }
      return BookkeepingView.href(
          book.id(),
          first,
          Period.with(keepFilters(), new String[] {"until", range.month().toString()}));
    }

    /** 새 달이 막 열려 비었을 때 "이전 달 보기". 검색 · 여러 달 · 필터 · 고른 날이면 null(까닭이 달이 아니다). */
    public String previousMonthHref() {
      return search || span != null || filtered() || day != null
          ? null
          : BookkeepingView.href(
              book.id(),
              range.month().minusMonths(1),
              Period.with(keepFilters(), "view", calendar() ? "calendar" : null));
    }

    /** 기준통화 환산인가. */
    public boolean converted() {
      return StatsView.CONVERTED.equals(currency);
    }

    /** 통화 칩 글자: 통화 코드 또는 "기준통화(KRW) 환산". */
    public String currencyLabel() {
      return converted()
          ? BookkeepingView.msg("bookkeeping.stats.converted", book.baseCurrency())
          : currency;
    }

    /** 화면이 지켜 둘 끝 달(until) · 통화 쌍. */
    private String[] extras() {
      return Period.with(until(), currencyPair());
    }

    /** 통화 조건 쌍(없으면 빈 배열). 검색어 · 필터처럼 월 이동 · 보기 전환에도 따라간다. */
    private String[] currencyPair() {
      return currency == null ? new String[0] : new String[] {"currency", currency};
    }

    /** 여러 달이면 끝 달(until) 쌍, 아니면 빈 배열. */
    private String[] until() {
      return span == null || search
          ? new String[0]
          : new String[] {"until", span.month().toString()};
    }

    /** 이 날의 아직 안 넣은 반복 회차. */
    public List<Due> dueOn(LocalDate date) {
      return recurringDue == null
          ? List.of()
          : recurringDue.stream().filter(d -> d.date().equals(date)).toList();
    }

    /** 분류를 한 번에 바꿀 수 있는 묶음: 검색 결과에서 같은 종류가 둘 이상일 때. 이체에는 분류가 없다. */
    public List<BulkCategory> bulkCategories() {
      if (!search) {
        return List.of();
      }
      return java.util.stream.Stream.of(EntryType.EXPENSE, EntryType.INCOME)
          .map(type ->
              new BulkCategory(
                  type, entries.stream().filter(e -> e.type() == type).map(Entry::id).toList()))
          .filter(b -> b.entryIds().size() > 1)
          .toList();
    }

    /** 한 번에 넣을 수 있는 회차: 날이 된 것이 둘 이상일 때만(하나면 그 줄의 "넣기"로 충분하다). 달력에서 하루를 골랐으면 없다. */
    public List<Due> dueByToday() {
      if (recurringDue == null || day != null) {
        return List.of();
      }
      var today = LocalDate.now();
      var ready = recurringDue.stream().filter(d -> !d.date().isAfter(today)).toList();
      return ready.size() < 2 ? List.of() : ready;
    }

    /** 목록에 그릴 날짜(최근 먼저): 내역이 있는 날과 예정 회차가 있는 날. */
    public List<LocalDate> dates() {
      var dates = new java.util.TreeSet<LocalDate>(java.util.Comparator.reverseOrder());
      entries.forEach(e -> dates.add(e.entryDate()));
      if (recurringDue != null) {
        recurringDue.forEach(d -> dates.add(d.date()));
      }
      // 달력에서 하루를 골랐으면 예정 줄도 그날 것만(내역은 이미 걸러져 있다)
      if (day != null) {
        dates.removeIf(date -> !date.equals(day));
      }
      return List.copyOf(dates);
    }

    /** 이 날의 내역(받은 순서 = 최근 시간 먼저). */
    public List<Entry> entriesOn(LocalDate date) {
      return entries.stream().filter(e -> e.entryDate().equals(date)).toList();
    }

    /** 이 날의 통화별 수입 · 지출(날짜 머리). */
    public List<CurrencyTotal> dayTotals(LocalDate date) {
      return entryTotals(
          BookkeepingView.countedInStats(entriesOn(date), categoriesById), assetsById);
    }

    /** 검색 · 필터 칸(entrySearch). 검색 중이면 달 · 보기를 지키지 않는다(전체 기간). */
    public net.luversof.web.gate.bookkeeping.support.SearchFilter filter() {
      var context = new java.util.ArrayList<String>();
      if (!search) {
        context.add("month");
        context.add(range.month().toString());
        if (calendar()) {
          context.add("view");
          context.add("calendar");
        }
        context.addAll(List.of(until()));
      }
      if (currency != null) {
        context.add("currency");
        context.add(currency);
      }
      return new net.luversof.web.gate.bookkeeping.support.SearchFilter(
          book.id(),
          "/bookkeeping/" + book.id(),
          context.toArray(String[]::new),
          q,
          categoryIds,
          assetIds,
          true,
          true,
          assets,
          assetsById,
          categories,
          categoriesById);
    }

    private static String[] keep(String q, List<UUID> categoryIds, List<UUID> assetIds) {
      return net.luversof.web.gate.bookkeeping.support.SearchFilter.pairs(q, categoryIds, assetIds);
    }
  }

  /** 빠른 입력 줄의 처음 값: 종류 · 날짜 · 자산(저장한 뒤에는 직전 값). */
  public record QuickForm(EntryType type, String date, UUID assetId) {}

  /** 분류를 한 번에 바꿀 같은 종류의 내역들. */
  public record BulkCategory(EntryType type, List<UUID> entryIds) {}

  /** 입력 모달의 값. open 이 false 면 모달을 그리지 않는다. 저장이 실패하면 받은 값 그대로 다시 그린다. */
  public record EntryForm(
      boolean open,
      UUID entryId,
      EntryType type,
      String date,
      String time,
      String amount,
      String toAmount,
      UUID assetId,
      UUID toAssetId,
      UUID categoryId,
      String content,
      String memo,
      Integer installmentMonths) {

    /** 일시불(할부 칸 없음). */
    public EntryForm(
        boolean open,
        UUID entryId,
        EntryType type,
        String date,
        String time,
        String amount,
        String toAmount,
        UUID assetId,
        UUID toAssetId,
        UUID categoryId,
        String content,
        String memo) {
      this(
          open,
          entryId,
          type,
          date,
          time,
          amount,
          toAmount,
          assetId,
          toAssetId,
          categoryId,
          content,
          memo,
          null);
    }

    public static EntryForm closed() {
      return new EntryForm(
          false, null, EntryType.EXPENSE, "", "", "", "", null, null, null, "", "");
    }

    public static EntryForm of(Entry e) {
      return new EntryForm(
          true,
          e.id(),
          e.type(),
          e.entryDate().toString(),
          e.entryTime() == null ? "" : e.entryTime().toString(),
          BookkeepingView.plainAmount(e.amount()),
          BookkeepingView.plainAmount(e.toAmount()),
          e.assetId(),
          e.toAssetId(),
          e.categoryId(),
          e.content() == null ? "" : e.content(),
          e.memo() == null ? "" : e.memo(),
          e.installmentMonths());
    }

    /** 있는 내역을 베낀 새 내역. 날짜만 새로 정하고 시간은 비운다. */
    public static EntryForm copy(Entry e, LocalDate date) {
      var f = of(e);
      return new EntryForm(
          true,
          null,
          f.type(),
          date.toString(),
          "",
          f.amount(),
          f.toAmount(),
          f.assetId(),
          f.toAssetId(),
          f.categoryId(),
          f.content(),
          f.memo(),
          f.installmentMonths());
    }

    /** 즐겨찾기로 채운 새 내역. 날짜는 모달이 보던 날. */
    public static EntryForm of(Favorite f, String date) {
      return new EntryForm(
          true,
          null,
          f.type(),
          date,
          "",
          BookkeepingView.plainAmount(f.amount()),
          BookkeepingView.plainAmount(f.toAmount()),
          f.assetId(),
          f.toAssetId(),
          f.categoryId(),
          f.content() == null ? "" : f.content(),
          f.memo() == null ? "" : f.memo());
    }
  }

  private final BookClient bookClient;
  private final MemberClient memberClient;
  private final AssetClient assetClient;
  private final CategoryClient categoryClient;
  private final EntryClient entryClient;
  private final StatsClient statsClient;
  private final FavoriteClient favoriteClient;
  private final RecurringClient recurringClient;
  private final FxRateClient fxRateClient;
  private final MmbakClient mmbakClient;

  public BookkeepingViewController(
      BookClient bookClient,
      MemberClient memberClient,
      AssetClient assetClient,
      CategoryClient categoryClient,
      EntryClient entryClient,
      StatsClient statsClient,
      FavoriteClient favoriteClient,
      RecurringClient recurringClient,
      FxRateClient fxRateClient,
      MmbakClient mmbakClient) {
    this.bookClient = bookClient;
    this.memberClient = memberClient;
    this.assetClient = assetClient;
    this.categoryClient = categoryClient;
    this.entryClient = entryClient;
    this.statsClient = statsClient;
    this.favoriteClient = favoriteClient;
    this.recurringClient = recurringClient;
    this.fxRateClient = fxRateClient;
    this.mmbakClient = mmbakClient;
  }

  // ---- 목록 · 만들기

  /**
   * 가계부가 있으면 첫 가계부의 내역으로(다른 가계부는 머리의 가계부 고르기로, 목록 · 새 가계부는 설정의 가계부 목록 탭). 없으면 첫 가계부를 만드는 화면. all 이
   * 있으면 목록에 머문다(오류 · 초대 화면의 "가계부 목록" 링크).
   */
  @GetMapping
  public String index(
      @RequestParam(required = false) String all, HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    var books = bookClient.list(UserUtil.requireUserId());
    if (all == null && !books.isEmpty()) {
      return "redirect:/bookkeeping/" + books.get(0).book().id();
    }
    model.addAttribute("books", books);
    model.addAttribute("currencies", BookkeepingView.CURRENCIES);
    return "bookkeeping/index";
  }

  @PostMapping
  public String create(
      @RequestParam String name,
      @RequestParam String baseCurrency,
      @RequestParam(required = false) Integer monthStartDay,
      HttpServletResponse response,
      Model model) {
    var userId = UserUtil.requireUserId();
    try {
      var book = bookClient.create(userId, new BookCommand(name, baseCurrency, monthStartDay));
      return "redirect:/bookkeeping/" + book.id();
    } catch (BlueskyException e) {
      failed(e, response, model);
      model.addAttribute("books", bookClient.list(userId));
      model.addAttribute("currencies", BookkeepingView.CURRENCIES);
      return "bookkeeping/index";
    }
  }

  // ---- 초대

  @GetMapping("/invite/{token}")
  public String invite(@PathVariable String token, HttpServletRequest request, Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    model.addAttribute("token", token);
    try {
      model.addAttribute("preview", memberClient.preview(token));
    } catch (BlueskyException e) {
      log.warn("bookkeeping invite preview failed", e);
      model.addAttribute(ERROR, failure(e));
    }
    return "bookkeeping/invite";
  }

  @PostMapping("/invite/{token}/accept")
  public String accept(@PathVariable String token, HttpServletResponse response, Model model) {
    try {
      var member = memberClient.accept(token, UserUtil.requireUserId());
      return "redirect:/bookkeeping/" + member.bookId();
    } catch (BlueskyException e) {
      failed(e, response, model);
      model.addAttribute("token", token);
      try {
        model.addAttribute("preview", memberClient.preview(token));
      } catch (BlueskyException ignored) {
        // 미리보기도 안 되면(없는 링크) 오류 문구만 보인다
      }
      return "bookkeeping/invite";
    }
  }

  // ---- 내역 화면

  /**
   * 내역 화면. 기본은 가계부 월(시작일 기준) 한 달이고, 검색어(q)가 있으면 전체 기간에서 찾는다. 분류 · 자산 필터는 여러 개(같은 종류끼리 "또는")이고 월 단위를
   * 그대로 둔다. 연도 · 월 고르기(y · m)는 month 와 같다.
   */
  @GetMapping("/{bookId}")
  public String month(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String month,
      @RequestParam(required = false) Integer y,
      @RequestParam(required = false) Integer m,
      @RequestParam(required = false) String day,
      @RequestParam(required = false) String q,
      @RequestParam(name = "categoryId", required = false) List<UUID> categoryIds,
      @RequestParam(name = "assetId", required = false) List<UUID> assetIds,
      @RequestParam(required = false) String view,
      @RequestParam(name = "new", required = false) String newEntry,
      @RequestParam(required = false) UUID edit,
      @RequestParam(required = false) EntryType type,
      @RequestParam(required = false) String date,
      @RequestParam(required = false) UUID fav,
      @RequestParam(required = false) String recurring,
      @RequestParam(required = false) EntryType qt,
      @RequestParam(required = false) UUID qa,
      @RequestParam(required = false) String qd,
      @RequestParam(required = false) String until,
      @RequestParam(required = false) String currency,
      HttpServletRequest request,
      HttpServletResponse response,
      Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    var userId = UserUtil.requireUserId();
    model.addAttribute("recurringOpen", recurring != null);
    EntryForm forced = null;
    if (newEntry != null && fav != null) {
      var formDate = BookkeepingView.parseDate(date);
      forced =
          favorites(bookId, userId).stream()
              .filter(f -> f.id().equals(fav))
              .findFirst()
              .map(f -> EntryForm.of(f, (formDate == null ? LocalDate.now() : formDate).toString()))
              .orElse(null);
    }
    var picked =
        month == null && y != null && m != null && m >= 1 && m <= 12
            ? YearMonth.of(y, m).toString()
            : month;
    return monthView(
        bookId,
        userId,
        new MonthQuery(
            picked,
            day,
            q,
            categoryIds,
            assetIds,
            view,
            newEntry,
            edit,
            type,
            date,
            qt,
            qa,
            qd,
            until,
            currency),
        forced,
        response,
        model);
  }

  /** 내역 화면을 여는 조건. 저장이 실패해 다시 그릴 때는 {@link Back#query}. */
  record MonthQuery(
      String month,
      String day,
      String q,
      List<UUID> categoryIds,
      List<UUID> assetIds,
      String view,
      String newEntry,
      UUID edit,
      EntryType type,
      String date,
      EntryType quickType,
      UUID quickAsset,
      String quickDate,
      String until,
      String currency) {}

  /**
   * 저장 · 삭제가 끝나고 돌아갈 자리(폼의 숨은 칸, {@link MonthPage#back}). 달만 지켰을 때는 달력이 목록으로 바뀌고, 여러 달 보기에서 고치면 첫 달
   * 하나로 떨어졌다(2026-12-24).
   */
  public record Back(
      String month,
      String q,
      List<UUID> categoryId,
      List<UUID> filterAssetId,
      String currency,
      String view,
      String day,
      String until) {

    /** 새로 넣은 내역이 가리지 않는 자리: 그 내역이 자산 · 분류 필터에 맞으면 그대로, 아니면 검색어 · 필터를 푼다. */
    public Back revealing(UUID assetId, UUID toAssetId, UUID entryCategoryId) {
      var assetShown =
          filterAssetId == null
              || filterAssetId.isEmpty()
              || filterAssetId.contains(assetId)
              || (toAssetId != null && filterAssetId.contains(toAssetId));
      var categoryShown =
          categoryId == null
              || categoryId.isEmpty()
              || (entryCategoryId != null && categoryId.contains(entryCategoryId));
      return assetShown && categoryShown && !searching() && (currency == null || currency.isBlank())
          ? this
          : new Back(month, null, null, null, null, view, day, until);
    }

    /** date 의 내역이 보이는 자리: 보던 기간 밖이면 그 날의 달로, 하루만 보던 중이면 그 날로. 검색은 전체 기간이라 그대로. */
    public Back showing(LocalDate date, int monthStartDay) {
      if (searching()) {
        return this;
      }
      var target = Period.monthOf(date, monthStartDay);
      var first = BookkeepingView.parseMonth(month);
      var last = BookkeepingView.parseMonth(until);
      var shown =
          first != null
              && !target.isBefore(first)
              && !target.isAfter(last == null || last.isBefore(first) ? first : last);
      return new Back(
          shown ? month : target.toString(),
          q,
          categoryId,
          filterAssetId,
          currency,
          view,
          day == null || day.isBlank() ? null : date.toString(),
          shown ? until : null);
    }

    /** 이 자리의 주소에 more 를 더한 것. 검색 중이면 달 없이(전체 기간). */
    public String url(UUID bookId, String... more) {
      var pairs = new ArrayList<String>();
      if (hasQuery()) {
        pairs.addAll(List.of("q", q.strip()));
      }
      for (var c : categoryId == null ? List.<UUID>of() : categoryId) {
        pairs.addAll(List.of("categoryId", c.toString()));
      }
      for (var a : filterAssetId == null ? List.<UUID>of() : filterAssetId) {
        pairs.addAll(List.of("assetId", a.toString()));
      }
      add(pairs, "currency", currency);
      if (!searching()) {
        add(pairs, "view", view);
        add(pairs, "day", day);
        add(pairs, "until", until);
      }
      pairs.addAll(java.util.Arrays.asList(more));
      return BookkeepingView.href(
          bookId,
          searching() ? null : BookkeepingView.parseMonth(month),
          pairs.toArray(String[]::new));
    }

    /** 저장이 실패해 같은 자리를 다시 그릴 때. */
    MonthQuery query() {
      return new MonthQuery(
          month,
          day,
          q,
          categoryId,
          filterAssetId,
          view,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          until,
          currency);
    }

    private boolean hasQuery() {
      return q != null && !q.isBlank();
    }

    /** 전체 기간 검색인가. 끝 달(until)이 있으면 그 기간만 찾는다. */
    private boolean searching() {
      return hasQuery() && BookkeepingView.parseMonth(until) == null;
    }

    private static void add(List<String> pairs, String name, String value) {
      if (value != null && !value.isBlank()) {
        pairs.addAll(List.of(name, value));
      }
    }
  }

  /**
   * 내역 화면을 그린다. forced 가 있으면(저장 실패) 그 입력값으로 모달을 연다.
   *
   * <p>실패를 리다이렉트 + 플래시로 넘기지 않는다 — 게이트 세션 저장소(api-user createSession)가 지운 속성을 지우지 않아 플래시가 다음 요청들에도
   * 계속 남았다(2026-11-03 실측: 한 번 실패한 입력 모달이 3분 동안 매 화면에 다시 열림).
   */
  private String monthView(
      UUID bookId,
      UUID userId,
      MonthQuery mq,
      EntryForm forced,
      HttpServletResponse response,
      Model model) {
    Book book;
    try {
      book = bookClient.get(bookId, userId);
    } catch (BlueskyException e) {
      return forbidden(e, response, model);
    }
    var parsedMonth = BookkeepingView.parseMonth(mq.month());
    var stats =
        statsClient.month(bookId, userId, parsedMonth == null ? null : parsedMonth.toString());
    var range = stats.range();
    var query = mq.q() == null || mq.q().isBlank() ? null : mq.q().strip();
    // 통계 → 내역: month ~ until 여러 달. 검색어는 until 이 있으면 그 기간만(한 달이어도), 없으면 전체 기간을 찾는다
    var lastMonth = BookkeepingView.parseMonth(mq.until());
    var span =
        lastMonth != null
                && (lastMonth.isAfter(range.month())
                    || query != null && lastMonth.equals(range.month()))
            ? new MonthRange(
                lastMonth,
                range.from(),
                statsClient.month(bookId, userId, lastMonth.toString()).range().to())
            : null;
    var search = query != null && span == null;
    var selectedDay = search || span != null ? null : BookkeepingView.parseDate(mq.day());
    if (selectedDay != null
        && (selectedDay.isBefore(range.from()) || selectedDay.isAfter(range.to()))) {
      selectedDay = null;
    }
    var assets = assetClient.list(bookId, userId);
    var categories = categoryClient.list(bookId, userId);
    var assetsById = BookkeepingView.assetsById(assets);
    var categoriesById = BookkeepingView.categoriesById(categories);
    // 이 가계부에 없는 분류 · 자산은 필터에서 뺀다
    var categoryIds = known(mq.categoryIds(), categoriesById.keySet());
    var assetIds = known(mq.assetIds(), assetsById.keySet());
    var shown = span == null ? range : span;
    var from = search ? null : shown.from().toString();
    var to = search ? null : shown.to().toString();
    var categoryFilter = categoryIds.isEmpty() ? null : categoryIds;
    var assetFilter = assetIds.isEmpty() ? null : withLinkedDebitCards(assetIds, assets);
    // 여러 달 보기는 해마다(최근부터) 나눠 부른다 - API 는 한 번에 SEARCH_LIMIT 건까지라 긴 기간은 오래된 내역과 합계가
    // 말없이 빠졌다(2026-12-08). 그래도 한도에 닿으면(기간 없는 검색) 화면이 알린다.
    var chunks =
        span != null && from != null
            ? yearChunks(LocalDate.parse(from), LocalDate.parse(to))
            : List.<String[]>of(new String[] {from, to});
    var found = new ArrayList<Entry>();
    var truncated = false;
    for (var c : chunks) {
      var part = entryClient.search(bookId, userId, c[0], c[1], query, categoryFilter, assetFilter);
      truncated |= part.size() >= EntryClient.SEARCH_LIMIT;
      found.addAll(part);
    }
    // 통계에서 고른 통화: 그 통화 자산의 내역만(통계도 자산 통화로 나눈다). FX(환산)면 모두 두고 합계만 기준통화로
    var currency = currency(mq.currency(), assets, book.baseCurrency());
    var inRange =
        currency == null || StatsView.CONVERTED.equals(currency)
            ? found
            : found.stream()
                .filter(
                    e -> currency.equals(BookkeepingView.assetCurrency(assetsById, e.assetId())))
                .toList();
    // 달력에서 고른 날은 목록만 좁힌다 - 합계와 달력 칸은 달 전체 그대로
    var onlyDay = selectedDay;
    var entries =
        onlyDay == null
            ? inRange
            : inRange.stream().filter(e -> onlyDay.equals(e.entryDate())).toList();

    var form = forced;
    if (form == null) {
      form = EntryForm.closed();
      if (mq.edit() != null) {
        var copyDate = BookkeepingView.parseDate(mq.date());
        form =
            entries.stream()
                .filter(e -> e.id().equals(mq.edit()))
                .findFirst()
                // new 와 함께 오면 그 내역을 베낀 새 내역(date 가 없으면 오늘)
                .map(e ->
                    mq.newEntry() == null
                        ? EntryForm.of(e)
                        : EntryForm.copy(e, copyDate == null ? LocalDate.now() : copyDate))
                .orElse(form);
      } else if (mq.newEntry() != null) {
        var formDate = BookkeepingView.parseDate(mq.date());
        if (formDate == null) {
          formDate = selectedDay != null ? selectedDay : defaultDate(range);
        }
        form =
            new EntryForm(
                true,
                null,
                mq.type() == null ? EntryType.EXPENSE : mq.type(),
                formDate.toString(),
                "",
                "",
                "",
                null,
                null,
                null,
                "",
                "");
      }
    }
    // 고치는 내역도 종류를 바꿀 수 있다: 막아 두어 잘못 고른 종류를 고치려면 지우고 다시 써야 했다(2026-12-25)
    if (form.open() && mq.type() != null && mq.type() != form.type()) {
      form = withType(form, mq.type());
    }
    var filtered = search || span != null || !categoryIds.isEmpty() || !assetIds.isEmpty();
    var quickDate = BookkeepingView.parseDate(mq.quickDate());
    // 이번 달을 볼 때는 지난달에 안 넣은 회차도 센다 - 그 달 화면에만 있어서 말일 회차를 놓치기 쉽다
    var today = LocalDate.now();
    var dueFrom =
        today.isBefore(range.from()) || today.isAfter(range.to())
            ? range.from()
            : range.from().minusMonths(1);
    var due =
        filtered || currency != null
            ? List.<Due>of()
            : recurringDue(bookId, userId, dueFrom, range.to());
    var fxMissing = new java.util.TreeSet<String>();
    var counted = BookkeepingView.countedInStats(inRange, categoriesById);
    model.addAttribute(
        "page",
        new MonthPage(
            book,
            range,
            search,
            StatsView.CONVERTED.equals(currency)
                ? convertedTotals(
                    counted,
                    assetsById,
                    book,
                    !categoryIds.isEmpty(),
                    rates(
                        bookId, userId, range.month(), span == null ? range.month() : span.month()),
                    fxMissing)
                : filtered || currency != null
                    ? entryTotals(counted, assetsById)
                    : BookkeepingView.totals(stats.daily()),
            BookkeepingView.calendar(
                range,
                filtered || currency != null ? dailyTotals(counted, assetsById) : stats.daily()),
            entries,
            selectedDay,
            query == null ? "" : query,
            categoryIds,
            assetIds,
            "calendar".equals(mq.view()) ? "calendar" : "list",
            years(entryClient, bookId, userId, book.monthStartDay(), range.month()),
            assets,
            assetsById,
            categories,
            categoriesById,
            form,
            new QuickForm(
                mq.quickType() == null ? EntryType.EXPENSE : mq.quickType(),
                (quickDate != null
                        ? quickDate
                        : selectedDay != null ? selectedDay : defaultDate(range))
                    .toString(),
                assetsById.containsKey(mq.quickAsset())
                    ? mq.quickAsset()
                    : assetIds.size() == 1 ? assetIds.get(0) : null),
            form.open() && form.entryId() == null ? favorites(bookId, userId) : List.of(),
            due == null ? null : dueSince(due, range.from()),
            span,
            currency,
            List.copyOf(fxMissing),
            truncated,
            search
                    || selectedDay != null
                    || currency != null
                    || truncated
                    || !categoryIds.isEmpty()
                    || assetIds.isEmpty()
                ? null
                : ledger(
                    bookId,
                    userId,
                    assetIds.stream().map(id -> assetsById.get(id).asset()).toList(),
                    entries,
                    assetFilter,
                    (span == null ? range : span).month()),
            due == null ? 0 : due.size() - dueSince(due, range.from()).size()));
    model.addAttribute(
        "synced",
        (search || entries.isEmpty() || (form.open() && form.entryId() != null))
            && mmbakClient.synced(bookId, userId));
    return "bookkeeping/month";
  }

  /** [from, to] 를 해마다 자른 [시작, 끝](yyyy-MM-dd), 최근 해부터 - 검색 결과가 최근 순이라 이어 붙여도 순서가 맞다. */
  public static List<String[]> yearChunks(LocalDate from, LocalDate to) {
    var chunks = new ArrayList<String[]>();
    var end = to;
    while (!end.isBefore(from)) {
      var start = end.withDayOfYear(1).isBefore(from) ? from : end.withDayOfYear(1);
      chunks.add(new String[] {start.toString(), end.toString()});
      end = start.minusDays(1);
    }
    return chunks;
  }

  /** 통화 조건: FX 는 외화 자산이 있을 때만, 통화 코드는 그 통화 자산이 있을 때만. 아니면 null(조건 없음). */
  public static String currency(String requested, List<AssetBalance> assets, String base) {
    if (requested == null || requested.isBlank()) {
      return null;
    }
    var currencies = assets.stream().map(a -> a.asset().currency()).distinct().toList();
    if (StatsView.CONVERTED.equals(requested)) {
      return currencies.stream().anyMatch(c -> !c.equals(base)) ? requested : null;
    }
    return currencies.contains(requested) ? requested : null;
  }

  /**
   * 기준통화로 환산한 수입 · 지출 한 줄. 통계와 같은 순서로 합친다 - 가계부 월 · 통화(분류 조건이 있으면 분류까지)별로 먼저 더한 뒤 그 달 환율로 한 번 바꿔야
   * 반올림까지 통계 숫자와 같다. 환율이 없는 달 · 통화는 통계처럼 빼고 missing 에 "USD 2026-11" 꼴로 남긴다. 이체는 빠진다.
   */
  public static List<CurrencyTotal> convertedTotals(
      List<Entry> entries,
      Map<UUID, AssetBalance> assets,
      Book book,
      boolean byCategory,
      Map<YearMonth, Map<String, BigDecimal>> rates,
      java.util.Set<String> missing) {
    record Key(YearMonth month, UUID categoryId, String currency) {}
    var sums = new java.util.LinkedHashMap<Key, BigDecimal[]>();
    for (var e : entries) {
      if (e.type() == EntryType.TRANSFER) {
        continue;
      }
      var key =
          new Key(
              Period.monthOf(e.entryDate(), book.monthStartDay()),
              byCategory ? e.categoryId() : null,
              BookkeepingView.assetCurrency(assets, e.assetId()));
      var s = sums.computeIfAbsent(key, k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      var i = e.type() == EntryType.INCOME ? 0 : 1;
      s[i] = s[i].add(e.amount());
    }
    var base = book.baseCurrency();
    var income = BigDecimal.ZERO;
    var expense = BigDecimal.ZERO;
    for (var entry : sums.entrySet()) {
      var monthRates = rates.getOrDefault(entry.getKey().month(), Map.of());
      var in = FxView.toBase(entry.getValue()[0], entry.getKey().currency(), base, monthRates);
      var out = FxView.toBase(entry.getValue()[1], entry.getKey().currency(), base, monthRates);
      if (in == null) {
        missing.add(entry.getKey().currency() + " " + entry.getKey().month());
      } else {
        income = income.add(in);
        expense = expense.add(out);
      }
    }
    return List.of(new CurrencyTotal(base, income, expense));
  }

  /** 가계부 월 start ~ end 의 환율. 곁가지 - 못 불러오면 빈 것(외화는 합계에서 빠진다). */
  private Map<YearMonth, Map<String, BigDecimal>> rates(
      UUID bookId, UUID userId, YearMonth start, YearMonth end) {
    try {
      return FxView.ratesByMonth(
          fxRateClient.range(bookId, userId, start.toString(), end.toString()));
    } catch (RuntimeException e) {
      log.warn("bookkeeping fx rates unavailable: {} ~ {}", start, end, e);
      return Map.of();
    }
  }

  /** 받은 id 중 이 가계부에 있는 것만(순서 유지, 겹침 없이). */
  static List<UUID> known(List<UUID> ids, java.util.Set<UUID> existing) {
    return ids == null ? List.of() : ids.stream().filter(existing::contains).distinct().toList();
  }

  /** 자산 필터: 은행을 고르면 그 계좌에 연결된 체크카드의 내역도 함께(체크카드 사용은 그 계좌에서 나간 돈이라). */
  static List<UUID> withLinkedDebitCards(List<UUID> ids, List<AssetBalance> assets) {
    var banks =
        assets.stream()
            .map(AssetBalance::asset)
            .filter(a -> a.kind() == AssetKind.BANK && ids.contains(a.id()))
            .map(AssetClient.Asset::id)
            .toList();
    return assets.stream()
        .map(AssetBalance::asset)
        .filter(a ->
            ids.contains(a.id())
                || (a.kind() == AssetKind.DEBIT_CARD
                    && a.linkedAssetId() != null
                    && banks.contains(a.linkedAssetId())))
        .map(AssetClient.Asset::id)
        .toList();
  }

  /** 필터를 건 달력의 날짜별 합 - API 의 날짜별 합은 그 달 전체라 필터를 따르지 않는다. */
  public static List<StatsClient.DailyTotal> dailyTotals(
      List<Entry> entries, Map<UUID, AssetBalance> assets) {
    var result = new java.util.ArrayList<StatsClient.DailyTotal>();
    entries.stream()
        .collect(java.util.stream.Collectors.groupingBy(Entry::entryDate))
        .forEach((date, list) ->
            entryTotals(list, assets)
                .forEach(t ->
                    result.add(
                        new StatsClient.DailyTotal(date, t.currency(), t.income(), t.expense()))));
    return result;
  }

  /** 보이는 내역의 통화별 수입 · 지출(통화는 자산 통화, 이체는 빠진다 - 합계 = 수입 - 지출). */
  static List<CurrencyTotal> entryTotals(List<Entry> entries, Map<UUID, AssetBalance> assets) {
    var sums = new java.util.TreeMap<String, BigDecimal[]>();
    for (var e : entries) {
      if (e.type() == EntryType.TRANSFER) {
        continue;
      }
      var s =
          sums.computeIfAbsent(
              BookkeepingView.assetCurrency(assets, e.assetId()),
              k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      var i = e.type() == EntryType.INCOME ? 0 : 1;
      s[i] = s[i].add(e.amount());
    }
    var result = new java.util.ArrayList<CurrencyTotal>();
    sums.forEach((currency, s) -> result.add(new CurrencyTotal(currency, s[0], s[1])));
    return result;
  }

  /**
   * 고른 자산(여럿이면 합쳐서)의 이체 · 잔액. 카드가 있거나 통화가 섞이면 null - 카드 잔액은 사용 누적이고, 다른 통화는 더할 수 없다. 곁가지 - 못 불러오면
   * null(잔액 없이 그린다).
   */
  private AssetLedger ledger(
      UUID bookId,
      UUID userId,
      List<AssetClient.Asset> assets,
      List<Entry> entries,
      List<UUID> sources,
      YearMonth last) {
    var currency = assets.get(0).currency();
    if (!assets.stream().allMatch(a -> a.kind().inNetWorth() && a.currency().equals(currency))) {
      return null;
    }
    var ids = assets.stream().map(AssetClient.Asset::id).toList();
    try {
      return statsClient.balances(bookId, userId, last.toString(), last.toString()).stream()
          .filter(b -> ids.contains(b.assetId()))
          .map(StatsClient.AssetMonthBalance::balance)
          .reduce(BigDecimal::add)
          .map(closing -> AssetLedger.of(currency, entries, sources, closing))
          .orElse(null);
    } catch (RuntimeException e) {
      log.warn("bookkeeping asset balance unavailable", e);
      return null;
    }
  }

  /**
   * 연도 고르기: 가장 이른 내역의 해부터 올해까지(최근 먼저). 해는 가계부 월로 센다 - 기준일 25 면 12-31 내역은 다음 해 1월이라, 달력 해로 세면 내역 없는
   * 해가 맨 앞에 빈 줄로 남았다(2026-12-08). 보고 있는 달의 해는 늘 넣는다. 곁가지 - 못 불러오면 올해부터.
   */
  static List<Integer> years(
      EntryClient entryClient, UUID bookId, UUID userId, int monthStartDay, YearMonth shown) {
    // 한 달이 25 일에 시작하면 12-25 부터 이미 새해다 - 달력의 해로 세면 연말 일주일 동안 새해를 못 고른다
    var thisYear = Period.currentMonth(monthStartDay).getYear();
    var last = Math.max(thisYear, shown.getYear());
    var first = Math.min(thisYear, shown.getYear());
    try {
      var date = entryClient.firstDate(bookId, userId).date();
      if (date != null) {
        first = Math.min(first, Period.monthOf(date, monthStartDay).getYear());
      }
    } catch (RuntimeException e) {
      log.warn("bookkeeping first entry date unavailable", e);
    }
    var years = new java.util.ArrayList<Integer>();
    for (int year = last; year >= first; year--) {
      years.add(year);
    }
    return years;
  }

  /** 검색칸 자동완성: 내용 · 메모 후보(두 글자부터). 실패하면 빈 목록 - 검색은 그대로 된다. */
  @GetMapping(value = "/{bookId}/suggestions", produces = MediaType.APPLICATION_JSON_VALUE)
  @org.springframework.web.bind.annotation.ResponseBody
  public List<String> suggestions(@PathVariable UUID bookId, @RequestParam String q) {
    if (StockViewSupport.isNotAuthenticated()) {
      return List.of();
    }
    try {
      return entryClient.suggestions(bookId, UserUtil.requireUserId(), q);
    } catch (RuntimeException e) {
      log.warn("bookkeeping suggestions unavailable", e);
      return List.of();
    }
  }

  /** 같은 내용의 가장 최근 내역의 분류. 없거나 실패하면 null - 입력은 그대로 된다. */
  public record LastCategory(UUID categoryId) {}

  /** 내용을 적으면 분류를 저절로 고르는 데 쓴다(categoryFill.jte). */
  @GetMapping(value = "/{bookId}/last-category", produces = MediaType.APPLICATION_JSON_VALUE)
  @org.springframework.web.bind.annotation.ResponseBody
  public LastCategory lastCategory(
      @PathVariable UUID bookId, @RequestParam EntryType type, @RequestParam String content) {
    if (StockViewSupport.isNotAuthenticated() || content.isBlank()) {
      return new LastCategory(null);
    }
    try {
      return new LastCategory(
          lastCategory(
              entryClient.search(
                  bookId,
                  UserUtil.requireUserId(),
                  null,
                  null,
                  '"' + content.strip() + '"',
                  null,
                  null),
              type));
    } catch (RuntimeException e) {
      log.warn("bookkeeping last category unavailable", e);
      return new LastCategory(null);
    }
  }

  /** 최근 순으로 받은 내역에서 그 종류의 첫 분류. */
  public static UUID lastCategory(List<Entry> latestFirst, EntryType type) {
    return latestFirst.stream()
        .filter(e -> e.type() == type && e.categoryId() != null)
        .map(Entry::categoryId)
        .findFirst()
        .orElse(null);
  }

  /**
   * 할부는 신용카드 지출에만 둔다. 입력 창은 다른 자산을 고르면 할부 칸을 숨길 뿐이라(JS 없음), 신용카드로 할부를 고른 뒤 자산을 바꾸면 숨은 값이 그대로 넘어온다.
   * 자산을 못 불러오면 받은 값을 그대로 둔다.
   */
  private boolean creditCard(UUID bookId, UUID userId, UUID assetId) {
    try {
      return assetClient.list(bookId, userId).stream()
          .anyMatch(
              a -> a.asset().id().equals(assetId) && a.asset().kind() == AssetKind.CREDIT_CARD);
    } catch (RuntimeException e) {
      log.warn("bookkeeping assets unavailable for installment check", e);
      return true;
    }
  }

  /**
   * 이체의 받는 금액. 같은 통화면 버린다(API 가 금액으로 채운다) - 고치기 창은 예전 받는 금액을 채워 두어, 금액만 바꾸면 API 가
   * TRANSFER_AMOUNT_MISMATCH 로 거절했다(2026-12-08). 같은 통화면 창에서 칸도 숨긴다(main.css). 자산을 못 불러오면 받은 값을 그대로
   * 둔다.
   */
  static BigDecimal transferToAmount(
      AssetClient assetClient,
      UUID bookId,
      UUID userId,
      UUID assetId,
      UUID toAssetId,
      String toAmount) {
    var value = number(toAmount);
    if (value == null || toAssetId == null) {
      return value;
    }
    try {
      var byId = BookkeepingView.assetsById(assetClient.list(bookId, userId));
      var from = byId.get(assetId);
      var to = byId.get(toAssetId);
      return from != null && to != null && from.asset().currency().equals(to.asset().currency())
          ? null
          : value;
    } catch (RuntimeException e) {
      log.warn("bookkeeping assets unavailable for transfer amount check", e);
      return value;
    }
  }

  /**
   * 내역 추가(entryId 없음) · 수정. next=continue 면 같은 날짜 · 종류로 모달을 다시 연다.
   *
   * <p>분류는 종류마다 다른 칸(incomeCategoryId · expenseCategoryId)으로 받는다 — 한 칸이면 종류를 바꿨을 때 다른 종류의 분류가 남는다.
   */
  @PostMapping("/{bookId}/entries")
  public String saveEntry(
      @PathVariable UUID bookId,
      @RequestParam(required = false) UUID entryId,
      @RequestParam EntryType type,
      @RequestParam String entryDate,
      @RequestParam(required = false) String entryTime,
      @RequestParam String amount,
      @RequestParam(required = false) String toAmount,
      @RequestParam UUID assetId,
      @RequestParam(required = false) UUID toAssetId,
      @RequestParam(required = false) UUID incomeCategoryId,
      @RequestParam(required = false) UUID expenseCategoryId,
      @RequestParam(required = false) String content,
      @RequestParam(required = false) String memo,
      @RequestParam(required = false) Integer installmentMonths,
      @RequestParam(required = false) String next,
      Back back,
      HttpServletResponse response,
      Model model) {
    var userId = UserUtil.requireUserId();
    var categoryId =
        switch (type) {
          case INCOME -> incomeCategoryId;
          case EXPENSE -> expenseCategoryId;
          case TRANSFER -> null;
        };
    var installment =
        type == EntryType.EXPENSE
                && installmentMonths != null
                && creditCard(bookId, userId, assetId)
            ? installmentMonths
            : null;
    var form =
        new EntryForm(
            true,
            entryId,
            type,
            entryDate,
            nullToEmpty(entryTime),
            amount,
            nullToEmpty(toAmount),
            assetId,
            type == EntryType.TRANSFER ? toAssetId : null,
            categoryId,
            nullToEmpty(content),
            nullToEmpty(memo),
            installment);
    try {
      var command =
          new EntryCommand(
              type,
              LocalDate.parse(entryDate),
              entryTime == null || entryTime.isBlank() ? null : LocalTime.parse(entryTime),
              number(amount),
              type == EntryType.TRANSFER
                  ? transferToAmount(assetClient, bookId, userId, assetId, toAssetId, toAmount)
                  : null,
              assetId,
              type == EntryType.TRANSFER ? toAssetId : null,
              categoryId,
              content,
              memo,
              installment);
      if (entryId == null) {
        entryClient.create(bookId, userId, command);
      } else {
        entryClient.update(bookId, entryId, userId, command);
      }
    } catch (DateTimeParseException | NumberFormatException e) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      model.addAttribute(ERROR, BookkeepingView.msg("bookkeeping.error.input"));
      return monthView(bookId, userId, back.query(), form, response, model);
    } catch (BlueskyException e) {
      failed(e, response, model);
      return monthView(bookId, userId, back.query(), form, response, model);
    }
    // 새 내역은 필터가 가리면 푼다. 고친 내역은 보던 필터를 지킨다
    var shown =
        (entryId == null ? back.revealing(assetId, toAssetId, categoryId) : back)
            .showing(LocalDate.parse(entryDate), bookClient.get(bookId, userId).monthStartDay());
    if ("continue".equals(next)) {
      return "redirect:" + shown.url(bookId, "new", "1", "type", type.name(), "date", entryDate);
    }
    if ("quick".equals(next)) {
      // 빠른 입력 줄: 같은 화면에 남고(다른 달 날짜면 그 달로) 종류 · 날짜 · 자산은 직전 값 그대로
      return "redirect:"
          + shown.url(bookId, "qt", type.name(), "qa", assetId.toString(), "qd", entryDate);
    }
    return "redirect:" + shown.url(bookId);
  }

  /** 입력 모달의 값으로 즐겨찾기를 만든다(비어 있는 칸은 비워 둔다). 끝나면 새 내역 모달로 돌아가 단추가 보인다. */
  @PostMapping("/{bookId}/favorites")
  public String saveFavorite(
      @PathVariable UUID bookId,
      @RequestParam(required = false) UUID entryId,
      @RequestParam EntryType type,
      @RequestParam(required = false) String favoriteName,
      @RequestParam(required = false) String entryDate,
      @RequestParam(required = false) String amount,
      @RequestParam(required = false) String toAmount,
      @RequestParam(required = false) UUID assetId,
      @RequestParam(required = false) UUID toAssetId,
      @RequestParam(required = false) UUID incomeCategoryId,
      @RequestParam(required = false) UUID expenseCategoryId,
      @RequestParam(required = false) String content,
      @RequestParam(required = false) String memo,
      Back back,
      HttpServletResponse response,
      Model model) {
    var userId = UserUtil.requireUserId();
    var categoryId =
        switch (type) {
          case INCOME -> incomeCategoryId;
          case EXPENSE -> expenseCategoryId;
          case TRANSFER -> null;
        };
    var transfer = type == EntryType.TRANSFER;
    var form =
        new EntryForm(
            true,
            entryId,
            type,
            nullToEmpty(entryDate),
            "",
            nullToEmpty(amount),
            nullToEmpty(toAmount),
            assetId,
            transfer ? toAssetId : null,
            categoryId,
            nullToEmpty(content),
            nullToEmpty(memo));
    try {
      favoriteClient.create(
          bookId,
          userId,
          new FavoriteCommand(
              favoriteName,
              type,
              number(amount),
              transfer
                  ? transferToAmount(assetClient, bookId, userId, assetId, toAssetId, toAmount)
                  : null,
              assetId,
              transfer ? toAssetId : null,
              categoryId,
              content,
              memo));
    } catch (NumberFormatException e) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      model.addAttribute(ERROR, BookkeepingView.msg("bookkeeping.error.input"));
      return monthView(bookId, userId, back.query(), form, response, model);
    } catch (BlueskyException e) {
      failed(e, response, model);
      return monthView(bookId, userId, back.query(), form, response, model);
    }
    return "redirect:" + back.url(bookId, "new", "1", "type", type.name(), "date", entryDate);
  }

  /**
   * 입력 모달의 값으로 반복 틀을 만든다. 시작일 = 모달의 날짜, 주기의 일 · 요일 · 월도 그 날짜에서 딴다. 만든 뒤 월 화면의 "예정 반복"에서 회차를 넣는다(이
   * 저장은 내역을 넣지 않는다).
   */
  @PostMapping("/{bookId}/recurrings")
  public String saveRecurring(
      @PathVariable UUID bookId,
      @RequestParam(required = false) UUID entryId,
      @RequestParam EntryType type,
      @RequestParam String entryDate,
      @RequestParam String amount,
      @RequestParam(required = false) String toAmount,
      @RequestParam UUID assetId,
      @RequestParam(required = false) UUID toAssetId,
      @RequestParam(required = false) UUID incomeCategoryId,
      @RequestParam(required = false) UUID expenseCategoryId,
      @RequestParam(required = false) String content,
      @RequestParam(required = false) String memo,
      @RequestParam String cycle,
      @RequestParam(required = false) String endDate,
      @RequestParam(required = false) String recurring,
      Back back,
      HttpServletResponse response,
      Model model) {
    var userId = UserUtil.requireUserId();
    // 저장이 실패해 다시 그릴 때 고른 주기 · 종료일을 지킨다: 매월로 돌아가 다시 누르면 다른 주기로 저장됐다(2026-12-25)
    model.addAttribute("recurringOpen", recurring != null);
    model.addAttribute("recurringCycle", cycle);
    model.addAttribute("recurringEnd", endDate);
    var categoryId =
        switch (type) {
          case INCOME -> incomeCategoryId;
          case EXPENSE -> expenseCategoryId;
          case TRANSFER -> null;
        };
    var transfer = type == EntryType.TRANSFER;
    var form =
        new EntryForm(
            true,
            entryId,
            type,
            entryDate,
            "",
            amount,
            nullToEmpty(toAmount),
            assetId,
            transfer ? toAssetId : null,
            categoryId,
            nullToEmpty(content),
            nullToEmpty(memo));
    UUID recurringId;
    try {
      var start = LocalDate.parse(entryDate);
      recurringId =
          recurringClient
              .create(
                  bookId,
                  userId,
                  new RecurringCommand(
                      type,
                      number(amount),
                      transfer
                          ? transferToAmount(
                              assetClient, bookId, userId, assetId, toAssetId, toAmount)
                          : null,
                      assetId,
                      transfer ? toAssetId : null,
                      categoryId,
                      content,
                      memo,
                      cycle,
                      start.getDayOfMonth(),
                      start.getDayOfWeek().getValue(),
                      start.getMonthValue(),
                      start,
                      endDate == null || endDate.isBlank() ? null : LocalDate.parse(endDate)))
              .id();
    } catch (DateTimeParseException | NumberFormatException e) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      model.addAttribute(ERROR, BookkeepingView.msg("bookkeeping.error.input"));
      return monthView(bookId, userId, back.query(), form, response, model);
    } catch (BlueskyException e) {
      failed(e, response, model);
      return monthView(bookId, userId, back.query(), form, response, model);
    }
    // 설정에서 왔으면 설정의 새 줄로: redirect 주소에 모델 값이 붙지 않게 비운다
    model.asMap().keySet().removeAll(List.of("recurringOpen", "recurringCycle", "recurringEnd"));
    return "redirect:"
        + (recurring == null
            ? back.url(bookId)
            : "/bookkeeping/" + bookId + "/settings/plan#bk-row-" + recurringId);
  }

  /** 반복 회차 하나를 내역으로 넣는다. */
  @PostMapping("/{bookId}/recurrings/{recurringId}/confirm")
  public String confirmRecurring(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam String date,
      @RequestParam(required = false) String amount,
      Back back,
      HttpServletResponse response,
      Model model) {
    return recurringOccurrence(
        bookId,
        userId -> {
          var changed = number(amount);
          recurringClient.confirm(
              bookId, recurringId, userId, date, changed == null ? null : changed.toPlainString());
        },
        back,
        response,
        model);
  }

  /** 화면에 보이던 회차 여럿을 반복의 금액 그대로 넣는다. occurrence 는 "반복 id/날짜". */
  @PostMapping("/{bookId}/recurrings/confirm")
  public String confirmRecurrings(
      @PathVariable UUID bookId,
      @RequestParam List<String> occurrence,
      Back back,
      HttpServletResponse response,
      Model model) {
    return recurringOccurrence(
        bookId,
        userId -> {
          for (var o : occurrence) {
            var parts = o.split("/", 2);
            recurringClient.confirm(
                bookId, UUID.fromString(parts[0]), userId, parts[parts.length - 1], null);
          }
        },
        back,
        response,
        model);
  }

  /** 반복 회차 하나를 내역 없이 건너뛴다. */
  @PostMapping("/{bookId}/recurrings/{recurringId}/skip")
  public String skipRecurring(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam String date,
      Back back,
      HttpServletResponse response,
      Model model) {
    return recurringOccurrence(
        bookId,
        userId -> recurringClient.skip(bookId, recurringId, userId, date),
        back,
        response,
        model);
  }

  private String recurringOccurrence(
      UUID bookId, Consumer<UUID> action, Back back, HttpServletResponse response, Model model) {
    var userId = UserUtil.requireUserId();
    try {
      action.accept(userId);
    } catch (BlueskyException e) {
      failed(e, response, model);
      return monthView(bookId, userId, back.query(), null, response, model);
    } catch (NumberFormatException e) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      model.addAttribute(ERROR, BookkeepingView.msg("bookkeeping.error.input"));
      return monthView(bookId, userId, back.query(), null, response, model);
    }
    return "redirect:" + back.url(bookId);
  }

  /** 검색 결과에 보이던 내역들의 분류를 한 번에 바꾼다. */
  @PostMapping("/{bookId}/entries/category")
  public String changeCategory(
      @PathVariable UUID bookId,
      @RequestParam List<UUID> entryIds,
      @RequestParam UUID newCategoryId,
      Back back,
      HttpServletResponse response,
      Model model) {
    var userId = UserUtil.requireUserId();
    try {
      entryClient.changeCategory(
          bookId, userId, new EntryClient.CategoryChange(entryIds, newCategoryId));
    } catch (BlueskyException e) {
      failed(e, response, model);
      return monthView(bookId, userId, back.query(), null, response, model);
    }
    return "redirect:" + back.url(bookId);
  }

  @PostMapping("/{bookId}/entries/{entryId}/delete")
  public String deleteEntry(
      @PathVariable UUID bookId,
      @PathVariable UUID entryId,
      Back back,
      HttpServletResponse response,
      Model model) {
    var userId = UserUtil.requireUserId();
    try {
      entryClient.delete(bookId, entryId, userId);
    } catch (BlueskyException e) {
      failed(e, response, model);
      return monthView(bookId, userId, back.query(), null, response, model);
    }
    return "redirect:" + back.url(bookId);
  }

  // ---- 도우미

  /** 새 내역의 날짜(빠른 입력 줄 · 추가 창 공통): 기간 안에서 오늘과 가장 가까운 날. 지난달은 마지막 날, 다음 달은 첫날. */
  public static LocalDate defaultDate(MonthRange range) {
    var today = LocalDate.now();
    return today.isBefore(range.from())
        ? range.from()
        : today.isAfter(range.to()) ? range.to() : today;
  }

  /** "12,000" 처럼 쓴 금액도 받는다. 비우면 null(API 가 INVALID_AMOUNT 로 거절). */
  static BigDecimal number(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return new BigDecimal(value.replace(",", "").strip());
  }

  private static EntryForm withType(EntryForm f, EntryType type) {
    return new EntryForm(
        f.open(),
        f.entryId(),
        type,
        f.date(),
        f.time(),
        f.amount(),
        f.toAmount(),
        f.assetId(),
        f.toAssetId(),
        f.categoryId(),
        f.content(),
        f.memo());
  }

  private static String nullToEmpty(String s) {
    return s == null ? "" : s;
  }

  private static String failure(BlueskyException e) {
    return StockViewSupport.failureMessage(e, BookkeepingView.msg("bookkeeping.error.action"));
  }

  /** 실패: 로그를 남기고 백엔드 사유(없으면 일반 문구)를 화면에 싣는다. 5xx 는 그대로 던진다. */
  static void failed(BlueskyException e, HttpServletResponse response, Model model) {
    if (e.getStatus() >= 500) {
      throw e;
    }
    log.warn("bookkeeping action failed", e);
    response.setStatus(e.getStatus() > 0 ? e.getStatus() : HttpStatus.BAD_REQUEST.value());
    model.addAttribute(ERROR, failure(e));
  }

  static List<Due> dueSince(List<Due> due, LocalDate from) {
    return due.stream().filter(d -> !d.date().isBefore(from)).toList();
  }

  /** 반복도 곁가지 - 못 불러오면 null(한 줄 안내). */
  private List<Due> recurringDue(UUID bookId, UUID userId, LocalDate from, LocalDate to) {
    try {
      return recurringClient.due(bookId, userId, from.toString(), to.toString());
    } catch (RuntimeException e) {
      log.warn("bookkeeping recurrings unavailable", e);
      return null;
    }
  }

  /** 즐겨찾기도 곁가지 - 못 불러오면 단추만 안 보인다. */
  private List<Favorite> favorites(UUID bookId, UUID userId) {
    try {
      return favoriteClient.list(bookId, userId);
    } catch (RuntimeException e) {
      log.warn("bookkeeping favorites unavailable", e);
      return List.of();
    }
  }

  /** 멤버가 아니거나 없는 가계부. 있는지 여부는 알리지 않는다. */
  static String forbidden(BlueskyException e, HttpServletResponse response, Model model) {
    if (e.getStatus() >= 500) {
      throw e;
    }
    log.warn("bookkeeping book not accessible: {}", e.getErrorCode());
    response.setStatus(HttpStatus.FORBIDDEN.value());
    model.addAttribute(ERROR, BookkeepingView.msg("bookkeeping.error.forbidden"));
    return FORBIDDEN_VIEW;
  }
}
