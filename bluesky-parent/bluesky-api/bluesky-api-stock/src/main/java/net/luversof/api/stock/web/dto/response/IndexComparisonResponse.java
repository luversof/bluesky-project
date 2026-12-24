package net.luversof.api.stock.web.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 보유 월배당 ETF 와 KOSPI200 총수익 지수의 비교.
 *
 * @param asOf 지수의 마지막 시세일. 지수 시세가 아직 없으면 null
 * @param others 월배당 목록에 있지만 지금 보유하지 않은 종목. 내 돈이 없어 money 는 null
 * @param markets 견줄 시장 · 업종 · 해외 · 채권 ETF. 수익률과 차트 점만 있고 나머지는 null
 * @param alternatives 같은 날 같은 돈으로 시장 ETF 를 샀다면 지금 얼마인지
 */
public record IndexComparisonResponse(
    LocalDate asOf,
    List<YearReturn> indexYears,
    List<Point> indexPoints,
    List<MoneyPoint> moneyPoints,
    List<Item> items,
    List<Item> others,
    List<Item> markets,
    List<Alternative> alternatives) {

  /**
   * 내 종목 대신 살 수 있었던 것.
   *
   * @param values 보유 종목 식별자마다, 그 종목에 넣고 뺀 돈이 여기 있었다면 지금 얼마인지. 첫 매수 때 시세가 없던 종목은 빠진다
   */
  public record Alternative(
      String symbol, String name, String kind, Map<UUID, BigDecimal> values) {}

  /** 그 주까지의 내 손익과 지수를 샀다면 냈을 손익(원, 받은 배당 포함). items 의 money 를 모두 더한 것이고 마지막 점은 그 합과 같다. */
  public record MoneyPoint(LocalDate date, BigDecimal profit, BigDecimal indexProfit) {}

  /** 한 해. partial 이면 상장한 해라 from 부터 센 값이고, 지수도 같은 구간으로 센다. 지수 자신의 해는 split 이 null. */
  public record YearReturn(
      int year,
      LocalDate from,
      boolean partial,
      BigDecimal returnPct,
      BigDecimal indexReturnPct,
      Split split) {}

  /**
   * 총수익률을 나눈 것. 나머지(총수익률 - 시세 - 배당)가 배당을 다시 투자해 더 벌거나 잃은 몫이다.
   *
   * @param pricePct 시세만의 수익률
   * @param payoutPct 그동안의 배당 합계 / 첫날 가격(세전)
   */
  public record Split(BigDecimal pricePct, BigDecimal payoutPct) {}

  /**
   * 배당을 모두 썼을 때 남는 돈. 지수 쪽은 종목이 배당을 줄 때마다 같은 금액을 팔아 쓴다. 비율은 모두 첫 돈 = 100.
   *
   * @param spentPct 쓴 배당(세전), leftPct 는 종목에 남은 돈, indexLeftPct 는 지수에 남은 돈
   */
  public record Living(
      LocalDate startDate, BigDecimal spentPct, BigDecimal leftPct, BigDecimal indexLeftPct) {}

  /**
   * @param drawdownPct 그 기간 안의 고점에서 가장 크게 내린 폭(%, 0 이하). 일별 종가로 센다
   * @param indexDrawdownPct 같은 기간 지수의 폭
   */
  public record PeriodReturn(
      int months,
      BigDecimal returnPct,
      BigDecimal indexReturnPct,
      Split split,
      BigDecimal drawdownPct,
      BigDecimal indexDrawdownPct) {}

  /**
   * 매주 한 번씩 사서 같은 기간 들고 있었을 때 지수와의 비교.
   *
   * @param starts 시작한 횟수, wins 는 그중 지수를 이긴 횟수
   * @param medianGapPct 지수와의 수익률 차이의 가운데값(%p)
   */
  public record HoldResult(int starts, int wins, BigDecimal medianGapPct) {}

  /** 총수익 지수 한 점(주 마지막 거래일). 값은 시작일 = 100. */
  public record Point(LocalDate date, BigDecimal value) {}

  /**
   * 내 돈. 같은 날 같은 금액으로 지수를 사고팔고, 받은 배당만큼 지수를 팔았다면과 견준다.
   *
   * @param paid 산 금액(수수료 포함)
   * @param sold 판 금액(세금 · 수수료 뺀 값)
   * @param dividends 받은 배당(세금 · 수수료 뺀 값)
   * @param indexValue 지수였다면 지금 평가액
   */
  public record Money(
      List<String> accountNames,
      BigDecimal paid,
      BigDecimal sold,
      BigDecimal dividends,
      BigDecimal value,
      BigDecimal indexValue,
      BigDecimal totalPaid,
      BigDecimal totalProfit) {}

  /**
   * @param stockItemId 종목 상세로 가는 id. 등록해 둔 종목이 아니면 null
   * @param kind COVERED_CALL · REIT · OTHER, 개별 주식은 STOCK
   * @param startDate 비교를 시작한 날(상장일, 지급 이력이 늦게 시작하면 그 첫 기준일)
   * @param living 배당을 모두 썼을 때 남는 돈. livingFromPeak 는 지수가 가장 높던 날부터 센 것(그날보다 늦게 상장했거나 그날이 한 달 안이면
   *     null)
   * @param upCapturePct 지수가 오른 주에 따라 오른 비율, downCapturePct 는 내린 주에 따라 내린 비율
   * @param currentDrawdownPct 고점에서 지금까지 내린 폭
   * @param holdYear 12 개월씩 들고 있었을 때 지수와의 비교. 이력이 짧으면 null
   * @param taxableRatioPct 최근 1 년 분배금 중 과세표준 비율
   * @param payoutChange 주당 배당의 변화(6 회보다 적게 줬으면 null)
   * @param latestPayoutDate 반영한 마지막 분배금의 지급기준일
   */
  public record Item(
      UUID stockItemId,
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

  /**
   * 주당 배당의 변화. 대상이 모두 월 1 회 지급이라 회 수로 센다.
   *
   * @param monthlyYieldPct 최근 3 회 평균이 지금 시세의 몇 % 인지(한 달치)
   * @param lastYear 최근 12 회 합(24 회보다 적게 줬으면 앞 해가 없어 lastYear · previousYear · yearChangePct 는 null)
   * @param previousYear 그 앞 12 회 합
   * @param recentAverage 최근 3 회 평균
   * @param baseAverage 최근 12 회 평균
   */
  public record PayoutChange(
      BigDecimal monthlyYieldPct,
      BigDecimal lastYear,
      BigDecimal previousYear,
      BigDecimal yearChangePct,
      BigDecimal recentAverage,
      BigDecimal baseAverage,
      BigDecimal recentChangePct) {}
}
