package net.luversof.web.gate.bookkeeping.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import io.github.luversof.boot.exception.BlueskyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.board.service.BoardUserInfoService;
import net.luversof.web.gate.bookkeeping.constant.BookRole;
import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient.Budget;
import net.luversof.web.gate.bookkeeping.httpexchange.BudgetClient.BudgetCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.CategoryCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;
import net.luversof.web.gate.bookkeeping.httpexchange.FavoriteClient;
import net.luversof.web.gate.bookkeeping.httpexchange.FavoriteClient.Favorite;
import net.luversof.web.gate.bookkeeping.httpexchange.FavoriteClient.FavoriteCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.FxRateClient;
import net.luversof.web.gate.bookkeeping.httpexchange.FxRateClient.FxRateCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.MemberClient;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Recurring;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.RecurringCommand;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Skip;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.BudgetView;
import net.luversof.web.gate.bookkeeping.support.FxView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.RecurringView;
import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 설정 화면: 탭마다 주소가 따로다 - 분류 · 예산 · 반복 · 즐겨찾기(plan) · 환율 · 가계부(정보 · 멤버) · 가계부 목록. 데이터 탭은 CSV 가져오기 ·
 * 편한가계부 동기화 화면(BookkeepingImportController · BookkeepingMmbakImportController). 자산 편집은 자산 화면.
 *
 * <p>쓰기는 성공하면 설정 화면으로 돌려보내고(PRG, 알릴 것은 ?notice=), 실패하면 그 자리에서 오류와 함께 다시 그린다(플래시를 쓰지 않는 이유는
 * BookkeepingViewController.monthView 주석). 권한(OWNER 전용 등)은 api-bookkeeping 이 판정하고, 화면은 역할에 맞는 단추만
 * 보인다.
 */
@Controller
@RequestMapping(value = "/bookkeeping/{bookId}/settings", produces = MediaType.TEXT_HTML_VALUE)
public class BookkeepingSettingsViewController {

  private static final Logger log =
      LoggerFactory.getLogger(BookkeepingSettingsViewController.class);

  /** 예산 입력 칸 이름: budget.total(전체) · budget.<지출 대분류 id>. */
  static final String BUDGET_PREFIX = "budget.";

  /** 예산 칸 옆 평균을 낼 지난 달 수(이번 달 제외). 메시지 bookkeeping.budget.recentAverage 와 맞춘다. */
  static final int BUDGET_HINT_MONTHS = 3;

  static final String BUDGET_TOTAL = BUDGET_PREFIX + "total";

  /** 환율 입력 칸 이름: rate.<통화>. */
  static final String FX_PREFIX = "rate.";

  /** 탭(주소 /settings/<탭>). 첫 탭이 기본. */
  static final List<String> TABS = List.of("categories", "plan", "fx", "book", "books");

  /** 환율 탭: 그 달 기준통화 밖 통화(자산 통화)와 지금 값. rates 가 null 이면 못 불러옴. */
  public record FxForm(YearMonth month, List<String> foreign, Map<String, BigDecimal> rates) {

    public String input(String currency) {
      var v = rates == null ? null : rates.get(currency);
      return v == null ? "" : v.stripTrailingZeros().toPlainString();
    }
  }

  /** 멤버 한 줄. */
  public record MemberRow(UUID userId, String name, BookRole role, boolean me) {}

  /**
   * 설정 화면 한 장. tab 이 고른 탭 - 그 탭에 필요한 것만 채운다(나머지는 빈 목록 · null). editRow 는 그 줄을 수정 폼으로 그린다. inviteUrl
   * 은 방금 만든 초대 링크. budgets · favorites · recurrings 가 null 이면 불러오지 못했다.
   */
  public record SettingsPage(
      String tab,
      Book book,
      BookRole myRole,
      List<Category> categories,
      List<AssetBalance> assets,
      List<MemberRow> members,
      UUID editRow,
      String inviteUrl,
      String notice,
      List<Budget> budgets,
      List<Favorite> favorites,
      List<Recurring> recurrings,
      FxForm fx,
      List<BookSummary> books,
      List<Skip> skips) {

    public boolean owner() {
      return myRole == BookRole.OWNER;
    }
  }

  @FunctionalInterface
  interface Action {
    String run(UUID userId);
  }

  private final BookClient bookClient;
  private final MemberClient memberClient;
  private final AssetClient assetClient;
  private final CategoryClient categoryClient;
  private final BudgetClient budgetClient;
  private final FavoriteClient favoriteClient;
  private final RecurringClient recurringClient;
  private final EntryClient entryClient;
  private final FxRateClient fxRateClient;
  private final StatsClient statsClient;
  private final BoardUserInfoService userInfoService;
  private final MmbakClient mmbakClient;

  public BookkeepingSettingsViewController(
      BookClient bookClient,
      MemberClient memberClient,
      AssetClient assetClient,
      CategoryClient categoryClient,
      BudgetClient budgetClient,
      FavoriteClient favoriteClient,
      RecurringClient recurringClient,
      EntryClient entryClient,
      FxRateClient fxRateClient,
      StatsClient statsClient,
      BoardUserInfoService userInfoService,
      MmbakClient mmbakClient) {
    this.bookClient = bookClient;
    this.memberClient = memberClient;
    this.assetClient = assetClient;
    this.categoryClient = categoryClient;
    this.budgetClient = budgetClient;
    this.favoriteClient = favoriteClient;
    this.recurringClient = recurringClient;
    this.entryClient = entryClient;
    this.fxRateClient = fxRateClient;
    this.statsClient = statsClient;
    this.userInfoService = userInfoService;
    this.mmbakClient = mmbakClient;
  }

  /** 데이터 탭: 동기화로 채우는 가계부면 동기화 화면, 아니면 CSV 화면을 먼저 연다. */
  @GetMapping("/data")
  public String data(@PathVariable UUID bookId, HttpServletRequest request) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    return "redirect:/bookkeeping/"
        + bookId
        + (mmbakClient.synced(bookId, UserUtil.requireUserId()) ? "/import/mmbak" : "/import");
  }

  @GetMapping({"", "/{tab}"})
  public String settings(
      @PathVariable UUID bookId,
      @PathVariable(required = false) String tab,
      @RequestParam(required = false) UUID editRow,
      @RequestParam(required = false) String month,
      @RequestParam(required = false) String notice,
      HttpServletRequest request,
      HttpServletResponse response,
      Model model) {
    if (StockViewSupport.isNotAuthenticated()) {
      return StockViewSupport.loginRedirectView(request);
    }
    if (tab != null && !TABS.contains(tab)) {
      response.setStatus(HttpStatus.NOT_FOUND.value());
      tab = null;
    }
    return view(
        new Req(bookId, UserUtil.requireUserId(), tab, month),
        editRow,
        null,
        notice(notice),
        response,
        model);
  }

  /** 다시 그릴 탭 · 달. */
  record Req(UUID bookId, UUID userId, String tab, String month) {}

  // ---- 가계부

  @PostMapping("/book")
  public String updateBook(
      @PathVariable UUID bookId,
      @RequestParam String name,
      @RequestParam String baseCurrency,
      @RequestParam(required = false) Integer monthStartDay,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "book",
        userId -> {
          bookClient.update(bookId, userId, new BookCommand(name, baseCurrency, monthStartDay));
          return back(bookId, "book", "saved");
        },
        response,
        model);
  }

  /** confirm 이 없으면(확인 칸을 안 고름) 지우지 않는다. */
  @PostMapping("/delete")
  public String deleteBook(
      @PathVariable UUID bookId,
      @RequestParam(required = false) String confirm,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "book",
        userId -> {
          if (confirm == null) {
            return back(bookId, "book", null);
          }
          bookClient.delete(bookId, userId);
          return "redirect:/bookkeeping";
        },
        response,
        model);
  }

  // ---- 분류

  @PostMapping("/categories")
  public String addCategory(
      @PathVariable UUID bookId,
      @RequestParam(required = false) UUID parentId,
      @RequestParam(required = false) CategoryKind kind,
      @RequestParam String name,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "categories",
        userId -> {
          categoryClient.create(
              bookId, userId, new CategoryCommand(parentId, kind, name, null, null));
          return back(bookId, "categories", "saved");
        },
        response,
        model);
  }

  @PostMapping("/categories/{categoryId}")
  public String updateCategory(
      @PathVariable UUID bookId,
      @PathVariable UUID categoryId,
      @RequestParam String name,
      @RequestParam(required = false) String hidden,
      @RequestParam(required = false) String statsExcluded,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "categories",
        null,
        categoryId,
        userId -> {
          categoryClient.update(
              bookId,
              categoryId,
              userId,
              new CategoryCommand(null, null, name, hidden != null, statsExcluded != null));
          return backToRow(bookId, "categories", categoryId);
        },
        response,
        model);
  }

  @PostMapping("/categories/{categoryId}/delete")
  public String deleteCategory(
      @PathVariable UUID bookId,
      @PathVariable UUID categoryId,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "categories",
        userId ->
            back(
                bookId,
                "categories",
                categoryClient.delete(bookId, categoryId, userId).deleted() ? "deleted" : "hidden"),
        response,
        model);
  }

  /** 화면에 보이던 안 쓰는 분류들을 숨긴다(지우지 않는다 - 줄마다 "고치기"에서 다시 보이게 한다). */
  @PostMapping("/categories/hide")
  public String hideCategories(
      @PathVariable UUID bookId,
      @RequestParam List<UUID> categoryIds,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "categories",
        userId -> {
          for (var c : categoryClient.list(bookId, userId)) {
            if (categoryIds.contains(c.id()) && !c.hidden()) {
              categoryClient.update(
                  bookId, c.id(), userId, new CategoryCommand(null, null, c.name(), true, null));
            }
          }
          return back(bookId, "categories", "hiddenUnused");
        },
        response,
        model);
  }

  /** 다른 분류로 합치고 남은 분류의 줄로 돌아간다. */
  @PostMapping("/categories/{categoryId}/merge")
  public String mergeCategory(
      @PathVariable UUID bookId,
      @PathVariable UUID categoryId,
      @RequestParam UUID targetId,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "categories",
        userId -> {
          categoryClient.merge(bookId, categoryId, userId, targetId);
          return back(bookId, "categories", "merged") + "#bk-row-" + targetId;
        },
        response,
        model);
  }

  @PostMapping("/categories/{categoryId}/move")
  public String moveCategory(
      @PathVariable UUID bookId,
      @PathVariable UUID categoryId,
      @RequestParam String direction,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "categories",
        userId -> {
          categoryClient.move(bookId, categoryId, userId, direction);
          return backToRow(bookId, "categories", categoryId);
        },
        response,
        model);
  }

  // ---- 즐겨찾기

  /** 종류는 바꾸지 않는다. */
  @PostMapping("/favorites/{favoriteId}")
  public String updateFavorite(
      @PathVariable UUID bookId,
      @PathVariable UUID favoriteId,
      @RequestParam String name,
      @RequestParam(required = false) String amount,
      @RequestParam(required = false) String toAmount,
      @RequestParam(required = false) UUID assetId,
      @RequestParam(required = false) UUID toAssetId,
      @RequestParam(required = false) UUID incomeCategoryId,
      @RequestParam(required = false) UUID expenseCategoryId,
      @RequestParam(required = false) String content,
      @RequestParam(required = false) String memo,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "plan",
        null,
        favoriteId,
        userId -> {
          favoriteClient.update(
              bookId,
              favoriteId,
              userId,
              new FavoriteCommand(
                  name,
                  null,
                  number(amount),
                  BookkeepingViewController.transferToAmount(
                      assetClient, bookId, userId, assetId, toAssetId, toAmount),
                  assetId,
                  toAssetId,
                  incomeCategoryId != null ? incomeCategoryId : expenseCategoryId,
                  content,
                  memo));
          return backToRow(bookId, "plan", favoriteId);
        },
        response,
        model);
  }

  @PostMapping("/favorites/{favoriteId}/delete")
  public String deleteFavorite(
      @PathVariable UUID bookId,
      @PathVariable UUID favoriteId,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "plan",
        userId -> {
          favoriteClient.delete(bookId, favoriteId, userId);
          return back(bookId, "plan", "deleted");
        },
        response,
        model);
  }

  // ---- 반복

  /** 종류 · 주기 · 시작일은 바꾸지 않는다. */
  @PostMapping("/recurrings/{recurringId}")
  public String updateRecurring(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam(required = false) String amount,
      @RequestParam(required = false) String toAmount,
      @RequestParam(required = false) UUID assetId,
      @RequestParam(required = false) UUID toAssetId,
      @RequestParam(required = false) UUID incomeCategoryId,
      @RequestParam(required = false) UUID expenseCategoryId,
      @RequestParam(required = false) String content,
      @RequestParam(required = false) String memo,
      @RequestParam(required = false) String endDate,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "plan",
        null,
        recurringId,
        userId -> {
          recurringClient.update(
              bookId,
              recurringId,
              userId,
              new RecurringCommand(
                  null,
                  number(amount),
                  BookkeepingViewController.transferToAmount(
                      assetClient, bookId, userId, assetId, toAssetId, toAmount),
                  assetId,
                  toAssetId,
                  incomeCategoryId != null ? incomeCategoryId : expenseCategoryId,
                  content,
                  memo,
                  null,
                  null,
                  null,
                  null,
                  null,
                  endDate == null || endDate.isBlank() ? null : LocalDate.parse(endDate)));
          return backToRow(bookId, "plan", recurringId);
        },
        response,
        model);
  }

  /** 건너뛴 회차를 다시 예정으로 돌린다. */
  /** 고른 반복 후보를 한 번에 매월 반복으로. 화면을 연 뒤 이미 반복이 된 것은 건너뛴다. */
  @PostMapping("/recurrings/suggested")
  public String saveSuggestedRecurrings(
      @PathVariable UUID bookId,
      @RequestParam(name = "entryId", required = false) List<UUID> entryIds,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "plan",
        userId -> {
          UUID last = null;
          var picked = entryIds == null ? List.<UUID>of() : entryIds;
          for (var e : recurringSuggestions(bookId, userId, recurringClient.list(bookId, userId))) {
            if (picked.contains(e.id())) {
              last = recurringClient.create(bookId, userId, RecurringView.monthlyFrom(e)).id();
            }
          }
          return last == null ? back(bookId, "plan", null) : backToRow(bookId, "plan", last);
        },
        response,
        model);
  }

  @PostMapping("/recurrings/{recurringId}/unskip")
  public String unskipRecurring(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      @RequestParam String date,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "plan",
        userId -> {
          recurringClient.unskip(bookId, recurringId, userId, date);
          return backToRow(bookId, "plan", recurringId);
        },
        response,
        model);
  }

  @PostMapping("/recurrings/{recurringId}/delete")
  public String deleteRecurring(
      @PathVariable UUID bookId,
      @PathVariable UUID recurringId,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "plan",
        userId -> {
          recurringClient.delete(bookId, recurringId, userId);
          return back(bookId, "plan", "deleted");
        },
        response,
        model);
  }

  // ---- 예산

  /** 바뀐 칸만 보낸다(빈 칸 = 지우기). 칸 이름이 틀리면(남의 id 등) API 가 거절한다. */
  @PostMapping("/budgets")
  public String saveBudgets(
      @PathVariable UUID bookId,
      @RequestParam Map<String, String> params,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "plan",
        userId -> {
          var current = budgetClient.list(bookId, userId);
          for (var p : params.entrySet()) {
            if (!p.getKey().startsWith(BUDGET_PREFIX)) {
              continue;
            }
            var total = BUDGET_TOTAL.equals(p.getKey());
            var categoryId = total ? null : uuid(p.getKey().substring(BUDGET_PREFIX.length()));
            if (!total && categoryId == null) {
              continue; // 화면이 만든 칸이 아니다
            }
            var amount = number(p.getValue());
            var before =
                current.stream()
                    .filter(b -> Objects.equals(b.categoryId(), categoryId))
                    .map(Budget::amount)
                    .findFirst()
                    .orElse(null);
            if (!sameAmount(before, amount)) {
              budgetClient.set(bookId, userId, new BudgetCommand(categoryId, amount));
            }
          }
          return back(bookId, "plan", "saved");
        },
        response,
        model);
  }

  private static UUID uuid(String value) {
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  static boolean sameAmount(BigDecimal a, BigDecimal b) {
    return a == null || b == null ? a == b : a.compareTo(b) == 0;
  }

  // ---- 멤버

  /** 초대 링크는 한 번만 보여 준다(다시 볼 수 없음) - 리다이렉트하지 않고 바로 그린다. */
  @PostMapping("/invites")
  public String createInvite(@PathVariable UUID bookId, HttpServletResponse response, Model model) {
    var userId = UserUtil.requireUserId();
    String url;
    try {
      var invite = memberClient.createInvite(bookId, userId);
      url =
          ServletUriComponentsBuilder.fromCurrentContextPath()
              .path("/bookkeeping/invite/{token}")
              .buildAndExpand(invite.token())
              .toUriString();
    } catch (BlueskyException e) {
      BookkeepingViewController.failed(e, response, model);
      return view(new Req(bookId, userId, "book", null), null, null, null, response, model);
    }
    return view(new Req(bookId, userId, "book", null), null, url, null, response, model);
  }

  /** 본인이면 나가기(목록으로), 남이면 추방(OWNER). */
  @PostMapping("/members/{memberUserId}/remove")
  public String removeMember(
      @PathVariable UUID bookId,
      @PathVariable UUID memberUserId,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "book",
        userId -> {
          memberClient.remove(bookId, memberUserId, userId);
          return userId.equals(memberUserId)
              ? "redirect:/bookkeeping"
              : back(bookId, "book", "saved");
        },
        response,
        model);
  }

  /** OWNER 넘기기. confirm(확인 칸)이 없으면 아무것도 하지 않는다. */
  @PostMapping("/members/{memberUserId}/owner")
  public String transferOwner(
      @PathVariable UUID bookId,
      @PathVariable UUID memberUserId,
      @RequestParam(required = false) String confirm,
      HttpServletResponse response,
      Model model) {
    return act(
        bookId,
        "book",
        userId -> {
          if (confirm == null) {
            return back(bookId, "book", null);
          }
          memberClient.transferOwner(bookId, memberUserId, userId);
          return back(bookId, "book", "saved");
        },
        response,
        model);
  }

  // ---- 환율

  /** 그 달 환율 저장: rate.<통화> 칸 중 바뀐 것만 보낸다(빈 칸 = 지우기). */
  @PostMapping("/fx")
  public String saveFxRates(
      @PathVariable UUID bookId,
      @RequestParam String month,
      @RequestParam Map<String, String> params,
      HttpServletResponse response,
      Model model) {
    var parsed = BookkeepingView.parseMonth(month);
    return act(
        bookId,
        "fx",
        month,
        userId -> {
          if (parsed == null) {
            throw new NumberFormatException(month);
          }
          var current = FxView.rates(fxRateClient.list(bookId, userId, parsed.toString()));
          for (var p : params.entrySet()) {
            if (!p.getKey().startsWith(FX_PREFIX)) {
              continue;
            }
            var currency = p.getKey().substring(FX_PREFIX.length());
            var rate = number(p.getValue());
            if (!sameAmount(current.get(currency), rate)) {
              fxRateClient.set(
                  bookId, userId, new FxRateCommand(parsed.toString(), currency, rate));
            }
          }
          return "redirect:/bookkeeping/"
              + bookId
              + "/settings/fx?month="
              + parsed
              + "&notice=saved";
        },
        response,
        model);
  }

  // ---- 도우미

  private String act(
      UUID bookId, String tab, Action action, HttpServletResponse response, Model model) {
    return act(bookId, tab, null, null, action, response, model);
  }

  private String act(
      UUID bookId,
      String tab,
      String month,
      Action action,
      HttpServletResponse response,
      Model model) {
    return act(bookId, tab, month, null, action, response, model);
  }

  /** editRow 는 실패했을 때 수정 폼을 연 채로 둘 줄. */
  private String act(
      UUID bookId,
      String tab,
      String month,
      UUID editRow,
      Action action,
      HttpServletResponse response,
      Model model) {
    var userId = UserUtil.requireUserId();
    try {
      return action.run(userId);
    } catch (NumberFormatException | DateTimeParseException e) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      model.addAttribute(
          BookkeepingViewController.ERROR, BookkeepingView.msg("bookkeeping.error.input"));
    } catch (BlueskyException e) {
      BookkeepingViewController.failed(e, response, model);
    }
    return view(new Req(bookId, userId, tab, month), editRow, null, null, response, model);
  }

  private String view(
      Req req,
      UUID editRow,
      String inviteUrl,
      String notice,
      HttpServletResponse response,
      Model model) {
    var bookId = req.bookId();
    var userId = req.userId();
    var tab = req.tab() == null ? TABS.get(0) : req.tab();
    Book book;
    try {
      book = bookClient.get(bookId, userId);
    } catch (BlueskyException e) {
      return BookkeepingViewController.forbidden(e, response, model);
    }
    var members = memberClient.members(bookId, userId);
    var names = userInfoService.fetchUsernames(members.stream().map(m -> m.userId()).toList());
    var rows =
        members.stream()
            .map(m ->
                new MemberRow(
                    m.userId(),
                    names.getOrDefault(
                        m.userId(), BookkeepingView.msg("bookkeeping.members.unknown")),
                    m.role(),
                    m.userId().equals(userId)))
            .toList();
    var myRole =
        rows.stream()
            .filter(MemberRow::me)
            .map(MemberRow::role)
            .findFirst()
            .orElse(BookRole.MEMBER);
    var plan = "plan".equals(tab);
    var assets =
        plan || "fx".equals(tab) ? assetClient.list(bookId, userId) : List.<AssetBalance>of();
    var categories =
        "categories".equals(tab) || plan
            ? categoryClient.list(bookId, userId)
            : List.<Category>of();
    if ("categories".equals(tab)) {
      var counts = entryCountsOrNull(bookId, userId);
      model.addAttribute("entryCounts", counts);
      model.addAttribute("synced", editRow != null && mmbakClient.synced(bookId, userId));
      model.addAttribute("unusedCategories", unusedCategories(bookId, userId, categories, counts));
    }
    if (plan) {
      model.addAttribute("budgetHints", budgetHints(bookId, userId, book, categories));
    }
    var recurrings = plan ? recurringsOrNull(bookId, userId) : List.<Recurring>of();
    if (plan && recurrings != null) {
      model.addAttribute("recurringSuggestions", recurringSuggestions(bookId, userId, recurrings));
    }
    model.addAttribute(
        "page",
        new SettingsPage(
            tab,
            book,
            myRole,
            categories,
            assets,
            "book".equals(tab) ? rows : List.of(),
            editRow,
            inviteUrl,
            notice,
            plan ? budgets(bookId, userId) : List.of(),
            plan ? favoritesOrNull(bookId, userId) : List.of(),
            recurrings,
            "fx".equals(tab) ? fx(bookId, userId, book, assets, req.month()) : null,
            "books".equals(tab) ? bookClient.list(userId) : List.of(),
            plan ? skips(bookId, userId) : List.of()));
    model.addAttribute("currencies", BookkeepingView.CURRENCIES);
    return "bookkeeping/settings";
  }

  /** 환율 탭: 고른 달(없거나 틀리면 이번 달)의 자산 통화 중 기준통화 밖 것. */
  private FxForm fx(UUID bookId, UUID userId, Book book, List<AssetBalance> assets, String month) {
    var parsed = BookkeepingView.parseMonth(month);
    var shown = parsed == null ? Period.currentMonth(book.monthStartDay()) : parsed;
    var foreign =
        assets.stream()
            .map(a -> a.asset().currency())
            .filter(c -> !c.equals(book.baseCurrency()))
            .distinct()
            .sorted()
            .toList();
    Map<String, BigDecimal> rates;
    try {
      rates = FxView.rates(fxRateClient.list(bookId, userId, shown.toString()));
    } catch (RuntimeException e) {
      log.warn("bookkeeping fx rates unavailable", e);
      rates = null;
    }
    return new FxForm(shown, foreign, rates);
  }

  /** 이만큼은 적은 가계부에서만 안 쓰는 분류를 가린다 - 갓 만든 가계부는 모두 0건이다. */
  private static final int UNUSED_MIN_ENTRIES = 100;

  /** 반복 · 즐겨찾기가 쓰는 분류는 내역이 없어도 뺀다. 하나라도 못 불러오면 권하지 않는다(빈 목록). */
  private List<Category> unusedCategories(
      UUID bookId, UUID userId, List<Category> categories, Map<UUID, Long> counts) {
    if (counts == null
        || counts.values().stream().mapToLong(Long::longValue).sum() < UNUSED_MIN_ENTRIES) {
      return List.of();
    }
    var recurrings = recurringsOrNull(bookId, userId);
    var favorites = favoritesOrNull(bookId, userId);
    if (recurrings == null || favorites == null) {
      return List.of();
    }
    var used = new java.util.HashSet<>(counts.keySet());
    recurrings.forEach(r -> used.add(r.categoryId()));
    favorites.forEach(f -> used.add(f.categoryId()));
    return unused(categories, used);
  }

  /** 숨기지 않은 분류 가운데 쓰이지 않는 것. 쓰는 소분류가 있는 대분류와, 쓰는 분류가 하나도 없는 종류(수입 · 지출)는 뺀다. */
  public static List<Category> unused(List<Category> categories, java.util.Set<UUID> used) {
    var keep = new java.util.HashSet<>(used);
    categories.stream()
        .filter(c -> used.contains(c.id()) && c.parentId() != null)
        .forEach(c -> keep.add(c.parentId()));
    return categories.stream()
        .filter(c -> !c.hidden() && !keep.contains(c.id()))
        .filter(c ->
            categories.stream()
                .anyMatch(o -> o.kind() == c.kind() && !o.hidden() && keep.contains(o.id())))
        .toList();
  }

  /** 분류 줄의 내역 건수는 곁가지 - 못 불러오면 null(건수만 빠진다). */
  private Map<UUID, Long> entryCountsOrNull(UUID bookId, UUID userId) {
    try {
      return categoryClient.entryCounts(bookId, userId);
    } catch (RuntimeException e) {
      log.warn("bookkeeping category entry counts unavailable", e);
      return null;
    }
  }

  /** 예산 칸 옆 참고값: 아직 채우는 달을 뺀 지난 3달의 평균 지출. 곁가지 - 못 불러오면 null(참고값 없이 뜬다). */
  private Map<String, BigDecimal> budgetHints(
      UUID bookId, UUID userId, Book book, List<Category> categories) {
    var before =
        BudgetView.averageBefore(
            Period.currentMonth(book.monthStartDay()),
            entryClient.enteredUntil(bookId, userId),
            book.monthStartDay());
    try {
      var totals =
          statsClient.categories(
              bookId,
              userId,
              before.minusMonths(BUDGET_HINT_MONTHS).toString(),
              before.minusMonths(1).toString());
      return BudgetView.recentAverages(
          totals,
          BookkeepingView.categoriesById(categories),
          book.baseCurrency(),
          BUDGET_HINT_MONTHS);
    } catch (RuntimeException e) {
      log.warn("bookkeeping budget hints unavailable", e);
      return null;
    }
  }

  /** 예산은 곁가지 - 못 불러와도 설정 화면은 뜬다(null = 안내만). */
  private List<Budget> budgets(UUID bookId, UUID userId) {
    try {
      return budgetClient.list(bookId, userId);
    } catch (RuntimeException e) {
      log.warn("bookkeeping budgets unavailable", e);
      return null;
    }
  }

  /** null = 못 불러옴(안내만). */
  private List<Recurring> recurringsOrNull(UUID bookId, UUID userId) {
    try {
      return recurringClient.list(bookId, userId);
    } catch (RuntimeException e) {
      log.warn("bookkeeping recurrings unavailable", e);
      return null;
    }
  }

  /** null = 못 불러옴(안내만). */
  private List<Favorite> favoritesOrNull(UUID bookId, UUID userId) {
    try {
      return favoriteClient.list(bookId, userId);
    } catch (RuntimeException e) {
      log.warn("bookkeeping favorites unavailable", e);
      return null;
    }
  }

  /** 반복으로 만들 만한 내역도 곁가지 - 못 불러오면 안 보인다. */
  private List<Entry> recurringSuggestions(UUID bookId, UUID userId, List<Recurring> recurrings) {
    var today = LocalDate.now();
    var month = YearMonth.from(today);
    var from = month.minusMonths(RecurringView.SUGGEST_MONTHS).atDay(1);
    try {
      return RecurringView.suggestions(
          entryClient.search(bookId, userId, from.toString(), today.toString(), null, null, null),
          recurrings,
          month);
    } catch (RuntimeException e) {
      log.warn("bookkeeping recurring suggestions unavailable", e);
      return List.of();
    }
  }

  /** 건너뛴 회차도 곁가지 - 못 불러오면 안 보인다. */
  private List<Skip> skips(UUID bookId, UUID userId) {
    try {
      return recurringClient.skips(bookId, userId);
    } catch (RuntimeException e) {
      log.warn("bookkeeping recurring skips unavailable", e);
      return List.of();
    }
  }

  private static String back(UUID bookId, String tab, String notice) {
    return "redirect:/bookkeeping/"
        + bookId
        + "/settings/"
        + tab
        + (notice == null ? "" : "?notice=" + notice);
  }

  /** 손댄 줄로 돌아간다 - 맨 위로 가면 여러 칸 옮길 때마다 다시 내려와야 했다. 바뀐 것은 그 줄에 보인다. */
  private static String backToRow(UUID bookId, String tab, UUID rowId) {
    return back(bookId, tab, null) + "#bk-row-" + rowId;
  }

  /** 알림 키는 정해진 것만 받는다(주소로 아무 문구나 띄우지 못하게). */
  private static String notice(String notice) {
    return notice != null
            && List.of("saved", "deleted", "hidden", "merged", "hiddenUnused").contains(notice)
        ? BookkeepingView.msg("bookkeeping.settings.notice." + notice)
        : null;
  }

  private static BigDecimal number(String value) {
    return BookkeepingViewController.number(value);
  }
}
