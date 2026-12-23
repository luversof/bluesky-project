package net.luversof.web.gate.stock.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;

import net.luversof.web.gate.stock.domain.TradeProfit;

/**
 * 배당 목록의 보유 손익 지도 여덟이 어느 행에서 나오는가(2026-10-22 dividendList 에서 addHoldingProfitAttributes 로 옮기며 처음 둔
 * 시험).
 *
 * <p>평가 금액 · 평가 손익은 지금 보유 계산의 <b>들고 있는 행</b>, 실현 손익은 <b>기간 계산</b>(기간을 골랐을 때)이다. 합산 수익률의 분모는 전체 기간이면
 * 지금까지 산 총액, 기간을 고르면 지금 원금 + 그 기간에 판 것의 원가다 - 분자와 분모가 다른 범위에서 나오지 않게 한다.
 */
class StockDividendHtmxControllerHoldingProfitTest {

  private static final UUID A1 = UUID.randomUUID();
  private static final UUID A2 = UUID.randomUUID();
  private static final UUID S1 = UUID.randomUUID();
  private static final UUID S2 = UUID.randomUUID();

  private static TradeProfit row(
      UUID account,
      UUID stock,
      int quantity,
      String evaluation,
      String evaluationProfit,
      String realized,
      String buyCost) {
    return row(
        account, stock, quantity, evaluation, evaluationProfit, realized, buyCost, null, null);
  }

  private static TradeProfit row(
      UUID account,
      UUID stock,
      int quantity,
      String evaluation,
      String evaluationProfit,
      String realized,
      String buyCost,
      String sellAmount,
      String sellTax) {
    return new TradeProfit(
        stock,
        "종목",
        account,
        "계좌",
        null,
        null,
        0,
        null,
        dec(sellAmount),
        dec(realized),
        quantity,
        null,
        dec(evaluation),
        dec(evaluationProfit),
        null,
        null,
        null,
        dec(sellTax),
        dec(buyCost),
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  private static BigDecimal dec(String value) {
    return value == null ? null : new BigDecimal(value);
  }

  @SuppressWarnings("unchecked")
  private static Map<UUID, BigDecimal> map(ExtendedModelMap model, String key) {
    return (Map<UUID, BigDecimal>) model.get(key);
  }

  @Test
  void 기간을_고르면_실현은_기간_계산_분모는_지금_원금과_그_기간에_판_것의_원가() {
    List<TradeProfit> current =
        List.of(
            row(A1, S1, 10, "1000", "100", "50", "900"),
            // 다 팔았다 - 평가 손익을 0 이 아닌 값으로 둔다(0 이면 모든 행을 더해도 같아 "들고 있는 행만" 을 못 본다)
            row(A1, S2, 0, "0", "-20", "30", "400"));
    // 이 기간에 500 에 팔고 세금 5 를 냈다: 원가 = 500 - 5 - 70 = 425
    List<TradeProfit> period = List.of(row(A2, S1, 0, null, null, "70", "600", "500", "5"));

    ExtendedModelMap model = new ExtendedModelMap();
    StockDividendHtmxController.addHoldingProfitAttributes(model, current, period);

    assertThat(model.keySet())
        .containsExactlyInAnyOrder(
            "currentValueByStock",
            "currentValueByAccount",
            "evaluationProfitByStock",
            "evaluationProfitByAccount",
            "realizedProfitByStock",
            "realizedProfitByAccount",
            "investedCostByStock",
            "investedCostByAccount");
    assertThat(map(model, "currentValueByStock")).containsOnlyKeys(S1);
    assertThat(map(model, "currentValueByStock").get(S1)).isEqualByComparingTo("1000");
    assertThat(map(model, "currentValueByAccount").get(A1)).isEqualByComparingTo("1000");
    assertThat(map(model, "evaluationProfitByStock")).containsOnlyKeys(S1);
    assertThat(map(model, "evaluationProfitByAccount").get(A1))
        .as("다 판 행의 평가 손익 -20 은 빠진다")
        .isEqualByComparingTo("100");
    assertThat(map(model, "realizedProfitByStock")).as("기간 계산의 실현 손익만").containsOnlyKeys(S1);
    assertThat(map(model, "realizedProfitByStock").get(S1)).isEqualByComparingTo("70");
    assertThat(map(model, "realizedProfitByAccount")).containsOnlyKeys(A2);
    assertThat(map(model, "investedCostByStock"))
        .as("기간 전에 다 판 종목(S2)은 분자에 없으니 분모에도 없다")
        .containsOnlyKeys(S1);
    assertThat(map(model, "investedCostByStock").get(S1))
        .as("지금 원금 900 + 판 것의 원가 425")
        .isEqualByComparingTo("1325");
    assertThat(map(model, "investedCostByAccount").get(A1)).isEqualByComparingTo("900");
    assertThat(map(model, "investedCostByAccount").get(A2)).isEqualByComparingTo("425");
  }

  @Test
  void 기간을_고르지_않으면_실현_손익도_지금_보유_계산에서() {
    List<TradeProfit> current =
        List.of(
            row(A1, S1, 10, "1000", "100", "50", "900"), row(A1, S2, 0, "0", "-20", "30", "400"));

    ExtendedModelMap model = new ExtendedModelMap();
    StockDividendHtmxController.addHoldingProfitAttributes(model, current, current);

    assertThat(map(model, "realizedProfitByAccount").get(A1)).isEqualByComparingTo("80");
    assertThat(map(model, "investedCostByAccount").get(A1))
        .as("지금까지 산 총액 - 다 판 종목도 든다")
        .isEqualByComparingTo("1300");
  }
}
