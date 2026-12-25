package net.luversof.web.gate.stock.httpexchange;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** 월배당 ETF 와 KOSPI200 총수익의 비교. 값의 뜻은 api-stock 의 IndexComparisonResponse 참고. */
@HttpExchange(url = "/api/indexComparison", accept = MediaType.APPLICATION_JSON_VALUE)
public interface IndexComparisonClient {

  /** 지수 시세가 아직 없으면 asOf 가 null 이다. dividends 가 false 면 종목과 지수 모두 배당을 빼고 시세만 견준다. */
  @GetExchange
  Comparison compare(@RequestParam UUID userId, @RequestParam boolean dividends);

  /** 월배당 목록 밖의 보유 종목(money 가 있다)과, 견줄 개별 주식(money 가 null). */
  @GetExchange("/stocks")
  List<Item> stocks(@RequestParam UUID userId, @RequestParam boolean dividends);

  /** 코스피200 총수익 지수(날짜 -> 배수). 2016-12-01 부터이며 시세가 없으면 비어 있다. */
  @GetExchange("/index")
  NavigableMap<LocalDate, Double> index();

  /** items 는 보유 종목, others 는 월배당 목록에 있지만 보유하지 않은 종목(money 가 null). */
  record Comparison(
      LocalDate asOf,
      List<YearReturn> indexYears,
      List<Point> indexPoints,
      List<MoneyPoint> moneyPoints,
      List<Item> items,
      List<Item> others,
      List<Item> markets,
      List<Alternative> alternatives) {

    /** 배포 중 옛 API 는 alternatives 를 주지 않는다. */
    public Comparison {
      alternatives = alternatives == null ? List.of() : alternatives;
    }
  }

  /** 내 종목 대신 살 수 있었던 시장 ETF. values 는 종목 식별자마다 그 돈이 지금 얼마일지, 견줄 수 없는 종목은 빠진다. */
  record Alternative(String symbol, String name, String kind, Map<UUID, BigDecimal> values) {}

  record MoneyPoint(LocalDate date, BigDecimal profit, BigDecimal indexProfit) {}

  record YearReturn(
      int year,
      LocalDate from,
      boolean partial,
      BigDecimal returnPct,
      BigDecimal indexReturnPct,
      Split split) {}

  /** drawdownPct 는 그 기간 안의 고점에서 가장 크게 내린 폭(%, 0 이하). */
  record PeriodReturn(
      int months,
      BigDecimal returnPct,
      BigDecimal indexReturnPct,
      Split split,
      BigDecimal drawdownPct,
      BigDecimal indexDrawdownPct) {}

  record Split(BigDecimal pricePct, BigDecimal payoutPct) {}

  record Point(LocalDate date, BigDecimal value) {}

  /** totalPaid · totalProfit 만 그 종목을 다 판 계좌까지 센다. 나머지는 지금 가진 계좌만이다. */
  record Money(
      List<String> accountNames,
      BigDecimal paid,
      BigDecimal sold,
      BigDecimal dividends,
      BigDecimal value,
      BigDecimal indexValue,
      BigDecimal totalPaid,
      BigDecimal totalProfit) {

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
      UUID stockItemId,
      String symbol,
      String name,
      String kind,
      LocalDate startDate,
      BigDecimal totalReturnPct,
      BigDecimal indexTotalReturnPct,
      Split totalSplit,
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
