package net.luversof.web.gate.stock.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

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

/** 지수 비교 화면의 묶음 · 차트 자료. */
@Component
public class IndexComparisonViewSupport {

  /** 흐름 차트에서 고를 수 있는 기간(개월). */
  public static final List<Integer> CHART_MONTHS = List.of(6, 12, 24, 36, 60);

  /** 기간별 표의 열. API 의 PERIOD_MONTHS 와 같은 기간이고, 줄을 세우는 12개월을 이름 바로 옆에 둔다(휴대폰 폭에서 화면 밖이었다). */
  public static final List<Integer> PERIOD_MONTHS = List.of(12, 1, 3, 6, 24, 36, 60, 120);

  private static final int DEFAULT_CHART_MONTHS = 12;

  /** 개별 주식의 종류 코드. */
  public static final String KIND_STOCK = "STOCK";

  /** 한 갈래(커버드콜 · 리츠 · 개별 주식)의 합계. */
  public record Group(String kind, List<Item> items, Money total) {

    /** 지수에 투자한 것보다 많이 번 종목 수. */
    public long ahead() {
      return items.stream().filter(item -> item.money().gap().signum() > 0).count();
    }
  }

  /**
   * 배당이 코스피200 과의 차이를 얼마나 바꾸는지 한 줄. 배당 제외 차이 + 받은 배당 - 지수의 배당 = 배당 포함 차이.
   *
   * @param stockItemId 종목 상세로 잇는 식별자, 갈래 합계면 null
   * @param label 종목 이름 또는 갈래 코드
   * @param indexGain 지수를 샀다면 배당 덕에 더 벌었을 돈(배당을 더한 지수 손익 - 뺀 지수 손익)
   */
  public record DividendEffect(
      UUID stockItemId,
      String label,
      BigDecimal paid,
      BigDecimal withoutGap,
      BigDecimal dividends,
      BigDecimal indexGain,
      BigDecimal withGap) {

    static DividendEffect of(UUID stockItemId, String label, Money included, Money excluded) {
      return new DividendEffect(
          stockItemId,
          label,
          included.paid(),
          excluded.gap(),
          included.dividends(),
          included.indexProfit().subtract(excluded.indexProfit()),
          included.gap());
    }

    public BigDecimal change() {
      return withGap.subtract(withoutGap);
    }
  }

  /** 배당 효과 표. total 은 맨 아래 전체 줄. */
  public record DividendEffectTable(
      List<DividendEffect> items, List<DividendEffect> groups, DividendEffect total) {}

  /** 흐름 차트. data 는 지수로 된 원값이고 산 날은 화면에서 옮긴다. starts 는 기간(개월) 단추가 옮겨 갈 산 날 - 자료가 모자란 기간은 뺀다. */
  public record TrendChart(
      Map<String, Object> data, LocalDate start, Map<Integer, LocalDate> starts) {}

  /**
   * 수익률 표의 한 칸: 시세 + 배당 + 재투자 = 총수익률. 보이는 값끼리 더해도 맞게 재투자는 뺄셈으로 낸다. partial 은 상장한 해라 그해 전체가 아닌 칸.
   */
  public record ReturnCell(
      BigDecimal price,
      BigDecimal payout,
      BigDecimal reinvest,
      BigDecimal total,
      BigDecimal index,
      BigDecimal gap,
      boolean partial) {

    static ReturnCell of(Split split, BigDecimal total, BigDecimal index, boolean partial) {
      return new ReturnCell(
          split == null ? null : split.pricePct(),
          split == null ? null : split.payoutPct(),
          split == null ? null : total.subtract(split.pricePct()).subtract(split.payoutPct()),
          total,
          index,
          index == null || total == null ? null : total.subtract(index),
          partial);
    }
  }

  /** 배당을 더한 비교와 뺀 비교를 나란히. 어느 한쪽이라도 없거나 기준일이 다르면 null(다른 날의 값끼리는 견줄 수 없다). */
  public DividendEffectTable dividendEffect(
      Comparison included,
      Comparison excluded,
      List<Item> includedItems,
      List<Item> excludedItems) {
    if (included == null
        || included.asOf() == null
        || excluded == null
        || !included.asOf().equals(excluded.asOf())) {
      return null;
    }
    Map<String, Money> excludedMoney =
        excludedItems.stream().collect(Collectors.toMap(Item::symbol, Item::money));
    // 한쪽에만 있는 종목(지수 시세가 늦게 시작해 한쪽만 견줄 수 있을 때)은 빼야 줄과 합계가 맞는다
    List<Item> both =
        includedItems.stream().filter(item -> excludedMoney.containsKey(item.symbol())).toList();
    Set<String> symbols = both.stream().map(Item::symbol).collect(Collectors.toSet());
    List<Item> excludedBoth =
        excludedItems.stream().filter(item -> symbols.contains(item.symbol())).toList();
    Map<String, Money> excludedTotals =
        groups(excludedBoth).stream().collect(Collectors.toMap(Group::kind, Group::total));
    return new DividendEffectTable(
        both.stream()
            .map(item ->
                DividendEffect.of(
                    item.stockItemId(),
                    item.name(),
                    item.money(),
                    excludedMoney.get(item.symbol())))
            .toList(),
        groups(both).stream()
            .map(group ->
                DividendEffect.of(
                    null, group.kind(), group.total(), excludedTotals.get(group.kind())))
            .toList(),
        DividendEffect.of(null, null, total(both), total(excludedBoth)));
  }

  /** 배당을 뺀 지수 시세가 더한 쪽보다 늦게 시작하면 그 첫날(시세 갱신이 앞을 채우기 전). 같은 구간이면 null. */
  public static LocalDate excludedSince(Comparison included, Comparison excluded) {
    if (included == null
        || excluded == null
        || included.indexPoints().isEmpty()
        || excluded.indexPoints().isEmpty()) {
      return null;
    }
    LocalDate since = excluded.indexPoints().get(0).date();
    return since.isAfter(included.indexPoints().get(0).date()) ? since : null;
  }

  /** 산 돈을 견줄 종목: 월배당 ETF 와, 지수로 샀다면 얼마였을지 셀 수 있는 그 밖의 보유 종목. */
  public static List<Item> moneyItems(Comparison comparison, List<Item> stocks) {
    return comparison == null || comparison.asOf() == null
        ? List.of()
        : Stream.concat(
                comparison.items().stream(),
                stocks.stream()
                    .filter(item -> item.money() != null && item.money().indexValue() != null))
            .toList();
  }

  /**
   * 내 종목 대신 살 수 있었던 것 한 줄.
   *
   * @param kind 갈래 코드. 코스피200 줄은 null
   * @param profits 묶음(전체, 갈래들)마다 그걸 샀다면 냈을 손익. 묶음에 첫 매수 때 시세가 없던 종목이 있으면 null
   */
  public record AlternativeRow(String name, String kind, List<BigDecimal> profits) {}

  /** 코스피200 과 시장 ETF 를, 첫 묶음의 손익이 높은 것부터. 셀 수 없는 것은 다음 묶음으로 줄 세워 뒤에 둔다. */
  public static List<AlternativeRow> alternatives(
      Comparison comparison, List<List<Item>> columns, String indexLabel) {
    if (comparison.alternatives().isEmpty()) {
      return List.of();
    }
    List<AlternativeRow> rows = new ArrayList<>();
    rows.add(
        new AlternativeRow(
            indexLabel, null, columns.stream().map(items -> total(items).indexProfit()).toList()));
    for (Alternative alternative : comparison.alternatives()) {
      List<BigDecimal> profits = new ArrayList<>();
      for (List<Item> items : columns) {
        profits.add(profitIn(alternative, items));
      }
      if (profits.stream().anyMatch(Objects::nonNull)) {
        rows.add(new AlternativeRow(alternative.name(), alternative.kind(), profits));
      }
    }
    Comparator<AlternativeRow> best = (a, b) -> 0;
    for (int i = 0; i < columns.size(); i++) {
      int column = i;
      best =
          best.thenComparing(
              row -> row.profits().get(column), Comparator.nullsLast(Comparator.reverseOrder()));
    }
    rows.sort(best);
    return rows;
  }

  private static BigDecimal profitIn(Alternative alternative, List<Item> items) {
    BigDecimal value = BigDecimal.ZERO;
    for (Item item : items) {
      BigDecimal there = alternative.values().get(item.stockItemId());
      if (there == null) {
        return null;
      }
      value = value.add(there);
    }
    Money mine = total(items);
    return value.add(mine.sold()).add(mine.dividends()).subtract(mine.paid());
  }

  /** 견줄 상대(markets)에 개별 주식을 더한다. 최근 1 년 수익률이 높은 것부터. 월배당 목록 밖의 보유 ETF 는 시장 ETF 와 겹쳐 뺀다. */
  public static Comparison withStocks(Comparison comparison, List<Item> stocks) {
    if (comparison == null) {
      return null;
    }
    List<Item> markets = new ArrayList<>(comparison.markets());
    stocks.stream()
        .filter(item -> KIND_STOCK.equals(item.kind()))
        .sorted(
            Comparator.comparing(
                IndexComparisonViewSupport::yearReturn,
                Comparator.nullsLast(Comparator.reverseOrder())))
        .forEach(markets::add);
    return new Comparison(
        comparison.asOf(),
        comparison.indexYears(),
        comparison.indexPoints(),
        comparison.moneyPoints(),
        comparison.items(),
        comparison.others(),
        markets,
        comparison.alternatives());
  }

  private static BigDecimal yearReturn(Item item) {
    return yearPeriods(Stream.of(item)).findFirst().map(PeriodReturn::returnPct).orElse(null);
  }

  /** 최근 1 년 사이 고점에서 가장 크게 떨어진 폭. 1 년이 안 된 종목은 null. */
  public static BigDecimal yearDrawdown(Item item) {
    return yearPeriods(Stream.of(item))
        .map(PeriodReturn::drawdownPct)
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(null);
  }

  /** 같은 1 년의 지수. 종목마다 같은 값이 실려 온다. */
  public static BigDecimal indexYearDrawdown(Comparison comparison) {
    return yearPeriods(comparison.items().stream())
        .map(PeriodReturn::indexDrawdownPct)
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(null);
  }

  private static Stream<PeriodReturn> yearPeriods(Stream<Item> items) {
    return items.flatMap(item -> item.periods().stream()).filter(period -> period.months() == 12);
  }

  /** 가진 개별 주식. */
  private static boolean heldStock(Item item) {
    return KIND_STOCK.equals(item.kind()) && item.money() != null;
  }

  public List<Group> groups(List<Item> items) {
    Map<String, List<Item>> byKind =
        items.stream()
            .collect(Collectors.groupingBy(Item::kind, LinkedHashMap::new, Collectors.toList()));
    return byKind.entrySet().stream()
        .map(entry -> new Group(entry.getKey(), entry.getValue(), total(entry.getValue())))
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
          row == null
              ? null
              : ReturnCell.of(row.split(), row.returnPct(), row.indexReturnPct(), row.partial()));
    }
    return cells;
  }

  /** 수익률 표의 처음 차례: 그 열의 수익률이 높은 것부터. 값이 없는 종목은 맨 뒤, 같으면 넘겨받은 차례. */
  public static List<Item> bestFirst(
      List<Item> items, Function<Item, List<ReturnCell>> cellsOf, int column) {
    return bestFirst(
        items,
        item -> {
          ReturnCell cell = cellsOf.apply(item).get(column);
          return cell == null ? null : cell.total();
        });
  }

  /** 큰 값부터. 모르는 값은 맨 뒤. */
  public static List<Item> bestFirst(List<Item> items, Function<Item, BigDecimal> value) {
    return items.stream()
        .sorted(Comparator.comparing(value, Comparator.nullsLast(Comparator.reverseOrder())))
        .toList();
  }

  /** 기간별 표의 한 종목. 마지막 칸은 상장 후. */
  public static List<ReturnCell> periodCells(Item item, List<Integer> months) {
    List<ReturnCell> cells = new ArrayList<>();
    for (int count : months) {
      cells.add(
          item.periods().stream()
              .filter(row -> row.months() == count)
              .findFirst()
              .map(row -> ReturnCell.of(row.split(), row.returnPct(), row.indexReturnPct(), false))
              .orElse(null));
    }
    cells.add(
        ReturnCell.of(item.totalSplit(), item.totalReturnPct(), item.indexTotalReturnPct(), false));
    return cells;
  }

  /** 연도별 표의 지수 줄. years 와 같은 순서. 지수 자료가 해 중간에 시작한 해는 한 해의 값이 아니라 비운다. */
  public static List<BigDecimal> indexYearCells(Comparison comparison, List<Integer> years) {
    List<BigDecimal> cells = new ArrayList<>();
    for (int year : years) {
      cells.add(
          comparison.indexYears().stream()
              .filter(row -> row.year() == year && !row.partial())
              .findFirst()
              .map(YearReturn::returnPct)
              .orElse(null));
    }
    return cells;
  }

  /** 기간별 표의 지수 줄. 지수의 기간 수익률은 종목마다 같은 값이 실려 온다. 상장 후 칸은 종목마다 시작일이 달라 하나로 적을 수 없다(null). */
  public static List<BigDecimal> indexPeriodCells(Comparison comparison, List<Integer> months) {
    List<BigDecimal> cells = new ArrayList<>();
    for (int count : months) {
      cells.add(
          comparison.items().stream()
              .flatMap(item -> item.periods().stream())
              .filter(row -> row.months() == count && row.indexReturnPct() != null)
              .findFirst()
              .map(PeriodReturn::indexReturnPct)
              .orElse(null));
    }
    cells.add(null);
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
    return new Money(List.of(), paid, sold, dividends, value, indexValue, null, null);
  }

  /** 종목마다 내 손익과 지수를 샀을 때의 손익을 가로 막대 둘로. 투자 규모가 다른 종목을 함께 보게 산 금액 대비 % 로 그린다. 맨 위는 전체. */
  public static Map<String, Object> moneyChart(
      List<Item> items, String totalLabel, String mineLabel, String indexLabel) {
    List<String> labels = new ArrayList<>();
    List<Money> rows = new ArrayList<>();
    if (items.size() > 1) {
      labels.add(totalLabel);
      rows.add(total(items));
    }
    for (Item item : items) {
      labels.add(item.name());
      rows.add(item.money());
    }
    return Map.of(
        "labels",
        labels,
        "series",
        List.of(
            series(mineLabel, "bar", 1, ofPaid(rows, Money::profit)),
            series(indexLabel, "bar", 0, ofPaid(rows, Money::indexProfit))),
        "percent",
        true,
        "horizontal",
        true);
  }

  /** 내 손익과 지수를 샀을 때의 손익을 주마다, 그 차이는 아래 칸에(두 선이 붙어 차이가 안 읽혔다). 한 주뿐이면 선이 안 되어 null. */
  public static Map<String, Object> moneyFlow(
      Comparison comparison,
      Comparison other,
      String mineLabel,
      String indexLabel,
      String otherLabel,
      String gapLabel) {
    List<MoneyPoint> points = comparison.moneyPoints();
    if (points == null || points.size() < 2) {
      return null;
    }
    List<Map<String, Object>> series = new ArrayList<>();
    series.add(series(mineLabel, "line", 1, points.stream().map(MoneyPoint::profit).toList()));
    series.add(
        series(indexLabel, "line", 0, points.stream().map(MoneyPoint::indexProfit).toList()));
    if (other != null && other.moneyPoints() != null && !other.moneyPoints().isEmpty()) {
      Map<LocalDate, MoneyPoint> otherByDate =
          other.moneyPoints().stream()
              .collect(Collectors.toMap(MoneyPoint::date, Function.identity()));
      series.add(dashed(mineLabel, otherLabel, 1, points, otherByDate, MoneyPoint::profit));
      series.add(dashed(indexLabel, otherLabel, 0, points, otherByDate, MoneyPoint::indexProfit));
    }
    series.add(
        series(
            gapLabel,
            "line",
            2,
            points.stream().map(point -> point.profit().subtract(point.indexProfit())).toList()));
    return Map.of(
        "labels",
        points.stream().map(point -> point.date().toString()).toList(),
        "series",
        series,
        "lower",
        series.size() - 1);
  }

  /** 같은 색의 점선. points 의 날짜에 맞추고 그날 값이 없으면 비운다. */
  private static Map<String, Object> dashed(
      String label,
      String otherLabel,
      int color,
      List<MoneyPoint> points,
      Map<LocalDate, MoneyPoint> otherByDate,
      Function<MoneyPoint, BigDecimal> amount) {
    return Map.of(
        "color",
        color,
        "dashed",
        true,
        "label",
        label + " (" + otherLabel + ")",
        "type",
        "line",
        "values",
        points.stream()
            .map(point -> otherByDate.get(point.date()))
            .map(point -> point == null ? null : amount.apply(point))
            .toList());
  }

  private static List<BigDecimal> ofPaid(List<Money> rows, Function<Money, BigDecimal> amount) {
    return rows.stream()
        .map(row ->
            row.paid().signum() <= 0
                ? null
                : amount.apply(row).movePointRight(2).divide(row.paid(), 1, RoundingMode.HALF_UP))
        .toList();
  }

  /** 가장 긴 기간만큼의 지수와 종목 값(상장 전은 null). 가장 짧은 기간도 덮지 못하면 null. */
  public TrendChart trendChart(
      Comparison comparison, String indexLabel, BiFunction<String, Integer, String> marketLabel) {
    NavigableMap<LocalDate, BigDecimal> index = byDate(comparison.indexPoints());
    Map<Integer, LocalDate> starts = new LinkedHashMap<>();
    for (int months : CHART_MONTHS) {
      LocalDate start = index.floorKey(comparison.asOf().minusMonths(months));
      if (start != null) {
        starts.put(months, start);
      }
    }
    if (starts.isEmpty()) {
      return null;
    }
    List<LocalDate> dates =
        List.copyOf(index.tailMap(Collections.min(starts.values()), true).keySet());
    List<Map<String, Object>> series = new ArrayList<>();
    series.add(series(indexLabel, "line", 0, valuesOn(index, dates)));
    List<Item> held =
        Stream.concat(
                comparison.items().stream(),
                comparison.markets().stream().filter(IndexComparisonViewSupport::heldStock))
            .toList();
    for (Item item : held) {
      series.add(
          series(item.name(), "line", series.size(), valuesOn(byDate(item.points()), dates)));
    }
    // 보유하지 않은 종목은 점선이고 처음에는 꺼 둔다. 색은 지수(0)를 빼고 밝은 여덟 색을 돌려 쓴다(10 번부터는 어두워 다크에서 묻힌다)
    for (int i = 0; i < comparison.others().size(); i++) {
      series.add(offSeries(comparison.others().get(i), i, dates, ""));
    }
    // 시장 ETF 는 묶음마다 범례의 접힌 목록 하나에 둔다
    Map<String, List<Item>> markets =
        comparison.markets().stream()
            .filter(item -> !heldStock(item))
            .collect(Collectors.groupingBy(Item::kind, LinkedHashMap::new, Collectors.toList()));
    markets.forEach((kind, items) -> {
      for (int i = 0; i < items.size(); i++) {
        series.add(offSeries(items.get(i), i, dates, marketLabel.apply(kind, items.size())));
      }
    });
    LocalDate start = starts.getOrDefault(DEFAULT_CHART_MONTHS, dates.get(0));
    return new TrendChart(
        Map.of(
            "labels",
            dates.stream().map(LocalDate::toString).toList(),
            "series",
            series,
            "percent",
            true,
            "rebase",
            start.toString()),
        start,
        starts);
  }

  /** 처음에는 꺼 둔 점선. group 이 비면 범례의 "보유하지 않은 ETF" 목록에 든다. */
  private static Map<String, Object> offSeries(
      Item item, int order, List<LocalDate> dates, String group) {
    return Map.of(
        "color",
        1 + order % 8,
        "dashed",
        true,
        // 색이 한 바퀴 돌면 더 잘게 끊어 앞의 같은 색 선과 가린다
        "dotted",
        order >= 8,
        "group",
        group,
        "label",
        item.name(),
        "off",
        true,
        "type",
        "line",
        "values",
        valuesOn(byDate(item.points()), dates));
  }

  private static List<BigDecimal> valuesOn(
      NavigableMap<LocalDate, BigDecimal> points, List<LocalDate> dates) {
    return dates.stream()
        .map(points::floorEntry)
        .map(entry -> entry == null ? null : entry.getValue())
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

  private static long wonOfHundredMillion(BigDecimal pct) {
    return pct.movePointRight(6).setScale(0, RoundingMode.HALF_UP).longValueExact();
  }
}
