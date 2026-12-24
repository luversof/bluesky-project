package net.luversof.api.stock.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;

import net.luversof.api.stock.domain.StockDailyClosePrice;
import net.luversof.api.stock.service.PeriodReturnCalculator.PayoutPoint;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse.HoldResult;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse.Living;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse.PayoutChange;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse.PeriodReturn;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse.Point;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse.Split;
import net.luversof.api.stock.web.dto.response.IndexComparisonResponse.YearReturn;
import net.luversof.core.calendar.KrxTradingDays;

/**
 * 총수익 지수(분배금을 배당락일 종가로 다시 투자)와 그 비교.
 *
 * <p>견주는 지수(TR ETF)가 분배금을 다시 투자하므로 종목도 같은 방식으로 센다. {@link PeriodReturnCalculator} 의 합산 수익률도 같은
 * 셈법이다.
 */
final class IndexComparisonCalculator {

  /** 상장 뒤 첫 분배금까지 이보다 길면 앞 이력이 빠진 것으로 보고 첫 기준일부터 견준다. */
  static final int FIRST_PAYOUT_GAP_DAYS = 100;

  private IndexComparisonCalculator() {}

  /** 날짜 -> 총수익 배수(첫날 1). 원주가를 넣는다 - 수정 종가에는 분배금이 이미 들어 있어 두 번 센다. */
  static NavigableMap<LocalDate, Double> totalReturn(
      List<StockDailyClosePrice> rawAsc, List<PayoutPoint> payouts) {
    return totalReturn(rawAsc, payouts, true);
  }

  /** dividends 가 false 면 분배금을 세지 않는다. 지급 이력은 시작일을 정하는 데만 써서 두 비교가 같은 날부터 시작한다. */
  static NavigableMap<LocalDate, Double> totalReturn(
      List<StockDailyClosePrice> rawAsc, List<PayoutPoint> payouts, boolean dividends) {
    NavigableMap<LocalDate, Double> result = new TreeMap<>();
    if (rawAsc.isEmpty()) {
      return result;
    }
    LocalDate start = startDate(rawAsc.get(0).tradeDate(), payouts);
    StockDailyClosePrice previous = null;
    double factor = 1;
    for (StockDailyClosePrice price : rawAsc) {
      if (price.tradeDate().isBefore(start)) {
        continue;
      }
      if (previous != null) {
        BigDecimal payout =
            dividends
                ? PeriodReturnCalculator.sumPayouts(
                    payouts, previous.tradeDate(), price.tradeDate())
                : BigDecimal.ZERO;
        factor *=
            price.closePrice().add(payout).doubleValue() / previous.closePrice().doubleValue();
      }
      result.put(price.tradeDate(), factor);
      previous = price;
    }
    return result;
  }

  /**
   * 지수 앞에 상장 전 구간을 잇는다.
   *
   * @param lines "날짜,값" 줄. 값은 지수 첫날 종가(firstPrice)와 같은 눈금이고, # 줄은 설명
   */
  static NavigableMap<LocalDate, Double> withHistory(
      NavigableMap<LocalDate, Double> index, double firstPrice, List<String> lines) {
    NavigableMap<LocalDate, Double> result = new TreeMap<>();
    for (String line : lines) {
      if (!line.isBlank() && !line.startsWith("#")) {
        String[] cells = line.trim().split(",");
        result.put(LocalDate.parse(cells[0]), Double.parseDouble(cells[1]) / firstPrice);
      }
    }
    result.putAll(index);
    return result;
  }

  private static LocalDate startDate(LocalDate firstPrice, Collection<PayoutPoint> payouts) {
    return payouts.stream()
        .map(PayoutPoint::recordDate)
        .min(Comparator.naturalOrder())
        .filter(first -> ChronoUnit.DAYS.between(firstPrice, first) > FIRST_PAYOUT_GAP_DAYS)
        .orElse(firstPrice);
  }

  /** from 부터 to 까지의 수익률(%). 휴장이면 그 전 거래일로. 이력이 from 을 덮지 못하면 null. */
  static BigDecimal returnPct(
      NavigableMap<LocalDate, Double> series, LocalDate from, LocalDate to) {
    Map.Entry<LocalDate, Double> base = series.floorEntry(from);
    Map.Entry<LocalDate, Double> last = series.floorEntry(to);
    return base == null || last == null ? null : pct(last.getValue() / base.getValue() - 1);
  }

  /** 총수익률을 시세와 배당으로 나눈다. 이력이 from 을 덮지 못하면 null. */
  static Split split(
      List<StockDailyClosePrice> rawAsc, List<PayoutPoint> payouts, LocalDate from, LocalDate to) {
    StockDailyClosePrice base = PeriodReturnCalculator.lastOnOrBefore(rawAsc, from);
    StockDailyClosePrice last = PeriodReturnCalculator.lastOnOrBefore(rawAsc, to);
    if (base == null || last == null) {
      return null;
    }
    double basePrice = base.closePrice().doubleValue();
    BigDecimal payout =
        PeriodReturnCalculator.sumPayouts(payouts, base.tradeDate(), last.tradeDate());
    return new Split(
        pct(last.closePrice().doubleValue() / basePrice - 1),
        pct(payout.doubleValue() / basePrice));
  }

  /** 가장 높던 날. */
  static LocalDate peakDate(NavigableMap<LocalDate, Double> series) {
    return Collections.max(series.entrySet(), Map.Entry.comparingByValue()).getKey();
  }

  /** 주당 배당이 1 년 전 · 최근 1 년 평균과 견줘 얼마나 바뀌었는지. 이력이 모자라면 null. */
  static PayoutChange payoutChange(List<PayoutPoint> payouts, BigDecimal price) {
    List<BigDecimal> amounts =
        payouts.stream()
            .filter(payout -> payout.recordDate() != null && payout.amountPerShare() != null)
            .sorted(Comparator.comparing(PayoutPoint::recordDate).reversed())
            .map(PayoutPoint::amountPerShare)
            .toList();
    PayoutTrendCalculator.PayoutTrend trend = PayoutTrendCalculator.compute(amounts);
    if (trend == null || price.signum() <= 0) {
      return null;
    }
    int year = PayoutTrendCalculator.BASE_COUNT;
    BigDecimal last = null;
    BigDecimal previous = null;
    BigDecimal change = null;
    if (amounts.size() >= 2 * year) {
      last = sum(amounts.subList(0, year));
      previous = sum(amounts.subList(year, 2 * year));
      change = previous.signum() > 0 ? pct(last.doubleValue() / previous.doubleValue() - 1) : null;
    }
    return new PayoutChange(
        BigDecimal.valueOf(100)
            .multiply(trend.recentAveragePerShare())
            .divide(price, 4, RoundingMode.HALF_UP),
        last,
        previous,
        change,
        trend.recentAveragePerShare(),
        trend.baseAveragePerShare(),
        trend.changePct());
  }

  private static BigDecimal sum(List<BigDecimal> amounts) {
    return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /** 배당을 모두 썼을 때 남는 돈. 지수가 바닥나면 0, 이력이 from 을 덮지 못하면 null. */
  static Living living(
      List<StockDailyClosePrice> rawAsc,
      List<PayoutPoint> payouts,
      NavigableMap<LocalDate, Double> index,
      LocalDate from,
      LocalDate to) {
    StockDailyClosePrice base = PeriodReturnCalculator.lastOnOrBefore(rawAsc, from);
    Split split = split(rawAsc, payouts, from, to);
    var indexBase = index.floorEntry(from);
    var indexLast = index.floorEntry(to);
    if (split == null || indexBase == null || indexLast == null) {
      return null;
    }
    double basePrice = base.closePrice().doubleValue();
    double units = 1 / indexBase.getValue();
    for (PayoutPoint payout : payouts) {
      if (payout.recordDate() == null || payout.amountPerShare() == null) {
        continue;
      }
      LocalDate exDate = KrxTradingDays.exDividendDate(payout.recordDate());
      if (exDate.isAfter(base.tradeDate()) && !exDate.isAfter(to)) {
        units -=
            payout.amountPerShare().doubleValue() / basePrice / index.floorEntry(exDate).getValue();
      }
    }
    return new Living(
        from,
        split.payoutPct(),
        split.pricePct().add(BigDecimal.valueOf(100)),
        pct(Math.max(units, 0) * indexLast.getValue()));
  }

  /** 해마다의 수익률. 상장한 해는 첫날부터 세고 partial 로 표시한다. */
  static List<YearReturn> years(
      NavigableMap<LocalDate, Double> series,
      NavigableMap<LocalDate, Double> index,
      BiFunction<LocalDate, LocalDate, Split> splitOf) {
    List<YearReturn> result = new ArrayList<>();
    if (series.isEmpty()) {
      return result;
    }
    for (int year = series.firstKey().getYear(); year <= series.lastKey().getYear(); year++) {
      LocalDate yearEnd = LocalDate.of(year, 12, 31);
      LocalDate from = yearEnd.minusYears(1);
      boolean partial = series.floorKey(from) == null;
      if (partial) {
        from = series.firstKey();
      }
      result.add(
          new YearReturn(
              year,
              from,
              partial,
              returnPct(series, from, yearEnd),
              returnPct(index, from, yearEnd),
              splitOf.apply(from, yearEnd)));
    }
    return result;
  }

  /** 종목 이력이 기간을 덮지 못하면 지수만 싣는다. 둘 다 없으면 그 기간을 뺀다. */
  static List<PeriodReturn> periods(
      NavigableMap<LocalDate, Double> series,
      NavigableMap<LocalDate, Double> index,
      LocalDate today,
      List<Integer> months,
      BiFunction<LocalDate, LocalDate, Split> splitOf) {
    return months.stream()
        .map(count -> {
          LocalDate from = today.minusMonths(count);
          BigDecimal returnPct = returnPct(series, from, today);
          return new PeriodReturn(
              count,
              returnPct,
              returnPct(index, from, today),
              // 시세는 첫 배당보다 앞에서도 있다 - 총수익률 없이 나눈 값만 실으면 화면이 재투자 몫을 빼다 멈춘다
              returnPct == null ? null : splitOf.apply(from, today),
              drawdownPct(series, from, today),
              drawdownPct(index, from, today));
        })
        .filter(period -> period.returnPct() != null || period.indexReturnPct() != null)
        .toList();
  }

  /** from ~ to 안의 고점에서 가장 많이 내린 폭. 이력이 from 을 덮지 못하면 null. */
  private static BigDecimal drawdownPct(
      NavigableMap<LocalDate, Double> series, LocalDate from, LocalDate to) {
    LocalDate start = series.floorKey(from);
    return start == null ? null : maxDrawdownPct(series.subMap(start, true, to, true));
  }

  /** 고점에서 가장 많이 내린 폭(%, 0 이하). 자료가 없으면 null. */
  static BigDecimal maxDrawdownPct(NavigableMap<LocalDate, Double> series) {
    if (series.isEmpty()) {
      return null;
    }
    double peak = 0;
    double worst = 0;
    for (double value : series.values()) {
      peak = Math.max(peak, value);
      worst = Math.min(worst, value / peak - 1);
    }
    return pct(worst);
  }

  /** 고점에서 지금까지 내린 폭(%, 0 이하). 자료가 없으면 null. */
  static BigDecimal currentDrawdownPct(NavigableMap<LocalDate, Double> series) {
    if (series.isEmpty()) {
      return null;
    }
    double peak = series.values().stream().mapToDouble(Double::doubleValue).max().orElseThrow();
    return pct(series.lastEntry().getValue() / peak - 1);
  }

  /** 주마다 사서 months 개월씩 들고 있었을 때 지수를 이긴 횟수. 시작이 13 번(석 달)에 못 미치면 우연이 커서 null. */
  static HoldResult holdResult(
      NavigableMap<LocalDate, Double> series, NavigableMap<LocalDate, Double> index, int months) {
    List<Double> gaps = new ArrayList<>();
    for (LocalDate from : weekEnds(series)) {
      LocalDate to = from.plusMonths(months);
      if (to.isAfter(series.lastKey()) || index.floorKey(from) == null) {
        continue;
      }
      gaps.add(
          series.floorEntry(to).getValue() / series.get(from)
              - index.floorEntry(to).getValue() / index.floorEntry(from).getValue());
    }
    if (gaps.size() < 13) {
      return null;
    }
    gaps.sort(null);
    int wins = (int) gaps.stream().filter(gap -> gap > 0).count();
    double median = (gaps.get((gaps.size() - 1) / 2) + gaps.get(gaps.size() / 2)) / 2;
    return new HoldResult(gaps.size(), wins, pct(median));
  }

  /** 지수가 오른(up) 또는 내린 주에 종목이 따라간 비율(%). 그런 주가 없으면 null. */
  static BigDecimal capturePct(
      NavigableMap<LocalDate, Double> series, NavigableMap<LocalDate, Double> index, boolean up) {
    double itemSum = 0;
    double indexSum = 0;
    LocalDate previous = null;
    for (LocalDate date : weekEnds(series)) {
      if (previous != null && index.floorEntry(previous) != null) {
        double indexMove =
            Math.log(index.floorEntry(date).getValue() / index.floorEntry(previous).getValue());
        if (up ? indexMove > 0 : indexMove < 0) {
          indexSum += indexMove;
          itemSum += Math.log(series.get(date) / series.get(previous));
        }
      }
      previous = date;
    }
    return indexSum == 0 ? null : pct(itemSum / indexSum);
  }

  /**
   * 주마다 한 점에 months 개월 전 시작일을 더한다 - 주말 점만 있으면 "12개월" 선이 며칠 앞에서 출발해 {@link #periods} 의 수익률과 어긋난다.
   */
  static List<Point> chartPoints(
      NavigableMap<LocalDate, Double> series, LocalDate today, List<Integer> months) {
    Set<LocalDate> dates = new TreeSet<>(weekEnds(series));
    months.stream()
        .map(count -> series.floorKey(today.minusMonths(count)))
        .filter(Objects::nonNull)
        .forEach(dates::add);
    return dates.stream()
        .map(date ->
            new Point(
                date, BigDecimal.valueOf(series.get(date) * 100).setScale(2, RoundingMode.HALF_UP)))
        .toList();
  }

  /** 주마다 마지막 거래일. */
  static Collection<LocalDate> weekEnds(NavigableMap<LocalDate, Double> series) {
    Map<Integer, LocalDate> byWeek = new TreeMap<>();
    for (LocalDate date : series.keySet()) {
      byWeek.put(
          date.get(IsoFields.WEEK_BASED_YEAR) * 100 + date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
          date);
    }
    return byWeek.values();
  }

  private static BigDecimal pct(double ratio) {
    return BigDecimal.valueOf(ratio * 100).setScale(1, RoundingMode.HALF_UP);
  }
}
