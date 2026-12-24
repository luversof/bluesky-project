package net.luversof.web.gate.stock.dto.response;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MonthlyDividendSnapshotResponse(
    UUID id,
    UUID userId,
    UUID stockItemId,
    String stockItemSymbol,
    String stockItemName,
    LocalDate asOfDate,
    BigDecimal latestMonthlyDividendPerShare,
    BigDecimal averageMonthlyDividendPerShare1y,
    BigDecimal averageTaxableBaseRatio1y,
    Integer heldQuantity,
    BigDecimal averageBuyPrice,
    BigDecimal currentPrice,
    BigDecimal currentMarketValue,
    BigDecimal expectedMonthlyDividend,
    BigDecimal expectedMonthlyYieldPct,
    BigDecimal expectedAnnualYieldPct,
    BigDecimal expectedMonthlyYieldOnCostPct,
    BigDecimal expectedAnnualYieldOnCostPct,
    BigDecimal expectedTaxableBaseAmount,
    BigDecimal totalReturnOnCostPct,
    BigDecimal expectedCombinedReturnPct,
    Instant updatedDate) {

  /** 수량을 바꾸고 수량에 비례하는 금액(평가액 · 예상 배당 · 과세표준)을 다시 낸 사본. 비율과 1주당 값은 그대로다. */
  public MonthlyDividendSnapshotResponse withHeldQuantity(int quantity) {
    BigDecimal count = BigDecimal.valueOf(quantity);
    BigDecimal dividend =
        averageMonthlyDividendPerShare1y == null
            ? expectedMonthlyDividend
            : averageMonthlyDividendPerShare1y.multiply(count);
    BigDecimal taxable =
        expectedTaxableBaseAmount == null || heldQuantity == null || heldQuantity == 0
            ? expectedTaxableBaseAmount
            : expectedTaxableBaseAmount
                .multiply(count)
                .divide(BigDecimal.valueOf(heldQuantity), 4, RoundingMode.HALF_UP);
    return new MonthlyDividendSnapshotResponse(
        id,
        userId,
        stockItemId,
        stockItemSymbol,
        stockItemName,
        asOfDate,
        latestMonthlyDividendPerShare,
        averageMonthlyDividendPerShare1y,
        averageTaxableBaseRatio1y,
        quantity,
        averageBuyPrice,
        currentPrice,
        currentPrice == null ? currentMarketValue : currentPrice.multiply(count),
        dividend,
        expectedMonthlyYieldPct,
        expectedAnnualYieldPct,
        expectedMonthlyYieldOnCostPct,
        expectedAnnualYieldOnCostPct,
        taxable,
        totalReturnOnCostPct,
        expectedCombinedReturnPct,
        updatedDate);
  }
}
