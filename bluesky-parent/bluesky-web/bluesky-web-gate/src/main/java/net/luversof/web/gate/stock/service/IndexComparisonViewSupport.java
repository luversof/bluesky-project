package net.luversof.web.gate.stock.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Living;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Money;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PayoutChange;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Point;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Split;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.YearReturn;

/** 지수 비교 화면의 묶음 · 차트 자료. */
@Component
public class IndexComparisonViewSupport {

  /** 흐름 차트에서 고를 수 있는 기간(개월). */
  public static final List<Integer> CHART_MONTHS = List.of(6, 12, 24, 36, 60);

  /** 기간별 표의 열. API 의 PERIOD_MONTHS 와 같다. */
  public static final List<Integer> PERIOD_MONTHS = List.of(1, 3, 6, 12, 24, 36, 60, 120);

  static final int DEFAULT_CHART_MONTHS = 12;

  /** 한 갈래(커버드콜 · 리츠)의 합계와 연도별 차트. yearChart 는 온전한 해가 없으면 null. */
  public record Group(String kind, List<Item> items, Money total, Map<String, Object> yearChart) {

    /** 지수에 투자한 것보다 많이 번 종목 수. */
    public long ahead() {
      return items.stream().filter(item -> item.money().gap().signum() > 0).count();
    }
  }

  /** 흐름 차트. excluded 는 고른 기간보다 늦게 상장해 뺀 종목. */
  public record TrendChart(Map<String, Object> data, List<String> excluded) {}

  /** 수익률 표의 한 칸: 시세 + 배당 + 재투자 = 총수익률. 보이는 값끼리 더해도 맞게 재투자는 뺄셈으로 낸다. */
  public record ReturnCell(
      BigDecimal price,
      BigDecimal payout,
      BigDecimal reinvest,
      BigDecimal total,
      BigDecimal index,
      BigDecimal gap) {

    static ReturnCell of(Split split, BigDecimal total, BigDecimal index) {
      return new ReturnCell(
          split == null ? null : split.pricePct(),
          split == null ? null : split.payoutPct(),
          split == null ? null : total.subtract(split.pricePct()).subtract(split.payoutPct()),
          total,
          index,
          index == null || total == null ? null : total.subtract(index));
    }
  }

  public int resolveMonths(Integer months) {
    return months != null && CHART_MONTHS.contains(months) ? months : DEFAULT_CHART_MONTHS;
  }

  public List<Group> groups(Comparison comparison, String indexLabel) {
    Map<String, List<Item>> byKind =
        comparison.items().stream()
            .collect(Collectors.groupingBy(Item::kind, LinkedHashMap::new, Collectors.toList()));
    return byKind.entrySet().stream()
        .map(entry ->
            new Group(
                entry.getKey(),
                entry.getValue(),
                total(entry.getValue()),
                yearChart(
                    entry.getValue(), comparison.items(), comparison.indexYears(), indexLabel)))
        .toList();
  }

  /** 표의 연도 열. 좁은 화면에서도 최근 해가 먼저 보이게 거꾸로. */
  public List<Integer> years(Comparison comparison) {
    return comparison.items().stream()
        .flatMap(item -> item.years().stream())
        .map(YearReturn::year)
        .distinct()
        .sorted(Comparator.reverseOrder())
        .toList();
  }

  private static YearReturn yearOf(Item item, int year) {
    return item.years().stream().filter(row -> row.year() == year).findFirst().orElse(null);
  }

  /** 연도별 표의 한 종목. years 와 같은 순서이고, 이력이 없는 해는 null. */
  public static List<ReturnCell> yearCells(Item item, List<Integer> years) {
    List<ReturnCell> cells = new ArrayList<>();
    for (int year : years) {
      YearReturn row = yearOf(item, year);
      cells.add(
          row == null ? null : ReturnCell.of(row.split(), row.returnPct(), row.indexReturnPct()));
    }
    return cells;
  }

  /** 기간별 표의 한 종목. 마지막 칸은 상장 후. */
  public static List<ReturnCell> periodCells(Item item, List<Integer> months) {
    List<ReturnCell> cells = new ArrayList<>();
    for (int count : months) {
      cells.add(
          item.periods().stream()
              .filter(row -> row.months() == count)
              .findFirst()
              .map(row -> ReturnCell.of(row.split(), row.returnPct(), row.indexReturnPct()))
              .orElse(null));
    }
    cells.add(ReturnCell.of(item.totalSplit(), item.totalReturnPct(), item.indexTotalReturnPct()));
    return cells;
  }

  public static Money total(List<Item> items) {
    BigDecimal paid = BigDecimal.ZERO;
    BigDecimal sold = BigDecimal.ZERO;
    BigDecimal dividends = BigDecimal.ZERO;
    BigDecimal value = BigDecimal.ZERO;
    BigDecimal indexValue = BigDecimal.ZERO;
    for (Item item : items) {
      paid = paid.add(item.money().paid());
      sold = sold.add(item.money().sold());
      dividends = dividends.add(item.money().dividends());
      value = value.add(item.money().value());
      indexValue = indexValue.add(item.money().indexValue());
    }
    return new Money(List.of(), paid, sold, dividends, value, indexValue);
  }

  /**
   * all 은 화면의 모든 종목 - 종목 색이 그래프마다 바뀌지 않게 그 순서로 색을 정한다. 상장한 해는 지수 막대와 구간이 달라 막대를 비운다 - 그 해는 표에서 같은
   * 구간끼리 견준다.
   */
  static Map<String, Object> yearChart(
      List<Item> items, List<Item> all, List<YearReturn> indexYears, String indexLabel) {
    List<Integer> years =
        items.stream()
            .flatMap(item -> item.years().stream())
            .filter(row -> !row.partial())
            .map(YearReturn::year)
            .distinct()
            .sorted()
            .toList();
    if (years.isEmpty()) {
      return null;
    }
    List<Map<String, Object>> series = new ArrayList<>();
    series.add(
        series(
            indexLabel,
            "bar",
            0,
            years.stream()
                .map(year ->
                    indexYears.stream()
                        .filter(row -> row.year() == year)
                        .findFirst()
                        .map(YearReturn::returnPct)
                        .orElse(null))
                .toList()));
    for (Item item : items) {
      series.add(
          series(
              item.name(),
              "bar",
              all.indexOf(item) + 1,
              years.stream()
                  .map(year -> {
                    YearReturn row = yearOf(item, year);
                    return row == null || row.partial() ? null : row.returnPct();
                  })
                  .toList()));
    }
    return chart(years.stream().map(String::valueOf).toList(), series);
  }

  /** 첫날을 0% 로 맞춘 누적 수익률. 지수 자료가 그 기간을 덮지 못하면 null. */
  public TrendChart trendChart(Comparison comparison, int months, String indexLabel) {
    NavigableMap<LocalDate, BigDecimal> index = byDate(comparison.indexPoints());
    LocalDate base = index.floorKey(comparison.asOf().minusMonths(months));
    if (base == null) {
      return null;
    }
    List<LocalDate> dates = List.copyOf(index.tailMap(base, true).keySet());
    List<Map<String, Object>> series = new ArrayList<>();
    series.add(series(indexLabel, "line", 0, rebased(index, dates)));
    List<String> excluded = new ArrayList<>();
    for (Item item : comparison.items()) {
      NavigableMap<LocalDate, BigDecimal> points = byDate(item.points());
      if (points.floorKey(base) == null) {
        excluded.add(item.name());
      } else {
        series.add(
            series(
                item.name(), "line", comparison.items().indexOf(item) + 1, rebased(points, dates)));
      }
    }
    return new TrendChart(
        chart(dates.stream().map(LocalDate::toString).toList(), series), excluded);
  }

  private static List<BigDecimal> rebased(
      NavigableMap<LocalDate, BigDecimal> points, List<LocalDate> dates) {
    BigDecimal hundred = BigDecimal.valueOf(100);
    BigDecimal first = points.floorEntry(dates.get(0)).getValue();
    return dates.stream()
        .map(date ->
            points
                .floorEntry(date)
                .getValue()
                .multiply(hundred)
                .divide(first, 1, RoundingMode.HALF_UP)
                .subtract(hundred))
        .toList();
  }

  private static NavigableMap<LocalDate, BigDecimal> byDate(List<Point> points) {
    NavigableMap<LocalDate, BigDecimal> result = new TreeMap<>();
    points.forEach(point -> result.put(point.date(), point.value()));
    return result;
  }

  private static Map<String, Object> series(
      String label, String type, int color, List<BigDecimal> values) {
    return Map.of("color", color, "label", label, "type", type, "values", values);
  }

  /** 1억 원을 넣고 배당을 모두 썼을 때의 한 줄(원). 지수 쪽은 같은 날 같은 금액을 팔아 쓴다. */
  public record LivingRow(
      String name, LocalDate startDate, long spent, long monthly, long left, long indexLeft) {}

  /** 지금 1억 원을 넣으면 최근 석 달 수준으로 한 달에 받는 배당. */
  public static long monthlyOfHundredMillion(PayoutChange change) {
    return wonOfHundredMillion(change.monthlyYieldPct());
  }

  /** 위 금액에서 배당소득세(최근 1 년 과세 비율 x 15.4%)를 뺀 값. 과세 비율을 모르면 null. */
  public static Long netMonthlyOfHundredMillion(Item item) {
    if (item.taxableRatioPct() == null) {
      return null;
    }
    double taxable = item.taxableRatioPct().doubleValue() / 100;
    return Math.round(monthlyOfHundredMillion(item.payoutChange()) * (1 - taxable * 0.154));
  }

  /** 자료가 없는 종목은 뺀다. */
  public static List<LivingRow> livingRows(
      List<Item> items, Function<Item, Living> livingOf, LocalDate asOf) {
    return items.stream()
        .filter(item -> livingOf.apply(item) != null)
        .map(item -> {
          Living living = livingOf.apply(item);
          long spent = wonOfHundredMillion(living.spentPct());
          double months = ChronoUnit.DAYS.between(living.startDate(), asOf) * 12 / 365.25;
          return new LivingRow(
              item.name(),
              living.startDate(),
              spent,
              Math.round(spent / Math.max(months, 1)),
              wonOfHundredMillion(living.leftPct()),
              wonOfHundredMillion(living.indexLeftPct()));
        })
        .toList();
  }

  private static long wonOfHundredMillion(BigDecimal pct) {
    return pct.movePointRight(6).setScale(0, RoundingMode.HALF_UP).longValueExact();
  }

  /** stock-charts.ts 의 SeriesChartData. */
  private static Map<String, Object> chart(List<String> labels, List<Map<String, Object>> series) {
    return Map.of("labels", labels, "series", series, "percent", true);
  }
}
