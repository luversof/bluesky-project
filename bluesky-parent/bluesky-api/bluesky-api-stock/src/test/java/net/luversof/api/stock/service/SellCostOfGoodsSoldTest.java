package net.luversof.api.stock.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/**
 * 매도 시 보유 원가에서 빼는 금액(COGS)의 기준을 고정한다.
 *
 * <p>시계열은 매도할 때 WMA 를 다시 계산하지 않고, 증권사가 기록한 실현손익에서 원가를 역산한다. 기록 실현손익의 정의는 {@code 매도금액 - 원가 - 세금 - 매도
 * 수수료} 다. 수수료를 빠뜨리면 COGS 가 수수료만큼 커져 보유 원가가 매도할 때마다 모자라게 남는다.
 *
 * <p>실측 2026-12-23(매도 56건): 전부 이 정의와 2원 이내, 합계 오차 0원. 2026-10 까지 가져온 기록은 수수료를 빼지 않은 값이었다.
 */
class SellCostOfGoodsSoldTest {

  /** 실제 매도와 같은 모양의 표본: 800주 x 150,000 = 120,000,000, 수수료 4,000, 세금 240,000. */
  @Test
  void 매도의_원가는_세금과_수수료와_기록손익을_뺀_나머지다() {
    BigDecimal cogs =
        TradeProfitService.costOfGoodsSold(
            new BigDecimal("120000000"),
            new BigDecimal("240000"),
            new BigDecimal("4000"),
            new BigDecimal("60000000"));

    assertEquals(0, new BigDecimal("59756000").compareTo(cogs));
  }

  @Test
  void 값이_없으면_0으로_본다() {
    assertEquals(
        0,
        new BigDecimal("1000")
            .compareTo(
                TradeProfitService.costOfGoodsSold(new BigDecimal("1000"), null, null, null)));
    assertEquals(
        0, BigDecimal.ZERO.compareTo(TradeProfitService.costOfGoodsSold(null, null, null, null)));
  }

  /** 10주를 1,000 에 사고 5주를 판 매도에 실현손익이 비면 원가는 매도금액(750)이 아니라 절반인 500 이다. */
  @Test
  void 실현손익이_비면_평균단가로_뺀다() {
    assertEquals(
        0,
        new BigDecimal("500")
            .compareTo(TradeProfitService.averageCost(new BigDecimal("1000"), 10, 5)));
    assertEquals(
        0, BigDecimal.ZERO.compareTo(TradeProfitService.averageCost(BigDecimal.ZERO, 0, 5)));
  }

  /** 손실 매도(기록손익 음수)면 원가가 매도금액보다 크다. */
  @Test
  void 손실_매도는_원가가_매도금액보다_크다() {
    BigDecimal cogs =
        TradeProfitService.costOfGoodsSold(
            new BigDecimal("1000000"), new BigDecimal("2000"), null, new BigDecimal("-150000"));
    assertEquals(0, new BigDecimal("1148000").compareTo(cogs));
  }
}
