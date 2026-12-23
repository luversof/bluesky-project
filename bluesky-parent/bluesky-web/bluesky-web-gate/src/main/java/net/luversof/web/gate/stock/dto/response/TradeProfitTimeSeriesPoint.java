package net.luversof.web.gate.stock.dto.response;

import static net.luversof.web.gate.stock.util.StockAmountUtil.nz;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TradeProfitTimeSeriesPoint(
    Instant timestamp,
    BigDecimal cumulativeRealizedProfit,
    BigDecimal dailyRealizedProfit,
    long tradeCount,
    long buyCount,
    long tradeVolume,
    BigDecimal totalHoldingsValue,
    BigDecimal totalHoldingsCost,
    BigDecimal cumulativeTotalProfit,
    BigDecimal cumulativeDividend) {

  /** 그날 무엇이든 들고 있었는가. */
  public boolean holding() {
    return nz(totalHoldingsValue).signum() != 0 || nz(totalHoldingsCost).signum() != 0;
  }
}
