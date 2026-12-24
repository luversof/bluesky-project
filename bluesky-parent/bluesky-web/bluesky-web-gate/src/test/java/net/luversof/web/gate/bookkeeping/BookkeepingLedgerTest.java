package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.support.AssetLedger;

/** 자산 하나만 볼 때: 이체에 부호가 붙고, 잔액이 끝 잔액에서 거꾸로 풀린다. */
class BookkeepingLedgerTest {

  @BeforeAll
  static void messages() {
    BookkeepingScreenTest.messages();
  }

  @AfterAll
  static void reset() {
    BookkeepingScreenTest.reset();
  }

  @Test
  void balancesUnwindFromClosing() {
    var bank = BookkeepingScreenTest.CASH.id();
    var card = UUID.randomUUID(); // 연결된 체크카드
    var other = UUID.randomUUID();
    var day = LocalDate.of(2026, 11, 3);
    var food = BookkeepingScreenTest.FOOD.id();
    var in =
        BookkeepingScreenTest.entry(EntryType.TRANSFER, day, "3", "4000", other, bank, null, null);
    var spent =
        BookkeepingScreenTest.entry(EntryType.EXPENSE, day, "500", null, card, null, food, null);
    var out =
        BookkeepingScreenTest.entry(
            EntryType.TRANSFER, day, "1500", "1500", bank, other, null, null);
    var salary =
        BookkeepingScreenTest.entry(EntryType.INCOME, day, "2000", null, bank, null, food, null);

    var ledger =
        AssetLedger.of(
            "KRW", List.of(in, spent, out, salary), List.of(bank, card), new BigDecimal("5000"));

    assertThat(ledger.after().get(in.id())).isEqualByComparingTo("5000");
    assertThat(ledger.after().get(spent.id())).isEqualByComparingTo("1000");
    assertThat(ledger.after().get(out.id())).isEqualByComparingTo("1500");
    assertThat(ledger.after().get(salary.id())).isEqualByComparingTo("3000");
    assertThat(ledger.opening()).isEqualByComparingTo("1000");
    assertThat(ledger.transfers()).isEqualByComparingTo("2500");
    assertThat(ledger.flowText(in.id(), "KRW")).isEqualTo("+4,000");

    var html =
        BookkeepingScreenTest.render(
            "bookkeeping/month.jte",
            Map.of(
                "page",
                new BookkeepingScreenTest.Month()
                    .entries(out)
                    .assetIds(List.of(bank))
                    .ledger(ledger)
                    .build()));
    assertThat(html).contains("-1,500").contains("잔액 1,500").contains("기간 끝 잔액");
  }

  @Test
  void transferBetweenChosenAssetsIsZero() {
    var a = UUID.randomUUID();
    var b = UUID.randomUUID();
    var move =
        BookkeepingScreenTest.entry(
            EntryType.TRANSFER, LocalDate.of(2026, 11, 3), "700", "700", a, b, null, null);
    var ledger = AssetLedger.of("KRW", List.of(move), List.of(a, b), new BigDecimal("900"));
    assertThat(ledger.opening()).isEqualByComparingTo("900");
    assertThat(ledger.flowText(move.id(), "KRW")).isEqualTo("0");
  }
}
