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
import net.luversof.web.gate.bookkeeping.constant.CategoryKind;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.BalanceScreen;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.KindView;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsPage;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.AssetMonthBalance;
import net.luversof.web.gate.bookkeeping.support.NetWorthView;
import net.luversof.web.gate.bookkeeping.support.Period;
import net.luversof.web.gate.bookkeeping.support.StatsView;

/** 통계의 검색 · 필터(월별 · 연별)와 자산 현황 탭. 금액은 지어낸 값. */
class BookkeepingStatsFilterTest {

  static final UUID BOOK = BookkeepingScreenTest.BOOK;

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  @Test
  void categoryFilterKeepsPickedCategoryAndItsChildren() {
    var rows = BookkeepingStatsScreenTest.MONTHLY;
    var cats = BookkeepingStatsScreenTest.CATS;
    var food = BookkeepingStatsScreenTest.FOOD.id();
    assertThat(BookkeepingStatsViewController.byCategory(rows, List.of(food), cats))
        .as("식비를 고르면 소분류 커피까지")
        .extracting(r -> r.categoryId())
        .containsExactly(BookkeepingStatsScreenTest.COFFEE.id());
    assertThat(BookkeepingStatsViewController.byCategory(rows, List.of(), cats)).isSameAs(rows);
  }

  @Test
  void chipsDropOneConditionAndClearDropsAll() {
    var asset = UUID.randomUUID();
    var taxi = BookkeepingStatsScreenTest.TAXI.id();
    var f =
        BookkeepingStatsScreenTest.filter(
            new String[] {"year", "2026", "currency", null}, "커피", List.of(taxi), List.of(asset));
    var base = "/bookkeeping/" + BOOK + "/stats?year=2026";
    assertThat(f.without("q", null)).isEqualTo(base + "&categoryId=" + taxi + "&assetId=" + asset);
    assertThat(f.without("categoryId", taxi))
        .isEqualTo(base + "&q=%EC%BB%A4%ED%94%BC&assetId=" + asset);
    assertThat(f.cleared()).isEqualTo(base);
  }

  @Test
  void flowStatsCarryConditionsIntoLinksAndTabs() {
    var period =
        new Period(Period.CUSTOM, YearMonth.of(2026, 1), YearMonth.of(2026, 12), Period.Unit.MONTH);
    var monthly = BookkeepingStatsScreenTest.MONTHLY;
    var cats = BookkeepingStatsScreenTest.CATS;
    var taxi = BookkeepingStatsScreenTest.TAXI.id();
    var asset = UUID.randomUUID();
    var stats =
        new StatsPage(
            BookkeepingScreenTest.book(),
            period,
            "KRW",
            List.of("KRW"),
            List.of(
                new KindView(
                    CategoryKind.EXPENSE,
                    StatsView.slices(
                        StatsView.sumCategories(monthly, period),
                        cats,
                        "KRW",
                        CategoryKind.EXPENSE,
                        null),
                    Map.of(),
                    null),
                new KindView(CategoryKind.INCOME, List.of(), Map.of(), null)),
            null);
    var row = BookkeepingStatsScreenTest.flow("2026-11", "100", "55000");
    java.util.function.Function<StatsView.FlowRow, String> render =
        r ->
            BookkeepingStatsScreenTest.render(
                new StatsScreen(
                    stats,
                    false,
                    YearMonth.of(2026, 1),
                    List.of(2026),
                    List.of(r),
                    r,
                    null,
                    BookkeepingStatsScreenTest.filter(
                        new String[] {"year", "2026"}, "커피", List.of(taxi), List.of(asset)),
                    null,
                    null,
                    BookkeepingStatsScreenTest.columns(stats, false),
                    null));
    // 맞는 내역이 없으면 0 뿐인 표 대신 같은 조건으로 전체 해를 찾게 한다
    assertThat(render.apply(BookkeepingStatsScreenTest.flow("2026-11", "0", "0")))
        .containsPattern("mode=year&amp;q=%EC%BB%A4[^>]*>전체 해에서 찾기</a>")
        .doesNotContain("bk-st-table", "bk-st-columns");
    var html = render.apply(row);
    assertThat(html).contains("role=\"search\"").contains("\"커피\" ✕");
    // 달 줄 → 같은 조건의 내역
    assertThat(html)
        .contains(
            "?month=2026-11&amp;q=%EC%BB%A4%ED%94%BC&amp;categoryId="
                + taxi
                + "&amp;assetId="
                + asset);
    // 탭을 옮겨도 조건이 남는다
    assertThat(html)
        .contains("mode=year&amp;q=%EC%BB%A4%ED%94%BC")
        .contains("mode=balance&amp;year=2026&amp;q=");
    assertThat(html).doesNotContain(">예산</th>");
    // 일부 내역만 골랐으면 저축률을 계산하지 않고 까닭을 밝힌다
    assertThat(html).contains("검색어나 분류로 좁힌 동안에는 저축률을 계산하지 않습니다.").doesNotContain("-54900.0%");
  }

  @Test
  void balanceTabShowsMonthEndTotalsChangesAndKinds() {
    var cash = BookkeepingAssetScreenTest.balance(AssetKind.CASH, "현금", "KRW", "0", false, null);
    var card = BookkeepingAssetScreenTest.balance(AssetKind.LOAN, "대출", "KRW", "0", false, null);
    var c = cash.asset().id();
    var k = card.asset().id();
    var balances =
        List.of(
            new AssetMonthBalance(YearMonth.of(2025, 12), c, new BigDecimal("100")),
            new AssetMonthBalance(YearMonth.of(2026, 1), c, new BigDecimal("200")),
            new AssetMonthBalance(YearMonth.of(2026, 2), c, new BigDecimal("300")),
            new AssetMonthBalance(YearMonth.of(2026, 2), k, new BigDecimal("-50")),
            new AssetMonthBalance(YearMonth.of(2026, 3), c, new BigDecimal("250")),
            new AssetMonthBalance(YearMonth.of(2026, 3), k, new BigDecimal("-80")));
    var period =
        new Period(Period.CUSTOM, YearMonth.of(2026, 1), YearMonth.of(2026, 3), Period.Unit.MONTH);
    var result =
        NetWorthView.of(balances, List.of(cash.asset(), card.asset()), "KRW", Map.of(), period);
    assertThat(result.points())
        .extracting(p -> p.assets().toPlainString() + " " + p.net().toPlainString())
        .containsExactly("200 200", "300 250", "250 170");
    assertThat(result.kindsWithBalance()).containsExactly(AssetKind.CASH, AssetKind.LOAN);
    // 기록은 있어도 내내 0 인 종류는 종류별 표에서 빠진다
    var etc = BookkeepingAssetScreenTest.balance(AssetKind.ETC, "기타", "KRW", "0", false, null);
    var withZero = new java.util.ArrayList<>(balances);
    withZero.add(new AssetMonthBalance(YearMonth.of(2026, 1), etc.asset().id(), BigDecimal.ZERO));
    withZero.add(new AssetMonthBalance(YearMonth.of(2026, 3), etc.asset().id(), BigDecimal.ZERO));
    assertThat(
            NetWorthView.of(
                    withZero,
                    List.of(cash.asset(), card.asset(), etc.asset()),
                    "KRW",
                    Map.of(),
                    period)
                .kindsWithBalance())
        .containsExactly(AssetKind.CASH, AssetKind.LOAN);
    var food = BookkeepingStatsScreenTest.FOOD.id();
    List<AssetBalance> assets = List.of(cash, card);
    var page =
        new BalanceScreen(
            BookkeepingScreenTest.book(),
            BookkeepingStatsScreenTest.filter(
                new String[] {"mode", "balance", "year", "2026"},
                null,
                List.of(food),
                List.of(),
                false,
                assets),
            false,
            2026,
            List.of(2026),
            result,
            List.of(AssetKind.CASH, AssetKind.LOAN),
            Map.of(AssetKind.CASH, List.of(c), AssetKind.LOAN, List.of(k)),
            new NetWorthView.Flow(
                new BigDecimal("100"), new BigDecimal("300"), new BigDecimal("180"), result.net()));
    assertThat(page.change(0)).isEqualByComparingTo("100"); // 첫 칸은 지난해 12월 끝과
    assertThat(page.change(2)).isEqualByComparingTo("-80");

    var html = BookkeepingScreenTest.render("bookkeeping/statsBalance.jte", Map.of("page", page));
    assertThat(html).contains("총 자산 (KRW)").contains(">종류별 잔액<").contains("+100");
    assertThat(
            BookkeepingScreenTest.render(
                "bookkeeping/statsBalance.jte",
                Map.of("page", page, "enteredUntil", java.time.LocalDate.of(2026, 3, 2))))
        .contains("자산 현황 · 2026년 · 3월 2일 (월)까지 입력");
    // 대비 열은 단위 이름(전월 대비), 맨 아래 기간 합계 = 기간 순자산 변화(170 - 100)
    assertThat(html).contains(">전월 대비</th>").doesNotContain("앞 칸").contains(">기간 합계</th>");
    assertThat(html).contains("+70");
    // 순자산 변화: 폭포 차트 + 금액 표, 그 밖의 변화 = 170 - 100 - 300 + 180
    assertThat(page.flow().other()).isEqualByComparingTo("-50");
    assertThat(html)
        .contains("id=\"bk-bal-flow\"")
        .contains("&#34;floating&#34;:true")
        .contains(">그 밖의 변화</th>");
    assertThat(html).contains("?month=2026-03\""); // 달 칸 → 그 달의 내역
    assertThat(html).contains("?month=2026-03&amp;assetId=" + k); // 종류 칸 → 그 종류의 자산만
    assertThat(html).contains("mode=balance&amp;unit=year"); // 월말 | 연말
    // 자산 필터만: 검색칸 · 분류 필터는 숨기되 분류 조건은 주소에 남는다
    assertThat(html).doesNotContain("role=\"search\"");
    assertThat(html).contains("type=\"hidden\" name=\"categoryId\" value=\"" + food + "\"");
    assertThat(html).contains("stats?year=2026&amp;categoryId=" + food); // 월별 탭

    var yearly =
        new BalanceScreen(
            page.book(),
            page.filter(),
            true,
            2026,
            List.of(2026),
            result,
            page.kinds(),
            page.kindAssets(),
            null);
    assertThat(yearly.changeLabel()).isEqualTo("전년 대비");
    assertThat(yearly.cellHref(result.points().get(0)))
        .isEqualTo("/bookkeeping/" + BOOK + "/stats?mode=balance&year=2026&categoryId=" + food);
  }
}
