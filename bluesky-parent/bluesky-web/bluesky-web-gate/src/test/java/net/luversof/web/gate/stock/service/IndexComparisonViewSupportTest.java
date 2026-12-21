package net.luversof.web.gate.stock.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Living;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Money;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PayoutChange;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Point;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Split;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.YearReturn;

/** 지수 비교 화면 자료. 값은 모두 지어낸 것이다. */
class IndexComparisonViewSupportTest {

  private final IndexComparisonViewSupport support = new IndexComparisonViewSupport();

  @Test
  void 상장한_해는_막대에서_뺀다() {
    var item =
        item("견본A", "REIT", List.of(year(2023, true, "5", "9"), year(2024, false, "10", "20")));

    Map<String, Object> chart =
        IndexComparisonViewSupport.yearChart(
            List.of(item),
            List.of(item),
            List.of(year(2023, false, "30", "30"), year(2024, false, "20", "20")),
            "지수");

    assertThat(chart.get("labels")).isEqualTo(List.of("2024"));
    assertThat(values(chart, 0)).containsExactly(new BigDecimal("20"));
    assertThat(((List<?>) chart.get("series")).get(1)).extracting("color").isEqualTo(1);
    assertThat(values(chart, 1)).containsExactly(new BigDecimal("10"));
  }

  @Test
  void 총수익률_칸은_시세와_배당과_재투자로_나뉜다() {
    var item = item("견본A", "REIT", List.of(year(2024, false, "10", "20")));

    var cells = IndexComparisonViewSupport.yearCells(item, List.of(2025, 2024));

    assertThat(cells.get(0)).isNull();
    // 시세 1 + 배당 2 + 재투자 7 = 총수익률 10, 지수 20 보다 10 낮다.
    assertThat(cells.get(1).reinvest()).isEqualByComparingTo("7");
    assertThat(cells.get(1).gap()).isEqualByComparingTo("-10");
  }

  @Test
  void 일억을_넣고_배당을_모두_썼을_때_남는_돈을_낸다() {
    // 배당 12%, 1년. 1억 -> 8,000만 남고 1,200만(한 달 100만)을 썼다. 자료가 없는 종목은 빠진다.
    var living =
        new Living(
            LocalDate.parse("2023-01-01"),
            new BigDecimal("12"),
            new BigDecimal("80"),
            new BigDecimal("130.5"));

    var rows =
        IndexComparisonViewSupport.livingRows(
            List.of(item("견본A", "REIT", List.of()), item("견본B", "REIT", List.of())),
            item -> item.name().equals("견본A") ? living : null,
            LocalDate.parse("2024-01-01"));

    assertThat(rows).singleElement();
    assertThat(rows.get(0).spent()).isEqualTo(12_000_000);
    assertThat(rows.get(0).monthly()).isBetween(1_000_000L, 1_001_000L);
    assertThat(rows.get(0).left()).isEqualTo(80_000_000);
    assertThat(rows.get(0).indexLeft()).isEqualTo(130_500_000);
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
    var cell = IndexComparisonViewSupport.ReturnCell.of(null, null, new BigDecimal("50"));

    assertThat(cell.index()).isEqualByComparingTo("50");
    assertThat(cell.total()).isNull();
    assertThat(cell.gap()).isNull();
  }

  @Test
  void 온전한_해가_없으면_차트를_내지_않는다() {
    var item = item("견본A", "REIT", List.of(year(2024, true, "5", "9")));

    assertThat(IndexComparisonViewSupport.yearChart(List.of(item), List.of(item), List.of(), "지수"))
        .isNull();
  }

  @Test
  void 흐름은_첫날을_0으로_맞추고_늦게_상장한_종목은_뺀다() {
    var old =
        item("견본A", "REIT", List.of(), point("2024-06-28", "200"), point("2024-12-27", "220"));
    var late = item("견본B", "REIT", List.of(), point("2024-12-27", "100"));
    var comparison =
        new Comparison(
            LocalDate.parse("2024-12-31"),
            List.of(),
            List.of(point("2024-06-28", "100"), point("2024-12-27", "150")),
            List.of(old, late));

    var trend = support.trendChart(comparison, 6, "지수");

    assertThat(trend.excluded()).containsExactly("견본B");
    assertThat(values(trend.data(), 0).get(1)).isEqualByComparingTo("50");
    assertThat(values(trend.data(), 1).get(1)).isEqualByComparingTo("10");
    assertThat(support.trendChart(comparison, 24, "지수")).isNull();
  }

  @Test
  void 갈래마다_돈을_더하고_모르는_기간은_기본값으로_본다() {
    var a = item("견본A", "COVERED_CALL", List.of());
    var b = item("견본B", "COVERED_CALL", List.of());
    var groups =
        support.groups(
            new Comparison(LocalDate.parse("2024-12-31"), List.of(), List.of(), List.of(a, b)),
            "지수");

    assertThat(groups).singleElement();
    // 한 종목: 1,000 원에 사서 100 원 받고 지금 950 원, 지수였다면 1,200 원.
    assertThat(groups.get(0).total().priceProfit()).isEqualByComparingTo("-100");
    assertThat(groups.get(0).total().dividends()).isEqualByComparingTo("200");
    assertThat(groups.get(0).total().profit()).isEqualByComparingTo("100");
    assertThat(groups.get(0).total().indexProfit()).isEqualByComparingTo("600");
    assertThat(groups.get(0).total().gap()).isEqualByComparingTo("-500");
    assertThat(groups.get(0).ahead()).isZero();
    assertThat(support.resolveMonths(7)).isEqualTo(12);
    assertThat(support.resolveMonths(24)).isEqualTo(24);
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

  private static Item item(String name, String kind, List<YearReturn> years, Point... points) {
    var money =
        new Money(
            List.of("견본 계좌"),
            new BigDecimal("1000"),
            BigDecimal.ZERO,
            new BigDecimal("100"),
            new BigDecimal("950"),
            new BigDecimal("1200"));
    return new Item(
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
        null,
        null,
        years,
        List.of(),
        Arrays.asList(points),
        money);
  }
}
