package net.luversof.web.gate.stock.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.constant.TradeType;
import net.luversof.web.gate.stock.dto.response.TradeResponse;

/**
 * 배당수익률의 <b>분모</b>가 되는 보유 원금 계산을 고정한다.
 *
 * <p>매도로 빠져나가는 원가(COGS)는 증권사 기록 실현손익에서 역산하는데, 기록 실현손익의 정의는 {@code 매도금액 - 원가 - 세금 - 매도 수수료} 다(실측
 * 2026-12-23: 매도 56 건 전부 2 원 이내). 하나라도 빠뜨리면 원금이 어긋난 채 남고, 원금이 분모인 배당수익률도 어긋난다.
 */
class CostBasisStateTest {

  private static TradeResponse trade(
      TradeType type, int quantity, String price, String fee, String tax, String realizedProfit) {
    return new TradeResponse(
        UUID.randomUUID(),
        UUID.randomUUID(),
        UUID.randomUUID(),
        "종목",
        type,
        quantity,
        new BigDecimal(price),
        new BigDecimal(fee),
        new BigDecimal(tax),
        new BigDecimal(price).multiply(BigDecimal.valueOf(quantity)),
        realizedProfit == null ? null : new BigDecimal(realizedProfit),
        Instant.parse("2026-01-02T00:00:00Z"));
  }

  /** 실제 매도와 같은 모양의 표본: 800주 x 150,000, 수수료 4,000, 세금 240,000, 기록손익 60,000,000. */
  @Test
  void 매도_원가는_세금과_수수료와_기록손익을_뺀_나머지다() {
    var state = new StockDividendHtmxController.CostBasisState();
    // 원가 200,000,000 짜리 보유를 만든 뒤 매도를 적용한다.
    state.apply(trade(TradeType.BUY, 1000, "200000", "0", "0", null));
    assertThat(state.averageCost()).isEqualByComparingTo("200000.00");

    state.apply(trade(TradeType.SELL, 800, "150000", "4000", "240000", "60000000"));

    // COGS = 120,000,000 - 240,000 - 4,000 - 60,000,000 = 59,756,000
    // 남는 원금 = 200,000,000 - 59,756,000 = 140,244,000, 남는 수량 200주
    assertThat(state.rawQuantity()).isEqualTo(200);
    assertThat(state.averageCost())
        .as("수수료를 빠뜨리면 원가가 4,000 만큼 더 빠져 분모가 모자란다")
        .isEqualByComparingTo("701220");
  }

  @Test
  void 전량_매도하면_원금과_수량이_0으로_정리된다() {
    var state = new StockDividendHtmxController.CostBasisState();
    state.apply(trade(TradeType.BUY, 100, "1000", "0", "0", null));
    state.apply(trade(TradeType.SELL, 100, "1500", "75", "150", "49850"));

    assertThat(state.rawQuantity()).isZero();
    assertThat(state.averageCost()).as("보유가 없으면 평균원가는 만들지 않는다").isNull();
  }

  @Test
  void 보유량보다_많이_팔아도_음수로_남지_않는다() {
    var state = new StockDividendHtmxController.CostBasisState();
    state.apply(trade(TradeType.BUY, 100, "1000", "0", "0", null));
    state.apply(trade(TradeType.SELL, 250, "1500", "0", "0", "100000"));

    assertThat(state.rawQuantity()).isZero();
    assertThat(state.averageCost()).isNull();
  }

  @Test
  void 수량이_0이하인_거래는_무시한다() {
    var state = new StockDividendHtmxController.CostBasisState();
    state.apply(trade(TradeType.BUY, 0, "1000", "0", "0", null));
    state.apply(trade(TradeType.SELL, -5, "1000", "0", "0", "0"));

    assertThat(state.rawQuantity()).isZero();
    assertThat(state.averageCost()).isNull();
  }

  /** 매수만 있으면 평균원가는 단순 가중평균이다(수수료는 원가에 넣지 않는다). */
  @Test
  void 매수만_있으면_가중평균이다() {
    var state = new StockDividendHtmxController.CostBasisState();
    state.apply(trade(TradeType.BUY, 100, "1000", "100", "0", null));
    state.apply(trade(TradeType.BUY, 100, "1200", "120", "0", null));

    assertThat(state.rawQuantity()).isEqualTo(200);
    assertThat(state.averageCost()).isEqualByComparingTo("1100.00");
  }
}
