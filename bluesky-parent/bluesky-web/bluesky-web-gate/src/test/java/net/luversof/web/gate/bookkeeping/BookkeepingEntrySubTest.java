package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;
import net.luversof.web.gate.bookkeeping.support.BookkeepingView;

/** 내역 한 줄 보조글: 제목을 되풀이하지 않는다(2026-12-08 - 가져온 이체가 "A → B · A" 로 보였다). */
class BookkeepingEntrySubTest {

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  static final AssetBalance A =
      BookkeepingAssetScreenTest.balance(AssetKind.BANK, "통장 가", "KRW", "0", false, null);
  static final AssetBalance B =
      BookkeepingAssetScreenTest.balance(AssetKind.BANK, "통장 나", "KRW", "0", false, null);
  static final Map<UUID, AssetBalance> ASSETS = Map.of(id(A), A, id(B), B);

  static UUID id(AssetBalance a) {
    return a.asset().id();
  }

  @Test
  void transferDropsAssetNameAndContentEqualToTitle() {
    assertThat(sub(EntryType.TRANSFER, "통장 가 → 통장 나", null)).isEmpty();
    assertThat(sub(EntryType.TRANSFER, " 통장 가 → 통장 나 ", null)).isEmpty();
    assertThat(sub(EntryType.TRANSFER, null, null)).isEmpty();
    assertThat(sub(EntryType.TRANSFER, "적금 넣기", null)).isEqualTo("적금 넣기");
  }

  @Test
  void incomeAndExpenseKeepContentAssetAndInstallment() {
    assertThat(sub(EntryType.EXPENSE, "점심", null)).isEqualTo("점심 · 통장 가");
    assertThat(sub(EntryType.EXPENSE, null, null)).isEqualTo("통장 가");
    assertThat(sub(EntryType.EXPENSE, "가전", 3)).isEqualTo("가전 · 통장 가 · 3개월 할부");
  }

  @Test
  void memoHitShowsTextAroundMatchOnly() {
    assertThat(BookkeepingView.memoHit("승인\n동네Mart  본점", "mart 본")).isEqualTo("승인 동네Mart 본점");
    assertThat(BookkeepingView.memoHit("가".repeat(40) + "마트", "마트"))
        .isEqualTo("…" + "가".repeat(15) + "마트");
    assertThat(BookkeepingView.memoHit("승인", "마트")).isEmpty();
    assertThat(BookkeepingView.memoHit(null, "마트")).isEmpty();
    assertThat(BookkeepingView.memoHit("승인", null)).isEmpty();
  }

  static String sub(EntryType type, String content, Integer months) {
    var e =
        new Entry(
            UUID.randomUUID(),
            BookkeepingScreenTest.BOOK,
            type,
            LocalDate.of(2026, 1, 2),
            null,
            new BigDecimal("1000"),
            null,
            id(A),
            type == EntryType.TRANSFER ? id(B) : null,
            null,
            content,
            null,
            months,
            null,
            null);
    return BookkeepingView.entrySub(e, ASSETS, Map.of());
  }
}
