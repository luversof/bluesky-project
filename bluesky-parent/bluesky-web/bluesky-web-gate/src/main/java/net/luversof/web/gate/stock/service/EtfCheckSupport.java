package net.luversof.web.gate.stock.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn;

/**
 * 가진 주식 · ETF 가 다른 것에 견줘 괜찮은지 가른다. 시장(코스피200)과 같은 종류, 두 가지를 따로 답한다(사용자 결정 2026-12-24). 하나로 합쳐 "양호"
 * 라 하던 때는 시장에 크게 뒤진 종목도 양호였다.
 */
public final class EtfCheckSupport {

  private static final int YEAR = 12;
  private static final int QUARTER = 3;

  /** 분배금이 이만큼(%) 넘게 줄면 따로 알린다. */
  public static final BigDecimal PAYOUT_CUT_PCT = new BigDecimal("-5");

  /** 가운데 값과 견주려면 같은 종류가 이만큼은 있어야 한다. */
  private static final int MIN_PEERS = 3;

  /** 종류마다 보여 줄 앞선 종목 수. */
  private static final int LEADERS = 3;

  /** 견준 결과. 종류 쪽은 한가운데도 AHEAD 다. */
  public enum Standing {
    AHEAD,
    BEHIND,
    UNKNOWN
  }

  /** 두 답을 모은 것. 모르는 답은 빼고 본다. 화면에 놓는 차례이기도 하다. */
  public enum Verdict {
    BEHIND,
    MIXED,
    AHEAD,
    UNKNOWN
  }

  /** 견준 결과와 따로 알릴 것. */
  public enum Reason {
    LOSS,
    /** 12 개월로는 앞서지만 최근 3 개월은 시장에도 같은 종류에도 뒤진다. */
    SLIPPING,
    /** 12 개월로는 뒤지지만 최근 3 개월은 시장에도 같은 종류에도 앞선다. */
    RECOVERING,
    PAYOUT_CUT
  }

  /**
   * @param year 12 개월 수익률과 같은 기간의 지수. 이력이 모자라면 null 이고 순위도 0
   * @param quarter 3 개월 수익률과 같은 기간의 지수
   * @param peerCount 같은 종류에서 12 개월 수익률을 아는 종목 수(자신 포함)
   * @param best 같은 종류의 1 위. 자신이거나 견줄 수 없으면 null
   * @param quarterRank 같은 종류의 3 개월 수익률 순위. 12 개월 순위와 다르면 요즘 앞뒤가 바뀐 것이다. 모르면 0
   * @param quarterPeerCount 같은 종류에서 3 개월 수익률을 아는 종목 수(자신 포함)
   */
  public record EtfCheck(
      Item item,
      PeriodReturn year,
      PeriodReturn quarter,
      int rank,
      int peerCount,
      Item best,
      BigDecimal bestReturn,
      Standing market,
      Standing peers,
      List<Reason> reasons,
      Verdict verdict,
      int quarterRank,
      int quarterPeerCount) {

    public boolean held() {
      return item != null && item.money() != null;
    }

    /** 시장에도 같은 종류에도 뒤진다. */
    public boolean behindBoth() {
      return market == Standing.BEHIND && peers == Standing.BEHIND;
    }

    /** 산 날마다 같은 금액으로 코스피200을 샀을 때보다 더 번 금액. 가지지 않았거나 지수 시세보다 먼저 샀으면 null. */
    public BigDecimal sinceBuy() {
      return item == null || item.money() == null || item.money().indexValue() == null
          ? null
          : item.money().gap();
    }
  }

  /**
   * 합계의 부호를 혼자 정한 종목.
   *
   * @param rest 그 종목을 뺀 나머지의 합계. 전체 합계와 부호가 반대다
   */
  public record Decisive(Item item, BigDecimal rest) {}

  public record Leader(Item item, BigDecimal returnPct) {}

  /**
   * 한 기간의 앞선 종목.
   *
   * @param count 그 기간 수익률을 아는 종목 수
   * @param ahead 그 가운데 코스피200 이상 번 종목 수
   * @param indexReturnPct 같은 기간의 코스피200. 모르면 null
   */
  public record Leaders(int count, long ahead, BigDecimal indexReturnPct, List<Leader> top) {}

  /** 한 종류에서 12 개월 · 3 개월에 앞선 종목. */
  public record KindLeaders(String kind, Leaders year, Leaders quarter) {}

  private EtfCheckSupport() {}

  /** 한 종목만 빼도 "산 뒤로 코스피200보다" 합계의 부호가 뒤집히면 그 종목. 아니면, 또는 견줄 종목이 셋보다 적으면 null. */
  public static Decisive decisive(List<EtfCheck> checks) {
    List<EtfCheck> comparable = checks.stream().filter(check -> check.sinceBuy() != null).toList();
    if (comparable.size() < MIN_PEERS) {
      return null;
    }
    BigDecimal total =
        comparable.stream().map(EtfCheck::sinceBuy).reduce(BigDecimal.ZERO, BigDecimal::add);
    Comparator<EtfCheck> bySinceBuy = Comparator.comparing(EtfCheck::sinceBuy);
    EtfCheck largest =
        comparable.stream()
            .max(total.signum() < 0 ? bySinceBuy.reversed() : bySinceBuy)
            .orElseThrow();
    BigDecimal rest = total.subtract(largest.sinceBuy());
    return total.signum() * rest.signum() < 0 ? new Decisive(largest.item(), rest) : null;
  }

  /** 월배당 목록 전부의 판정(종목코드로 찾는다). 추천 카드가 점검 탭과 같은 말을 하게 같은 셈을 쓴다. */
  public static Map<String, EtfCheck> bySymbol(Comparison comparison) {
    List<Item> pool = pool(comparison, List.of());
    return pool.stream()
        .collect(
            Collectors.toMap(Item::symbol, item -> check(item, pool), (first, second) -> first));
  }

  /** 견줄 상대 전부. 가진 것이 앞이다. 리츠처럼 월배당 목록만으로는 상대가 모자라는 종류를 시장 ETF 가 채운다. */
  private static List<Item> pool(Comparison comparison, List<Item> stocks) {
    return Stream.of(comparison.items(), comparison.others(), stocks, comparison.markets())
        .flatMap(List::stream)
        .toList();
  }

  /**
   * 가진 종목만, 나쁜 것부터.
   *
   * @param stocks 월배당 목록 밖의 종목. money 가 있으면 가진 것, 없으면 견줄 상대
   */
  public static List<EtfCheck> check(Comparison comparison, List<Item> stocks) {
    List<Item> pool = pool(comparison, stocks);
    return Stream.concat(
            comparison.items().stream(), stocks.stream().filter(item -> item.money() != null))
        .map(item -> check(item, pool))
        .sorted(
            Comparator.comparing(EtfCheck::verdict)
                .thenComparing(
                    check -> yearReturn(check.item()),
                    Comparator.nullsLast(Comparator.naturalOrder())))
        .toList();
  }

  /** 한 종목의 점검. 가지지 않은 종목과 시장 ETF 도 본다. 견줄 자료가 없는 종목이면 null. */
  public static EtfCheck of(Comparison comparison, List<Item> stocks, UUID stockItemId) {
    List<Item> pool = pool(comparison, stocks);
    return pool.stream()
        .filter(item -> stockItemId.equals(item.stockItemId()))
        .findFirst()
        .map(item -> check(item, pool))
        .orElse(null);
  }

  /** 종류마다 앞선 종목. 많이 가진 종류부터, 가지지 않은 종류는 뒤에. 하나뿐인 종류는 앞뒤가 없어 뺀다. */
  public static List<KindLeaders> leaders(Comparison comparison, List<Item> stocks) {
    Map<String, List<Item>> byKind =
        pool(comparison, stocks).stream()
            .collect(Collectors.groupingBy(Item::kind, LinkedHashMap::new, Collectors.toList()));
    return byKind.entrySet().stream()
        .sorted(
            Comparator.comparing(
                (Map.Entry<String, List<Item>> entry) -> heldValue(entry.getValue()),
                Comparator.reverseOrder()))
        .map(entry ->
            new KindLeaders(
                entry.getKey(),
                leaders(entry.getValue(), YEAR),
                leaders(entry.getValue(), QUARTER)))
        .filter(kind -> Math.max(kind.year().count(), kind.quarter().count()) > 1)
        .toList();
  }

  private static BigDecimal heldValue(List<Item> items) {
    return items.stream()
        .filter(item -> item.money() != null && item.money().value() != null)
        .map(item -> item.money().value())
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static Leaders leaders(List<Item> items, int months) {
    List<Leader> known =
        items.stream()
            .filter(item -> period(item, months) != null)
            .map(item -> new Leader(item, period(item, months).returnPct()))
            .sorted(Comparator.comparing(Leader::returnPct).reversed())
            .toList();
    List<PeriodReturn> comparable =
        items.stream()
            .map(item -> period(item, months))
            .filter(period -> period != null && period.indexReturnPct() != null)
            .toList();
    return new Leaders(
        known.size(),
        comparable.stream()
            .filter(period -> period.returnPct().compareTo(period.indexReturnPct()) >= 0)
            .count(),
        comparable.isEmpty() ? null : comparable.get(0).indexReturnPct(),
        known.stream().limit(LEADERS).toList());
  }

  private static EtfCheck check(Item item, List<Item> all) {
    PeriodReturn year = period(item, YEAR);
    BigDecimal mine = yearReturn(item);
    List<Item> group =
        all.stream()
            .filter(peer -> Objects.equals(peer.kind(), item.kind()) && yearReturn(peer) != null)
            .sorted(Comparator.comparing(EtfCheckSupport::yearReturn).reversed())
            .toList();
    PeriodReturn quarter = period(item, QUARTER);
    List<BigDecimal> quarterGroup =
        all.stream()
            .filter(peer -> Objects.equals(peer.kind(), item.kind()))
            .map(peer -> period(peer, QUARTER))
            .filter(Objects::nonNull)
            .map(PeriodReturn::returnPct)
            .toList();

    int rank = 0;
    Item best = null;
    Standing market = Standing.UNKNOWN;
    Standing peers = Standing.UNKNOWN;
    List<Reason> reasons = new ArrayList<>();
    if (mine != null) {
      int ahead = rank(mine, group.stream().map(EtfCheckSupport::yearReturn).toList()) - 1;
      long behind = group.stream().filter(peer -> yearReturn(peer).compareTo(mine) < 0).count();
      rank = ahead + 1;
      best = ahead > 0 ? group.get(0) : null;
      if (year.indexReturnPct() != null) {
        market = mine.compareTo(year.indexReturnPct()) >= 0 ? Standing.AHEAD : Standing.BEHIND;
      }
      if (group.size() >= MIN_PEERS) {
        peers = ahead > behind ? Standing.BEHIND : Standing.AHEAD;
      }
      if (mine.signum() < 0) {
        reasons.add(Reason.LOSS);
      }
    }
    Verdict verdict = verdict(market, peers);
    Verdict lately = lately(quarter, quarterGroup);
    if (verdict == Verdict.AHEAD && lately == Verdict.BEHIND) {
      reasons.add(Reason.SLIPPING);
    }
    if (verdict == Verdict.BEHIND && lately == Verdict.AHEAD) {
      reasons.add(Reason.RECOVERING);
    }
    if (item.payoutChange() != null
        && item.payoutChange().recentChangePct() != null
        && item.payoutChange().recentChangePct().compareTo(PAYOUT_CUT_PCT) <= 0) {
      reasons.add(Reason.PAYOUT_CUT);
    }
    return new EtfCheck(
        item,
        year,
        quarter,
        rank,
        group.size(),
        best,
        best == null ? null : yearReturn(best),
        market,
        peers,
        List.copyOf(reasons),
        verdict,
        quarter == null ? 0 : rank(quarter.returnPct(), quarterGroup),
        quarterGroup.size());
  }

  /** 최근 3 개월의 시장 · 같은 종류. 종류의 한가운데면 어느 쪽도 아니므로 {@code MIXED} 다. */
  private static Verdict lately(PeriodReturn quarter, List<BigDecimal> group) {
    if (quarter == null || quarter.indexReturnPct() == null || group.size() < MIN_PEERS) {
      return Verdict.UNKNOWN;
    }
    BigDecimal mine = quarter.returnPct();
    int ahead = rank(mine, group) - 1;
    long behind = group.stream().filter(value -> value.compareTo(mine) < 0).count();
    boolean beatsMarket = mine.compareTo(quarter.indexReturnPct()) >= 0;
    if (beatsMarket && behind > ahead) {
      return Verdict.AHEAD;
    }
    return !beatsMarket && ahead > behind ? Verdict.BEHIND : Verdict.MIXED;
  }

  /** 1 위부터. 값이 같으면 같은 순위다. */
  private static int rank(BigDecimal mine, List<BigDecimal> group) {
    return (int) group.stream().filter(value -> value.compareTo(mine) > 0).count() + 1;
  }

  private static Verdict verdict(Standing market, Standing peers) {
    List<Standing> known =
        Stream.of(market, peers)
            .filter(standing -> standing != Standing.UNKNOWN)
            .distinct()
            .toList();
    if (known.isEmpty()) {
      return Verdict.UNKNOWN;
    }
    if (known.size() > 1) {
      return Verdict.MIXED;
    }
    return known.get(0) == Standing.AHEAD ? Verdict.AHEAD : Verdict.BEHIND;
  }

  private static PeriodReturn period(Item item, int months) {
    return item.periods().stream()
        .filter(period -> period.months() == months && period.returnPct() != null)
        .findFirst()
        .orElse(null);
  }

  private static BigDecimal yearReturn(Item item) {
    PeriodReturn year = period(item, YEAR);
    return year == null ? null : year.returnPct();
  }
}
