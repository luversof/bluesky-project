package net.luversof.web.gate.stock.domain;

import static net.luversof.web.gate.stock.util.StockAmountUtil.nz;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TradeProfit(
    UUID stockItemId,
    String stockItemName,
    UUID accountId,
    String accountName,

    // 매수 관련 정보 (수수료 제외: 기존 호환 유지)
    BigDecimal totalBuyAmount,
    BigDecimal averageBuyPrice,

    // 매도 관련 정보 (실현 손익 - 수수료/거래세 제외: 기존 호환 유지)
    int totalSellQuantity,
    BigDecimal averageSellPrice,
    BigDecimal totalSellAmount,
    BigDecimal realizedProfit,

    // 보유 관련 정보 (미실현 손익 - 수수료 제외: 기존 호환 유지)
    int holdingQuantity,
    BigDecimal currentPrice,
    BigDecimal evaluationAmount,
    BigDecimal evaluationProfit,

    // 총 손익 (실현 + 미실현) - 수수료 제외: 기존 호환 유지
    BigDecimal totalProfit,

    // -----------------------------
    // 수수료/거래세 포함한 실제 손익 계산을 위한 추가 필드
    // -----------------------------
    // 합계 수수료/거래세
    BigDecimal totalBuyFee, // BUY 거래 수수료 합계
    BigDecimal totalSellFee, // SELL 거래 수수료 합계
    BigDecimal totalSellTax, // SELL 거래세 합계

    // 순수 매수/매도 금액 (수수료/세금 반영)
    BigDecimal totalBuyCost, // 매수 총원가 = 총매수액 + 매수수수료
    BigDecimal totalSellProceeds, // 매도 총수령액 = 총매도액 - 매도수수료 - 거래세

    // 수수료/세금 반영 평단
    BigDecimal averageBuyPriceNet, // (총매수액+수수료)/수량
    BigDecimal averageSellPriceNet, // (총매도액-수수료-세금)/수량

    // 실현/미실현/총 손익 (수수료/세금 반영)
    BigDecimal realizedProfitNet, // 총수령액 - 총원가
    BigDecimal evaluationProfitNet, // 평가액 - (평단NET*보유수량)
    BigDecimal totalProfitNet, // realizedNet + evaluationNet

    /** currentPrice 가 어느 거래일 종가인지. 오늘 시세가 아직 없으면 과거 일자가 온다. */
    LocalDate currentPriceDate,

    /** currentPrice 행을 마지막으로 받은 시각(2026-10-02). 그 거래일 장중이면 currentPrice 는 종가가 아니라 장중 값이다. */
    Instant currentPriceUpdatedAt) {

  /** 갱신 시각 없이(화면 집계 행 · 시험). */
  public TradeProfit(
      UUID stockItemId,
      String stockItemName,
      UUID accountId,
      String accountName,
      BigDecimal totalBuyAmount,
      BigDecimal averageBuyPrice,
      int totalSellQuantity,
      BigDecimal averageSellPrice,
      BigDecimal totalSellAmount,
      BigDecimal realizedProfit,
      int holdingQuantity,
      BigDecimal currentPrice,
      BigDecimal evaluationAmount,
      BigDecimal evaluationProfit,
      BigDecimal totalProfit,
      BigDecimal totalBuyFee,
      BigDecimal totalSellFee,
      BigDecimal totalSellTax,
      BigDecimal totalBuyCost,
      BigDecimal totalSellProceeds,
      BigDecimal averageBuyPriceNet,
      BigDecimal averageSellPriceNet,
      BigDecimal realizedProfitNet,
      BigDecimal evaluationProfitNet,
      BigDecimal totalProfitNet,
      LocalDate currentPriceDate) {
    this(
        stockItemId,
        stockItemName,
        accountId,
        accountName,
        totalBuyAmount,
        averageBuyPrice,
        totalSellQuantity,
        averageSellPrice,
        totalSellAmount,
        realizedProfit,
        holdingQuantity,
        currentPrice,
        evaluationAmount,
        evaluationProfit,
        totalProfit,
        totalBuyFee,
        totalSellFee,
        totalSellTax,
        totalBuyCost,
        totalSellProceeds,
        averageBuyPriceNet,
        averageSellPriceNet,
        realizedProfitNet,
        evaluationProfitNet,
        totalProfitNet,
        currentPriceDate,
        null);
  }

  /** 이 행에서 판 것의 원가. 식은 {@link #soldCost(BigDecimal, BigDecimal, BigDecimal, BigDecimal)}. */
  public BigDecimal soldCost() {
    return soldCost(totalSellAmount, totalSellTax, totalSellFee, realizedProfit);
  }

  /**
   * 판 것의 원가 = 매도 금액 - 거래세 - 매도 수수료 - 기록된 실현 손익. 기록된 실현 손익이 이미 뺀 것을 여기서 빼지 않으면 원가가 그만큼 부풀고 수익률이 낮게
   * 나온다.
   *
   * <p>2026-10 까지 가져온 기록은 거래세만 뺀 값이었는데 그 뒤 기록은 매도 수수료까지 뺀 값이다(실측 2026-12-23: 매도 56 건 전부 이 식과 2 원
   * 이내, 합계 오차 0 원). api-stock 의 {@code costOfGoodsSold} 와 같은 식이다.
   */
  public static BigDecimal soldCost(
      BigDecimal sellAmount, BigDecimal sellTax, BigDecimal sellFee, BigDecimal realizedProfit) {
    return nz(sellAmount).subtract(nz(sellTax)).subtract(nz(sellFee)).subtract(nz(realizedProfit));
  }

  // --- 팩토리 메서드 ---

  /** 자산 현황 - 계좌별 집계 행 생성 */
  public static TradeProfit ofAccountStatus(
      String accountName,
      BigDecimal evalAmt,
      BigDecimal evalProfit,
      BigDecimal realizedProfit,
      BigDecimal totalBuyCost,
      BigDecimal totalSellProceeds) {
    return new TradeProfit(
        null,
        null,
        null,
        accountName,
        null,
        null,
        0,
        null,
        null,
        realizedProfit,
        0,
        null,
        evalAmt,
        evalProfit,
        null,
        null,
        null,
        null,
        totalBuyCost,
        totalSellProceeds,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  /** 자산 현황 - 종목별 집계 행 생성 */
  public static TradeProfit ofStockStatus(
      UUID stockItemId,
      String stockItemName,
      BigDecimal avgBuyPrice,
      int holdingQty,
      BigDecimal currentPrice,
      BigDecimal evalAmt,
      BigDecimal evalProfit,
      BigDecimal realizedProfit,
      BigDecimal totalBuyCost) {
    return new TradeProfit(
        stockItemId,
        stockItemName,
        null,
        null,
        null,
        avgBuyPrice,
        0,
        null,
        null,
        realizedProfit,
        holdingQty,
        currentPrice,
        evalAmt,
        evalProfit,
        null,
        null,
        null,
        null,
        totalBuyCost,
        null,
        avgBuyPrice,
        null,
        null,
        null,
        null,
        null);
  }

  /** 실현손익 현황 - 종목별 집계 행 생성 (수수료/세금 반영 포함) */
  public static TradeProfit ofStockRealized(
      UUID stockItemId,
      String stockItemName,
      int holdingQty,
      int totalSellQty,
      BigDecimal totalBuyAmount,
      BigDecimal totalSellAmount,
      BigDecimal evalAmt,
      BigDecimal evalProfit,
      BigDecimal realizedProfit,
      BigDecimal realizedProfitNet,
      BigDecimal totalBuyCost,
      BigDecimal totalSellProceeds,
      BigDecimal totalBuyFee,
      BigDecimal totalSellFee,
      BigDecimal totalSellTax) {
    return new TradeProfit(
        stockItemId,
        stockItemName,
        null,
        null,
        totalBuyAmount,
        null,
        totalSellQty,
        null,
        totalSellAmount,
        // 화면(종목별 실현손익 표)은 거래에 기록된 실현손익을 쓴다. 예전에는 이 자리에도 net 값을
        // 넣어, 같은 화면의 헤드라인·거래목록(기록값)과 표 합계가 어긋났다(실측 0.11% 차이).
        realizedProfit,
        holdingQty,
        null,
        evalAmt,
        evalProfit,
        null,
        totalBuyFee,
        totalSellFee,
        totalSellTax,
        totalBuyCost,
        totalSellProceeds,
        null,
        null,
        realizedProfitNet,
        null,
        null,
        null);
  }

  /** 이름 정보를 주입하여 새 TradeProfit 생성 */
  public static TradeProfit withNames(
      TradeProfit source, String stockItemName, String accountName) {
    return new TradeProfit(
        source.stockItemId(),
        stockItemName,
        source.accountId(),
        accountName,
        source.totalBuyAmount(),
        source.averageBuyPrice(),
        source.totalSellQuantity(),
        source.averageSellPrice(),
        source.totalSellAmount(),
        source.realizedProfit(),
        source.holdingQuantity(),
        source.currentPrice(),
        source.evaluationAmount(),
        source.evaluationProfit(),
        source.totalProfit(),
        source.totalBuyFee(),
        source.totalSellFee(),
        source.totalSellTax(),
        source.totalBuyCost(),
        source.totalSellProceeds(),
        source.averageBuyPriceNet(),
        source.averageSellPriceNet(),
        source.realizedProfitNet(),
        source.evaluationProfitNet(),
        source.totalProfitNet(),
        source.currentPriceDate(),
        source.currentPriceUpdatedAt());
  }
}
