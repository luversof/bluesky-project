package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.luversof.web.gate.bookkeeping.constant.EntryType;
import net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry;

/**
 * 자산을 골라 볼 때의 통장 모양(여럿이면 합쳐서, 그 사이 이체는 0): 내역마다 그 자산에서 늘고 준 금액과 그 뒤 잔액. 수입 · 지출 합계는 이체를 빼고 세므로
 * 그것만으로는 잔액이 왜 변했는지 알 수 없다(2026-12-24).
 *
 * @param flows 내역 → 그 자산의 증감(부호 그대로, 자산 통화)
 * @param after 내역 → 그 내역까지 반영한 잔액
 * @param transfers 이체로 늘고 준 합
 * @param opening 보이는 기간 앞 잔액
 * @param closing 보이는 기간 끝 잔액
 */
public record AssetLedger(
    String currency,
    Map<UUID, BigDecimal> flows,
    Map<UUID, BigDecimal> after,
    BigDecimal transfers,
    BigDecimal opening,
    BigDecimal closing) {

  /**
   * @param entries 보이는 기간의 그 자산 내역 전부(최근 먼저)
   * @param sources 잔액에 쌓이는 자산들(자신, 은행이면 연결된 체크카드까지)
   * @param closing 보이는 기간 끝 잔액
   */
  public static AssetLedger of(
      String currency, List<Entry> entries, Collection<UUID> sources, BigDecimal closing) {
    var flows = new HashMap<UUID, BigDecimal>();
    var after = new HashMap<UUID, BigDecimal>();
    var transfers = BigDecimal.ZERO;
    var balance = closing;
    for (var e : entries) {
      var flow = flow(e, sources);
      flows.put(e.id(), flow);
      after.put(e.id(), balance);
      balance = balance.subtract(flow);
      if (e.type() == EntryType.TRANSFER) {
        transfers = transfers.add(flow);
      }
    }
    return new AssetLedger(currency, flows, after, transfers, balance, closing);
  }

  private static BigDecimal flow(Entry e, Collection<UUID> sources) {
    if (e.type() == EntryType.INCOME) {
      return e.amount();
    }
    var flow = sources.contains(e.assetId()) ? e.amount().negate() : BigDecimal.ZERO;
    return e.type() == EntryType.TRANSFER && sources.contains(e.toAssetId())
        ? flow.add(e.toAmount())
        : flow;
  }

  /** "+1,000" · "-1,000" · "0". */
  public String flowText(UUID entryId, String base) {
    return signed(flows.get(entryId), base);
  }

  public String transfersText(String base) {
    return signed(transfers, base);
  }

  private String signed(BigDecimal value, String base) {
    return (value.signum() > 0 ? "+" : "") + BookkeepingView.amount(value, currency, base);
  }
}
