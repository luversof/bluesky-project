package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.Back;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.EntryForm;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthRange;

/** 저장 · 삭제 뒤 돌아갈 자리: 보던 화면을 지키고, 다른 달 날짜로 넣으면 그 달로 간다. */
class BookkeepingReturnTest {

  static final UUID BOOK = BookkeepingScreenTest.BOOK;

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  static Back back(String month, String q, String view, String day, String until) {
    return new Back(month, q, null, null, null, view, day, until);
  }

  @Test
  void keepsCalendarDayAndSpan() {
    assertThat(back("2026-11", "", "calendar", "2026-11-03", "").url(BOOK))
        .endsWith("?month=2026-11&view=calendar&day=2026-11-03");
    assertThat(back("2013-01", null, null, null, "2026-11").url(BOOK))
        .endsWith("?month=2013-01&until=2026-11");
    assertThat(new Back("2026-11", null, null, null, "FX", null, null, null).url(BOOK))
        .endsWith("?month=2026-11&currency=FX");
    assertThat(back("2026-11", "점심", "calendar", null, null).url(BOOK))
        .doesNotContain("month=", "view=");
    // 통계에서 온 기간 안 검색은 저장한 뒤에도 그 기간이다
    assertThat(back("2026-11", "lunch", null, null, "2026-11").url(BOOK))
        .endsWith("?month=2026-11&q=lunch&until=2026-11");
  }

  @Test
  void followsEntryDateOutsideShownPeriod() {
    var day = LocalDate.of(2026, 12, 26);
    // 시작일 25: 12-26 은 1월
    assertThat(back("2026-12", null, "calendar", null, null).showing(day, 25).url(BOOK))
        .endsWith("?month=2027-01&view=calendar");
    assertThat(back("2026-12", null, null, null, null).showing(day, 1).url(BOOK))
        .endsWith("?month=2026-12");
    assertThat(back("2026-12", null, "calendar", "2026-12-03", null).showing(day, 1).url(BOOK))
        .endsWith("day=2026-12-26");
    var span = back("2026-01", null, null, null, "2026-12");
    assertThat(span.showing(day, 1)).isEqualTo(span);
    assertThat(span.showing(day, 25).url(BOOK)).endsWith("?month=2027-01");
    var search = back("2026-01", "점심", null, null, null);
    assertThat(search.showing(day, 1)).isEqualTo(search);
  }

  @Test
  void newEntryIsNotHiddenByFilter() {
    var bank = UUID.randomUUID();
    var food = UUID.randomUUID();
    var filtered = new Back("2026-11", null, null, List.of(bank), null, null, null, null);
    assertThat(filtered.revealing(bank, null, food)).isEqualTo(filtered);
    assertThat(filtered.revealing(UUID.randomUUID(), bank, null)).isEqualTo(filtered);
    assertThat(filtered.revealing(UUID.randomUUID(), null, food).url(BOOK))
        .endsWith("?month=2026-11");
  }

  @Test
  void filteredCalendarSumsOnlyTheShownEntries() {
    var day = LocalDate.of(2026, 11, 3);
    var cash = BookkeepingScreenTest.CASH;
    var entries =
        List.of(
            BookkeepingScreenTest.entry(
                EntryType.EXPENSE, day, "1000", null, cash.id(), null, null, null),
            BookkeepingScreenTest.entry(
                EntryType.EXPENSE, day, "500", null, cash.id(), null, null, null),
            BookkeepingScreenTest.entry(
                EntryType.TRANSFER,
                day.plusDays(1),
                "700",
                "700",
                cash.id(),
                cash.id(),
                null,
                null));
    var daily =
        BookkeepingViewController.dailyTotals(
            entries,
            java.util.Map.of(
                cash.id(),
                new net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance(
                    cash, java.math.BigDecimal.ZERO)));
    assertThat(daily).hasSize(1);
    assertThat(daily.get(0).date()).isEqualTo(day);
    assertThat(daily.get(0).currency()).isEqualTo("KRW");
    assertThat(daily.get(0).expense()).isEqualByComparingTo("1500");
  }

  @Test
  void chosenDayCanBeReleased() {
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/month.jte",
            Map.of(
                "page",
                new BookkeepingScreenTest.Month()
                    .view("calendar")
                    .day(LocalDate.of(2026, 11, 3))
                    .build()));
    var released = "href=\"/bookkeeping/" + BOOK + "?month=2026-11&amp;view=calendar\" class=\"";
    assertThat(html)
        .contains(released + "badge")
        .contains(released + "block rounded-box")
        .doesNotContain("day=2026-11-03\" class=\"block")
        .contains("day=2026-11-04\" class=\"block");
  }

  @Test
  void formFieldsBindToBack() throws Exception {
    var asset = UUID.randomUUID();
    MockMvcBuilders.standaloneSetup(new Echo())
        .build()
        .perform(
            post("/echo")
                .param("assetId", UUID.randomUUID().toString())
                .param("filterAssetId", asset.toString())
                .param("month", "2026-11")
                .param("view", "calendar"))
        .andExpect(
            content()
                .string(
                    "/bookkeeping/" + BOOK + "?month=2026-11&assetId=" + asset + "&view=calendar"));
    MockMvcBuilders.standaloneSetup(new Echo())
        .build()
        .perform(post("/echo").param("assetId", UUID.randomUUID().toString()))
        .andExpect(content().string("/bookkeeping/" + BOOK));
  }

  @RestController
  static class Echo {
    @PostMapping("/echo")
    String echo(@RequestParam UUID assetId, Back back) {
      return back.url(BOOK);
    }
  }

  @Test
  void editInSpanSendsUntil() {
    var e =
        BookkeepingScreenTest.entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "5",
            null,
            BookkeepingScreenTest.CASH.id(),
            null,
            BookkeepingScreenTest.FOOD.id(),
            "x");
    MonthPage page =
        new BookkeepingScreenTest.Month()
            .entries(e)
            .form(EntryForm.of(e))
            .span(
                new MonthRange(
                    java.time.YearMonth.of(2026, 12),
                    LocalDate.of(2026, 11, 1),
                    LocalDate.of(2026, 12, 31)))
            .build();
    assertThat(List.of(page.back())).containsSequence("until", "2026-12");
    var html = BookkeepingScreenTest.render("bookkeeping/month.jte", Map.of("page", page));
    // 저장 폼과 삭제 폼 둘 다
    assertThat(html.split("name=\"until\" value=\"2026-12\"")).hasSizeGreaterThanOrEqualTo(3);
  }
}
