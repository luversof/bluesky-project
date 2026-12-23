package net.luversof.web.gate.stock.util;

import static net.luversof.web.gate.stock.util.StockAmountUtil.nz;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntFunction;

import net.luversof.web.gate.stock.constant.TradeType;
import net.luversof.web.gate.stock.dto.response.DividendResponse;
import net.luversof.web.gate.stock.dto.response.HoldingsSnapshotItem;
import net.luversof.web.gate.stock.dto.response.TradeResponse;

/**
 * 연도 x (계좌 | 종목) 손익.
 *
 * <p>자산 성장에는 연도별 합계와 기간 하나의 종목별 기여가 따로 있어 "어느 계좌 · 종목이 어느 해에 벌고 잃었나" 를 볼 곳이 없었다(2026-12-23 사용자 요청).
 *
 * <p>손익 = 평가 변동 + 실현 손익 + 배당(세후). {@link StockContributionUtil} 과 같은 쪼갬이라 해마다 더하면 연도별 성과의 손익과 같다.
 */
public final class YearlyProfitFlowUtil {

  private YearlyProfitFlowUtil() {}

  /** 한 해의 손익. */
  public record Cell(BigDecimal unrealizedDelta, BigDecimal realizedProfit, BigDecimal dividend) {

    static final Cell ZERO = new Cell(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

    public BigDecimal total() {
      return unrealizedDelta.add(realizedProfit).add(dividend);
    }

    Cell plus(Cell other) {
      return new Cell(
          unrealizedDelta.add(other.unrealizedDelta),
          realizedProfit.add(other.realizedProfit),
          dividend.add(other.dividend));
    }
  }

  /** 어느 해 · 어느 계좌 · 어느 종목에서 난 손익 한 조각. */
  public record Entry(int year, UUID accountId, UUID stockItemId, Cell cell) {}

  /**
   * @param id 접힌 줄과 합계 줄은 null
   * @param cells {@link Flow#years()} 와 같은 순서
   */
  public record Row(UUID id, String name, List<Cell> cells) {

    public Cell sum() {
      return cells.stream().reduce(Cell.ZERO, Cell::plus);
    }

    /** 해마다의 크기를 더한 값. 크게 벌고 크게 잃어 합이 0 인 줄을 작은 줄로 보지 않는다. */
    BigDecimal movement() {
      return cells.stream()
          .map(cell -> cell.total().abs())
          .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }

  /**
   * @param years 손익이 있던 해만, 오래된 해부터
   * @param rows 합계가 큰 순
   */
  public record Flow(List<Integer> years, List<Row> rows) {

    public Row total() {
      return merge(null, rows, years.size());
    }

    /** 움직임이 큰 {@code limit} 줄만 두고 나머지를 맨 아래 한 줄(id 없음)로 합친다. 한 줄만 접힐 때는 접지 않는다. */
    public Flow fold(int limit, IntFunction<String> othersLabel) {
      if (rows.size() <= limit + 1) {
        return this;
      }
      List<Row> ranked = new ArrayList<>(rows);
      ranked.sort(Comparator.comparing(Row::movement).reversed());
      List<Row> hidden = ranked.subList(limit, ranked.size());
      List<Row> result = new ArrayList<>(rows);
      result.removeAll(hidden);
      result.add(merge(othersLabel.apply(hidden.size()), hidden, years.size()));
      return new Flow(years, result);
    }

    /** 쌓은 막대 차트 데이터(stock-charts.ts SeriesChartData). 접힌 줄은 공통 "기타" 색이다. */
    public Map<String, Object> chart() {
      List<Map<String, Object>> series = new ArrayList<>();
      for (int i = 0; i < rows.size(); i++) {
        Row row = rows.get(i);
        series.add(
            Map.of(
                "label",
                row.name(),
                "type",
                "bar",
                "color",
                row.id() == null ? OTHERS_COLOR : i,
                "values",
                row.cells().stream().map(Cell::total).toList()));
      }
      return Map.of(
          "labels",
          years.stream().map(String::valueOf).toList(),
          "series",
          series,
          "stacked",
          true);
    }
  }

  /** stock-charts.ts 의 OTHERS_INDEX. */
  private static final int OTHERS_COLOR = 9;

  private static Row merge(String name, List<Row> rows, int size) {
    List<Cell> cells = new ArrayList<>();
    for (int i = 0; i < size; i++) {
      int index = i;
      cells.add(rows.stream().map(row -> row.cells().get(index)).reduce(Cell.ZERO, Cell::plus));
    }
    return new Row(null, name, cells);
  }

  /** 해마다 보유 평가를 찍을 날: 지난해들은 12-31, 올해는 오늘. */
  public static List<LocalDate> yearEnds(int firstYear, LocalDate today) {
    List<LocalDate> result = new ArrayList<>();
    for (int year = firstYear; year < today.getYear(); year++) {
      result.add(LocalDate.of(year, 12, 31));
    }
    result.add(today);
    return result;
  }

  /**
   * @param yearEnds {@link #yearEnds}
   * @param snapshots 계좌 -> (날짜 -> 보유). 보유 응답에는 계좌가 없어 계좌마다 따로 받는다.
   */
  public static List<Entry> entries(
      List<LocalDate> yearEnds,
      Map<UUID, Map<String, List<HoldingsSnapshotItem>>> snapshots,
      List<TradeResponse> trades,
      List<DividendResponse> dividends,
      ZoneId zone) {
    List<Entry> entries = new ArrayList<>();
    snapshots.forEach((accountId, byDate) -> {
      Map<UUID, BigDecimal> before = Map.of();
      for (LocalDate end : yearEnds) {
        Map<UUID, BigDecimal> now = new LinkedHashMap<>();
        for (HoldingsSnapshotItem item : byDate.getOrDefault(end.toString(), List.of())) {
          now.merge(item.stockItemId(), nz(item.unrealizedProfit()), BigDecimal::add);
        }
        for (var held : now.entrySet()) {
          add(entries, end.getYear(), accountId, held.getKey(), held.getValue(), null, null);
        }
        // 지난해 말의 평가손익은 올해 몫이 아니다. 다 판 종목은 여기서 빠진 만큼이 실현 손익으로 옮겨 간다.
        for (var held : before.entrySet()) {
          add(
              entries,
              end.getYear(),
              accountId,
              held.getKey(),
              held.getValue().negate(),
              null,
              null);
        }
        before = now;
      }
    });
    for (TradeResponse trade : trades) {
      if (trade.type() == TradeType.SELL && trade.tradeDate() != null) {
        add(
            entries,
            StockZoneUtil.recordedDate(trade.tradeDate(), zone).getYear(),
            trade.accountId(),
            trade.stockItemId(),
            null,
            trade.realizedProfit(),
            null);
      }
    }
    for (DividendResponse dividend : dividends) {
      if (dividend.payDate() != null) {
        add(
            entries,
            StockZoneUtil.recordedDate(dividend.payDate(), zone).getYear(),
            dividend.accountId(),
            dividend.stockItemId(),
            null,
            null,
            dividend.netAmount());
      }
    }
    return entries;
  }

  private static void add(
      List<Entry> entries,
      int year,
      UUID accountId,
      UUID stockItemId,
      BigDecimal unrealized,
      BigDecimal realized,
      BigDecimal dividend) {
    entries.add(
        new Entry(
            year, accountId, stockItemId, new Cell(nz(unrealized), nz(realized), nz(dividend))));
  }

  /**
   * @param key 줄을 가르는 기준({@code Entry::accountId} 또는 {@code Entry::stockItemId})
   */
  public static Flow flow(List<Entry> entries, Function<Entry, UUID> key, Map<UUID, String> names) {
    Map<UUID, Map<Integer, Cell>> sums = new LinkedHashMap<>();
    for (Entry entry : entries) {
      sums.computeIfAbsent(key.apply(entry), id -> new LinkedHashMap<>())
          .merge(entry.year(), entry.cell(), Cell::plus);
    }
    TreeSet<Integer> years = new TreeSet<>();
    sums.values()
        .forEach(byYear ->
            byYear.forEach((year, cell) -> {
              if (moved(cell)) {
                years.add(year);
              }
            }));
    List<Row> rows = new ArrayList<>();
    sums.forEach((id, byYear) -> {
      if (byYear.values().stream().anyMatch(YearlyProfitFlowUtil::moved)) {
        rows.add(
            new Row(
                id,
                names.getOrDefault(id, "-"),
                years.stream().map(year -> byYear.getOrDefault(year, Cell.ZERO)).toList()));
      }
    });
    rows.sort(
        Comparator.comparing((Row row) -> row.sum().total()).reversed().thenComparing(Row::name));
    return new Flow(List.copyOf(years), rows);
  }

  private static boolean moved(Cell cell) {
    return cell.unrealizedDelta().signum() != 0
        || cell.realizedProfit().signum() != 0
        || cell.dividend().signum() != 0;
  }
}
