package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;

/** 자산 화면: 종류별 묶음 · 통화별 소계 · 총액. 숨긴 자산은 묶음과 총액에서 빼고 따로 둔다. */
public final class AssetGroups {

  private AssetGroups() {}

  /** 통화별 금액. */
  public record CurrencyAmount(String currency, BigDecimal amount) {}

  /** 한 종류의 자산(목록 순서 그대로)과 통화별 소계. */
  public record Group(AssetKind kind, List<AssetBalance> assets, List<CurrencyAmount> subtotals) {}

  /**
   * 화면 한 장: 종류별 묶음(자산 없는 종류는 빼고 AssetKind 순서), 통화별 총액, 숨긴 자산, 체크카드 사용 누적(통화별, 총액에 이미 들어 있다), 자산
   * 이름(체크카드 연결 계좌 표시용).
   */
  public record Page(
      List<Group> groups,
      List<CurrencyAmount> totals,
      List<AssetBalance> hidden,
      List<CurrencyAmount> debitUsage,
      Map<UUID, String> names) {

    public String name(UUID assetId) {
      return assetId == null ? null : names.get(assetId);
    }
  }

  public static Page of(List<AssetBalance> all) {
    var visible = all.stream().filter(a -> !a.asset().hidden()).toList();
    var groups = new ArrayList<Group>();
    for (var kind : AssetKind.values()) {
      var assets = visible.stream().filter(a -> a.asset().kind() == kind).toList();
      if (!assets.isEmpty()) {
        groups.add(new Group(kind, assets, sumByCurrency(assets)));
      }
    }
    var names = new HashMap<UUID, String>();
    all.forEach(a -> names.put(a.asset().id(), a.asset().name()));
    return new Page(
        groups,
        sumByCurrency(visible),
        all.stream().filter(a -> a.asset().hidden()).toList(),
        sumByCurrency(
            visible.stream().filter(a -> a.asset().kind() == AssetKind.DEBIT_CARD).toList()),
        names);
  }

  /**
   * 체크카드의 이번 달 사용액(지난달 끝 잔액 - 이번 달 끝 잔액, 환불을 뺀 순사용). 잔액이 사용 누적(음수)이라 줄어든 만큼이 쓴 돈이다. 월말 잔액이 두 달 치
   * 없으면 null.
   */
  public static BigDecimal monthUsage(List<BigDecimal> monthEndBalances) {
    if (monthEndBalances == null || monthEndBalances.size() < 2) {
      return null;
    }
    int n = monthEndBalances.size();
    return monthEndBalances.get(n - 2).subtract(monthEndBalances.get(n - 1));
  }

  /** 통화별 잔액 합(통화 이름 순). 카드 · 대출의 음수 잔액도 그대로 더한다(순자산). */
  static List<CurrencyAmount> sumByCurrency(List<AssetBalance> assets) {
    var sums = new TreeMap<String, BigDecimal>();
    for (var a : assets) {
      sums.merge(a.asset().currency(), a.balance(), BigDecimal::add);
    }
    var result = new ArrayList<CurrencyAmount>();
    sums.forEach((currency, amount) -> result.add(new CurrencyAmount(currency, amount)));
    return result;
  }
}
