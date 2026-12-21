package net.luversof.web.gate.stock.httpexchange;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** 보유 월배당 ETF 와 KOSPI200 총수익의 비교. 값의 뜻은 api-stock 의 IndexComparisonResponse 참고. */
@HttpExchange(url = "/api/indexComparison", accept = MediaType.APPLICATION_JSON_VALUE)
public interface IndexComparisonClient {

  /** 지수 시세가 아직 없으면 asOf 가 null 이다. */
  @GetExchange
  Comparison compare(@RequestParam UUID userId);

  record Comparison(
      LocalDate asOf, List<YearReturn> indexYears, List<Point> indexPoints, List<Item> items) {}

  record YearReturn(
      int year,
      LocalDate from,
      boolean partial,
      BigDecimal returnPct,
      BigDecimal indexReturnPct,
      Split split) {}

  record PeriodReturn(int months, BigDecimal returnPct, BigDecimal indexReturnPct, Split split) {}

  record Split(BigDecimal pricePct, BigDecimal payoutPct) {}

  record Living(
      LocalDate startDate, BigDecimal spentPct, BigDecimal leftPct, BigDecimal indexLeftPct) {}

  record Point(LocalDate date, BigDecimal value) {}

  record Money(
      List<String> accountNames,
      BigDecimal paid,
      BigDecimal sold,
      BigDecimal dividends,
      BigDecimal value,
      BigDecimal indexValue) {

    /** 배당을 뺀 매매 · 평가 손익. */
    public BigDecimal priceProfit() {
      return value.add(sold).subtract(paid);
    }

    /** 배당까지 더한 손익. */
    public BigDecimal profit() {
      return priceProfit().add(dividends);
    }

    public BigDecimal indexProfit() {
      return indexValue.add(sold).add(dividends).subtract(paid);
    }

    public BigDecimal gap() {
      return value.subtract(indexValue);
    }
  }

  record PayoutChange(
      BigDecimal monthlyYieldPct,
      BigDecimal lastYear,
      BigDecimal previousYear,
      BigDecimal yearChangePct,
      BigDecimal recentAverage,
      BigDecimal baseAverage,
      BigDecimal recentChangePct) {}

  record HoldResult(int starts, int wins, BigDecimal medianGapPct) {}

  record Item(
      String symbol,
      String name,
      String kind,
      LocalDate startDate,
      BigDecimal totalReturnPct,
      BigDecimal indexTotalReturnPct,
      Split totalSplit,
      Living living,
      Living livingFromPeak,
      BigDecimal maxDrawdownPct,
      BigDecimal indexMaxDrawdownPct,
      BigDecimal upCapturePct,
      BigDecimal downCapturePct,
      BigDecimal currentDrawdownPct,
      BigDecimal indexCurrentDrawdownPct,
      HoldResult holdYear,
      BigDecimal taxableRatioPct,
      PayoutChange payoutChange,
      LocalDate latestPayoutDate,
      List<YearReturn> years,
      List<PeriodReturn> periods,
      List<Point> points,
      Money money) {}
}
