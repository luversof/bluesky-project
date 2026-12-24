package net.luversof.web.gate.stock.util;

import static net.luversof.web.gate.stock.util.StockAmountUtil.nz;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import net.luversof.web.gate.stock.domain.TradeProfit;

/**
 * 자산 현황의 종목별 <b>실현손익 · 누적배당 · 합산손익</b>.
 *
 * <p>이 세 값은 종목 상세에만 있었다. 그래서 "이 종목으로 지금까지 얼마 벌었나" 를 보려면 종목을 하나씩 열어야 했고, 종목끼리 견주는 것은 아예 되지 않았다.
 *
 * <p>정의는 <b>종목 상세와 같은 것을 쓴다</b> &mdash; 실현손익은 {@link TradeProfit#realizedProfit()}(매도에 기록된 값.
 * {@code realizedProfitNet} 을 쓰면 같은 화면의 거래 행 합계와 어긋난다), 배당은 {@code /api/dividend/totalByStockItem}
 * 의 <b>세후</b> 합이다. 두 화면이 다른 잣대를 쓰면 같은 종목이 두 값을 갖게 된다.
 *
 * <p>합산은 <b>현재 평가손익 + 누적 실현손익 + 누적 배당</b>이다. 종목 상세의 합산 손익은 <i>기간</i> 평가 변동을 쓰지만, 이 화면은 기간이 없는 '지금
 * 보유' 스냅샷이라(컨트롤러가 기간을 떨어낸다) 전 기간이 대상이고, 전 기간의 평가 변동은 곧 현재 평가손익이다(기초가 0 이므로). 그래서 두 화면이 어긋나지 않는다.
 *
 * <p><b>주의</b> &mdash; 이 표에는 지금 <b>보유 중인 종목만</b> 나온다(보유 수량 0 은 걸러진다). 그래서 열을 다 더해도 전체 누적과 같지 않다(실측
 * 2026-09-03: 보유 9 종목의 실현 N · 배당 N 인데, 이미 다 판 34 종목에 실현 N · 배당 N 이 더 있다). 화면이 이 사실을 밝힌다.
 */
public final class StockCombinedProfitUtil {

  private StockCombinedProfitUtil() {}

  /**
   * @param realizedProfit 누적 실현손익
   * @param dividendTotal 누적 배당(세후)
   * @param combinedProfit 현재 평가손익 + 실현손익 + 배당
   * @param totalBuyCost 지금까지 산 총액(매수 수수료 포함). 모르면 0
   */
  public record Breakdown(
      BigDecimal realizedProfit,
      BigDecimal dividendTotal,
      BigDecimal combinedProfit,
      BigDecimal totalBuyCost) {

    public static final Breakdown ZERO =
        new Breakdown(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

    /** 합산에 들어간 평가손익 몫. */
    public BigDecimal evaluationProfit() {
      return combinedProfit.subtract(realizedProfit).subtract(dividendTotal);
    }

    /** 누적 수익률(%) = 합산 손익 / 지금까지 산 총액. 배당 탭 · 대시보드와 같은 분모다. 총액을 모르면 null. */
    public BigDecimal combinedProfitPct() {
      return StockAmountUtil.percentOrNull(combinedProfit, totalBuyCost, 4);
    }
  }

  /** 종목 id 로 찾는다. 화면은 줄마다 한 번 찾아 세 칸을 채운다. */
  public static Map<UUID, Breakdown> byStockItem(
      List<TradeProfit> stockAggregated,
      Map<UUID, BigDecimal> dividendByStockItem,
      Map<UUID, BigDecimal> totalBuyCostByStockItem) {
    Map<UUID, Breakdown> result = new LinkedHashMap<>();
    if (stockAggregated == null) {
      return result;
    }
    for (TradeProfit profit : stockAggregated) {
      if (profit == null || profit.stockItemId() == null) {
        continue;
      }
      BigDecimal realized = nz(profit.realizedProfit());
      BigDecimal dividend =
          dividendByStockItem == null
              ? BigDecimal.ZERO
              : nz(dividendByStockItem.get(profit.stockItemId()));
      result.put(
          profit.stockItemId(),
          new Breakdown(
              realized,
              dividend,
              nz(profit.evaluationProfit()).add(realized).add(dividend),
              nz(totalBuyCostByStockItem.get(profit.stockItemId()))));
    }
    return result;
  }

  /**
   * 계좌별 총손익. 원금을 직접 입력하지 않은 계좌의 '원금 대비 손익' 은 평가손익과 같아 배당 · 실현이 빠지므로, 계좌끼리는 이 값으로 견준다.
   *
   * @param rows 계좌 x 종목 손익 행. 이미 다 판 종목(수량 0)도 넣는다 - 계좌 상세 '전체' 기간의 총손익과 같아야 한다
   */
  public static Map<UUID, Breakdown> byAccount(
      List<TradeProfit> rows, Map<UUID, BigDecimal> dividendByAccount) {
    Map<UUID, List<TradeProfit>> rowsByAccount = new LinkedHashMap<>();
    for (TradeProfit row : rows) {
      if (row.accountId() != null) {
        rowsByAccount.computeIfAbsent(row.accountId(), id -> new ArrayList<>()).add(row);
      }
    }
    // 거래 없이 배당만 있는 계좌도 센다 - 빼면 계좌 합이 대시보드의 총손익보다 작다.
    dividendByAccount.keySet().stream()
        .filter(Objects::nonNull)
        .forEach(id -> rowsByAccount.computeIfAbsent(id, key -> new ArrayList<>()));
    Map<UUID, Breakdown> result = new LinkedHashMap<>();
    rowsByAccount.forEach((accountId, list) -> {
      BigDecimal realized = StockAmountUtil.sum(list, TradeProfit::realizedProfit);
      BigDecimal dividend = nz(dividendByAccount.get(accountId));
      result.put(
          accountId,
          new Breakdown(
              realized,
              dividend,
              StockAmountUtil.sum(list, TradeProfit::evaluationProfit).add(realized).add(dividend),
              StockAmountUtil.sum(list, TradeProfit::totalBuyCost)));
    });
    return result;
  }

  /** 표 아래 합계. 보유 중인 종목만 더한 값이라는 점은 화면이 밝힌다. */
  public static Breakdown total(Map<UUID, Breakdown> byStockItem) {
    var rows = byStockItem == null ? List.<Breakdown>of() : byStockItem.values();
    return new Breakdown(
        StockAmountUtil.sum(rows, Breakdown::realizedProfit),
        StockAmountUtil.sum(rows, Breakdown::dividendTotal),
        StockAmountUtil.sum(rows, Breakdown::combinedProfit),
        StockAmountUtil.sum(rows, Breakdown::totalBuyCost));
  }
}
