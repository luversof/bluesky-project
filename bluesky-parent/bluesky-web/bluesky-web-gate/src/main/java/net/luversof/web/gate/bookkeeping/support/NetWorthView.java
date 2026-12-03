package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.AssetMonthBalance;

/**
 * 자산 추이: 월말 자산 잔액을 기간 단위 칸으로 묶고 기준통화로 환산한다. 칸 값은 그 칸 마지막 달의 잔액(흐름이 아니라 시점 값).
 *
 * <p>플러스 잔액은 자산 종류별로 쌓고, 마이너스 잔액(카드 · 대출 등)은 부채 하나로 아래에 쌓는다. 자산별 표는 자산 통화 그대로.
 */
public final class NetWorthView {

  private NetWorthView() {}

  /** 한 칸: 종류별 플러스 합, 부채(마이너스 합), 순자산. 기준통화. */
  public record Point(
      String label, Map<AssetKind, BigDecimal> byKind, BigDecimal liabilities, BigDecimal net) {}

  /** 자산 하나의 기간 시작(시작 달 바로 앞 달 끝) · 끝 잔액. 자산 통화. */
  public record AssetRow(Asset asset, BigDecimal start, BigDecimal end) {

    public BigDecimal change() {
      return end.subtract(start);
    }
  }

  /**
   * @param assets 기간 끝 플러스 합(기준통화)
   * @param liabilities 기간 끝 마이너스 합(기준통화, 0 이하)
   * @param netStart 시작 달 바로 앞 달 끝 순자산
   * @param missing 환율이 없어 뺀 "USD 2026-11" 들
   */
  public record Result(
      List<Point> points,
      List<AssetRow> rows,
      BigDecimal assets,
      BigDecimal liabilities,
      BigDecimal net,
      BigDecimal netStart,
      List<String> missing) {

    public BigDecimal netChange() {
      return net.subtract(netStart);
    }
  }

  /**
   * 어느 자산이든 월말 잔액이 앞 달과 달라진 첫 달(= 첫 내역이 있는 달). 시작 잔액만 있고 바뀐 적이 없으면 null. "전체" 기간의 시작으로 쓴다 - 시작 잔액이
   * 있는 자산은 모든 달에 0 이 아닌 잔액이 있어 "0 이 아닌 첫 달" 로는 줄지 않는다.
   */
  public static YearMonth firstChange(List<AssetMonthBalance> balances) {
    var byAsset = new HashMap<UUID, TreeMap<YearMonth, BigDecimal>>();
    balances.forEach(b ->
        byAsset.computeIfAbsent(b.assetId(), k -> new TreeMap<>()).put(b.month(), b.balance()));
    YearMonth first = null;
    for (var months : byAsset.values()) {
      BigDecimal prev = null;
      for (var e : months.entrySet()) {
        if (prev != null && prev.compareTo(e.getValue()) != 0) {
          if (first == null || e.getKey().isBefore(first)) {
            first = e.getKey();
          }
          break;
        }
        prev = e.getValue();
      }
    }
    return first;
  }

  /**
   * @param balances 시작 달 바로 앞 달부터 끝 달까지의 월말 잔액
   * @param assets 가계부의 모든 자산(숨긴 것 포함)
   * @param rates 달 → 통화 → 기준통화 rate
   */
  public static Result of(
      List<AssetMonthBalance> balances,
      List<Asset> assets,
      String base,
      Map<YearMonth, Map<String, BigDecimal>> rates,
      Period period) {
    Map<UUID, Asset> byId = new LinkedHashMap<>();
    // 체크카드는 순자산에 넣지 않는다(AssetKind.inNetWorth)
    assets.stream().filter(a -> a.kind().inNetWorth()).forEach(a -> byId.put(a.id(), a));
    var at = new HashMap<String, BigDecimal>(); // 달|자산 → 잔액
    balances.forEach(b -> at.put(b.month() + "|" + b.assetId(), b.balance()));
    var missing = new TreeSet<String>();

    // 칸마다 그 칸의 마지막 달
    var lastOfBucket = new LinkedHashMap<String, YearMonth>();
    for (var m = period.start(); !m.isAfter(period.end()); m = m.plusMonths(1)) {
      lastOfBucket.put(period.bucket(m), m);
    }
    var points = new ArrayList<Point>();
    lastOfBucket.forEach((label, month) -> {
      var byKind = new EnumMap<AssetKind, BigDecimal>(AssetKind.class);
      var liabilities = BigDecimal.ZERO;
      for (var a : byId.values()) {
        var v = converted(at.get(month + "|" + a.id()), a, base, rates, month, missing);
        if (v.signum() > 0) {
          byKind.merge(a.kind(), v, BigDecimal::add);
        } else {
          liabilities = liabilities.add(v);
        }
      }
      var net = byKind.values().stream().reduce(liabilities, BigDecimal::add);
      points.add(new Point(label, byKind, liabilities, net));
    });

    var before = period.start().minusMonths(1);
    var rows = new ArrayList<AssetRow>();
    var netStart = BigDecimal.ZERO;
    for (var a : byId.values()) {
      var start = at.getOrDefault(before + "|" + a.id(), BigDecimal.ZERO);
      var end = at.getOrDefault(period.end() + "|" + a.id(), BigDecimal.ZERO);
      netStart = netStart.add(converted(start, a, base, rates, before, missing));
      if (start.signum() != 0 || end.signum() != 0) {
        rows.add(new AssetRow(a, start, end));
      }
    }
    var last = points.get(points.size() - 1);
    var positive = last.byKind().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    return new Result(
        points, rows, positive, last.liabilities(), last.net(), netStart, List.copyOf(missing));
  }

  private static BigDecimal converted(
      BigDecimal balance,
      Asset asset,
      String base,
      Map<YearMonth, Map<String, BigDecimal>> rates,
      YearMonth month,
      Set<String> missing) {
    if (balance == null || balance.signum() == 0) {
      return BigDecimal.ZERO;
    }
    var v = FxView.toBase(balance, asset.currency(), base, rates.getOrDefault(month, Map.of()));
    if (v == null) {
      missing.add(asset.currency() + " " + month);
      return BigDecimal.ZERO;
    }
    return v;
  }

  /** 차트 JSON: 종류별 막대(위) · 부채 막대(아래)를 쌓고 순자산 선. 이름은 화면이 넘긴다. */
  public static String chartJson(
      List<Point> points,
      Map<AssetKind, String> kindLabels,
      String liabilityLabel,
      String netLabel) {
    var labels = new ArrayList<String>();
    points.forEach(p -> labels.add(StatsView.jsonString(p.label())));
    var series = new ArrayList<String>();
    for (var kind : AssetKind.values()) {
      if (points.stream().anyMatch(p -> p.byKind().containsKey(kind))) {
        series.add(
            series(
                kindLabels.get(kind),
                points.stream().map(p -> p.byKind().getOrDefault(kind, BigDecimal.ZERO)).toList(),
                "bar"));
      }
    }
    if (points.stream().anyMatch(p -> p.liabilities().signum() != 0)) {
      series.add(series(liabilityLabel, points.stream().map(Point::liabilities).toList(), "bar"));
    }
    series.add(series(netLabel, points.stream().map(Point::net).toList(), "line"));
    return "{\"stacked\":true,\"labels\":["
        + String.join(",", labels)
        + "],\"series\":["
        + String.join(",", series)
        + "]}";
  }

  /** 자산 하나의 칸별 잔액(그 칸 마지막 달 끝, 자산 통화). Point.net 에 담는다. */
  public static List<Point> assetPoints(
      List<AssetMonthBalance> balances, UUID assetId, Period period) {
    var at = new HashMap<YearMonth, BigDecimal>();
    balances.stream()
        .filter(b -> b.assetId().equals(assetId))
        .forEach(b -> at.put(b.month(), b.balance()));
    var lastOfBucket = new LinkedHashMap<String, YearMonth>();
    for (var m = period.start(); !m.isAfter(period.end()); m = m.plusMonths(1)) {
      lastOfBucket.put(period.bucket(m), m);
    }
    var points = new ArrayList<Point>();
    lastOfBucket.forEach((label, month) ->
        points.add(
            new Point(label, Map.of(), BigDecimal.ZERO, at.getOrDefault(month, BigDecimal.ZERO))));
    return points;
  }

  /** 순자산 선 하나(개요). */
  public static String lineJson(List<Point> points, String label) {
    var labels = points.stream().map(p -> StatsView.jsonString(p.label())).toList();
    return "{\"labels\":["
        + String.join(",", labels)
        + "],\"series\":["
        + series(label, points.stream().map(Point::net).toList(), "line")
        + "]}";
  }

  private static String series(String label, List<BigDecimal> values, String type) {
    var numbers = values.stream().map(v -> v.stripTrailingZeros().toPlainString()).toList();
    return "{\"label\":"
        + StatsView.jsonString(label)
        + ",\"type\":\""
        + type
        + "\",\"dashed\":false,\"values\":["
        + String.join(",", numbers)
        + "]}";
  }
}
