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
import java.util.TreeSet;
import java.util.UUID;

import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset;
import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.AssetMonthBalance;

/**
 * 자산 현황: 월말 자산 잔액을 기간 단위 칸으로 묶고 기준통화로 환산한다. 칸 값은 그 칸 마지막 달의 잔액(흐름이 아니라 시점 값).
 *
 * <p>플러스 잔액은 자산 종류별로 쌓고, 마이너스 잔액(대출 등)은 부채 하나로 아래에 쌓는다. 카드는 넣지 않는다(AssetKind.inNetWorth). 자산별 표는 자산
 * 통화 그대로.
 */
public final class NetWorthView {

  private NetWorthView() {}

  /**
   * 한 칸: 종류별 플러스 합, 종류별 잔액 합(부호 그대로 - 대출은 음수), 부채(마이너스 합), 순자산. 기준통화.
   *
   * @param month 칸의 마지막 달(잔액을 읽은 달)
   */
  public record Point(
      String label,
      YearMonth month,
      Map<AssetKind, BigDecimal> byKind,
      Map<AssetKind, BigDecimal> kinds,
      BigDecimal liabilities,
      BigDecimal net) {

    /** 총 자산(플러스 합). */
    public BigDecimal assets() {
      return byKind.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }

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

    /** 종류별 표에 둘 종류: 어느 칸에든 0 아닌 잔액이 있는 것, 종류 순서. 내내 0 인 종류(다 갚은 대출 등)는 0 만 늘어선 줄이라 뺀다. */
    public List<AssetKind> kindsWithBalance() {
      return points.stream()
          .flatMap(p -> p.kinds().entrySet().stream())
          .filter(e -> e.getValue().signum() != 0)
          .map(Map.Entry::getKey)
          .distinct()
          .sorted()
          .toList();
    }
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
    // 카드(체크 · 신용)는 순자산에 넣지 않는다(AssetKind.inNetWorth)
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
      var kinds = new EnumMap<AssetKind, BigDecimal>(AssetKind.class);
      var liabilities = BigDecimal.ZERO;
      for (var a : byId.values()) {
        var v = converted(at.get(month + "|" + a.id()), a, base, rates, month, missing);
        if (at.containsKey(month + "|" + a.id())) {
          kinds.merge(a.kind(), v, BigDecimal::add);
        }
        if (v.signum() > 0) {
          byKind.merge(a.kind(), v, BigDecimal::add);
        } else {
          liabilities = liabilities.add(v);
        }
      }
      var net = byKind.values().stream().reduce(liabilities, BigDecimal::add);
      points.add(new Point(label, month, byKind, kinds, liabilities, net));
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
    return new Result(
        points,
        rows,
        last.assets(),
        last.liabilities(),
        last.net(),
        netStart,
        List.copyOf(missing));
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

  /** 총 자산 · 순자산 선 둘(통계 자산 현황). */
  public static String linesJson(List<Point> points, String assetsLabel, String netLabel) {
    var labels = points.stream().map(p -> StatsView.jsonString(p.label())).toList();
    return "{\"labels\":["
        + String.join(",", labels)
        + "],\"series\":["
        + series(assetsLabel, points.stream().map(Point::assets).toList(), "line")
        + ","
        + series(netLabel, points.stream().map(Point::net).toList(), "line")
        + "]}";
  }

  /**
   * 기간 동안 순자산이 바뀐 까닭(자산 현황 폭포 차트). 시작 + 수입 - 지출 + 그 밖의 변화 = 끝.
   *
   * @param start 기간 바로 앞 시점 순자산
   * @param income 기간 수입(기준통화, 같은 자산 필터)
   * @param expense 기간 지출
   * @param end 기간 끝 순자산
   */
  public record Flow(BigDecimal start, BigDecimal income, BigDecimal expense, BigDecimal end) {

    /** 그 밖의 변화(GLOSSARY.md): 합계로 설명되지 않는 몫 - 평가액 변동 · 잔액 수정 · 필터 밖 자산과의 이체. */
    public BigDecimal other() {
      return end.subtract(start).subtract(income).add(expense);
    }
  }

  /**
   * 폭포 차트 JSON: 막대 다섯(시작 · 수입 · 지출 · 그 밖의 변화 · 끝)을 [아래, 위] 로 띄운다. colors 는 차트 팔레트 번호.
   *
   * @param labels 막대 이름 다섯, 위 순서
   */
  public static String flowJson(Flow f, List<String> labels, String seriesLabel) {
    var a = f.start();
    var b = a.add(f.income());
    var c = b.subtract(f.expense());
    var bars =
        List.of(
            List.of(BigDecimal.ZERO, a),
            List.of(a, b),
            List.of(b, c),
            List.of(c, f.end()),
            List.of(BigDecimal.ZERO, f.end()));
    var values =
        bars.stream()
            .map(p ->
                "["
                    + p.get(0).stripTrailingZeros().toPlainString()
                    + ","
                    + p.get(1).stripTrailingZeros().toPlainString()
                    + "]")
            .toList();
    return "{\"floating\":true,\"labels\":["
        + String.join(",", labels.stream().map(StatsView::jsonString).toList())
        + "],\"series\":[{\"label\":"
        + StatsView.jsonString(seriesLabel)
        + ",\"type\":\"bar\",\"dashed\":false,\"colors\":[9,0,1,2,9],\"values\":["
        + String.join(",", values)
        + "]}]}";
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
