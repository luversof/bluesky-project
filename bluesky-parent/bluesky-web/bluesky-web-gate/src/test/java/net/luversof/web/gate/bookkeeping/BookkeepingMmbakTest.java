package net.luversof.web.gate.bookkeeping;

import static net.luversof.web.gate.bookkeeping.BookkeepingScreenTest.BOOK;
import static net.luversof.web.gate.bookkeeping.BookkeepingScreenTest.render;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingMmbakImportController.MmbakResult;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.Counts;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.DayChange;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.EntryChange;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.EntryLine;
import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.MmbakImportResult;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;

/** 편한가계부 백업 동기화 화면 · 결과 조각. */
class BookkeepingMmbakTest {

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  @Test
  void pageOffersOnlyThePreviewBeforeAResult() {
    var html = render("bookkeeping/mmbak.jte", Map.of("book", BookkeepingScreenTest.book()));
    var url = "hx-post=\"/bookkeeping/" + BOOK + "/import/mmbak\"";
    assertThat(html)
        .contains("hx-encoding=\"multipart/form-data\"")
        .contains("name=\"file\"")
        .contains(url + " hx-vals='{\"dryRun\": \"true\"}'")
        .doesNotContain("\"dryRun\": \"false\"")
        .contains("id=\"bk-mmbak-result\"")
        .doesNotContain("마지막 내역");
    assertThat(
            render(
                "bookkeeping/mmbak.jte",
                Map.of(
                    "book", BookkeepingScreenTest.book(), "lastDate", LocalDate.of(2026, 11, 3))))
        .contains("지금 가계부의 마지막 내역: 2026-11-03");
  }

  @Test
  void previewShowsCountsAndSaysNothingChanged() {
    var counts = new Counts(1, 2, 3, 4, 0, 5);
    var html =
        render(
            "bookkeeping/fragments/mmbakResult.jte",
            Map.of(
                "result",
                new MmbakResult(
                    BOOK,
                    new MmbakImportResult(
                        true,
                        counts,
                        counts,
                        new Counts(7, 0, 8, 0, 9, 10),
                        new DayChange(1, 25),
                        List.of(
                            new EntryChange(line("1500", "과자"), null),
                            new EntryChange(line("1500", "빵"), line("1800", "빵"))),
                        LocalDate.of(2026, 11, 3)),
                    null)));
    assertThat(html)
        .contains(BookkeepingView.msg("bookkeeping.mmbak.previewDone"))
        .doesNotContain(BookkeepingView.msg("bookkeeping.mmbak.applied"))
        .containsSubsequence("</table>", "\"dryRun\": \"false\"", "hx-confirm=", "내역 9건이 지워집니다")
        .contains("hx-include=\"#bk-mmbak-form\"")
        .contains("시험 간식 · 과자 · 현금")
        .contains(BookkeepingView.msg("bookkeeping.field.amount") + ": 1,500 → 1,800")
        .contains(BookkeepingView.msg("bookkeeping.import.more", 15))
        .contains(">7</td>")
        .contains(">9</td>")
        .contains(">10</td>")
        .contains(BookkeepingView.msg("bookkeeping.mmbak.monthStartDay", "1", "25"));
  }

  /** 지워지고 바뀌는 내역은 반영 전에 모두 볼 수 있다. 50건이 넘으면 나머지를 접는다. */
  @Test
  void previewFoldsButKeepsEveryDeletion() {
    var deleted =
        java.util.stream.IntStream.range(0, 53)
            .mapToObj(i -> new EntryChange(line("1500", "과자" + i + "번"), null))
            .toList();
    var none = new Counts(0, 0, 0, 0, 0, 1);
    var html =
        render(
            "bookkeeping/fragments/mmbakResult.jte",
            Map.of(
                "result",
                new MmbakResult(
                    BOOK,
                    new MmbakImportResult(
                        true,
                        none,
                        none,
                        new Counts(0, 0, 0, 0, 53, 0),
                        null,
                        deleted,
                        LocalDate.of(2026, 11, 3)),
                    null)));
    assertThat(html)
        .containsSubsequence("과자49번", "<details", "나머지 3건 보기", "과자50번", "과자52번", "</details>")
        .doesNotContain("외 ");
  }

  /** 이력은 화면에 보이고, 반영하면 결과와 함께 와서 바뀐다. 한 번도 안 했으면 없다. */
  @Test
  void historyShowsPastSyncsAndRefreshesAfterApply() {
    var history =
        List.of(
            new net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.MmbakSync(
                java.time.Instant.parse("2026-11-04T03:00:00Z"),
                LocalDate.of(2026, 11, 3),
                12,
                3,
                4));
    var book = BookkeepingScreenTest.book();
    assertThat(render("bookkeeping/mmbak.jte", Map.of("book", book))).doesNotContain("동기화 이력");
    assertThat(render("bookkeeping/mmbak.jte", Map.of("book", book, "history", history)))
        .containsSubsequence("동기화 이력", "2026-11-0", "2026-11-03", ">12</td>", ">3</td>", ">4</td>")
        .doesNotContain("hx-swap-oob");
    var none = new Counts(0, 0, 0, 0, 0, 1);
    var applied =
        new MmbakImportResult(false, none, none, none, null, List.of(), LocalDate.of(2026, 11, 3));
    assertThat(
            render(
                "bookkeeping/fragments/mmbakResult.jte",
                Map.of("result", new MmbakResult(BOOK, applied, null), "history", history)))
        .contains("id=\"bk-mmbak-history\" hx-swap-oob=\"true\"");
  }

  /** 옛 백업을 올리면 미리보기에서 알리고, 반영하면 위쪽 마지막 날도 바뀐다. */
  @Test
  void resultTellsWhereTheBackupEnds() {
    var none = new Counts(0, 0, 0, 0, 0, 1);
    var last = LocalDate.of(2026, 11, 3);
    java.util.function.BiFunction<Boolean, LocalDate, String> at =
        (dryRun, source) ->
            render(
                "bookkeeping/fragments/mmbakResult.jte",
                Map.of(
                    "result",
                    new MmbakResult(
                        BOOK,
                        new MmbakImportResult(dryRun, none, none, none, null, List.of(), source),
                        null),
                    "lastDate",
                    last));
    assertThat(at.apply(true, last.plusDays(1)))
        .contains("백업의 마지막 내역: 2026-11-04")
        .contains("반영할 것이 없습니다")
        .doesNotContain("hx-post")
        .doesNotContain("옛 백업");
    assertThat(at.apply(true, last.minusDays(1))).contains("옛 백업이 아닌지 확인하세요");
    assertThat(at.apply(false, last))
        .contains("id=\"bk-mmbak-last\" hx-swap-oob=\"true\"", "2026-11-03")
        .doesNotContain("옛 백업");
  }

  /** 지워지는 내역이 없으면 다시 묻지 않고, 추가는 접어 "반영" 단추가 가까이 온다. */
  @Test
  void additionsAreFoldedAndNeedNoSecondConfirm() {
    var none = new Counts(0, 0, 0, 0, 0, 1);
    var html =
        render(
            "bookkeeping/fragments/mmbakResult.jte",
            Map.of(
                "result",
                new MmbakResult(
                    BOOK,
                    new MmbakImportResult(
                        true,
                        none,
                        none,
                        new Counts(70, 0, 0, 0, 0, 10),
                        null,
                        List.of(new EntryChange(null, line("1500", "과자"))),
                        null),
                    null)));
    assertThat(html)
        .containsSubsequence("<details", "추가 70건</summary>", "시험 간식 · 과자", "외 69건", "</details>")
        .contains("\"dryRun\": \"false\"")
        .doesNotContain("hx-confirm")
        .doesNotContain(BookkeepingView.msg("bookkeeping.mmbak.change.preview"));
  }

  private static EntryLine line(String amount, String content) {
    return new EntryLine(
        EntryType.EXPENSE,
        LocalDate.of(2026, 11, 3),
        null,
        new BigDecimal(amount),
        null,
        "현금",
        null,
        "시험 간식",
        content,
        null,
        null);
  }

  @Test
  void appliedLinksBackToMonthAndErrorShowsAlert() {
    var zero = new Counts(0, 0, 0, 0, 0, 0);
    var applied =
        render(
            "bookkeeping/fragments/mmbakResult.jte",
            Map.of(
                "result",
                new MmbakResult(
                    BOOK,
                    new MmbakImportResult(false, zero, zero, zero, null, List.of(), null),
                    null)));
    assertThat(applied)
        .contains(BookkeepingView.msg("bookkeeping.mmbak.applied"))
        .contains("href=\"/bookkeeping/" + BOOK + "\"")
        .doesNotContain("\"dryRun\"")
        .doesNotContain(BookkeepingView.msg("bookkeeping.mmbak.monthStartDay", "1", "25"));
    // 마지막 내역이 든 달을 알면 그 달로 간다
    assertThat(
            render(
                "bookkeeping/fragments/mmbakResult.jte",
                Map.of(
                    "result",
                    new MmbakResult(
                        BOOK,
                        new MmbakImportResult(false, zero, zero, zero, null, List.of(), null),
                        null),
                    "month",
                    "2026-12")))
        .contains("href=\"/bookkeeping/" + BOOK + "?month=2026-12\"");

    var error =
        render(
            "bookkeeping/fragments/mmbakResult.jte",
            Map.of("result", new MmbakResult(BOOK, null, "읽지 못했습니다")));
    assertThat(error).contains("role=\"alert\"").contains("읽지 못했습니다").doesNotContain("<table");
  }
}
