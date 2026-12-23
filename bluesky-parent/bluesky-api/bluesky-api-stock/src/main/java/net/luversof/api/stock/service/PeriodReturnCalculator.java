package net.luversof.api.stock.service;

import static net.luversof.api.stock.util.StockMath.percent;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

import net.luversof.api.stock.domain.StockDailyClosePrice;
import net.luversof.core.calendar.KrxTradingDays;

/**
 * 기간 수익률(사용자 요청 2026-09-21: "연 성장률 기준 수익률 · 배당 수익률 · 합산 수익률과 1 · 3 · 6 · 12 개월 수익률").
 *
 * <p>두 가지를 낸다.
 *
 * <ul>
 *   <li><b>가격 수익률</b> = (기말 종가 - 기초 종가) &divide; 기초 종가. 분배금을 뺀 순수 가격 변화다.
 *   <li><b>합산(총) 수익률</b> = 그 기간 분배금을 배당락일 종가로 다시 산 수익률. 커버드콜처럼 분배금이 큰 상품은 이 값으로 견줘야 한다 &mdash; 분배금만
 *       보면 원금이 줄어드는 상품을 좋게 오해한다.
 * </ul>
 *
 * <p>분배금은 <b>배당락일</b>(지급기준일의 앞 거래일)로 센다. 가격이 떨어지는 날이 그날이므로, 지급일로 세면 가격 하락과 분배금이 서로 다른 기간에 들어가 합산이
 * 어긋난다. 예전엔 기준일로 셌다 - 국내 시장은 기준일 하루 전 거래일에 가격이 떨어져서, 기초일이 그 사이(금 · 토 · 일)에 걸리면 이미 떨어진 가격에 분배금을 또 더해
 * 한 번 치 분배금만큼 부풀었다(2026-10-28 감사).
 *
 * <p><b>이력이 모자라면 아무 값도 내지 않는다</b>(null). 열흘치 이력으로 "1 년 수익률" 을 적으면 거짓이 된다 &mdash; 화면은 대신 이력 시작일을
 * 알린다.
 */
public final class PeriodReturnCalculator {

  private PeriodReturnCalculator() {}

  /** 한 기간의 결과. 기초 날짜를 함께 돌려줘 화면이 "무엇과 견줬는지" 를 말할 수 있게 한다. */
  public record PeriodReturn(
      int months, LocalDate baseDate, BigDecimal priceReturnPct, BigDecimal totalReturnPct) {}

  /** 분배금 한 건(지급기준일 · 주당 금액). 이 계산기는 도메인 객체를 모른다. */
  public record PayoutPoint(LocalDate recordDate, BigDecimal amountPerShare) {}

  /**
   * 기간 수익률.
   *
   * @param pricesAsc 날짜 오름차순 종가(거래량 0 인 날은 이미 빠져 있다)
   * @param payouts 분배금(순서 무관)
   * @param today 기준일
   * @param months 거슬러 갈 개월 수
   * @return 이력이 그 기간을 덮지 못하면 {@code null}
   */
  public static PeriodReturn compute(
      List<StockDailyClosePrice> pricesAsc,
      List<PayoutPoint> payouts,
      LocalDate today,
      int months) {
    if (pricesAsc == null || pricesAsc.size() < 2 || today == null || months <= 0) {
      return null;
    }

    LocalDate target = today.minusMonths(months);
    StockDailyClosePrice base = lastOnOrBefore(pricesAsc, target);
    if (base == null) {
      // 이력이 기간을 못 덮는다 - 지어내지 않는다.
      return null;
    }

    StockDailyClosePrice last = pricesAsc.get(pricesAsc.size() - 1);
    if (last.tradeDate() == null
        || !last.tradeDate().isAfter(base.tradeDate())
        || base.closePrice() == null
        || base.closePrice().signum() <= 0
        || last.closePrice() == null) {
      return null;
    }

    BigDecimal priceChange = last.closePrice().subtract(base.closePrice());
    return new PeriodReturn(
        months,
        base.tradeDate(),
        percent(priceChange, base.closePrice()),
        reinvestedPct(pricesAsc, payouts, base, last));
  }

  /**
   * 분배금을 배당락일 종가로 다시 산 수익률(%). 지수 비교({@link IndexComparisonCalculator#totalReturn})와 같은 값이다 - 예전엔
   * 분배금을 더하기만 해서 같은 ETF 의 1 년 수익률이 두 메뉴에서 달랐다(2026-12-23).
   */
  private static BigDecimal reinvestedPct(
      List<StockDailyClosePrice> pricesAsc,
      List<PayoutPoint> payouts,
      StockDailyClosePrice base,
      StockDailyClosePrice last) {
    // 배당락일은 분배금마다 한 번만 구한다 - 날마다 구하면 종목 x 기간 x 거래일만큼 휴장일 표를 뒤진다.
    NavigableMap<LocalDate, BigDecimal> byExDate = new TreeMap<>();
    for (PayoutPoint payout : payouts == null ? List.<PayoutPoint>of() : payouts) {
      if (payout != null && payout.recordDate() != null && payout.amountPerShare() != null) {
        byExDate.merge(
            KrxTradingDays.exDividendDate(payout.recordDate()),
            payout.amountPerShare(),
            BigDecimal::add);
      }
    }

    double factor = last.closePrice().doubleValue() / base.closePrice().doubleValue();
    LocalDate previous = base.tradeDate();
    for (StockDailyClosePrice price : pricesAsc) {
      if (price.tradeDate() == null || !price.tradeDate().isAfter(previous)) {
        continue;
      }
      for (BigDecimal payout : byExDate.subMap(previous, false, price.tradeDate(), true).values()) {
        factor *= 1 + payout.doubleValue() / price.closePrice().doubleValue();
      }
      previous = price.tradeDate();
    }
    return BigDecimal.valueOf((factor - 1) * 100).setScale(2, RoundingMode.HALF_UP);
  }

  /** 기간 안 분배금 합 - 배당락일이 기초일 <b>다음날</b>부터 기말일까지인 것. 배당락일이 기초일인 분배금은 이미 기초 가격에 반영돼 있다. */
  static BigDecimal sumPayouts(
      List<PayoutPoint> payouts, LocalDate afterDate, LocalDate untilDate) {
    if (payouts == null || payouts.isEmpty()) {
      return BigDecimal.ZERO;
    }

    BigDecimal sum = BigDecimal.ZERO;
    for (PayoutPoint payout : payouts) {
      if (payout == null || payout.recordDate() == null || payout.amountPerShare() == null) {
        continue;
      }
      LocalDate exDate = KrxTradingDays.exDividendDate(payout.recordDate());
      if (exDate.isAfter(afterDate) && !exDate.isAfter(untilDate)) {
        sum = sum.add(payout.amountPerShare());
      }
    }
    return sum;
  }

  /** 그 날 또는 그 전의 마지막 종가(휴장일이면 직전 거래일). 날짜 오름차순 목록을 뒤에서부터 본다. */
  static StockDailyClosePrice lastOnOrBefore(List<StockDailyClosePrice> pricesAsc, LocalDate date) {
    for (int index = pricesAsc.size() - 1; index >= 0; index--) {
      StockDailyClosePrice point = pricesAsc.get(index);
      if (point.tradeDate() != null && !point.tradeDate().isAfter(date)) {
        return point;
      }
    }
    return null;
  }

  /**
   * 기간 수익률에 쓸 종가 시계열 - 원주가가 오늘까지 있으면 원주가, 아니면 수정 종가(2026-10-02).
   *
   * <p>수정 종가는 받은 때마다 분배금 수정 기준이 다르다 - 처음 한꺼번에 받은 옛 날은 분배금만큼 깎여 있고 매일 이어 받은 최근 날은 그대로다. 기초 가격이 깎여
   * 있으면 가격 수익률이 부풀고, 합산 수익률은 거기에 분배금을 또 더해 두 번 센다(종목코드 12 개월 기초 원주가 N / 수정 N). 원주가는 실제 거래 가격이라 분배금은
   * 합산에서 한 번만 들어간다. 원주가의 마지막 날이 수정 종가의 마지막 날과 다르면(오늘 원주가가 아직 없다) 기말이 어긋나므로 예전대로 수정 종가를 쓴다.
   */
  public static List<StockDailyClosePrice> preferRaw(
      List<StockDailyClosePrice> rawAsc, List<StockDailyClosePrice> adjustedAsc) {
    if (rawAsc == null || rawAsc.isEmpty() || adjustedAsc == null || adjustedAsc.isEmpty()) {
      return adjustedAsc;
    }
    LocalDate rawLast = rawAsc.get(rawAsc.size() - 1).tradeDate();
    LocalDate adjustedLast = adjustedAsc.get(adjustedAsc.size() - 1).tradeDate();
    return rawLast != null && rawLast.equals(adjustedLast) ? rawAsc : adjustedAsc;
  }
}
