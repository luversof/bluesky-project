package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.controller.BookkeepingAssetViewController;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.support.AssetGroups;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;
import net.luversof.web.gate.bookkeeping.support.NetWorthView;

/** 자산 화면: 종류별 묶음 · 통화별 합계 · 숨긴 자산 · 렌더. */
class BookkeepingAssetScreenTest {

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
  void groupsByKindInEnumOrderAndSumsPerCurrency() {
    var page =
        AssetGroups.of(
            List.of(
                balance(AssetKind.CREDIT_CARD, "카드", "KRW", "-120000", false, 14),
                balance(AssetKind.CASH, "현금", "KRW", "50000", false, null),
                balance(AssetKind.BANK, "통장", "KRW", "1000000", false, null),
                balance(AssetKind.BANK, "달러", "USD", "100.25", false, null),
                balance(AssetKind.BANK, "옛 통장", "KRW", "7", true, null)));
    assertThat(page.groups())
        .extracting(g -> g.kind())
        .containsExactly(AssetKind.CASH, AssetKind.BANK, AssetKind.CREDIT_CARD);
    assertThat(page.groups().get(1).subtotals())
        .extracting(s -> s.currency() + " " + s.amount().toPlainString())
        .containsExactly("KRW 1000000", "USD 100.25");
    assertThat(page.totals())
        .extracting(s -> s.currency() + " " + s.amount().toPlainString())
        .containsExactly("KRW 1050000", "USD 100.25"); // 숨긴 자산(7) · 카드(결제 전 사용분) 제외
    assertThat(page.hidden()).extracting(a -> a.asset().name()).containsExactly("옛 통장");
  }

  @Test
  void assetsPageRenders() {
    var page =
        AssetGroups.of(
            List.of(
                balance(AssetKind.CASH, "현금", "KRW", "50000", false, null),
                balance(AssetKind.CREDIT_CARD, "카드", "KRW", "-120000", false, 14),
                balance(AssetKind.BANK, "옛 통장", "KRW", "7", true, null)));
    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/assets.jte", Map.of("book", BookkeepingScreenTest.book(), "page", page));
    assertThat(html).contains("<title>우리집 자산 · Bluesky 가계부</title>");
    // 순자산 요약이 없으면 총액을 보인다
    assertThat(html).contains("bk-assets-total-title");
    // 툴팁 끝 맞춤은 본문 칸을 경계로 - 옆 메뉴 위로 넘어가지 않게
    assertThat(html).contains("data-tooltip-bounds");
    // 시간에 따른 변화(추이선 · 그래프)는 통계의 자산 현황이 맡는다
    assertThat(html).doesNotContain("<polyline").doesNotContain("data-bk-chart");
    // 총액은 카드를 빼고(50,000), 카드 묶음에는 잔액이 그대로 보인다
    assertThat(html).doesNotContain("-70,000").contains("-120,000").contains("14일 결제");
    assertThat(html).contains(">신용카드<").contains(">현금<");
    assertThat(html).contains("숨긴 자산 1개").contains("옛 통장");
    assertThat(html).contains("/bookkeeping/" + BOOK + "?assetId=");
    assertThat(html).contains("aria-current=\"page\"");

    var empty =
        BookkeepingScreenTest.render(
            "bookkeeping/assets.jte",
            Map.of("book", BookkeepingScreenTest.book(), "page", AssetGroups.of(List.of())));
    assertThat(empty).contains("자산이 없습니다.").doesNotContain("숨긴 자산");
  }

  @Test
  void netWorthSummaryAndAssetEditorRender() {
    var card = balance(AssetKind.CREDIT_CARD, "카드", "KRW", "-120000", false, 14);
    var cash = balance(AssetKind.CASH, "현금", "KRW", "50000", false, null);
    var assets = List.of(cash, card);
    var result =
        new NetWorthView.Result(
            List.of(),
            List.of(),
            new BigDecimal("50000"),
            new BigDecimal("-120000"),
            new BigDecimal("-70000"),
            BigDecimal.ZERO,
            List.of("USD 2026-11"));
    var model = new java.util.HashMap<String, Object>();
    model.put("book", BookkeepingScreenTest.book());
    model.put("page", AssetGroups.of(assets));
    model.put("assets", assets);
    model.put("editAsset", card.asset().id());
    model.put("currencies", BookkeepingView.CURRENCIES);
    model.put("worth", new BookkeepingAssetViewController.Worth(result, "KRW"));
    var html = BookkeepingScreenTest.render("bookkeeping/assets.jte", model);
    assertThat(html).contains("순자산 (KRW)").contains(">부채<").contains("-70,000");
    assertThat(html).contains("환율이 없어 빠짐: USD 2026-11");
    // 총액(50,000 KRW)이 요약의 "자산"과 같으면 같은 숫자를 또 보이지 않는다
    assertThat(html).doesNotContain("bk-assets-total-title");
    // 입력칸 옆 ⓘ 는 Tab 순서에서 빠지고, 설명은 입력칸의 aria-describedby 로 읽힌다
    assertThat(html)
        .containsPattern("id=\"(af[0-9a-f-]+-openingBalance)\" aria-describedby=\"\\1-tip\"")
        .containsPattern("id=\"af[0-9a-f-]+-openingBalance-tip\" role=\"note\" tabindex=\"-1\"");
    assertThat(html).doesNotContain("data-bk-chart");
    assertThat(html).doesNotContain("/networth");
    // 잔액 옆 통화는 기준통화가 아닐 때만(모두 KRW 면 단위를 줄마다 되풀이하지 않는다)
    assertThat(html).doesNotContain("text-base-content/60\">KRW</span>");
    // 종류마다 하나뿐이라 위로 · 아래로 단추가 모두 꺼진다(이동은 같은 종류 안에서)
    assertThat(html)
        .contains("disabled aria-label=\"현금 위로\"")
        .contains("disabled aria-label=\"현금 아래로\"");
    // 자산 관리: 고칠 자산은 폼으로 열리고, 추가 폼은 자산 화면 주소로 보낸다
    assertThat(html)
        .contains("id=\"bk-asset-manage\" class=\"mt-6\" open")
        .contains("action=\"/bookkeeping/" + BOOK + "/assets/" + card.asset().id() + "\"")
        .contains("value=\"카드\"")
        .contains("action=\"/bookkeeping/" + BOOK + "/assets\"")
        .contains("/assets/" + cash.asset().id() + "/move");
  }

  /** 결제일 · 연결 계좌 칸은 그 종류를 고를 때만 보인다 - 폼의 표지와 main.css 의 규칙이 짝이다. */
  @Test
  void assetFormFieldsFollowTheKind() throws java.io.IOException {
    var dir = java.nio.file.Path.of("src/main");
    var form =
        java.nio.file.Files.readString(dir.resolve("jte/bookkeeping/fragments/assetForm.jte"));
    var css = java.nio.file.Files.readString(dir.resolve("resources/static/main.css"));
    for (var mark : List.of("data-bk-payment-day", "data-bk-linked-asset")) {
      assertThat(form).contains("w-full\" " + mark + ">");
      assertThat(css).contains("[" + mark + "]");
    }
    assertThat(form).contains("<select name=\"kind\"");
  }

  /** 같은 종류의 자산 조건이 넷 이상이면 칩 하나로 묶고, ✕ 는 그 종류만 푼다. */
  @Test
  void manyAssetsOfOneKindShareOneFilterChip() {
    var cash = balance(AssetKind.CASH, "현금", "KRW", "0", false, null);
    var assets = new java.util.ArrayList<AssetBalance>(List.of(cash));
    for (int i = 1; i <= 4; i++) {
      assets.add(balance(AssetKind.BANK, "통장" + i, "KRW", "0", false, null));
    }
    var ids = assets.stream().map(a -> a.asset().id()).toList();
    assertThat(filter(assets, ids).assetChips())
        .extracting(c -> c.label())
        .containsExactly("현금", "은행 (4)");
    assertThat(filter(assets, ids).assetChips().get(1).href())
        .isEqualTo("/x?assetId=" + cash.asset().id());
    assertThat(filter(assets, ids.subList(0, 4)).assetChips())
        .extracting(c -> c.label())
        .containsExactly("현금", "통장1", "통장2", "통장3");
  }

  private static net.luversof.web.gate.bookkeeping.support.SearchFilter filter(
      List<AssetBalance> assets, List<UUID> ids) {
    return new net.luversof.web.gate.bookkeeping.support.SearchFilter(
        BOOK,
        "/x",
        new String[0],
        null,
        List.of(),
        ids,
        true,
        true,
        assets,
        BookkeepingView.assetsById(assets),
        List.of(),
        Map.of());
  }

  /** 연결 계좌를 숨겨도 고치기 폼에 남는다 - 빠지면 이름만 고쳐 저장해도 연결이 풀린다. */
  @Test
  void editingDebitCardKeepsItsHiddenLinkedAccount() {
    var bank = balance(AssetKind.BANK, "숨긴 통장", "KRW", "0", true, null);
    var other = balance(AssetKind.BANK, "남의 숨긴 통장", "KRW", "0", true, null);
    var check =
        new AssetBalance(
            new Asset(
                UUID.randomUUID(),
                BOOK,
                AssetKind.DEBIT_CARD,
                "시험 체크",
                "KRW",
                BigDecimal.ZERO,
                null,
                bank.asset().id(),
                0,
                false),
            BigDecimal.ZERO);
    var assets = List.of(bank, other, check);
    var model = new java.util.HashMap<String, Object>();
    model.put("book", BookkeepingScreenTest.book());
    model.put("page", AssetGroups.of(assets));
    model.put("assets", assets);
    model.put("currencies", BookkeepingView.CURRENCIES);
    model.put("manage", true);
    assertThat(BookkeepingScreenTest.render("bookkeeping/assets.jte", model))
        .contains("id=\"bk-asset-manage\" class=\"mt-6\" open")
        .doesNotContain("<option value=\"" + bank.asset().id());
    model.put("editAsset", check.asset().id());
    assertThat(BookkeepingScreenTest.render("bookkeeping/assets.jte", model))
        .contains("<option value=\"" + bank.asset().id() + "\" selected>")
        .doesNotContain("<option value=\"" + other.asset().id());
  }

  @Test
  void debitCardShowsMonthUsageAndLinkedAccountInsteadOfItsBalance() {
    var bank = balance(AssetKind.BANK, "시험 통장", "KRW", "800000", false, null);
    var check =
        new AssetBalance(
            new Asset(
                UUID.randomUUID(),
                BOOK,
                AssetKind.DEBIT_CARD,
                "시험 체크",
                "KRW",
                BigDecimal.ZERO,
                null,
                bank.asset().id(),
                0,
                false),
            new BigDecimal("-345678"));
    var page = AssetGroups.of(List.of(bank, check));
    assertThat(page.totals())
        .extracting(s -> s.amount().toPlainString())
        .as("체크카드 사용 누적은 총액에 넣지 않는다")
        .containsExactly("800000");
    // 월말 잔액 -300,000 → -345,678: 이번 달 45,678 사용
    assertThat(
            AssetGroups.monthUsage(List.of(new BigDecimal("-300000"), new BigDecimal("-345678"))))
        .isEqualByComparingTo("45678");
    assertThat(AssetGroups.monthUsage(List.of(BigDecimal.ONE))).isNull();

    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/assets.jte",
            Map.of(
                "book",
                BookkeepingScreenTest.book(),
                "page",
                page,
                "monthEnds",
                Map.of(
                    check.asset().id(),
                    List.of(new BigDecimal("-300000"), new BigDecimal("-345678")))));
    assertThat(html)
        .contains(">체크카드<")
        .contains("이번 달 사용 45,678")
        .contains("시험 통장에서 나감")
        .doesNotContain("-345,678");
  }

  static AssetBalance balance(
      AssetKind kind,
      String name,
      String currency,
      String balance,
      boolean hidden,
      Integer paymentDay) {
    return new AssetBalance(
        new Asset(
            UUID.randomUUID(),
            BOOK,
            kind,
            name,
            currency,
            BigDecimal.ZERO,
            paymentDay,
            null,
            0,
            hidden),
        new BigDecimal(balance));
  }
}
