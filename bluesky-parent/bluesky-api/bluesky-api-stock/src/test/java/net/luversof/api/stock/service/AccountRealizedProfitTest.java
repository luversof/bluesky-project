package net.luversof.api.stock.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Trade;

/** 실현손익은 여러 계좌를 합치지 않고 그 계좌의 평균 단가로 센다. */
class AccountRealizedProfitTest {

  private static final UUID ITEM = UUID.randomUUID();
  private static final UUID CHEAP = UUID.randomUUID();
  private static final UUID DEAR = UUID.randomUUID();

  private static Trade trade(
      UUID account, TradeType type, int quantity, String price, String at, String realized) {
    Trade trade = new Trade();
    trade.setId(UUID.randomUUID());
    trade.setAccountId(account);
    trade.setStockItemId(ITEM);
    trade.setType(type);
    trade.setQuantity(quantity);
    trade.setPrice(new BigDecimal(price));
    trade.setFee(new BigDecimal(type == TradeType.SELL ? "10" : "5"));
    trade.setTax(new BigDecimal(type == TradeType.SELL ? "20" : "0"));
    trade.setTradeDate(Instant.parse(at));
    trade.setRealizedProfit(realized == null ? null : new BigDecimal(realized));
    return trade;
  }

  @Test
  void 같은_종목을_두_계좌에서_팔아도_계좌마다_제_평균_단가를_쓴다() {
    Trade cheapSell = trade(CHEAP, TradeType.SELL, 10, "1500", "2025-03-03T00:00:00Z", "0");
    Trade dearSell = trade(DEAR, TradeType.SELL, 5, "1500", "2025-03-04T00:00:00Z", "0");

    AccountRealizedProfit.apply(
        List.of(
            dearSell,
            cheapSell,
            trade(CHEAP, TradeType.BUY, 10, "1000", "2025-01-02T00:00:00Z", "0"),
            trade(DEAR, TradeType.BUY, 5, "1800", "2025-01-02T00:00:00Z", "0"),
            trade(DEAR, TradeType.BUY, 5, "2000", "2025-02-03T00:00:00Z", "0")));

    // 15,000 - 10,000 - 30, 7,500 - 1,900 x 5 - 30
    assertThat(cheapSell.getRealizedProfit()).isEqualByComparingTo("4970");
    assertThat(dearSell.getRealizedProfit()).isEqualByComparingTo("-2030");
  }

  @Test
  void 원가를_알_수_없으면_저장된_값을_그대로_둔다() {
    Trade withoutBuy = trade(CHEAP, TradeType.SELL, 10, "1500", "2025-03-03T00:00:00Z", "777");
    Trade withoutRecord = trade(DEAR, TradeType.SELL, 1, "1500", "2025-03-03T00:00:00Z", null);

    AccountRealizedProfit.apply(
        List.of(
            withoutBuy,
            withoutRecord,
            trade(DEAR, TradeType.BUY, 5, "1800", "2025-01-02T00:00:00Z", "0")));

    assertThat(withoutBuy.getRealizedProfit()).isEqualByComparingTo("777");
    assertThat(withoutRecord.getRealizedProfit()).isNull();
  }

  @Test
  void 기간은_시작을_넣고_끝을_뺀다() {
    List<Trade> sells =
        List.of(
            trade(CHEAP, TradeType.SELL, 1, "1", "2025-01-01T00:00:00Z", "100"),
            trade(CHEAP, TradeType.SELL, 1, "1", "2026-01-01T00:00:00Z", "1000"));

    assertThat(
            AccountRealizedProfit.sum(
                sells,
                Instant.parse("2025-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z")))
        .isEqualByComparingTo("100");
    assertThat(AccountRealizedProfit.sum(sells, null, null)).isEqualByComparingTo("1100");
  }
}
