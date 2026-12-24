package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.BookRole;
import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.EntryForm;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Due;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Recurring;
import net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Skip;
import net.luversof.web.gate.bookkeeping.support.RecurringView;

/** 반복: 주기 문구 · 모달 반복으로 저장 · 설정 목록(내역의 "예정" 줄은 BookkeepingScreenTest). */
class BookkeepingRecurringTest {

  static final UUID BOOK = BookkeepingScreenTest.BOOK;
  static final Recurring RENT =
      new Recurring(
          UUID.randomUUID(),
          BOOK,
          EntryType.EXPENSE,
          new BigDecimal("500000"),
          null,
          BookkeepingScreenTest.CASH.id(),
          null,
          BookkeepingScreenTest.FOOD.id(),
          "월세 <집>",
          null,
          "MONTHLY",
          31,
          null,
          null,
          LocalDate.of(2026, 1, 31),
          null,
          UUID.randomUUID(),
          Instant.now());

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  @Test
  void cycleLabels() {
    assertThat(RecurringView.cycleLabel(RENT)).isEqualTo("매월 31일");
  }

  static Entry monthly(String content, String date) {
    return BookkeepingScreenTest.entry(
        EntryType.EXPENSE,
        LocalDate.parse(date),
        "17000",
        null,
        BookkeepingScreenTest.CASH.id(),
        null,
        BookkeepingScreenTest.FOOD.id(),
        content);
  }

  @Test
  void suggestsWhatCameOnceAMonthAndIsNotRecurringYet() {
    var latest = monthly("음악 <구독>", "2026-12-07");
    var entries =
        List.of(
            latest, // 이달 것이 있으면 그것이 최근 내역
            monthly("음악 <구독> ", "2026-11-07"),
            monthly("음악 <구독>", "2026-10-08"),
            monthly("음악 <구독>", "2026-09-07"),
            // 한 달에 두 번
            monthly("김밥", "2026-11-03"),
            monthly("김밥", "2026-11-04"),
            monthly("김밥", "2026-10-03"),
            monthly("김밥", "2026-09-03"),
            // 날짜가 들쭉날쭉
            monthly("미용실", "2026-11-02"),
            monthly("미용실", "2026-10-20"),
            monthly("미용실", "2026-09-11"),
            // 두 달만
            monthly("책", "2026-11-05"),
            monthly("책", "2026-10-05"),
            // 이미 반복에 있음
            monthly("월세 <집>", "2026-11-30"),
            monthly("월세 <집>", "2026-10-31"),
            monthly("월세 <집>", "2026-09-30"));

    var suggestions =
        RecurringView.suggestions(entries, List.of(RENT), java.time.YearMonth.of(2026, 12));
    assertThat(suggestions).containsExactly(latest);

    var page = settings(List.of(RENT), null, List.of());
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/settings.jte",
            Map.of(
                "page",
                page,
                "currencies",
                net.luversof.web.gate.bookkeeping.support.BookkeepingView.CURRENCIES,
                "recurringSuggestions",
                suggestions));
    assertThat(html)
        .contains("매달 나오는데 반복에 없는 내역 1건")
        .contains("음악 &lt;구독&gt;")
        .contains("edit=" + latest.id() + "&date=2027-01-07&recurring=1")
        .contains("/settings/recurrings/suggested")
        .contains("name=\"entryId\" value=\"" + latest.id() + "\"");
    // 그대로 만들면 이미 넣은 달 다음부터, 같은 날에
    var made = RecurringView.monthlyFrom(latest);
    assertThat(made.startDate()).isEqualTo(LocalDate.of(2027, 1, 7));
    assertThat(made.dayOfMonth()).isEqualTo(7);
    assertThat(made.amount()).isEqualTo(latest.amount());
    assertThat(BookkeepingSettingsScreenTest.render(page)).doesNotContain("반복에 없는 내역");
  }

  @Test
  void entryModalOpensSaveAsRecurringWhenAsked() {
    var form = EntryForm.copy(monthly("음악", "2026-11-07"), LocalDate.of(2026, 12, 7));
    var page = with(form, List.of());
    var opened =
        BookkeepingScreenTest.render(
            "bookkeeping/month.jte", Map.of("page", page, "recurringOpen", true));
    assertThat(opened).containsPattern("<details open>\\s*<summary[^>]*>반복으로 저장");
    // 반복 저장만 있는 창: 일반 저장 단추가 없고 닫으면 설정으로
    assertThat(opened)
        .contains("name=\"recurring\" value=\"1\"")
        .contains("id=\"bk-entry-close\" href=\"/bookkeeping/" + BOOK + "/settings/plan\"")
        .contains(">시작일<")
        .contains("&amp;type=INCOME&amp;date=2026-12-07&amp;recurring=1")
        .doesNotContain("name=\"entryTime\"")
        .doesNotContain("installmentMonths")
        .doesNotContain("저장 후 계속 입력")
        .doesNotContain("즐겨찾기로 저장");
    // 저장이 실패해 다시 그려도 고른 주기 · 종료일이 남는다
    assertThat(
            BookkeepingScreenTest.render(
                "bookkeeping/month.jte",
                Map.of("page", page, "recurringCycle", "WEEKLY", "recurringEnd", "2026-12-01")))
        .containsPattern("<details open>\\s*<summary[^>]*>반복으로 저장")
        .containsPattern("<option value=\"WEEKLY\" selected")
        .contains("name=\"endDate\" value=\"2026-12-01\"");
    assertThat(render(page)).contains("저장 후 계속 입력").doesNotContain("name=\"recurring\"");
    assertThat(render(page)).doesNotContainPattern("<details open>\\s*<summary[^>]*>반복으로 저장");
  }

  @Test
  void entryModalOffersSaveAsRecurringFromItsDate() {
    var form =
        new EntryForm(
            true, null, EntryType.EXPENSE, "2026-11-03", "", "", "", null, null, null, "", "");
    var html = render(with(form, List.of()));
    assertThat(html)
        .contains("formaction=\"/bookkeeping/" + BOOK + "/recurrings\"")
        .contains("<option value=\"WEEKLY\">매주 - 위 날짜의 요일</option>")
        .contains("name=\"endDate\"")
        // 종류를 바꿔도 적던 값을 들고 간다(entryCarry.jte)
        .containsPattern("<a href=\"[^\"]*type=INCOME[^\"]*\" data-bk-carry")
        .contains("bkEntryCarry");
  }

  @Test
  void settingsListsRecurringsWithDelete() {
    var html = BookkeepingSettingsScreenTest.render(settings(List.of(RENT)));
    assertThat(html)
        .contains("/settings/recurrings/" + RENT.id() + "/delete")
        .contains("매월 31일 · 2026-01-31 ~ ");
    assertThat(BookkeepingSettingsScreenTest.render(settings(null))).contains("반복 내역을 불러오지 못했습니다.");
  }

  @Test
  void settingsEditsOneRecurringInPlace() {
    var html = BookkeepingSettingsScreenTest.render(settings(List.of(RENT), RENT.id(), List.of()));
    assertThat(html)
        .contains("action=\"/bookkeeping/" + BOOK + "/settings/recurrings/" + RENT.id() + "\"")
        .contains("id=\"bk-row-" + RENT.id() + "\"")
        .contains("value=\"500,000\"")
        .contains("name=\"expenseCategoryId\" required")
        // 메모는 여러 줄일 수 있다 - 한 줄 칸이면 저장할 때 줄바꿈이 사라진다
        .contains("<textarea name=\"memo\"")
        .contains("name=\"endDate\" value=\"\" min=\"2026-01-31\"")
        // 할부 · 즐겨찾기 이름은 반복에 없다
        .doesNotContain("name=\"installmentMonths\"")
        .doesNotContain("/recurrings/" + RENT.id() + "/delete");
  }

  @Test
  void settingsListsSkippedOccurrencesWithUndo() {
    var skip = new Skip(RENT.id(), LocalDate.of(2026, 4, 30));
    assertThat(BookkeepingSettingsScreenTest.render(settings(List.of(RENT), null, List.of(skip))))
        .contains("건너뛴 회차 1")
        .contains("/settings/recurrings/" + RENT.id() + "/unskip")
        .contains("name=\"date\" value=\"2026-04-30\"");
    assertThat(BookkeepingSettingsScreenTest.render(settings(List.of(RENT))))
        .doesNotContain("건너뛴 회차")
        .contains("/settings/plan?editRow=" + RENT.id());
    // 고치는 줄에도 바꿀 수 없는 주기 · 시작일이 보인다
    assertThat(BookkeepingSettingsScreenTest.render(settings(List.of(RENT), RENT.id(), List.of())))
        .containsPattern("</span> 매월[^<]* · " + RENT.startDate() + " ~");
  }

  @Test
  void thisMonthTellsAboutLastMonthsOpenOccurrences() {
    assertThat(render(new BookkeepingScreenTest.Month().overdue(2).build()))
        .contains("지난달에 넣지 않은 반복 내역 2건")
        .contains("month=2026-10\"");
    assertThat(render(new BookkeepingScreenTest.Month().build())).doesNotContain("지난달에 넣지 않은");
  }

  static SettingsPage settings(List<Recurring> recurrings) {
    return settings(recurrings, null, List.of());
  }

  static SettingsPage settings(List<Recurring> recurrings, UUID editRow, List<Skip> skips) {
    var p = BookkeepingSettingsScreenTest.page("plan", BookRole.MEMBER, null, null, null);
    return new SettingsPage(
        p.tab(),
        p.book(),
        p.myRole(),
        p.categories(),
        p.assets(),
        p.members(),
        editRow,
        null,
        null,
        List.of(),
        List.of(),
        recurrings,
        null,
        List.of(),
        skips);
  }

  static MonthPage with(EntryForm form, List<Due> due) {
    return new BookkeepingScreenTest.Month().form(form).due(due).build();
  }

  static String render(MonthPage page) {
    return BookkeepingScreenTest.render("bookkeeping/month.jte", Map.of("page", page));
  }
}
