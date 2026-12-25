package net.luversof.web.gate.stock.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Money;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PayoutChange;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn;
import net.luversof.web.gate.stock.service.EtfCheckSupport.EtfCheck;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Reason;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Standing;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Verdict;

/** 내 ETF 점검의 가르기. 수치는 지어낸 값이다. */
class EtfCheckSupportTest {

  private static BigDecimal number(String value) {
    return value == null ? null : new BigDecimal(value);
  }

  private static Item item(String symbol, String kind, String yearReturn, String payoutChange) {
    return item(symbol, kind, yearReturn, payoutChange, null);
  }

  private static Item item(
      String symbol, String kind, String yearReturn, String payoutChange, Money money) {
    return item(
        symbol,
        kind,
        payoutChange,
        money,
        yearReturn == null
            ? List.of()
            : List.of(new PeriodReturn(12, number(yearReturn), number("30"), null, null, null)));
  }

  private static Item item(
      String symbol, String kind, String payoutChange, Money money, List<PeriodReturn> periods) {
    return new Item(
        null,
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
        periods,
        List.of(),
        money);
  }

  private static Money money() {
    return new Money(List.of(), null, null, null, BigDecimal.TEN, null, null, null);
  }

  private static Comparison comparison(List<Item> held, List<Item> others) {
    return new Comparison(
        null, List.of(), List.of(), List.of(), held, others, List.of(), List.of());
  }

  private static List<EtfCheck> check(List<Item> held, List<Item> others) {
    return EtfCheckSupport.check(comparison(held, others), List.of());
  }

  @Test
  void 산_뒤로_더_번_금액은_지수로_샀을_때와_견줄_수_있을_때만_준다() {
    Money comparable =
        new Money(List.of(), null, null, null, BigDecimal.TEN, new BigDecimal("4"), null, null);

    assertThat(
            check(
                List.of(
                    item("A", "REIT", "1", null, comparable),
                    item("B", "REIT", "2", null, money()),
                    item("C", "REIT", "3", null)),
                List.of()))
        .extracting(EtfCheck::sinceBuy)
        .containsExactly(new BigDecimal("6"), null, null);
  }

  private static Item bought(String symbol, String value, String indexValue) {
    return item(
        symbol,
        "REIT",
        "1",
        null,
        new Money(
            List.of(), null, null, null, number(value), new BigDecimal(indexValue), null, null));
  }

  @Test
  void 한_종목을_빼면_합계의_부호가_뒤집힐_때만_그_종목을_알린다() {
    var carried =
        EtfCheckSupport.decisive(
            check(
                List.of(
                    bought("BIG", "100", "40"), bought("B", "10", "25"), bought("C", "9", "14")),
                List.of()));
    assertThat(carried.item().symbol()).isEqualTo("BIG");
    assertThat(carried.rest()).isEqualByComparingTo("-20");

    var dragged =
        EtfCheckSupport.decisive(
            check(
                List.of(
                    bought("BAD", "40", "100"), bought("B", "25", "10"), bought("C", "14", "9")),
                List.of()));
    assertThat(dragged.item().symbol()).isEqualTo("BAD");
    assertThat(dragged.rest()).isEqualByComparingTo("20");

    assertThat(
            EtfCheckSupport.decisive(
                check(
                    List.of(
                        bought("BIG", "100", "40"),
                        bought("B", "30", "25"),
                        bought("C", "9", "14")),
                    List.of())))
        .as("나머지가 0 이면 반대로 간 것이 아니다")
        .isNull();
    assertThat(
            EtfCheckSupport.decisive(
                check(List.of(bought("BIG", "100", "40"), bought("B", "10", "25")), List.of())))
        .as("둘뿐이면 표만 봐도 안다")
        .isNull();
  }

  @Test
  void 시장과_같은_종류를_따로_견주고_나쁜_것부터_놓는다() {
    List<EtfCheck> checks =
        check(
            List.of(
                item("BOTH", "COVERED_CALL", "35", "0"),
                item("PEERS", "COVERED_CALL", "25", "0"),
                item("NEITHER", "COVERED_CALL", "3", "-5"),
                item("LONELY", "REIT", "-1", "2"),
                item("NEW", "COVERED_CALL", null, "-9")),
            List.of(item("LOW", "COVERED_CALL", "1", null)));

    assertThat(checks)
        .extracting(check -> check.item().symbol())
        .containsExactly("LONELY", "NEITHER", "PEERS", "BOTH", "NEW");
    assertThat(checks)
        .extracting(EtfCheck::verdict)
        .containsExactly(
            Verdict.BEHIND, Verdict.BEHIND, Verdict.MIXED, Verdict.AHEAD, Verdict.UNKNOWN);
    assertThat(checks)
        .extracting(EtfCheck::market)
        .containsExactly(
            Standing.BEHIND, Standing.BEHIND, Standing.BEHIND, Standing.AHEAD, Standing.UNKNOWN);
    assertThat(checks)
        .extracting(EtfCheck::peers)
        .as("하나뿐인 종류는 견주지 않는다")
        .containsExactly(
            Standing.UNKNOWN, Standing.BEHIND, Standing.AHEAD, Standing.AHEAD, Standing.UNKNOWN);
    assertThat(checks.get(0).reasons()).containsExactly(Reason.LOSS);
    assertThat(checks.get(1).reasons()).containsExactly(Reason.PAYOUT_CUT);
  }

  @Test
  void 가진_개별_주식은_개별_주식끼리_견준다() {
    List<EtfCheck> checks =
        EtfCheckSupport.check(
            comparison(List.of(), List.of(item("ETF", "OTHER", "90", null))),
            List.of(
                item("MINE", "STOCK", "40", null, money()),
                item("TOP", "STOCK", "80", null),
                item("LOW", "STOCK", "-5", null)));

    assertThat(checks)
        .singleElement()
        .satisfies(mine -> {
          assertThat(mine.item().symbol()).as("money 가 없으면 견줄 상대일 뿐이다").isEqualTo("MINE");
          assertThat(mine.rank()).isEqualTo(2);
          assertThat(mine.peerCount()).isEqualTo(3);
          assertThat(mine.best().symbol()).isEqualTo("TOP");
          assertThat(mine.peers()).as("한가운데는 위쪽이다").isEqualTo(Standing.AHEAD);
          assertThat(mine.verdict()).isEqualTo(Verdict.AHEAD);
        });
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
    assertThat(mine.peers()).as("둘뿐이면 종류는 견주지 않는다").isEqualTo(Standing.UNKNOWN);
    assertThat(mine.verdict()).as("시장(30)에 뒤진 것만 남는다").isEqualTo(Verdict.BEHIND);
  }

  /** 12 개월과 3 개월 수익률을 아는 종목. */
  private static Item both(String symbol, String kind, String year, String quarter) {
    return item(
        symbol,
        kind,
        null,
        null,
        List.of(
            new PeriodReturn(12, number(year), number("30"), null, null, null),
            new PeriodReturn(3, number(quarter), number("1"), null, null, null)));
  }

  @Test
  void 석달_순위는_열두달_순위와_따로_매긴다() {
    List<EtfCheck> checks =
        check(
            List.of(both("MINE", "OTHER", "10", "7"), item("YEAR", "OTHER", "15", null)),
            List.of(
                both("TOP", "OTHER", "20", "-3"),
                both("TIE", "OTHER", "5", "7"),
                both("CALL", "COVERED_CALL", "50", "50")));

    assertThat(checks)
        .filteredOn(check -> check.item().symbol().equals("MINE"))
        .singleElement()
        .satisfies(mine -> {
          assertThat(mine.rank()).isEqualTo(3);
          assertThat(mine.quarterRank()).as("값이 같으면 같은 순위").isEqualTo(1);
          assertThat(mine.quarterPeerCount()).as("3개월 값을 모르는 종목은 뺀다").isEqualTo(3);
        });
    assertThat(checks)
        .filteredOn(check -> check.item().symbol().equals("YEAR"))
        .extracting(EtfCheck::quarterRank)
        .containsExactly(0);
  }

  @Test
  void 앞선_종목은_종류마다_기간별로_따로_뽑고_가진_종류가_먼저다() {
    var leaders =
        EtfCheckSupport.leaders(
            comparison(
                List.of(),
                List.of(
                    both("A", "OTHER", "10", "7"),
                    both("B", "OTHER", "20", "-3"),
                    both("C", "OTHER", "5", "2"),
                    both("D", "OTHER", "1", "9"),
                    both("ONLY", "REIT", "50", "50"))),
            List.of(item("HELD", "STOCK", "4", null, money()), item("PEER", "STOCK", "8", null)));

    assertThat(leaders)
        .extracting(EtfCheckSupport.KindLeaders::kind)
        .as("하나뿐인 종류는 뺀다")
        .containsExactly("STOCK", "OTHER");
    assertThat(leaders.get(1).year().count()).isEqualTo(4);
    assertThat(leaders.get(1).quarter().ahead()).as("지수 1% 이상 번 것").isEqualTo(3);
    assertThat(leaders.get(1).quarter().indexReturnPct()).isEqualByComparingTo("1");
    assertThat(leaders.get(1).year().top())
        .extracting(leader -> leader.item().symbol())
        .containsExactly("B", "A", "C");
    assertThat(leaders.get(1).quarter().top())
        .extracting(leader -> leader.item().symbol())
        .containsExactly("D", "A", "C");
    assertThat(leaders.get(0).quarter().count()).as("3개월 값이 없으면 비어 있다").isZero();
  }

  private static Item market(UUID id, String symbol, String year) {
    return new Item(
        id,
        symbol,
        symbol,
        "SECTOR",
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
        null,
        null,
        List.of(),
        List.of(new PeriodReturn(12, number(year), number("30"), null, null, null)),
        List.of(),
        null);
  }

  @Test
  void 가지지_않은_시장_ETF도_같은_종류와_견주고_모르는_종목은_비운다() {
    UUID id = UUID.randomUUID();
    var comparison =
        new Comparison(
            null,
            List.of(),
            List.of(),
            List.of(),
            List.of(item("MINE", "REIT", "10", null, money())),
            List.of(),
            List.of(
                market(id, "BANK", "20"),
                market(UUID.randomUUID(), "CHIP", "50"),
                market(UUID.randomUUID(), "CAR", "5")),
            List.of());

    EtfCheck check = EtfCheckSupport.of(comparison, List.of(), id);

    assertThat(check.held()).isFalse();
    assertThat(check.rank()).isEqualTo(2);
    assertThat(check.peerCount()).isEqualTo(3);
    assertThat(check.best().symbol()).isEqualTo("CHIP");
    assertThat(EtfCheckSupport.of(comparison, List.of(), UUID.randomUUID())).isNull();
  }

  @Test
  void 월배당_목록에_둘뿐인_종류는_시장_ETF가_채워_견준다() {
    var held = List.of(item("MINE", "SECTOR", "10", null, money()));
    var others = List.of(item("OTHER", "SECTOR", "4", null));

    assertThat(check(held, others).get(0).peers()).isEqualTo(Standing.UNKNOWN);
    assertThat(
            EtfCheckSupport.check(
                    new Comparison(
                        null,
                        List.of(),
                        List.of(),
                        List.of(),
                        held,
                        others,
                        List.of(market(UUID.randomUUID(), "BANK", "20")),
                        List.of()),
                    List.of())
                .get(0)
                .peers())
        .isEqualTo(Standing.AHEAD);
  }

  private static Item lately(String symbol, String year, String quarter) {
    return item(
        symbol,
        "STOCK",
        null,
        null,
        List.of(
            new PeriodReturn(12, number(year), number("30"), null, null, null),
            new PeriodReturn(3, number(quarter), number("5"), null, null, null)));
  }

  @Test
  void 뒤진_종목이_최근_3개월에_시장과_종류_모두를_앞서면_알린다() {
    var others = List.of(lately("B", "10", "8"), lately("C", "5", "3"));

    assertThat(check(List.of(lately("BOTH", "1", "9")), others).get(0).reasons())
        .containsExactly(Reason.RECOVERING);
    assertThat(check(List.of(lately("MARKET_ONLY", "1", "7")), others).get(0).reasons())
        .as("같은 종류의 한가운데면 알리지 않는다")
        .isEmpty();
    assertThat(check(List.of(lately("MIXED", "20", "9")), others).get(0).reasons())
        .as("12개월에 엇갈린 종목은 뒤진 것이 아니다")
        .isEmpty();
  }

  @Test
  void 앞선_종목이_최근_3개월에_시장과_종류_모두에_뒤지면_알린다() {
    var others = List.of(lately("B", "10", "8"), lately("C", "5", "9"));

    assertThat(check(List.of(lately("BOTH", "50", "-3")), others).get(0).reasons())
        .containsExactly(Reason.SLIPPING);
    assertThat(check(List.of(lately("MARKET_OK", "50", "6")), others).get(0).reasons()).isEmpty();
    assertThat(check(List.of(lately("BEHIND", "1", "-3")), others).get(0).reasons())
        .as("12개월로 이미 뒤진 종목에는 겹쳐 적지 않는다")
        .isEmpty();
    assertThat(
            check(
                    List.of(lately("PEERS_OK", "50", "4")),
                    List.of(others.get(0), lately("D", "5", "1")))
                .get(0)
                .reasons())
        .as("같은 종류의 한가운데면 알리지 않는다")
        .isEmpty();
  }

  @Test
  void 미보유_종목도_종목코드로_판정을_찾는다() {
    var bySymbol =
        EtfCheckSupport.bySymbol(
            comparison(
                List.of(item("MINE", "REIT", "40", null)),
                List.of(item("OTHER", "REIT", "-3", null))));

    assertThat(bySymbol.get("MINE").verdict()).isEqualTo(Verdict.AHEAD);
    assertThat(bySymbol.get("OTHER").verdict()).isEqualTo(Verdict.BEHIND);
  }

  @Test
  void 일등이면_앞선_종목을_적지_않는다() {
    EtfCheck mine = check(List.of(item("MINE", "REIT", "10", null)), List.of()).get(0);

    assertThat(mine.rank()).isEqualTo(1);
    assertThat(mine.best()).isNull();
  }
}
