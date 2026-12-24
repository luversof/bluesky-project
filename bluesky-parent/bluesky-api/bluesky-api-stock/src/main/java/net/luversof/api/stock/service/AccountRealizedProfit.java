package net.luversof.api.stock.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Trade;

/**
 * 매도의 실현손익을 그 계좌의 평균 단가로 다시 센다: 판 금액 - 원가 - 거래세 - 매도 수수료(매수 수수료는 원가에 없다).
 *
 * <p>원장 시트는 여러 계좌를 합친 평균 단가로 계산해, 계좌별 평균 단가를 쓰는 평가손익과 더하면 총손익이 어긋났다(사용자 결정 2026-12-24). 저장된 값은 그대로
 * 두고 읽을 때만 바꾼다.
 */
public final class AccountRealizedProfit {

  /** 같은 시각이면 매수를 먼저 본다 - 당일 매매에서 매도가 앞서면 보유가 0 이라 원가를 모른다. */
  public static final Comparator<Trade> TRADE_ORDER =
      Comparator.comparing(Trade::getTradeDate)
          .thenComparing(trade -> trade.getType() == TradeType.BUY ? 0 : 1)
          .thenComparing(Trade::getId, Comparator.nullsLast(Comparator.naturalOrder()));

  private AccountRealizedProfit() {}

  /**
   * @param trades 계좌 x 종목마다 처음부터의 거래가 모두 들어 있어야 한다
   * @return 매도의 실현손익을 바꾼 같은 목록. 저장된 값이 없거나 보유보다 많이 판 매도는 그대로 둔다
   */
  static List<Trade> apply(List<Trade> trades) {
    trades.stream()
        .filter(trade ->
            trade.getAccountId() != null
                && trade.getStockItemId() != null
                && trade.getTradeDate() != null
                && trade.getPrice() != null)
        .collect(
            Collectors.groupingBy(
                trade -> List.<UUID>of(trade.getAccountId(), trade.getStockItemId())))
        .values()
        .forEach(AccountRealizedProfit::applyToPosition);
    return trades;
  }

  private static void applyToPosition(List<Trade> position) {
    long quantity = 0;
    BigDecimal cost = BigDecimal.ZERO;
    for (Trade trade : position.stream().sorted(TRADE_ORDER).toList()) {
      BigDecimal amount = trade.getPrice().multiply(BigDecimal.valueOf(trade.getQuantity()));
      if (trade.getType() == TradeType.BUY) {
        quantity += trade.getQuantity();
        cost = cost.add(amount);
      } else if (trade.getType() == TradeType.SELL) {
        if (trade.getQuantity() > quantity) {
          quantity = 0;
          cost = BigDecimal.ZERO;
          continue;
        }
        BigDecimal sold = TradeProfitService.averageCost(cost, quantity, trade.getQuantity());
        quantity -= trade.getQuantity();
        cost = cost.subtract(sold);
        if (trade.getRealizedProfit() != null) {
          trade.setRealizedProfit(
              amount
                  .subtract(sold)
                  .subtract(nz(trade.getTax()))
                  .subtract(nz(trade.getFee()))
                  .setScale(2, RoundingMode.HALF_UP));
        }
      }
    }
  }

  /** 기간 [startDate, endDate) 안 매도의 실현손익 합. 널이면 그쪽 끝을 자르지 않는다. */
  static BigDecimal sum(Collection<Trade> trades, Instant startDate, Instant endDate) {
    return trades.stream()
        .filter(trade -> trade.getType() == TradeType.SELL && trade.getRealizedProfit() != null)
        .filter(trade -> trade.getTradeDate() != null)
        .filter(trade -> startDate == null || !trade.getTradeDate().isBefore(startDate))
        .filter(trade -> endDate == null || trade.getTradeDate().isBefore(endDate))
        .map(Trade::getRealizedProfit)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static BigDecimal nz(BigDecimal value) {
    return value != null ? value : BigDecimal.ZERO;
  }
}
