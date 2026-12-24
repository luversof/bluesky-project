package net.luversof.web.gate.stock.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Alternative;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Money;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.MoneyPoint;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PayoutChange;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Point;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Split;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.YearReturn;

/** 지수 비교 화면 자료. 값은 모두 지어낸 것이다. */
class IndexComparisonViewSupportTest {

  private final IndexComparisonViewSupport support = new IndexComparisonViewSupport();

  @Test
  void 내_손익과_지수를_샀을_때의_손익을_산_금액_대비로_견준다() {
    var chart =
        IndexComparisonViewSupport.moneyChart(
            List.of(item("견본A", "REIT", List.of()), item("견본B", "REIT", List.of())),
            "전체",
            "내 ETF",
            "지수");

    assertThat(chart.get("labels")).isEqualTo(List.of("전체", "견본A", "견본B"));
    // 1,000 원에 사서 100 원 받고 지금 950 원 = +5%, 지수였다면 1,200 원 + 100 원 = +30%.
    assertThat(values(chart, 0)).allSatisfy(v -> assertThat(v).isEqualByComparingTo("5"));
    assertThat(values(chart, 1)).allSatisfy(v -> assertThat(v).isEqualByComparingTo("30"));
  }

  @Test
  void 지수_줄은_표의_열_순서를_따르고_상장_후_칸은_비운다() {
    var item =
        withPeriods(
            new PeriodReturn(1, new BigDecimal("2"), new BigDecimal("6"), null, null, null),
            new PeriodReturn(36, null, new BigDecimal("144"), null, null, null));
    var comparison =
        new Comparison(
            LocalDate.parse("2024-12-31"),
            List.of(year(2023, false, "30", "30"), year(2024, false, "20", "20")),
            List.of(),
            List.of(),
            List.of(item),
            List.of(),
            List.of(),
            List.of());

    assertThat(IndexComparisonViewSupport.indexYearCells(comparison, List.of(2024, 2023, 2022)))
        .containsExactly(new BigDecimal("20"), new BigDecimal("30"), null);
    // 종목이 상장하기 전부터 세는 기간(36개월)도 지수 값은 있다.
    assertThat(IndexComparisonViewSupport.indexPeriodCells(comparison, List.of(1, 3, 36)))
        .containsExactly(new BigDecimal("6"), null, new BigDecimal("144"), null);
  }

  @Test
  void 총수익률_칸은_시세와_배당과_재투자로_나뉜다() {
    var item = item("견본A", "REIT", List.of(year(2024, true, "10", "20")));

    var cells = IndexComparisonViewSupport.yearCells(item, List.of(2025, 2024));

    assertThat(cells.get(0)).isNull();
    // 시세 1 + 배당 2 + 재투자 7 = 총수익률 10, 지수 20 보다 10 낮다.
    assertThat(cells.get(1).reinvest()).isEqualByComparingTo("7");
    assertThat(cells.get(1).gap()).isEqualByComparingTo("-10");
    assertThat(cells.get(1).partial()).as("상장한 해").isTrue();
  }

  @Test
  void 한_달_배당에서_과세되는_몫의_세금만_뺀다() {
    var change =
        new PayoutChange(new BigDecimal("1"), null, null, null, null, null, BigDecimal.ZERO);

    assertThat(IndexComparisonViewSupport.netMonthlyOfHundredMillion(paying(change, "50")))
        .isEqualTo(923_000L);
    assertThat(IndexComparisonViewSupport.netMonthlyOfHundredMillion(paying(change, "0")))
        .isEqualTo(1_000_000L);
    assertThat(IndexComparisonViewSupport.netMonthlyOfHundredMillion(paying(change, null)))
        .isNull();
  }

  private static Item paying(PayoutChange change, String taxableRatioPct) {
    return new Item(
        null,
        "A00001",
        "견본A",
        "REIT",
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
        taxableRatioPct == null ? null : new BigDecimal(taxableRatioPct),
        change,
        null,
        List.of(),
        List.of(),
        List.of(),
        null);
  }

  @Test
  void 종목_이력이_없는_기간은_지수만_남는다() {
    var cell = IndexComparisonViewSupport.ReturnCell.of(null, null, new BigDecimal("50"), false);

    assertThat(cell.index()).isEqualByComparingTo("50");
    assertThat(cell.total()).isNull();
    assertThat(cell.gap()).isNull();
  }

  @Test
  void 흐름은_원값을_보내고_상장_전은_비우며_자료가_있는_기간만_고른다() {
    var old =
        item("견본A", "REIT", List.of(), point("2024-06-28", "200"), point("2024-12-27", "220"));
    var late = item("견본B", "REIT", List.of(), point("2024-12-27", "100"));
    var comparison =
        new Comparison(
            LocalDate.parse("2024-12-31"),
            List.of(),
            List.of(point("2024-06-28", "100"), point("2024-12-27", "150")),
            List.of(),
            List.of(old, late),
            List.of(),
            List.of(),
            List.of());

    var trend = support.trendChart(comparison, "지수", (kind, count) -> kind + count);

    assertThat(values(trend.data(), 0))
        .containsExactly(new BigDecimal("100"), new BigDecimal("150"));
    assertThat(values(trend.data(), 1))
        .containsExactly(new BigDecimal("200"), new BigDecimal("220"));
    assertThat(values(trend.data(), 2)).containsExactly(null, new BigDecimal("100"));
    // 1 년 전 자료가 없으면 6 개월만 고를 수 있고 거기서 시작한다
    assertThat(trend.starts()).containsExactly(Map.entry(6, LocalDate.parse("2024-06-28")));
    assertThat(trend.start()).isEqualTo("2024-06-28");
    assertThat(trend.data()).containsEntry("rebase", "2024-06-28");

    // 보유하지 않은 종목은 보유 종목 뒤에 점선으로, 처음에는 꺼진 채 따라온다
    var withOther =
        new Comparison(
            comparison.asOf(),
            List.of(),
            comparison.indexPoints(),
            List.of(),
            List.of(old),
            List.of(late),
            List.of(),
            List.of());
    var series =
        (List<?>)
            support.trendChart(withOther, "지수", (kind, count) -> kind + count).data().get("series");
    assertThat(series).hasSize(3);
    assertThat(series.get(1)).asInstanceOf(InstanceOfAssertFactories.MAP).doesNotContainKey("off");
    assertThat(series.get(2))
        .asInstanceOf(InstanceOfAssertFactories.MAP)
        .containsEntry("label", "견본B")
        .containsEntry("off", true)
        .containsEntry("dashed", true)
        .containsEntry("color", 1);

    // 시장 ETF 는 묶음 이름을 달고 맨 뒤에 꺼진 채 온다
    var withMarket =
        new Comparison(
            comparison.asOf(),
            List.of(),
            comparison.indexPoints(),
            List.of(),
            List.of(old),
            List.of(),
            List.of(late),
            List.of());
    var marketSeries =
        (List<?>)
            support
                .trendChart(withMarket, "지수", (kind, count) -> "묶음" + count)
                .data()
                .get("series");
    assertThat(marketSeries.get(2))
        .asInstanceOf(InstanceOfAssertFactories.MAP)
        .containsEntry("off", true)
        .containsEntry("group", "묶음1");

    var tooNew =
        new Comparison(
            comparison.asOf(),
            List.of(),
            List.of(point("2024-12-27", "150")),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of());
    assertThat(support.trendChart(tooNew, "지수", (kind, count) -> kind + count)).isNull();
  }

  @Test
  void 손익_흐름은_내_손익과_지수를_두_선으로_주고_한_주뿐이면_없다() {
    var first =
        new MoneyPoint(LocalDate.parse("2024-12-20"), new BigDecimal("10"), new BigDecimal("30"));
    var last =
        new MoneyPoint(LocalDate.parse("2024-12-27"), new BigDecimal("-5"), new BigDecimal("40"));

    var other =
        new MoneyPoint(LocalDate.parse("2024-12-27"), new BigDecimal("-9"), new BigDecimal("35"));

    var flow =
        IndexComparisonViewSupport.moneyFlow(
            money(first, last), money(other), "내 ETF", "지수", "배당 제외", "지수보다");

    assertThat(flow).containsEntry("labels", List.of("2024-12-20", "2024-12-27"));
    assertThat(flow).as("차이는 아래 칸에 따로").containsEntry("lower", 4);
    assertThat(values(flow, 4)).containsExactly(new BigDecimal("-20"), new BigDecimal("-45"));
    assertThat(values(flow, 0)).containsExactly(new BigDecimal("10"), new BigDecimal("-5"));
    assertThat(values(flow, 1)).containsExactly(new BigDecimal("30"), new BigDecimal("40"));
    assertThat(values(flow, 2)).as("점선은 날짜를 맞춘다").containsExactly(null, new BigDecimal("-9"));
    assertThat(values(flow, 3)).containsExactly(null, new BigDecimal("35"));
    assertThat(((List<?>) flow.get("series")).get(2))
        .hasFieldOrPropertyWithValue("label", "내 ETF (배당 제외)")
        .hasFieldOrPropertyWithValue("dashed", true);
    assertThat(
            values(
                IndexComparisonViewSupport.moneyFlow(
                    money(first, last), null, "내 ETF", "지수", "배당 제외", "지수보다"),
                1))
        .hasSize(2);
    assertThat(
            IndexComparisonViewSupport.moneyFlow(
                money(last), money(other), "내 ETF", "지수", "배당 제외", "지수보다"))
        .isNull();
  }

  private static Comparison money(MoneyPoint... points) {
    return new Comparison(
        LocalDate.parse("2024-12-31"),
        List.of(),
        List.of(),
        List.of(points),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  @Test
  void 갈래마다_돈을_더한다() {
    var a = item("견본A", "COVERED_CALL", List.of());
    var b = item("견본B", "COVERED_CALL", List.of());
    var groups = support.groups(List.of(a, b));

    assertThat(groups).singleElement();
    // 한 종목: 1,000 원에 사서 100 원 받고 지금 950 원, 지수였다면 1,200 원.
    assertThat(groups.get(0).total().priceProfit()).isEqualByComparingTo("-100");
    assertThat(groups.get(0).total().dividends()).isEqualByComparingTo("200");
    assertThat(groups.get(0).total().profit()).isEqualByComparingTo("100");
    assertThat(groups.get(0).total().indexProfit()).isEqualByComparingTo("600");
    assertThat(groups.get(0).total().gap()).isEqualByComparingTo("-500");
    assertThat(groups.get(0).ahead()).isZero();
  }

  @Test
  void 다른_ETF_를_샀다면_손익은_좋은_것부터_놓고_셀_수_없는_묶음은_비운다() {
    var a = owned(UUID.randomUUID(), "REIT");
    var b = owned(UUID.randomUUID(), "STOCK");
    var comparison =
        new Comparison(
            LocalDate.parse("2024-12-31"),
            List.of(),
            List.of(),
            List.of(),
            List.of(a, b),
            List.of(),
            List.of(),
            List.of(
                alternative("늦게 상장", Map.of(a.stockItemId(), new BigDecimal("9000"))),
                alternative("없는 것", Map.of()),
                alternative(
                    "좋은 것",
                    Map.of(
                        a.stockItemId(), new BigDecimal("3000"),
                        b.stockItemId(), new BigDecimal("4000")))));

    var rows =
        IndexComparisonViewSupport.alternatives(
            comparison, List.of(List.of(a, b), List.of(a)), "코스피200");

    assertThat(rows)
        .extracting(IndexComparisonViewSupport.AlternativeRow::name)
        .containsExactly("좋은 것", "코스피200", "늦게 상장");
    // 종목마다 1,000 원에 사서 지수였다면 1,500 원
    assertThat(rows.get(0).profits())
        .containsExactly(new BigDecimal("5000"), new BigDecimal("2000"));
    assertThat(rows.get(1).profits())
        .containsExactly(new BigDecimal("1000"), new BigDecimal("500"));
    assertThat(rows.get(2).profits()).containsExactly(null, new BigDecimal("8000"));
  }

  private static Alternative alternative(String name, Map<UUID, BigDecimal> values) {
    return new Alternative(name, name, "SECTOR", values);
  }

  private static Item owned(UUID id, String kind) {
    return new Item(
        id,
        id.toString(),
        kind,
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
        null,
        null,
        List.of(),
        List.of(),
        List.of(),
        stockMoney("1500"));
  }

  @Test
  void 산_돈은_가진_개별_주식까지_견준다() {
    var etf = held("견본A", "100", "1200");
    var mine = stock("견본전자", "10", stockMoney("1500"));
    var beforeIndex = stock("견본옛주식", "10", stockMoney(null));
    var peer = stock("견본화학", "20", null);

    var items =
        IndexComparisonViewSupport.moneyItems(
            comparison("2020-01-03", etf), List.of(mine, beforeIndex, peer));

    assertThat(items)
        .as("지수보다 먼저 산 종목과 가지지 않은 종목은 견줄 수 없다")
        .extracting(Item::name)
        .containsExactly("견본A", "견본전자");
    assertThat(support.groups(items))
        .extracting(IndexComparisonViewSupport.Group::kind)
        .containsExactly("REIT", "STOCK");
    assertThat(IndexComparisonViewSupport.total(items).gap()).isEqualByComparingTo("250");
  }

  private static Money stockMoney(String indexValue) {
    return new Money(
        List.of("견본 계좌"),
        new BigDecimal("1000"),
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        new BigDecimal("2000"),
        indexValue == null ? null : new BigDecimal(indexValue),
        null,
        null);
  }

  @Test
  void 배당이_바꾼_금액은_받은_배당에서_지수의_배당을_뺀_값이다() {
    // 배당 포함: 1,000 원에 사서 100 원 받고 지금 950 원, 지수였다면 1,200 원. 배당 제외: 지수가 1,230 원.
    var included = held("견본A", "100", "1200");
    var excluded = held("견본A", "0", "1230");

    var effect =
        support.dividendEffect(
            comparison("2020-01-03", included),
            comparison("2020-01-03", excluded),
            List.of(included),
            List.of(excluded));

    var row = effect.items().get(0);
    assertThat(row.withoutGap()).isEqualByComparingTo("-280");
    assertThat(row.dividends()).isEqualByComparingTo("100");
    assertThat(row.indexGain()).isEqualByComparingTo("70");
    assertThat(row.change()).isEqualByComparingTo("30");
    assertThat(row.withGap()).isEqualByComparingTo("-250");
    assertThat(row.withoutGap().add(row.dividends()).subtract(row.indexGain()))
        .isEqualByComparingTo(row.withGap());
    assertThat(effect.groups()).singleElement();
    assertThat(effect.total().change()).isEqualByComparingTo("30");
    assertThat(
            support.dividendEffect(
                comparison("2020-01-03", included),
                new Comparison(
                    null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                    List.of()),
                List.of(included),
                List.of()))
        .isNull();
    assertThat(
            support.dividendEffect(
                comparison("2020-01-03", included),
                new Comparison(
                    LocalDate.parse("2024-12-30"),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of()),
                List.of(included),
                List.of(excluded)))
        .as("기준일이 다르면 견주지 않는다")
        .isNull();
  }

  @Test
  void 배당을_뺀_지수_시세가_늦게_시작할_때만_그_첫날을_알린다() {
    var item = held("견본A", "100", "1200");
    var included = comparison("2020-01-03", item);

    assertThat(IndexComparisonViewSupport.excludedSince(included, comparison("2024-11-15", item)))
        .isEqualTo("2024-11-15");
    assertThat(IndexComparisonViewSupport.excludedSince(included, included)).isNull();
  }

  private static Comparison comparison(String indexFrom, Item item) {
    return new Comparison(
        LocalDate.parse("2024-12-31"),
        List.of(),
        List.of(point(indexFrom, "100")),
        List.of(),
        List.of(item),
        List.of(),
        List.of(),
        List.of());
  }

  @Test
  void 수익률_표는_높은_것부터_놓고_값이_없는_종목은_맨_뒤로_보낸다() {
    Item none = item("없음", "REIT", List.of(), List.of(), (Money) null);
    Item low = item("낮음", "REIT", List.of(), List.of(), (Money) null);
    Item high = item("높음", "REIT", List.of(), List.of(), (Money) null);
    Map<Item, String> returns = Map.of(low, "-3", high, "12");

    assertThat(
            IndexComparisonViewSupport.bestFirst(
                List.of(none, low, high),
                item ->
                    java.util.Collections.singletonList(
                        returns.containsKey(item)
                            ? IndexComparisonViewSupport.ReturnCell.of(
                                null, new BigDecimal(returns.get(item)), null, false)
                            : null),
                0))
        .containsExactly(high, low, none);
  }

  private static Item held(String name, String dividends, String indexValue) {
    return item(
        name,
        "REIT",
        List.of(),
        List.of(),
        new Money(
            List.of("견본 계좌"),
            new BigDecimal("1000"),
            BigDecimal.ZERO,
            new BigDecimal(dividends),
            new BigDecimal("950"),
            new BigDecimal(indexValue),
            null,
            null));
  }

  @SuppressWarnings("unchecked")
  private static List<BigDecimal> values(Map<String, Object> chart, int index) {
    return (List<BigDecimal>)
        ((List<Map<String, Object>>) chart.get("series")).get(index).get("values");
  }

  private static YearReturn year(int year, boolean partial, String pct, String indexPct) {
    return new YearReturn(
        year,
        LocalDate.of(year, 1, 2),
        partial,
        new BigDecimal(pct),
        new BigDecimal(indexPct),
        new Split(new BigDecimal("1"), new BigDecimal("2")));
  }

  private static Point point(String date, String value) {
    return new Point(LocalDate.parse(date), new BigDecimal(value));
  }

  private static Item withPeriods(PeriodReturn... periods) {
    return item("견본A", "REIT", List.of(), Arrays.asList(periods));
  }

  @Test
  void 개별_주식은_견줄_묶음에_넣고_가진_것만_처음부터_켠다() {
    var base = comparison("2024-01-02", held("견본 종목", "100", "1200"));
    var money = base.items().get(0).money();
    Item mine = stock("견본전자", "20", money);
    Item top = stock("견본화학", "50", null);
    Item young = stock("견본신규", null, null);
    Item marketEtf = item("KODEX 견본", "OTHER", List.of(), List.of(), money);

    Comparison merged =
        IndexComparisonViewSupport.withStocks(base, List.of(young, mine, marketEtf, top));

    assertThat(merged.markets())
        .as("수익률이 높은 것부터, 개별 주식만")
        .extracting(Item::name)
        .containsExactly("견본화학", "견본전자", "견본신규");
    assertThat(merged.items()).as("산 돈을 견주는 쪽은 그대로다").isEqualTo(base.items());
    var trend = support.trendChart(merged, "지수", (kind, count) -> kind + count);
    assertThat(trend).isNotNull();
    assertThat((List<?>) trend.data().get("series"))
        .extracting(
            row -> ((Map<?, ?>) row).get("label"),
            row -> ((Map<?, ?>) row).get("off"),
            row -> ((Map<?, ?>) row).get("group"))
        .containsExactly(
            tuple("지수", null, null),
            tuple("견본 종목", null, null),
            tuple("견본전자", null, null),
            tuple("견본화학", true, "STOCK2"),
            tuple("견본신규", true, "STOCK2"));
  }

  @Test
  void 일년_최대_하락은_열두_달_것만_쓴다() {
    BigDecimal fall = new BigDecimal("-25");
    BigDecimal indexFall = new BigDecimal("-12");
    Item item =
        withPeriods(
            new PeriodReturn(6, null, null, null, new BigDecimal("-3"), new BigDecimal("-2")),
            new PeriodReturn(12, null, null, null, fall, indexFall));

    assertThat(IndexComparisonViewSupport.yearDrawdown(item)).isEqualTo(fall);
    assertThat(IndexComparisonViewSupport.indexYearDrawdown(comparison("2024-01-02", item)))
        .isEqualTo(indexFall);
    assertThat(IndexComparisonViewSupport.yearDrawdown(withPeriods())).isNull();
  }

  private static Item stock(String name, String yearReturn, Money money) {
    return item(
        name,
        "STOCK",
        List.of(),
        yearReturn == null
            ? List.of()
            : List.of(new PeriodReturn(12, new BigDecimal(yearReturn), null, null, null, null)),
        money);
  }

  private static Item item(String name, String kind, List<YearReturn> years, Point... points) {
    return item(name, kind, years, List.of(), points);
  }

  private static Item item(
      String name,
      String kind,
      List<YearReturn> years,
      List<PeriodReturn> periods,
      Point... points) {
    var money =
        new Money(
            List.of("견본 계좌"),
            new BigDecimal("1000"),
            BigDecimal.ZERO,
            new BigDecimal("100"),
            new BigDecimal("950"),
            new BigDecimal("1200"),
            null,
            null);
    return item(name, kind, years, periods, money, points);
  }

  private static Item item(
      String name,
      String kind,
      List<YearReturn> years,
      List<PeriodReturn> periods,
      Money money,
      Point... points) {
    return new Item(
        null,
        "A00001",
        name,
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
        null,
        null,
        years,
        periods,
        Arrays.asList(points),
        money);
  }
}
