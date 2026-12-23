package net.luversof.web.gate.stock.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PayoutChange;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn;
import net.luversof.web.gate.stock.service.EtfCheckSupport.EtfCheck;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Reason;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Verdict;

/** 내 ETF 점검의 가르기. 수치는 지어낸 값이다. */
class EtfCheckSupportTest {

  private static BigDecimal number(String value) {
    return value == null ? null : new BigDecimal(value);
  }

  private static Item item(String symbol, String kind, String yearReturn, String payoutChange) {
    return new Item(
        symbol,
        symbol,
        kind,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        payoutChange == null
            ? null
            : new PayoutChange(null, null, null, null, null, null, number(payoutChange)),
        null,
        List.of(),
        yearReturn == null
            ? List.of()
            : List.of(new PeriodReturn(12, number(yearReturn), number("30"), null)),
        List.of(),
        null);
  }

  private static List<EtfCheck> check(List<Item> held, List<Item> others) {
    return EtfCheckSupport.check(
        new Comparison(null, List.of(), List.of(), List.of(), held, others, List.of()));
  }

  @Test
  void 신호를_세어_나쁜_것부터_놓는다() {
    List<EtfCheck> checks =
        check(
            List.of(
                item("GOOD", "COVERED_CALL", "25", "0"),
                item("WATCH", "COVERED_CALL", "5", "-1"),
                item("TWO", "COVERED_CALL", "3", "-5"),
                item("LOSS", "REIT", "-1", "2"),
                item("NEW", "COVERED_CALL", null, "-9")),
            List.of(item("TOP", "COVERED_CALL", "28", null)));

    assertThat(checks)
        .extracting(check -> check.item().symbol())
        .containsExactly("LOSS", "TWO", "WATCH", "GOOD", "NEW");
    assertThat(checks)
        .extracting(EtfCheck::verdict)
        .containsExactly(
            Verdict.CHECK, Verdict.CHECK, Verdict.WATCH, Verdict.GOOD, Verdict.UNKNOWN);
    assertThat(checks.get(1).reasons()).containsExactly(Reason.BEHIND_PEERS, Reason.PAYOUT_CUT);
    assertThat(checks.get(4).reasons()).containsExactly(Reason.PAYOUT_CUT);
  }

  @Test
  void 순위는_같은_종류끼리_미보유까지_넣어_매긴다() {
    EtfCheck mine =
        check(
                List.of(item("MINE", "OTHER", "10", null)),
                List.of(
                    item("TOP", "OTHER", "20", null),
                    item("NEW", "OTHER", null, null),
                    item("CALL", "COVERED_CALL", "50", null)))
            .get(0);

    assertThat(mine.rank()).isEqualTo(2);
    assertThat(mine.peerCount()).as("12개월 값이 없는 종목과 다른 종류는 뺀다").isEqualTo(2);
    assertThat(mine.best().symbol()).isEqualTo("TOP");
    assertThat(mine.reasons()).as("둘뿐이면 아래쪽 절반이라 하지 않는다").isEmpty();
    assertThat(mine.verdict()).as("지수(30)에 진 것은 신호가 아니다").isEqualTo(Verdict.GOOD);
  }

  @Test
  void 미보유_종목도_종목코드로_판정을_찾는다() {
    var bySymbol =
        EtfCheckSupport.bySymbol(
            new Comparison(
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(item("MINE", "REIT", "10", null)),
                List.of(item("OTHER", "REIT", "-3", null)),
                List.of()));

    assertThat(bySymbol.get("MINE").verdict()).isEqualTo(Verdict.GOOD);
    assertThat(bySymbol.get("OTHER").verdict()).isEqualTo(Verdict.CHECK);
  }

  @Test
  void 일등이면_앞선_종목을_적지_않는다() {
    EtfCheck mine = check(List.of(item("MINE", "REIT", "10", null)), List.of()).get(0);

    assertThat(mine.rank()).isEqualTo(1);
    assertThat(mine.best()).isNull();
  }
}
