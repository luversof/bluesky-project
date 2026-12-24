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
