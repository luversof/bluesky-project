package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.constant.BookRole;
import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.FxForm;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.MemberRow;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;

/** 설정 화면 렌더: OWNER / MEMBER 보기 · 수정 폼 · 초대 링크 · 알림. */
class BookkeepingSettingsScreenTest {

  static final UUID BOOK = BookkeepingScreenTest.BOOK;
  static final UUID ME = UUID.randomUUID();
  static final UUID OTHER = UUID.randomUUID();
  static final Category FOOD =
      new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "식비", 0, false, false);
  static final Category COFFEE =
      new Category(UUID.randomUUID(), BOOK, FOOD.id(), CategoryKind.EXPENSE, "커피", 0, true, false);
  static final Asset CARD =
      new Asset(
          UUID.randomUUID(),
          BOOK,
          AssetKind.CREDIT_CARD,
          "카드",
          "KRW",
          new BigDecimal("-5000.0000"),
          14,
          null,
          0,
          false);

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  @Test
  void ownerSeesEditDeleteInviteAndKick() {
    var html =
        render(
            page("book", BookRole.OWNER, null, "https://gate/bookkeeping/invite/tok", "저장했습니다."));
    assertThat(html).contains("<title>우리집 설정 · Bluesky 가계부</title>");
    assertThat(html)
        .contains("/settings/book")
        .contains("/settings/delete")
        .contains("name=\"confirm\"");
    assertThat(html)
        .contains("/settings/invites")
        .contains("value=\"https://gate/bookkeeping/invite/tok\"");
    assertThat(html)
        .contains("/members/" + OTHER + "/remove")
        .doesNotContain("/members/" + ME + "/remove");
    assertThat(html).contains("내보내기").doesNotContain(">나가기<");
    assertThat(html)
        .contains("/members/" + OTHER + "/owner")
        .doesNotContain("/members/" + ME + "/owner");
    assertThat(html).contains("친구님에게 소유자를 넘깁니다");
    assertThat(html).contains("role=\"status\"").contains("저장했습니다.");
    // 다른 탭의 내용은 그리지 않는다
    assertThat(html).doesNotContain("/settings/categories/" + FOOD.id() + "/move");
  }

  @Test
  void memberCannotEditBookOrInviteButCanLeave() {
    var html = render(page("book", BookRole.MEMBER, null, null, null));
    assertThat(html)
        .doesNotContain("action=\"/bookkeeping/" + BOOK + "/settings/book\"")
        .doesNotContain("/settings/delete")
        .doesNotContain("/settings/invites");
    assertThat(html).contains("/members/" + ME + "/remove").contains("나가기");
    assertThat(html).doesNotContain("/members/" + OTHER + "/remove").doesNotContain("/owner\"");
  }

  @Test
  void tabsHaveTheirOwnUrlsAndMarkTheActiveOne() {
    var html = render(page("categories", BookRole.OWNER, null, null, null));
    var base = "/bookkeeping/" + BOOK;
    assertThat(html)
        .contains("href=\"" + base + "/settings/plan\"")
        .contains("href=\"" + base + "/settings/fx\"")
        .contains("href=\"" + base + "/settings/data\"")
        .contains("href=\"" + base + "/settings/book\"")
        .contains("href=\"" + base + "/settings/books\"")
        .contains("aria-current=\"page\" href=\"" + base + "/settings/categories\"");
    assertThat(html).contains("· 커피").contains("숨김"); // 소분류 · 숨긴 표시
    assertThat(html).contains("/settings/categories/" + FOOD.id() + "/move");
    assertThat(html).doesNotContain("/assets/" + CARD.id());
  }

  @Test
  void categoryEditFormPrefillsAndCancelsBackToItsTab() {
    var html = render(page("categories", BookRole.OWNER, COFFEE.id(), null, null));
    assertThat(html)
        .contains("action=\"/bookkeeping/" + BOOK + "/settings/categories/" + COFFEE.id() + "\"")
        .contains("value=\"커피\"")
        .contains(
            "href=\"/bookkeeping/" + BOOK + "/settings/categories#bk-row-" + COFFEE.id() + "\"")
        .contains("<li id=\"bk-row-" + COFFEE.id() + "\"");
  }

  @Test
  void statsExcludedCategoryShowsBadgeAndEditFormHasItsCheckbox() {
    var flagged = new Category(FOOD.id(), BOOK, null, CategoryKind.EXPENSE, "식비", 0, false, true);
    var p = page("categories", BookRole.OWNER, COFFEE.id(), null, null);
    var html =
        render(
            new SettingsPage(
                p.tab(),
                p.book(),
                p.myRole(),
                List.of(flagged, COFFEE),
                p.assets(),
                p.members(),
                p.editRow(),
                p.inviteUrl(),
                p.notice(),
                p.budgets(),
                p.favorites(),
                p.recurrings(),
                p.fx(),
                p.books(),
                List.of()));
    // 표시한 대분류는 목록에 배지, 고치는 소분류의 칸은 꺼진 채(소분류 자신은 표시가 없다)
    assertThat(html).contains("badge-ghost ml-1\">통계에서 빼기</span>");
    String id = "cat-" + COFFEE.id() + "-statsExcluded";
    assertThat(html)
        .contains(
            "id=\""
                + id
                + "\" aria-describedby=\""
                + id
                + "-tip\" type=\"checkbox\" name=\"statsExcluded\" value=\"1\" class=")
        .contains("id=\"" + id + "-tip\" role=\"note\" tabindex=\"-1\"");
  }

  @Test
  void fxTabListsForeignCurrenciesWithCurrentRates() {
    var withUsd =
        with(
            page("fx", BookRole.OWNER, null, null, null),
            new FxForm(
                YearMonth.of(2026, 11),
                List.of("USD"),
                Map.of("USD", new BigDecimal("1380.5000"))));
    var html = render(withUsd);
    assertThat(html)
        .contains("action=\"/bookkeeping/" + BOOK + "/settings/fx\"")
        .contains("name=\"month\" value=\"2026-11\"")
        .contains("name=\"rate.USD\" value=\"1,380.5\"")
        .contains("/settings/fx?month=2026-10")
        .contains("/settings/fx?month=2026-12");
    var none =
        with(
            page("fx", BookRole.OWNER, null, null, null),
            new FxForm(YearMonth.of(2026, 11), List.of(), Map.of()));
    assertThat(render(none))
        .contains("환율이 필요 없습니다")
        .doesNotContain("name=\"rate.")
        .doesNotContain("/settings/fx?month="); // 외화가 없으면 달 이동도 없다
  }

  @Test
  void booksTabListsBooksAndCreateForm() {
    var p = page("books", BookRole.OWNER, null, null, null);
    var other =
        new Book(UUID.randomUUID(), "여행", "USD", 1, BookkeepingScreenTest.book().createdDate());
    var html =
        render(
            new SettingsPage(
                p.tab(),
                p.book(),
                p.myRole(),
                p.categories(),
                p.assets(),
                p.members(),
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                null,
                List.of(
                    new BookSummary(p.book(), BookRole.OWNER),
                    new BookSummary(other, BookRole.MEMBER)),
                List.of()));
    assertThat(html)
        .contains("href=\"/bookkeeping/" + other.id() + "\"")
        .contains("멤버 · USD")
        .contains("지금 가계부")
        .contains("action=\"/bookkeeping\"");
  }

  @Test
  void categoryRowsShowHowManyEntriesUseThem() {
    var page = page("categories", BookRole.OWNER, null, null, null);
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/settings.jte",
            Map.of(
                "page",
                page,
                "currencies",
                BookkeepingView.CURRENCIES,
                "entryCounts",
                Map.of(FOOD.id(), 1234L)));
    assertThat(html).contains(">1,234건</span>").contains(">0건</span>");
    // 못 불러오면 건수만 빠진다
    assertThat(render(page)).doesNotContain("건</span>");
  }

  /** 동기화한 가계부면 고치는 자리에서 다음 동기화가 되돌린다고 알린다. */
  @Test
  void editingACategoryOfASyncedBookWarnsAboutTheNextSync() {
    var page = page("categories", BookRole.OWNER, FOOD.id(), null, null);
    var hint = "다음 동기화 때 원본 값으로 돌아갑니다";
    assertThat(
            BookkeepingScreenTest.render(
                "bookkeeping/settings.jte",
                Map.of("page", page, "currencies", BookkeepingView.CURRENCIES, "synced", true)))
        .containsOnlyOnce(hint);
    assertThat(render(page)).doesNotContain(hint);
  }

  /** 안 쓰는 분류: 숨긴 것, 쓰는 소분류가 있는 대분류, 쓰는 분류가 없는 종류는 뺀다. */
  @Test
  void unusedCategoriesKeepParentsAndUntouchedKinds() {
    var drink =
        new Category(
            UUID.randomUUID(), BOOK, FOOD.id(), CategoryKind.EXPENSE, "음료", 1, false, false);
    var bus =
        new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "교통", 1, false, false);
    var pay =
        new Category(UUID.randomUUID(), BOOK, null, CategoryKind.INCOME, "급여", 0, false, false);
    var all = List.of(FOOD, COFFEE, drink, bus, pay); // COFFEE 는 숨긴 소분류
    assertThat(
            net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.unused(
                all, java.util.Set.of(drink.id())))
        .containsExactly(bus);

    var page = page("categories", BookRole.OWNER, null, null, null);
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/settings.jte",
            Map.of(
                "page",
                page,
                "currencies",
                BookkeepingView.CURRENCIES,
                "unusedCategories",
                List.of(bus)));
    assertThat(html)
        .contains("한 번도 안 쓴 분류 1개")
        .contains("name=\"categoryIds\" value=\"" + bus.id() + "\"");
    assertThat(render(page)).doesNotContain("한 번도 안 쓴 분류");
  }

  /** 고치는 줄에서 같은 종류의 다른 분류로 합친다. 소분류가 있는 분류에는 없다. */
  @Test
  void categoryMergesIntoAnotherOfTheSameKind() {
    var bus =
        new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "교통", 1, false, false);
    var pay =
        new Category(UUID.randomUUID(), BOOK, null, CategoryKind.INCOME, "급여", 0, false, false);
    java.util.function.Function<UUID, String> editing =
        id -> {
          var p = page("categories", BookRole.OWNER, id, null, null);
          return render(
              new SettingsPage(
                  p.tab(),
                  p.book(),
                  p.myRole(),
                  List.of(FOOD, COFFEE, bus, pay),
                  p.assets(),
                  p.members(),
                  p.editRow(),
                  null,
                  null,
                  List.of(),
                  List.of(),
                  List.of(),
                  null,
                  List.of(),
                  List.of()));
        };
    var html = editing.apply(bus.id());
    var form = html.substring(html.indexOf("/categories/" + bus.id() + "/merge\""));
    assertThat(form.substring(0, form.indexOf("</form>")))
        .contains("value=\"" + FOOD.id() + "\"")
        .doesNotContain("value=\"" + bus.id() + "\"", "value=\"" + pay.id() + "\"");
    assertThat(editing.apply(FOOD.id())).doesNotContain("/merge\"");
  }

  @Test
  void moveButtonsAreOffAtTheEndsOfEachGroup() {
    var p = page("categories", BookRole.OWNER, null, null, null);
    var bus =
        new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "교통", 1, false, false);
    var rent =
        new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "주거", 2, false, false);
    var html =
        render(
            new SettingsPage(
                p.tab(),
                p.book(),
                p.myRole(),
                List.of(FOOD, COFFEE, bus, rent),
                p.assets(),
                p.members(),
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                null,
                List.of(),
                List.of()));
    // 대분류 식비 · 교통 · 주거: 맨 앞 ↑ 와 맨 뒤 ↓ 만 꺼진다. 혼자인 소분류(커피)는 둘 다 꺼진다.
    assertThat(html)
        .contains("disabled aria-label=\"식비 위로\"")
        .contains("btn-ghost\" aria-label=\"식비 아래로\"")
        .contains("btn-ghost\" aria-label=\"교통 위로\"")
        .contains("btn-ghost\" aria-label=\"교통 아래로\"")
        .contains("btn-ghost\" aria-label=\"주거 위로\"")
        .contains("disabled aria-label=\"주거 아래로\"")
        .contains("disabled aria-label=\"커피 위로\"")
        .contains("disabled aria-label=\"커피 아래로\"");
  }

  static String render(SettingsPage page) {
    return BookkeepingScreenTest.render(
        "bookkeeping/settings.jte", Map.of("page", page, "currencies", BookkeepingView.CURRENCIES));
  }

  static SettingsPage with(SettingsPage p, FxForm fx) {
    return new SettingsPage(
        p.tab(),
        p.book(),
        p.myRole(),
        p.categories(),
        p.assets(),
        p.members(),
        p.editRow(),
        p.inviteUrl(),
        p.notice(),
        p.budgets(),
        p.favorites(),
        p.recurrings(),
        fx,
        p.books(),
        List.of());
  }

  static SettingsPage page(
      String tab, BookRole myRole, UUID editRow, String inviteUrl, String notice) {
    var owner = myRole == BookRole.OWNER;
    var members =
        List.of(
            new MemberRow(owner ? ME : OTHER, owner ? "나" : "주인", BookRole.OWNER, owner),
            new MemberRow(owner ? OTHER : ME, owner ? "친구" : "나", BookRole.MEMBER, !owner));
    return new SettingsPage(
        tab,
        BookkeepingScreenTest.book(),
        myRole,
        List.of(FOOD, COFFEE),
        List.of(new AssetBalance(CARD, new BigDecimal("-5000"))),
        members,
        editRow,
        inviteUrl,
        notice,
        List.of(),
        List.of(),
        List.of(),
        null,
        List.of(),
        List.of());
  }
}
