package net.luversof.web.gate.stock.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn;

/**
 * 가진 월배당 ETF 가 괜찮은지 가른다(2026-12-23). 지수에 진 것은 신호로 세지 않는다 - 오름장에서는 커버드콜이 모두 지수에 져서 가르는 힘이 없다. 같은
 * 종류끼리 견준다.
 */
public final class EtfCheckSupport {

  private static final int MONTHS = 12;

  /** 분배금이 이만큼(%) 넘게 줄면 신호로 센다. */
  public static final BigDecimal PAYOUT_CUT_PCT = new BigDecimal("-5");

  /** 가운데 값과 견주려면 같은 종류가 이만큼은 있어야 한다. */
  private static final int MIN_PEERS = 3;

  /** 화면에 놓는 차례이기도 하다. */
  public enum Verdict {
    CHECK,
    WATCH,
    GOOD,
    UNKNOWN
  }

  public enum Reason {
    LOSS,
    BEHIND_PEERS,
    PAYOUT_CUT
  }

  /**
   * @param yearReturn 12 개월 총수익(분배금 재투자). 이력이 모자라면 null 이고 순위도 0
   * @param peerCount 같은 종류에서 12 개월 총수익을 아는 종목 수(자신 포함)
   * @param best 같은 종류의 1 위. 자신이거나 견줄 수 없으면 null
   */
  public record EtfCheck(
      Item item,
      BigDecimal yearReturn,
      BigDecimal indexReturn,
      int rank,
      int peerCount,
      Item best,
      BigDecimal bestReturn,
      List<Reason> reasons,
      Verdict verdict) {}

  private EtfCheckSupport() {}

  /** 등록된 종목 전부의 판정(종목코드로 찾는다). 추천 카드가 점검 탭과 같은 말을 하게 같은 셈을 쓴다. */
  public static Map<String, EtfCheck> bySymbol(Comparison comparison) {
    List<Item> all = all(comparison);
    return all.stream()
        .collect(
            Collectors.toMap(Item::symbol, item -> check(item, all), (first, second) -> first));
  }

  private static List<Item> all(Comparison comparison) {
    return Stream.concat(comparison.items().stream(), comparison.others().stream()).toList();
  }

  /** 가진 종목만, 나쁜 것부터. */
  public static List<EtfCheck> check(Comparison comparison) {
    List<Item> all = all(comparison);
    return comparison.items().stream()
        .map(item -> check(item, all))
        .sorted(
            Comparator.comparing(EtfCheck::verdict)
                .thenComparing(
                    EtfCheck::yearReturn, Comparator.nullsLast(Comparator.naturalOrder())))
        .toList();
  }

  private static EtfCheck check(Item item, List<Item> all) {
    PeriodReturn year = year(item);
    BigDecimal mine = year == null ? null : year.returnPct();
    List<Item> peers =
        all.stream()
            .filter(peer -> Objects.equals(peer.kind(), item.kind()) && yearReturn(peer) != null)
            .sorted(Comparator.comparing(EtfCheckSupport::yearReturn).reversed())
            .toList();

    List<Reason> reasons = new ArrayList<>();
    int rank = 0;
    Item best = null;
    if (mine != null) {
      int ahead = (int) peers.stream().filter(peer -> yearReturn(peer).compareTo(mine) > 0).count();
      rank = ahead + 1;
      best = ahead > 0 ? peers.get(0) : null;
      if (mine.signum() < 0) {
        reasons.add(Reason.LOSS);
      }
      // 아래쪽 절반: 앞선 종목이 뒤진 종목보다 많다.
      long behind = peers.stream().filter(peer -> yearReturn(peer).compareTo(mine) < 0).count();
      if (peers.size() >= MIN_PEERS && ahead > behind) {
        reasons.add(Reason.BEHIND_PEERS);
      }
    }
    if (item.payoutChange() != null
        && item.payoutChange().recentChangePct() != null
        && item.payoutChange().recentChangePct().compareTo(PAYOUT_CUT_PCT) <= 0) {
      reasons.add(Reason.PAYOUT_CUT);
    }
    return new EtfCheck(
        item,
        mine,
        year == null ? null : year.indexReturnPct(),
        rank,
        peers.size(),
        best,
        best == null ? null : yearReturn(best),
        List.copyOf(reasons),
        verdict(mine, reasons));
  }

  private static Verdict verdict(BigDecimal yearReturn, List<Reason> reasons) {
    if (yearReturn == null) {
      return Verdict.UNKNOWN;
    }
    if (reasons.contains(Reason.LOSS) || reasons.size() > 1) {
      return Verdict.CHECK;
    }
    return reasons.isEmpty() ? Verdict.GOOD : Verdict.WATCH;
  }

  private static PeriodReturn year(Item item) {
    return item.periods().stream()
        .filter(period -> period.months() == MONTHS && period.returnPct() != null)
        .findFirst()
        .orElse(null);
  }

  private static BigDecimal yearReturn(Item item) {
    PeriodReturn year = year(item);
    return year == null ? null : year.returnPct();
  }
}
