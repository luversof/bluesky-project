package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.constant.BookRole;
import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.EntryForm;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.QuickForm;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book;
import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;
import net.luversof.web.gate.bookkeeping.httpexchange.MemberClient.InvitePreview;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.DailyTotal;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.MonthRange;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView.CurrencyTotal;

/** 가계부 화면 렌더(미리 컴파일된 jte) · 표시 도우미. 원격 호출 없이 가짜 데이터로 그린다. */
public class BookkeepingScreenTest {

  static final UUID BOOK = UUID.fromString("00000000-0000-0000-0000-000000000001");
  static final Asset CASH =
      new Asset(
          UUID.randomUUID(),
          BOOK,
          AssetKind.CASH,
          "현금",
          "KRW",
          BigDecimal.ZERO,
          null,
          null,
          0,
          false);
  static final Asset USD =
      new Asset(
          UUID.randomUUID(),
          BOOK,
          AssetKind.BANK,
          "달러 통장",
          "USD",
          BigDecimal.ZERO,
          null,
          null,
          1,
          false);
  static final Asset OLD =
      new Asset(
          UUID.randomUUID(),
          BOOK,
          AssetKind.BANK,
          "숨긴 통장",
          "KRW",
          BigDecimal.ZERO,
          null,
          null,
          2,
          true);
  static final Category FOOD =
      new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "식비", 0, false, false);
  static final Category COFFEE =
      new Category(UUID.randomUUID(), BOOK, FOOD.id(), CategoryKind.EXPENSE, "커피", 0, false, false);
  static final Category SALARY =
      new Category(UUID.randomUUID(), BOOK, null, CategoryKind.INCOME, "급여", 0, false, false);
  static final MonthRange RANGE =
      new MonthRange(
          YearMonth.of(2026, 11), LocalDate.of(2026, 10, 25), LocalDate.of(2026, 11, 24));

  @BeforeAll
  public static void messages() {
    var source = new ReloadableResourceBundleMessageSource();
    source.setBasenames("classpath:bookkeepingUiMessage", "classpath:uiMessage");
    source.setDefaultEncoding("UTF-8");
    source.setFallbackToSystemLocale(false);
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source));
    LocaleContextHolder.setLocale(Locale.KOREAN);
  }

  @AfterAll
  static void reset() {
    MessageUtil.setMessageSourceAccessor(null);
    LocaleContextHolder.resetLocaleContext();
  }

  // ---- 표시 도우미

  @Test
  void calendarStartsSundayAndBlanksOutsideRange() {
    var weeks = BookkeepingView.calendar(RANGE, List.of());
    assertThat(weeks).hasSize(5).allSatisfy(w -> assertThat(w).hasSize(7));
    assertThat(weeks.get(0).get(0).date()).isEqualTo(LocalDate.of(2026, 10, 25)); // 일요일
    assertThat(weeks.get(4).get(2).date()).isEqualTo(LocalDate.of(2026, 11, 24));
    assertThat(weeks.get(4).get(3).date()).isNull();
    var calendarMonth =
        new MonthRange(
            YearMonth.of(2026, 11), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
    var nov = BookkeepingView.calendar(calendarMonth, List.of());
    assertThat(nov.get(0).get(0).date()).isEqualTo(LocalDate.of(2026, 11, 1)); // 2026-11-01 은 일요일
    assertThat(nov.stream().flatMap(List::stream).filter(c -> c.date() != null)).hasSize(30);
  }

  /** 두 달에 걸친 달력은 첫 칸과 1일 칸에 달을 붙인다. 1일 시작이면 숫자만. */
  @Test
  void calendarDayShowsMonthWhereTheMonthChanges() {
    assertThat(BookkeepingView.calendarDay(LocalDate.of(2026, 10, 25), RANGE)).isEqualTo("10.25");
    assertThat(BookkeepingView.calendarDay(LocalDate.of(2026, 10, 26), RANGE)).isEqualTo("26");
    assertThat(BookkeepingView.calendarDay(LocalDate.of(2026, 11, 1), RANGE)).isEqualTo("11.1");
    var calendarMonth =
        new MonthRange(
            YearMonth.of(2026, 11), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
    assertThat(BookkeepingView.calendarDay(LocalDate.of(2026, 11, 1), calendarMonth))
        .isEqualTo("1");
  }

  @Test
  void totalsPerCurrencyAndAmountDigits() {
    var totals =
        BookkeepingView.totals(
            List.of(
                new DailyTotal(
                    LocalDate.of(2026, 11, 1), "KRW", new BigDecimal("3000000"), BigDecimal.ZERO),
                new DailyTotal(
                    LocalDate.of(2026, 11, 2), "KRW", BigDecimal.ZERO, new BigDecimal("12000")),
                new DailyTotal(
                    LocalDate.of(2026, 11, 2), "USD", BigDecimal.ZERO, new BigDecimal("3.5"))));
    assertThat(totals)
        .extracting(t -> t.currency() + " " + t.net().toPlainString())
        .containsExactly("KRW 2988000", "USD -3.5");
    assertThat(BookkeepingView.amount(new BigDecimal("2988000"), "KRW")).isEqualTo("2,988,000");
    assertThat(BookkeepingView.amount(new BigDecimal("3.5"), "USD")).isEqualTo("3.50");
    assertThat(BookkeepingView.plainAmount(new BigDecimal("12000.0000"))).isEqualTo("12000");
  }

  @Test
  void hrefSkipsEmptyValues() {
    assertThat(BookkeepingView.href(BOOK, YearMonth.of(2026, 11), "day", null, "q", "", "new", "1"))
        .isEqualTo("/bookkeeping/" + BOOK + "?month=2026-11&new=1");
    assertThat(BookkeepingView.href(BOOK, null, "q", "커피 & 빵"))
        .isEqualTo("/bookkeeping/" + BOOK + "?q=%EC%BB%A4%ED%94%BC%20%26%20%EB%B9%B5");
  }

  @Test
  void optionsHideHiddenButKeepSelected() {
    var assets = List.of(balance(CASH), balance(USD), balance(OLD));
    assertThat(BookkeepingView.assetOptions(assets, List.of(), "KRW"))
        .extracting(o -> o.label())
        .containsExactly("현금", "달러 통장 (USD)");
    assertThat(BookkeepingView.assetOptions(assets, List.of(OLD.id()), "KRW")).hasSize(3);
    var categories = List.of(FOOD, SALARY, COFFEE);
    assertThat(BookkeepingView.categoryOptions(categories, CategoryKind.EXPENSE, List.of()))
        .extracting(o -> o.label() + (o.child() ? "(child)" : ""))
        .containsExactly("식비", "커피(child)");
    // 숨긴 대분류 아래 숨긴 소분류를 고른 상태: 둘 다 남는다
    var parent =
        new Category(UUID.randomUUID(), BOOK, null, CategoryKind.EXPENSE, "옛 분류", 0, true, false);
    var child =
        new Category(
            UUID.randomUUID(), BOOK, parent.id(), CategoryKind.EXPENSE, "옛 소분류", 0, true, false);
    assertThat(
            BookkeepingView.categoryOptions(
                List.of(parent, child), CategoryKind.EXPENSE, List.of(child.id())))
        .extracting(o -> o.label())
        .containsExactly("옛 분류", "옛 소분류");
  }

  /** 새 이체가 같은 자산끼리로 시작하면 그대로 저장할 때 거절된다. */
  @Test
  void newTransferStartsWithAnotherAsset() {
    var wallet =
        new Asset(
            UUID.randomUUID(),
            BOOK,
            AssetKind.CASH,
            "지갑",
            "KRW",
            BigDecimal.ZERO,
            null,
            null,
            3,
            false);
    var assets = List.of(balance(CASH), balance(USD), balance(OLD), balance(wallet));
    assertThat(BookkeepingView.otherAsset(assets, null)).isEqualTo(wallet.id());
    assertThat(BookkeepingView.otherAsset(assets, USD.id())).isEqualTo(CASH.id());
    assertThat(BookkeepingView.otherAsset(List.of(balance(CASH)), null)).isNull();
    assertThat(BookkeepingView.otherAsset(List.of(), null)).isNull();
  }

  // ---- 화면 렌더

  @Test
  void monthPageRendersSummaryQuickEntryDateGroupsAndModal() {
    var lunch =
        entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "12000",
            null,
            CASH.id(),
            null,
            COFFEE.id(),
            "점심 <b>");
    var fx =
        entry(
            EntryType.TRANSFER,
            LocalDate.of(2026, 11, 2),
            "140000",
            "100.25",
            CASH.id(),
            USD.id(),
            null,
            null);
    var daily =
        List.of(
            new DailyTotal(
                LocalDate.of(2026, 11, 3), "KRW", BigDecimal.ZERO, new BigDecimal("12000")));
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of("page", page(List.of(lunch, fx), daily, EntryForm.of(lunch))));

    assertThat(html).contains("<title>우리집 2026년 11월 · Bluesky 가계부</title>");
    assertThat(html).contains("10.25 ~ 11.24");
    // 월 이동: 연도 · 월 고르기, 이전 · 다음
    assertThat(html)
        .contains("name=\"y\"")
        .contains("name=\"m\"")
        .contains("month=2026-10")
        .contains("month=2026-12");
    // 요약: 수입 · 지출 · 합계
    assertThat(html).contains("합계").contains("12,000");
    // 빠른 입력 줄: 지출 기본, 저장 뒤 같은 화면(next=quick)
    assertThat(html)
        .contains("name=\"next\" value=\"quick\"")
        .contains("value=\"EXPENSE\" checked")
        .contains("list=\"bk-suggest\"");
    // 날짜별 묶음: 최근 날짜 먼저, 날짜 머리에 그날 지출
    assertThat(html.indexOf("11월 3일")).isLessThan(html.indexOf("11월 2일"));
    assertThat(html).contains("식비 &gt; 커피").contains("점심 &lt;b&gt;"); // 이스케이프
    assertThat(html).contains("현금 → 달러 통장").contains("→ 100.25 USD");
    assertThat(html).contains("-12,000");
    assertThat(html).contains("aria-labelledby=\"bk-entry-title\"").contains("내역 수정");
    assertThat(html).contains("name=\"entryId\" value=\"" + lunch.id() + "\"");
    assertThat(html).contains("name=\"expenseCategoryId\"");
    // 빠른 입력도 분류 · 받는 자산을 비우면 브라우저가 먼저 알린다
    assertThat(html)
        .contains("name=\"expenseCategoryId\" data-qe-type=\"EXPENSE\" required")
        .contains("name=\"incomeCategoryId\" data-qe-type=\"INCOME\" required")
        .contains("name=\"toAssetId\" data-qe-type=\"TRANSFER\" required");
    assertThat(html).contains("/entries/" + lunch.id() + "/delete");
    assertThat(html).doesNotContain("숨긴 통장");
    // 기본은 목록 - 달력은 보기를 바꿔야 그린다
    assertThat(html)
        .contains("tab tab-active\" aria-current=\"page\"")
        .doesNotContain("aria-label=\"달력\"");
    assertThat(html).doesNotContain("export.csv");
  }

  @Test
  void calendarViewRendersCalendarAndKeepsViewInLinks() {
    var html =
        render("bookkeeping/month.jte", Map.of("page", new Month().view("calendar").build()));
    assertThat(html).contains("aria-label=\"달력\"").contains("view=calendar");
  }

  @Test
  void searchCoversAllPeriodsWithoutMonthNavOrQuickEntry() {
    var old =
        entry(
            EntryType.EXPENSE,
            LocalDate.of(2019, 3, 4),
            "5000",
            null,
            CASH.id(),
            null,
            COFFEE.id(),
            "커피");
    var html =
        render("bookkeeping/month.jte", Map.of("page", new Month().q("커피").entries(old).build()));
    assertThat(html).contains("\"커피\" 검색 결과").contains("월별 내역으로");
    assertThat(html).contains("2019년 3월 4일"); // 여러 해에 걸치므로 연도까지
    assertThat(html).contains(">보이는 내역 합계</h2>").doesNotContain(">이달 합계</h2>");
    assertThat(html).doesNotContain("name=\"next\" value=\"quick\"").doesNotContain("name=\"y\"");
    // 수정 링크는 검색어를 지키고 달을 붙이지 않는다
    assertThat(html).contains("?q=%EC%BB%A4%ED%94%BC&amp;edit=" + old.id());
  }

  @Test
  void spanFromStatsShowsSeveralMonthsWithoutMonthNavCalendarOrQuickEntry() {
    var e =
        entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 3, 4),
            "5000",
            null,
            CASH.id(),
            null,
            COFFEE.id(),
            "커피");
    var span = new MonthRange(YearMonth.of(2026, 12), RANGE.from(), LocalDate.of(2026, 12, 31));
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of(
                "page",
                new Month()
                    .categoryIds(List.of(COFFEE.id()))
                    .view("calendar")
                    .entries(e)
                    .span(span)
                    .build()));
    assertThat(html)
        .contains("2026년 11월 ~ 2026년 12월 (2026.10.25 ~ 2026.12.31)")
        .contains("월별 내역으로");
    assertThat(html).contains("2026년 3월 4일");
    assertThat(html).contains(">보이는 내역 합계</h2>"); // 숨은 제목도 여러 달
    assertThat(html)
        .doesNotContain("name=\"next\" value=\"quick\"")
        .doesNotContain("name=\"y\"")
        .doesNotContain("bk-calendar");
    // 기간 안 검색(통계의 가게 → 내역): 한 달이면 달 이름 하나, 월별 내역으로 가면 검색어를 푼다
    var month = new MonthRange(YearMonth.of(2026, 11), RANGE.from(), RANGE.to());
    var inMonth =
        render("bookkeeping/month.jte", Map.of("page", new Month().q("커피").span(month).build()));
    assertThat(inMonth)
        .doesNotContain("2026년 11월 ~")
        .contains("name=\"until\" value=\"2026-11\"")
        .containsPattern("href=\"[^\"]*\\?month=2026-11\"[^>]*>월별 내역으로")
        .containsPattern("href=\"[^\"]*\\?q=[^\"&]*\"[^>]*>전체 기간에서 보기");
    // 칩 · 수정 링크 · 검색 폼이 끝 달(until)을 지킨다
    assertThat(html).contains("until=2026-12&amp;edit=" + e.id());
    assertThat(html).contains("name=\"until\" value=\"2026-12\"");
  }

  @Test
  void convertedTotalsSumPerMonthAndCurrencyBeforeConvertingLikeStats() {
    var food = FOOD.id();
    var entries =
        List.of(
            entry(
                EntryType.EXPENSE,
                LocalDate.of(2026, 11, 3),
                "0.01",
                null,
                USD.id(),
                null,
                food,
                "a"),
            entry(
                EntryType.EXPENSE,
                LocalDate.of(2026, 11, 4),
                "0.01",
                null,
                USD.id(),
                null,
                food,
                "b"),
            entry(
                EntryType.EXPENSE,
                LocalDate.of(2026, 11, 5),
                "1000",
                null,
                CASH.id(),
                null,
                food,
                "c"),
            // 11-26 은 시작일 25 라 가계부 12월 - 그 달 환율이 없어 통계처럼 뺀다
            entry(
                EntryType.EXPENSE,
                LocalDate.of(2026, 11, 26),
                "5",
                null,
                USD.id(),
                null,
                food,
                "d"),
            entry(
                EntryType.TRANSFER,
                LocalDate.of(2026, 11, 6),
                "9",
                "9",
                USD.id(),
                CASH.id(),
                null,
                "e"));
    var assets = BookkeepingView.assetsById(List.of(balance(CASH), balance(USD)));
    var rates = Map.of(YearMonth.of(2026, 11), Map.of("USD", new BigDecimal("1350")));
    var missing = new java.util.TreeSet<String>();
    var totals =
        BookkeepingViewController.convertedTotals(entries, assets, book(), true, rates, missing);
    // 0.01 + 0.01 = 0.02 를 한 번에 바꾸면 27(하나씩 바꾸면 14 + 14 = 28) + 1000
    assertThat(totals)
        .containsExactly(new CurrencyTotal("KRW", BigDecimal.ZERO, new BigDecimal("1027")));
    assertThat(missing).containsExactly("USD 2026-12");
  }

  @Test
  void currencyConditionKeepsOnlyKnownCurrencies() {
    var both = List.of(balance(CASH), balance(USD));
    assertThat(BookkeepingViewController.currency("FX", both, "KRW")).isEqualTo("FX");
    assertThat(BookkeepingViewController.currency("USD", both, "KRW")).isEqualTo("USD");
    assertThat(BookkeepingViewController.currency("EUR", both, "KRW")).isNull();
    assertThat(BookkeepingViewController.currency("FX", List.of(balance(CASH)), "KRW")).isNull();
    assertThat(BookkeepingViewController.currency(null, both, "KRW")).isNull();
  }

  @Test
  void currencyFromStatsShowsRemovableChipAndStaysInLinks() {
    var e =
        entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "5",
            null,
            USD.id(),
            null,
            FOOD.id(),
            "x");
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of("page", new Month().entries(e).currency("USD").build()));
    assertThat(html)
        .contains("?month=2026-11\" class=\"badge badge-outline gap-1\"")
        .contains(">USD ✕</a>");
    // 다른 조건 칩과 같은 줄(칩 줄은 하나), "조건 지우기" 는 통화까지 푼다
    assertThat(html)
        .containsOnlyOnce("<ul class=\"mt-2 flex")
        .contains(
            "<a href=\"/bookkeeping/"
                + BOOK
                + "?month=2026-11\" class=\"link link-hover text-xs\">");
    assertThat(html).contains("currency=USD&amp;edit=" + e.id());
    assertThat(html).contains("name=\"currency\" value=\"USD\"");
    // 기준통화(KRW)가 아닌 금액에는 통화 코드가 붙는다(날짜 합계 · 줄)
    assertThat(html).contains("-5.00 USD</span>");
    // 월 이동 · 목록/달력 전환도 통화를 지킨다
    assertThat(html).contains("?month=2026-10&amp;currency=USD\"");
    var fx =
        render(
            "bookkeeping/month.jte", Map.of("page", new Month().entries(e).currency("FX").build()));
    assertThat(fx).contains(">기준통화(KRW) 환산 ✕</a>").doesNotContain("환율이 없어 빠짐");
    var missing =
        render(
            "bookkeeping/month.jte",
            Map.of("page", new Month().entries(e).currency("FX").fxMissing("USD 2026-12").build()));
    assertThat(missing).contains("환율이 없어 빠짐: USD 2026-12");
  }

  @Test
  void entryModalSendsAssetFilterUnderOwnNameNotTheEntryAsset() {
    var e =
        entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "5",
            null,
            USD.id(),
            null,
            FOOD.id(),
            "x");
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of(
                "page",
                new Month().entries(e).assetIds(List.of(CASH.id())).form(EntryForm.of(e)).build()));
    // 내역의 자산 고르기(assetId)와 겹치면 서버가 필터 자산을 내역 자산으로 받는다
    var start = html.lastIndexOf("action=\"/bookkeeping/" + BOOK + "/entries\"");
    var modal = html.substring(start, html.indexOf("</form>", start));
    assertThat(modal)
        .contains("type=\"hidden\" name=\"filterAssetId\" value=\"" + CASH.id() + "\"")
        .doesNotContain("type=\"hidden\" name=\"assetId\"");
  }

  @Test
  void filtersShowCheckedBoxesAndRemovableChips() {
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of(
                "page",
                new Month()
                    .categoryIds(List.of(FOOD.id(), SALARY.id()))
                    .assetIds(List.of(CASH.id()))
                    .build()));
    assertThat(html)
        .contains("name=\"categoryId\" value=\"" + FOOD.id() + "\" checked")
        .contains("name=\"assetId\" value=\"" + CASH.id() + "\" checked")
        .contains("name=\"categoryId\" value=\"" + COFFEE.id() + "\" class");
    // 칩 하나를 빼면 나머지는 남는다. 필터만이면 한 달 단위 그대로(month=)
    assertThat(html)
        .contains(
            "href=\"/bookkeeping/"
                + BOOK
                + "?month=2026-11&amp;categoryId="
                + SALARY.id()
                + "&amp;assetId="
                + CASH.id()
                + "\"")
        .contains("식비 ✕")
        .contains("현금 ✕");
    assertThat(html).contains("조건에 맞는 내역이 없습니다.");
  }

  /** 새 달이 막 열려 비었으면 이전 달로 가는 단추를 준다. 필터나 고른 날 때문에 비었으면 주지 않는다. */
  @Test
  void emptyMonthOffersThePreviousMonth() {
    assertThat(render("bookkeeping/month.jte", Map.of("page", new Month().build())))
        .contains("이전 달 보기")
        .contains(
            "href=\"/bookkeeping/" + BOOK + "?month=2026-10\" class=\"btn btn-sm btn-outline\"");
    var sync = "href=\"/bookkeeping/" + BOOK + "/import/mmbak\"";
    assertThat(render("bookkeeping/month.jte", Map.of("page", new Month().build(), "synced", true)))
        .contains(sync);
    assertThat(render("bookkeeping/month.jte", Map.of("page", new Month().build())))
        .doesNotContain(sync);
    for (var page :
        List.of(
            new Month().categoryIds(List.of(FOOD.id())).build(),
            new Month().view("calendar").day(LocalDate.of(2026, 11, 3)).build())) {
      assertThat(render("bookkeeping/month.jte", Map.of("page", page))).doesNotContain("이전 달 보기");
    }
  }

  @Test
  void dueRecurringShowsAsPlannedRowOnItsDate() {
    var rent =
        new net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Recurring(
            UUID.randomUUID(),
            BOOK,
            EntryType.EXPENSE,
            new BigDecimal("500000"),
            null,
            CASH.id(),
            null,
            FOOD.id(),
            "월세",
            null,
            "MONTHLY",
            24,
            null,
            null,
            LocalDate.of(2026, 1, 24),
            null,
            UUID.randomUUID(),
            Instant.now());
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of(
                "page",
                new Month()
                    .due(
                        List.of(
                            new net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Due(
                                rent, LocalDate.of(2026, 11, 24))))
                    .build()));
    assertThat(html)
        .contains("11월 24일")
        .contains("예정")
        .contains("/recurrings/" + rent.id() + "/confirm\"")
        .contains("/recurrings/" + rent.id() + "/skip\" data-confirm=\"2026-11-24 회차를 건너뜁니다.")
        .contains("name=\"date\" value=\"2026-11-24\"")
        // 이번만 다른 금액으로 고쳐 넣을 수 있다(건너뛰기 쪽에는 없다)
        .containsOnlyOnce("name=\"amount\" value=\"500,000\"")
        .doesNotContain("예정 1");
    // 날이 된 회차가 둘 이상이면 한 번에 넣는다(하나뿐인 위 화면에는 없다)
    assertThat(html).doesNotContain("모두 넣기");
    assertThat(
            render(
                "bookkeeping/month.jte",
                Map.of(
                    "page",
                    new Month()
                        .due(
                            List.of(
                                new net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient
                                    .Due(rent, LocalDate.of(2026, 11, 3)),
                                new net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient
                                    .Due(rent, LocalDate.of(2026, 11, 24)),
                                new net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient
                                    .Due(rent, LocalDate.of(2999, 1, 1))))
                        .build())))
        .contains("오늘까지 온 예정 2건 모두 넣기")
        .contains("name=\"occurrence\" value=\"" + rent.id() + "/2026-11-24\"")
        .doesNotContain("/2999-01-01\"");
    // 달력에서는 그 날 칸에 몇 건이 예정인지 보인다
    assertThat(
            render(
                "bookkeeping/month.jte",
                Map.of(
                    "page",
                    new Month()
                        .view("calendar")
                        .due(
                            List.of(
                                new net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient
                                    .Due(rent, LocalDate.of(2026, 11, 24))))
                        .build())))
        .containsOnlyOnce("예정 1");
    // 하루를 고르면 다른 날의 예정 줄은 목록에 없다
    assertThat(
            render(
                "bookkeeping/month.jte",
                Map.of(
                    "page",
                    new Month()
                        .view("calendar")
                        .day(LocalDate.of(2026, 11, 3))
                        .due(
                            List.of(
                                new net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient
                                    .Due(rent, LocalDate.of(2026, 11, 24))))
                        .build())))
        .contains("예정 1")
        .doesNotContain("/recurrings/" + rent.id() + "/confirm");
    assertThat(render("bookkeeping/month.jte", Map.of("page", new Month().due(null).build())))
        .contains("반복 내역을 불러오지 못했습니다.");
  }

  @Test
  void newTransferModalShowsTargetAssetAndToAmount() {
    var form =
        new EntryForm(
            true, null, EntryType.TRANSFER, "2026-11-03", "", "", "", null, null, null, "", "");
    var html = render("bookkeeping/month.jte", Map.of("page", page(List.of(), List.of(), form)));
    assertThat(html).contains("name=\"toAssetId\"").contains("name=\"toAmount\"");
    assertThat(html).doesNotContain("name=\"entryId\"");
    assertThat(html).contains("value=\"continue\"").contains("내역이 없습니다.");
  }

  /** 저장이 안 되면 오류는 다시 열린 모달 안에 한 번만. 분류를 안 고른 새 내역은 빈 선택지로 시작한다. */
  @Test
  void failedEntryShowsTheErrorInsideTheModal() {
    var form =
        new EntryForm(
            true, null, EntryType.EXPENSE, "2026-11-03", "", "1", "", null, null, null, "", "");
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of("page", page(List.of(), List.of(), form), "error", "저장하지 못했습니다"));
    assertThat(html)
        .containsOnlyOnce("저장하지 못했습니다")
        .containsSubsequence("id=\"bk-entry-title\"", "저장하지 못했습니다", "name=\"entryDate\"")
        .containsPattern(
            "name=\"expenseCategoryId\" required class=\"[^\"]*\">\\s*<option value=\"\">");
  }

  @Test
  void indexAndInviteRender() {
    var model = new HashMap<String, Object>();
    model.put("books", List.of(new BookSummary(book(), BookRole.MEMBER)));
    model.put("currencies", BookkeepingView.CURRENCIES);
    var index = render("bookkeeping/index.jte", model);
    assertThat(index)
        .contains("우리집")
        .contains("멤버 · KRW")
        .contains("action=\"/bookkeeping\"")
        .contains("25일");

    var invite =
        render(
            "bookkeeping/invite.jte",
            Map.of("token", "tok", "preview", new InvitePreview(BOOK, "우리집", false, false)));
    assertThat(invite).contains("/bookkeeping/invite/tok/accept").contains("참여하기");
    var used =
        render(
            "bookkeeping/invite.jte",
            Map.of("token", "tok", "preview", new InvitePreview(BOOK, "우리집", false, true)));
    assertThat(used).contains("이미 사용한 초대 링크입니다.").doesNotContain("/accept");
  }

  // ---- 도우미

  static String render(String template, Map<String, Object> model) {
    var output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html).render(template, model, output);
    return output.toString();
  }

  static Book book() {
    return new Book(BOOK, "우리집", "KRW", 25, Instant.parse("2026-11-01T00:00:00Z"));
  }

  @Test
  void transferOptionsCarryCurrencyForTheToAmountField() {
    var form =
        new EntryForm(
            true,
            null,
            EntryType.TRANSFER,
            "2026-11-03",
            "",
            "",
            "",
            CASH.id(),
            USD.id(),
            null,
            "",
            "");
    var html = render("bookkeeping/month.jte", Map.of("page", new Month().form(form).build()));
    // main.css 가 두 선택지의 data-currency 가 같으면 받는 금액 칸을 숨긴다
    assertThat(html)
        .contains("data-bk-toamount")
        .contains("value=\"" + CASH.id() + "\" selected data-currency=\"KRW\">")
        .contains("value=\"" + USD.id() + "\" selected data-currency=\"USD\">");
  }

  @Test
  void searchResultChangesCategoriesAtOnce() {
    var date = LocalDate.of(2026, 11, 3);
    var a = entry(EntryType.EXPENSE, date, "5000", null, CASH.id(), null, COFFEE.id(), "커피");
    var b = entry(EntryType.EXPENSE, date, "4000", null, CASH.id(), null, COFFEE.id(), "커피");
    var one = entry(EntryType.INCOME, date, "1000", null, CASH.id(), null, SALARY.id(), "커피");
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of("page", new Month().q("커피").entries(a, b, one).build()));
    // 같은 종류가 둘 이상일 때만, 그 종류의 내역만 싣는다
    assertThat(html)
        .contains("지출 2건 분류 한 번에 바꾸기")
        .contains("name=\"entryIds\" value=\"" + a.id() + "," + b.id() + "\"")
        .doesNotContain("수입 1건 분류");
    // 달 화면에는 없다
    assertThat(render("bookkeeping/month.jte", Map.of("page", new Month().entries(a, b).build())))
        .doesNotContain("분류 한 번에 바꾸기");
  }

  /** 지출을 수입으로 바꿔 고치면 옛 분류가 목록에 없다 - 첫 분류를 말없이 고르지 않고 비워 둔다. */
  @Test
  void changingTheTypeAsksForTheCategoryAgain() {
    var form =
        new EntryForm(
            true,
            UUID.randomUUID(),
            EntryType.INCOME,
            "2026-11-03",
            "",
            "5000",
            "",
            CASH.id(),
            null,
            COFFEE.id(),
            "커피",
            "");
    var html = render("bookkeeping/month.jte", Map.of("page", new Month().form(form).build()));
    var modal = html.substring(html.indexOf("name=\"incomeCategoryId\" required"));
    assertThat(modal.substring(0, modal.indexOf("</select>")))
        .contains("<option value=\"\">")
        .doesNotContain("selected");
  }

  @Test
  void deletingAnEntryTakesTwoSteps() {
    var coffee =
        entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "5000",
            null,
            CASH.id(),
            null,
            COFFEE.id(),
            "커피");
    var html =
        render(
            "bookkeeping/month.jte",
            Map.of("page", new Month().entries(coffee).form(EntryForm.of(coffee)).build()));
    // 열리면 금액 칸에 포커스, Esc 는 닫기 단추 주소로
    assertThat(html)
        .contains("name=\"amount\" value=\"5,000\" required autofocus")
        .contains("id=\"bk-entry-close\"")
        .contains("e.key === \"Escape\"");
    // 펼쳐야 실제 삭제 단추가 보인다(되돌릴 수 없어서)
    assertThat(html)
        .contains("<details class=\"mt-2\">")
        // 잘못 고른 종류를 지우지 않고 바꾼다
        .contains("edit=" + coffee.id() + "&amp;type=INCOME\" data-bk-carry")
        .contains(">이 내역 삭제</summary>")
        .contains("지우면 되돌릴 수 없습니다.")
        .contains("/entries/" + coffee.id() + "/delete");
  }

  @Test
  void truncatedResultsSayOnlyTheLatestAreShown() {
    assertThat(render("bookkeeping/month.jte", Map.of("page", new Month().truncated(true).build())))
        .contains("최근 2,000건만 보입니다");
    assertThat(render("bookkeeping/month.jte", Map.of("page", new Month().build())))
        .doesNotContain("건만 보입니다");
    // 여러 달 보기는 해마다, 최근 해부터 나눠 부른다(양 끝은 자른다)
    var chunks =
        BookkeepingViewController.yearChunks(LocalDate.of(2024, 12, 25), LocalDate.of(2026, 3, 24));
    assertThat(chunks.stream().map(c -> c[0] + "~" + c[1]))
        .containsExactly("2026-01-01~2026-03-24", "2025-01-01~2025-12-31", "2024-12-25~2024-12-31");
  }

  @Test
  void emptyFilteredMonthOffersAllPeriods() {
    var empty = new Month().assetIds(List.of(CASH.id())).build();
    // 내역이 있는 첫 해(2025) 1월 ~ 이 달(2026-11)을 같은 필터로 여러 달로 본다
    assertThat(empty.allTimeHref())
        .isEqualTo(
            "/bookkeeping/" + BOOK + "?month=2025-01&assetId=" + CASH.id() + "&until=2026-11");
    assertThat(render("bookkeeping/month.jte", Map.of("page", empty)))
        .contains("전체 기간에서 보기")
        .contains("until=2026-11");
    // 필터가 없거나 검색 중이면 두지 않는다
    assertThat(new Month().build().allTimeHref()).isNull();
    assertThat(new Month().q("커피").assetIds(List.of(CASH.id())).build().allTimeHref()).isNull();
  }

  static AssetBalance balance(Asset a) {
    return new AssetBalance(a, BigDecimal.ZERO);
  }

  static MonthPage page(List<Entry> entries, List<DailyTotal> daily, EntryForm form) {
    return new Month().entries(entries).daily(daily).form(form).build();
  }

  /** 내역 화면 한 장(가짜). 바꿀 칸만 고르고 build(). */
  static final class Month {
    private List<Entry> entries = List.of();
    private List<DailyTotal> daily = List.of();
    private EntryForm form = EntryForm.closed();
    private String q = "";
    private List<UUID> categoryIds = List.of();
    private List<UUID> assetIds = List.of();
    private String view = "list";
    private List<net.luversof.web.gate.bookkeeping.httpexchange.FavoriteClient.Favorite> favorites =
        List.of();
    private List<net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Due> due =
        List.of();
    private MonthRange span;
    private String currency;
    private List<String> fxMissing = List.of();
    private boolean truncated;
    private LocalDate day;

    Month day(LocalDate v) {
      day = v;
      return this;
    }

    private net.luversof.web.gate.bookkeeping.support.AssetLedger ledger;

    Month ledger(net.luversof.web.gate.bookkeeping.support.AssetLedger v) {
      ledger = v;
      return this;
    }

    Month truncated(boolean v) {
      truncated = v;
      return this;
    }

    private List<AssetBalance> assets = List.of(balance(CASH), balance(USD), balance(OLD));

    Month currency(String v) {
      currency = v;
      return this;
    }

    Month span(MonthRange v) {
      span = v;
      return this;
    }

    Month fxMissing(String... v) {
      fxMissing = List.of(v);
      return this;
    }

    Month entries(List<Entry> v) {
      entries = v;
      return this;
    }

    Month entries(Entry... v) {
      entries = List.of(v);
      return this;
    }

    Month daily(List<DailyTotal> v) {
      daily = v;
      return this;
    }

    Month form(EntryForm v) {
      form = v;
      return this;
    }

    Month q(String v) {
      q = v;
      return this;
    }

    Month categoryIds(List<UUID> v) {
      categoryIds = v;
      return this;
    }

    Month assetIds(List<UUID> v) {
      assetIds = v;
      return this;
    }

    Month view(String v) {
      view = v;
      return this;
    }

    Month favorites(
        List<net.luversof.web.gate.bookkeeping.httpexchange.FavoriteClient.Favorite> v) {
      favorites = v;
      return this;
    }

    Month due(List<net.luversof.web.gate.bookkeeping.httpexchange.RecurringClient.Due> v) {
      due = v;
      return this;
    }

    int overdue;

    Month overdue(int v) {
      overdue = v;
      return this;
    }

    Month assets(List<AssetBalance> v) {
      assets = v;
      return this;
    }

    MonthPage build() {
      var categories = List.of(FOOD, COFFEE, SALARY);
      return new MonthPage(
          book(),
          RANGE,
          !q.isEmpty() && span == null,
          BookkeepingView.totals(daily),
          BookkeepingView.calendar(RANGE, daily),
          entries,
          day,
          q,
          categoryIds,
          assetIds,
          view,
          List.of(2025, 2026),
          assets,
          BookkeepingView.assetsById(assets),
          categories,
          BookkeepingView.categoriesById(categories),
          form,
          new QuickForm(EntryType.EXPENSE, "2026-11-01", null),
          favorites,
          due,
          span,
          currency,
          fxMissing,
          truncated,
          ledger,
          overdue);
    }
  }

  @Test
  void contentComesBeforeCategoryInBothEntryForms() {
    var html = render("bookkeeping/month.jte", Map.of("page", new Month().build()));
    assertThat(html.indexOf("name=\"content\""))
        .isPositive()
        .isLessThan(html.indexOf("name=\"expenseCategoryId\""));
    assertThat(html).contains("last\\-category");
    var lunch =
        entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "9000",
            null,
            CASH.id(),
            null,
            FOOD.id(),
            "점심");
    var modal =
        render(
            "bookkeeping/month.jte",
            Map.of("page", new Month().entries(lunch).form(EntryForm.of(lunch)).build()));
    modal = modal.substring(modal.indexOf("bk-entry-title"));
    assertThat(modal.indexOf("name=\"content\""))
        .isPositive()
        .isLessThan(modal.indexOf("name=\"expenseCategoryId\""));
  }

  @Test
  void lastCategoryIsTheLatestOfTheSameType() {
    var day = LocalDate.of(2026, 11, 3);
    var refund = entry(EntryType.INCOME, day, "1", null, CASH.id(), null, UUID.randomUUID(), "점심");
    var coffee = entry(EntryType.EXPENSE, day, "1", null, CASH.id(), null, COFFEE.id(), "점심");
    var food = entry(EntryType.EXPENSE, day, "1", null, CASH.id(), null, FOOD.id(), "점심");
    var latestFirst = List.of(refund, coffee, food);
    assertThat(BookkeepingViewController.lastCategory(latestFirst, EntryType.EXPENSE))
        .isEqualTo(COFFEE.id());
    assertThat(BookkeepingViewController.lastCategory(List.of(refund), EntryType.EXPENSE)).isNull();
  }

  @Test
  void editModalCopiesTheEntryAsNew() {
    var lunch =
        entry(
            EntryType.EXPENSE,
            LocalDate.of(2026, 11, 3),
            "9000",
            null,
            CASH.id(),
            null,
            FOOD.id(),
            "점심");
    var edit =
        render(
            "bookkeeping/month.jte",
            Map.of("page", new Month().entries(lunch).form(EntryForm.of(lunch)).build()));
    assertThat(edit).containsPattern("href=\"[^\"]*new=1[^\"]*edit=" + lunch.id() + "\"");

    var copy = EntryForm.copy(lunch, LocalDate.of(2026, 12, 24));
    assertThat(copy.entryId()).isNull();
    assertThat(copy.date()).isEqualTo("2026-12-24");
    assertThat(copy.amount()).isEqualTo("9000");
    assertThat(copy.content()).isEqualTo("점심");
    var html =
        render(
            "bookkeeping/month.jte", Map.of("page", new Month().entries(lunch).form(copy).build()));
    // 베낀 창은 새 내역이다 - 원래 내역을 고치거나 지우지 않는다
    assertThat(html)
        .doesNotContain("name=\"entryId\"")
        .doesNotContain("/entries/" + lunch.id() + "/delete")
        .contains("name=\"entryDate\" value=\"2026-12-24\"");
  }

  static Entry entry(
      EntryType type,
      LocalDate day,
      String amount,
      String toAmount,
      UUID asset,
      UUID toAsset,
      UUID category,
      String content) {
    return new Entry(
        UUID.randomUUID(),
        BOOK,
        type,
        day,
        null,
        new BigDecimal(amount),
        toAmount == null ? null : new BigDecimal(toAmount),
        asset,
        toAsset,
        category,
        content,
        null,
        null,
        UUID.randomUUID(),
        Instant.now());
  }

  /** 빠른 입력 줄과 추가 창이 지난달에서 서로 다른 날짜를 주지 않게 규칙은 하나다. */
  @Test
  void newEntryDateIsTheDayClosestToToday() {
    var today = LocalDate.now();
    assertThat(defaultDateOf(today.minusDays(40), today.minusDays(10)))
        .isEqualTo(today.minusDays(10));
    assertThat(defaultDateOf(today.minusDays(3), today.plusDays(3))).isEqualTo(today);
    assertThat(defaultDateOf(today.plusDays(10), today.plusDays(40))).isEqualTo(today.plusDays(10));
  }

  private static LocalDate defaultDateOf(LocalDate from, LocalDate to) {
    return BookkeepingViewController.defaultDate(
        new StatsClient.MonthRange(java.time.YearMonth.from(to), from, to));
  }
}
