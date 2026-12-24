package net.luversof.api.stock.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.api.stock.constant.TradeType;
import net.luversof.api.stock.domain.Dividend;
import net.luversof.api.stock.domain.StockDailyClosePrice;
import net.luversof.api.stock.domain.Trade;
import net.luversof.api.stock.service.PeriodReturnCalculator.PayoutPoint;

/** 지수 비교 계산. 값은 모두 지어낸 것이다. */
class IndexComparisonTest {

  private static final UUID ID = UUID.randomUUID();

  @Test
  void 분배금은_배당락일에_다시_투자한다() {
    // 2025-01-10(금) 기준일 -> 배당락 01-09(목). 가격이 분배금만큼 떨어져도 총수익은 그대로다.
    var series =
        IndexComparisonCalculator.totalReturn(
            prices("2025-01-08", 1000, "2025-01-09", 900, "2025-01-10", 990),
            List.of(payout("2025-01-10", 100)));

    assertThat(series.get(LocalDate.parse("2025-01-09"))).isEqualTo(1.0);
    assertThat(series.lastEntry().getValue()).isCloseTo(1.1, within());
  }

  @Test
  void 배당을_빼면_시세만_세고_시작일은_그대로다() {
    // 첫 지급이 상장 100 일 뒤라 앞 이력이 빠진 종목. 배당을 빼도 첫 기준일부터 견줘야 두 비교가 같은 구간이다.
    var prices = prices("2025-01-02", 1000, "2025-07-01", 900, "2025-07-02", 990);
    var payouts = List.of(payout("2025-07-01", 100), payout("2025-07-03", 90));

    var withDividends = IndexComparisonCalculator.totalReturn(prices, payouts, true);
    var priceOnly = IndexComparisonCalculator.totalReturn(prices, payouts, false);

    assertThat(priceOnly.keySet()).isEqualTo(withDividends.keySet());
    assertThat(priceOnly.firstKey()).isEqualTo("2025-07-01");
    assertThat(priceOnly.lastEntry().getValue()).isCloseTo(1.1, within());
    assertThat(withDividends.lastEntry().getValue()).isCloseTo(1.2, within());
  }

  @Test
  void 차트_점에는_기간의_시작일도_있다() {
    // 04-05 의 한 달 전은 그 주의 끝(03-07)이 아니라 03-05 다. 12개월 전은 이력이 없어 더하지 않는다.
    NavigableMap<LocalDate, Double> series =
        new TreeMap<>(
            Map.of(
                LocalDate.parse("2025-03-03"), 1.0,
                LocalDate.parse("2025-03-05"), 1.1,
                LocalDate.parse("2025-03-07"), 1.2,
                LocalDate.parse("2025-04-05"), 1.3));

    assertThat(
            IndexComparisonCalculator.chartPoints(
                series, LocalDate.parse("2025-04-05"), List.of(1, 12)))
        .extracting(point -> point.date().toString())
        .containsExactly("2025-03-05", "2025-03-07", "2025-04-05");
  }

  @Test
  void 총수익률을_시세와_배당으로_나눈다() {
    // 1,000 원 -> 배당 100 원 뒤 900 원 -> 990 원. 시세 -1%, 배당 +10%, 총수익 +10%(재투자 몫 +1%).
    var prices = prices("2025-01-08", 1000, "2025-01-09", 900, "2025-01-10", 990);
    var payouts = List.of(payout("2025-01-10", 100));
    LocalDate from = LocalDate.parse("2025-01-08");
    LocalDate to = LocalDate.parse("2025-01-10");

    var split = IndexComparisonCalculator.split(prices, payouts, from, to);

    assertThat(split.pricePct()).isEqualByComparingTo("-1");
    assertThat(split.payoutPct()).isEqualByComparingTo("10");
    assertThat(
            IndexComparisonCalculator.returnPct(
                IndexComparisonCalculator.totalReturn(prices, payouts), from, to))
        .isEqualByComparingTo("10");
    assertThat(IndexComparisonCalculator.split(prices, payouts, from.minusDays(1), to)).isNull();
  }

  @Test
  void 배당만큼_지수를_팔아_썼다면_남는_돈을_낸다() {
    // 배당락일 1/9 에 지수는 2 배다. 첫 돈의 10% 를 팔면 0.05 좌가 줄고, 남은 0.95 좌가 4 배가 되어 380.
    var prices = prices("2025-01-08", 1000, "2025-01-09", 900, "2025-01-10", 990);
    var index = series("2025-01-08", 1.0, "2025-01-09", 2.0, "2025-01-10", 4.0);
    LocalDate from = LocalDate.parse("2025-01-08");
    LocalDate to = LocalDate.parse("2025-01-10");

    var living =
        IndexComparisonCalculator.living(
            prices, List.of(payout("2025-01-10", 100)), index, from, to);

    assertThat(living.spentPct()).isEqualByComparingTo("10");
    assertThat(living.leftPct()).isEqualByComparingTo("99");
    assertThat(living.indexLeftPct()).isEqualByComparingTo("380");
    assertThat(
            IndexComparisonCalculator.living(
                    prices, List.of(payout("2025-01-10", 3000)), index, from, to)
                .indexLeftPct())
        .isEqualByComparingTo("0");
    assertThat(IndexComparisonCalculator.living(prices, List.of(), index, from.minusDays(1), to))
        .isNull();
    assertThat(
            IndexComparisonCalculator.peakDate(
                series("2025-01-08", 1.0, "2025-01-09", 2.0, "2025-01-10", 1.5)))
        .isEqualTo("2025-01-09");
  }

  @Test
  void 과세표준만큼만_세금을_뺀다() {
    var payout = new net.luversof.api.stock.domain.MonthlyDividendPayout();
    payout.setRecordDate(LocalDate.parse("2025-01-10"));
    payout.setDividendAmountPerShare(new BigDecimal("100"));
    assertThat(IndexComparisonService.net(payout).amountPerShare()).isEqualByComparingTo("100");

    payout.setTaxableBasePerShare(new BigDecimal("50"));
    assertThat(IndexComparisonService.net(payout).amountPerShare()).isEqualByComparingTo("92.3");
  }

  @Test
  void 주당_배당을_앞_해와_최근_석_달로_견준다() {
    // 앞 해 12 회는 100 씩, 최근 해는 9 회 200 뒤 3 회 100. 자료 순서는 뒤섞여 온다.
    var payouts = new java.util.ArrayList<PayoutPoint>();
    for (int i = 0; i < 24; i++) {
      payouts.add(
          payout(
              LocalDate.parse("2024-01-15").plusMonths(i).toString(),
              i >= 12 && i < 21 ? 200 : 100));
    }
    java.util.Collections.shuffle(payouts, new java.util.Random(1));

    var change = IndexComparisonCalculator.payoutChange(payouts, new BigDecimal("10000"));

    assertThat(change.monthlyYieldPct()).isEqualByComparingTo("1");
    assertThat(change.lastYear()).isEqualByComparingTo("2100");
    assertThat(change.previousYear()).isEqualByComparingTo("1200");
    assertThat(change.yearChangePct()).isEqualByComparingTo("75");
    assertThat(change.recentAverage()).isEqualByComparingTo("100");
    assertThat(change.baseAverage()).isEqualByComparingTo("175");
    assertThat(change.recentChangePct()).isEqualByComparingTo("-42.86");

    payouts.sort(java.util.Comparator.comparing(PayoutPoint::recordDate));
    var shorter =
        IndexComparisonCalculator.payoutChange(payouts.subList(1, 24), new BigDecimal("10000"));
    assertThat(shorter.yearChangePct()).isNull();
    assertThat(shorter.recentChangePct()).isNotNull();
    assertThat(
            IndexComparisonCalculator.payoutChange(payouts.subList(0, 5), new BigDecimal("10000")))
        .isNull();
  }

  @Test
  void 지급_이력이_늦게_시작하면_그날부터_견준다() {
    var prices = prices("2024-01-02", 1000, "2024-07-01", 800, "2024-07-31", 880);

    assertThat(
            IndexComparisonCalculator.totalReturn(prices, List.of(payout("2024-07-01", 10)))
                .firstKey())
        .isEqualTo("2024-07-01");
    assertThat(
            IndexComparisonCalculator.totalReturn(prices, List.of(payout("2024-02-01", 10)))
                .firstKey())
        .isEqualTo("2024-01-02");
  }

  @Test
  void 상장한_해는_상장일부터_지수도_같은_구간으로_센다() {
    var item = series("2024-07-01", 1.0, "2024-12-30", 1.2, "2025-12-30", 1.5);
    var index = series("2023-12-28", 1.0, "2024-07-01", 2.0, "2024-12-30", 2.2, "2025-12-30", 3.3);

    var years = IndexComparisonCalculator.years(item, index, (from, to) -> null);

    assertThat(years.get(0).partial()).isTrue();
    assertThat(years.get(0).returnPct()).isEqualByComparingTo("20");
    assertThat(years.get(0).indexReturnPct()).isEqualByComparingTo("10");
    assertThat(years.get(1).partial()).isFalse();
    assertThat(years.get(1).returnPct()).isEqualByComparingTo("25");
    assertThat(years.get(1).indexReturnPct()).isEqualByComparingTo("50");
  }

  @Test
  void 종목이_늦게_상장했으면_지수만_싣는다() {
    var item = series("2025-09-01", 1.0, "2025-12-01", 1.1);
    var index = series("2025-06-01", 1.0, "2025-12-01", 1.5);

    var periods =
        IndexComparisonCalculator.periods(
            item, index, LocalDate.parse("2025-12-01"), List.of(6), (from, to) -> null);

    assertThat(periods.get(0).returnPct()).isNull();
    assertThat(periods.get(0).indexReturnPct()).isEqualByComparingTo("50");
  }

  @Test
  void 지수_앞에_상장_전_구간을_같은_눈금으로_잇는다() {
    var index = series("2017-11-21", 1.0, "2017-11-22", 1.1);

    var joined =
        IndexComparisonCalculator.withHistory(index, 200, List.of("# 설명", "2017-11-20,100"));

    assertThat(
            IndexComparisonCalculator.returnPct(
                joined, LocalDate.parse("2017-11-20"), LocalDate.parse("2017-11-22")))
        .isEqualByComparingTo("120");
  }

  @Test
  void 실려_있는_상장_전_자료는_상장일_바로_앞까지_이어진다() {
    var history =
        IndexComparisonCalculator.withHistory(
            new java.util.TreeMap<>(), 10045, IndexComparisonService.readIndexHistory());

    assertThat(history.firstKey()).isBefore("2016-12-21");
    assertThat(history.lastKey()).isEqualTo("2017-11-20");
    assertThat(history.size()).isGreaterThan(230);
    assertThat(history.values()).allMatch(value -> value > 0.5 && value < 1.2);
  }

  @Test
  void 이력이_기간을_덮지_못하면_그_기간을_빼고_낸다() {
    var item = series("2025-09-01", 1.0, "2025-12-01", 1.1);

    assertThat(
            IndexComparisonCalculator.periods(
                item, item, LocalDate.parse("2025-12-01"), List.of(3, 6), (from, to) -> null))
        .singleElement()
        .satisfies(period -> assertThat(period.months()).isEqualTo(3));
  }

  @Test
  void 첫_배당보다_앞에서_시작하는_기간은_시세와_배당도_비운다() {
    var prices = prices("2024-01-02", 1000, "2025-01-02", 1100, "2025-06-02", 1200);
    var payouts = List.of(payout("2025-01-03", 50));
    var item = IndexComparisonCalculator.totalReturn(prices, payouts);
    var index = series("2024-01-02", 1.0, "2025-06-02", 1.5);

    assertThat(
            IndexComparisonCalculator.periods(
                item,
                index,
                LocalDate.parse("2025-06-02"),
                List.of(12),
                (from, to) -> IndexComparisonCalculator.split(prices, payouts, from, to)))
        .singleElement()
        .satisfies(period -> {
          assertThat(period.returnPct()).isNull();
          assertThat(period.split()).isNull();
          assertThat(period.indexReturnPct()).isEqualByComparingTo("50");
        });
  }

  @Test
  void 오른_주와_내린_주를_따로_센다() {
    // 지수: 한 주 +20%, 다음 주 -20%. 종목은 오를 때 그대로, 내릴 때는 지수만큼.
    var index = series("2025-01-03", 1.0, "2025-01-10", 1.2, "2025-01-17", 0.96);
    var item = series("2025-01-03", 1.0, "2025-01-10", 1.0, "2025-01-17", 0.8);

    assertThat(IndexComparisonCalculator.capturePct(item, index, true)).isEqualByComparingTo("0");
    assertThat(IndexComparisonCalculator.capturePct(item, index, false))
        .isEqualByComparingTo("100");
    assertThat(IndexComparisonCalculator.maxDrawdownPct(index)).isEqualByComparingTo("-20");
  }

  @Test
  void 지금_고점에서_얼마나_내려와_있는지_낸다() {
    var series = series("2024-01-05", 1.0, "2024-01-12", 2.0, "2024-01-19", 1.0, "2024-01-26", 1.5);

    assertThat(IndexComparisonCalculator.currentDrawdownPct(series)).isEqualByComparingTo("-25");
  }

  @Test
  void 매주_사서_1년씩_들고_있었을_때_지수를_이긴_횟수를_센다() {
    NavigableMap<LocalDate, Double> item = new TreeMap<>();
    NavigableMap<LocalDate, Double> index = new TreeMap<>();
    LocalDate first = LocalDate.of(2023, 1, 6);
    for (int week = 0; week < 72; week++) {
      index.put(first.plusWeeks(week), 1.0);
      // 앞의 5 주에 산 것만 1 년 뒤 10% 오른다
      item.put(first.plusWeeks(week), week >= 52 && week < 57 ? 1.1 : 1.0);
    }

    var result = IndexComparisonCalculator.holdResult(item, index, 12);

    assertThat(result.starts()).isEqualTo(19);
    assertThat(result.wins()).isEqualTo(5);
    assertThat(result.medianGapPct()).isEqualByComparingTo("0");
    assertThat(
            IndexComparisonCalculator.holdResult(
                item.headMap(first.plusWeeks(60), true), index, 12))
        .as("시작이 석 달 치도 안 되면 내지 않는다")
        .isNull();
  }

  @Test
  void 같은_날_같은_돈으로_지수를_샀다면_지금_얼마인지_낸다() {
    UUID account = UUID.randomUUID();
    Trade buy = trade(account, TradeType.BUY, "2025-01-02T03:00:00Z");
    Dividend dividend = new Dividend();
    dividend.setAccountId(account);
    dividend.setGrossAmount(new BigDecimal("2200"));
    dividend.setTax(new BigDecimal("200"));
    dividend.setPayDate(Instant.parse("2025-06-02T03:00:00Z"));
    var index = series("2025-01-02", 1.0, "2025-06-02", 2.0, "2025-12-01", 3.0);

    var money =
        IndexComparisonService.Position.of(
                List.of(buy), List.of(dividend), List.of(close("2025-12-01", "900")))
            .money(index, LocalDate.MAX, Map.of(account, "견본 계좌"));

    // 지수 10,000 좌를 사서 배당 2,000 원만큼(1,000 좌) 팔았다 -> 9,000 좌 x 3.
    assertThat(money.paid()).isEqualByComparingTo("10000");
    assertThat(money.sold()).isZero();
    assertThat(money.dividends()).isEqualByComparingTo("2000");
    assertThat(money.value()).isEqualByComparingTo("9000");
    assertThat(money.indexValue()).isEqualByComparingTo("27000");
    assertThat(money.accountNames()).containsExactly("견본 계좌");
  }

  @Test
  void 다_판_계좌는_세지_않는다() {
    UUID account = UUID.randomUUID();
    var index = series("2025-01-02", 1.0, "2025-06-02", 2.0, "2025-12-01", 3.0);

    var money =
        IndexComparisonService.Position.of(
                List.of(
                    trade(account, TradeType.BUY, "2025-01-02T03:00:00Z"),
                    trade(account, TradeType.SELL, "2025-06-02T03:00:00Z")),
                List.of(),
                List.of(close("2025-12-01", "900")))
            .money(index, LocalDate.MAX, Map.of(account, "견본 계좌"));

    assertThat(money.paid()).isZero();
    assertThat(money.indexValue()).isZero();
    assertThat(money.accountNames()).isEmpty();
  }

  @Test
  void 종목_전체_손익에는_다_판_계좌의_손익과_배당도_들어간다() {
    UUID held = UUID.randomUUID();
    UUID closed = UUID.randomUUID();
    Trade heldBuy = trade(held, TradeType.BUY, "2025-01-02T03:00:00Z");
    heldBuy.setFee(new BigDecimal("30"));
    Dividend dividend = new Dividend();
    dividend.setAccountId(closed);
    dividend.setGrossAmount(new BigDecimal("500"));
    dividend.setPayDate(Instant.parse("2025-05-02T03:00:00Z"));
    var index = series("2025-01-02", 1.0, "2025-06-02", 2.0, "2025-12-01", 3.0);

    var money =
        IndexComparisonService.Position.of(
                List.of(
                    heldBuy,
                    trade(closed, TradeType.BUY, "2025-01-02T03:00:00Z"),
                    trade(closed, TradeType.SELL, "2025-06-02T03:00:00Z")),
                List.of(dividend),
                List.of(close("2025-12-01", "900")))
            .money(index, LocalDate.MAX, Map.of(held, "견본 계좌"));

    assertThat(money.paid()).isEqualByComparingTo("10030");
    assertThat(money.dividends()).isZero();
    assertThat(money.totalPaid()).isEqualByComparingTo("20030");
    // 가진 계좌 9,000 - 10,000, 다 판 계좌 10,000 - 10,000 + 배당 500. 살 때 낸 수수료는 빼지 않는다
    assertThat(money.totalProfit()).isEqualByComparingTo("-500");
  }

  @Test
  void 손익_흐름은_처음_산_주부터_그때까지의_거래만_세고_마지막은_표와_같다() {
    UUID account = UUID.randomUUID();
    Dividend dividend = new Dividend();
    dividend.setAccountId(account);
    dividend.setGrossAmount(new BigDecimal("2000"));
    dividend.setPayDate(Instant.parse("2025-06-02T03:00:00Z"));
    var index = series("2024-12-02", 1.0, "2025-01-02", 1.0, "2025-06-02", 2.0, "2025-12-01", 3.0);
    var position =
        IndexComparisonService.Position.of(
            List.of(trade(account, TradeType.BUY, "2025-01-02T03:00:00Z")),
            List.of(dividend),
            List.of(
                close("2025-01-02", "1000"),
                close("2025-06-02", "1100"),
                // 지수 시세가 하루 늦어도 마지막 점은 표처럼 가장 새 종가를 쓴다
                close("2025-12-02", "900")));

    var points = IndexComparisonService.moneyPoints(List.of(position), index);

    assertThat(points)
        .extracting(point -> point.date().toString())
        .containsExactly("2025-01-02", "2025-06-02", "2025-12-01");
    assertThat(points.get(0).profit()).isZero();
    assertThat(points.get(0).indexProfit()).isZero();
    // 10 주: 11,000 + 배당 2,000 - 10,000. 지수: 9,000 좌 x 2 + 2,000 - 10,000.
    assertThat(points.get(1).profit()).isEqualByComparingTo("3000");
    assertThat(points.get(1).indexProfit()).isEqualByComparingTo("10000");
    assertThat(points.get(2).profit()).isEqualByComparingTo("1000");
    assertThat(points.get(2).indexProfit()).isEqualByComparingTo("19000");
  }

  @Test
  void 리츠와_커버드콜을_나눈다() {
    assertThat(IndexComparisonService.kind("견본 부동산인프라", Set.of("리츠"))).isEqualTo("REIT");
    assertThat(IndexComparisonService.kind("견본위클리커버드콜", Set.of())).isEqualTo("COVERED_CALL");
    assertThat(IndexComparisonService.kind("견본 고배당", Set.of())).isEqualTo("OTHER");
  }

  private static org.assertj.core.data.Offset<Double> within() {
    return org.assertj.core.data.Offset.offset(1e-9);
  }

  private static Trade trade(UUID account, TradeType type, String at) {
    Trade trade = new Trade();
    trade.setAccountId(account);
    trade.setType(type);
    trade.setQuantity(10);
    trade.setPrice(new BigDecimal("1000"));
    trade.setTradeDate(Instant.parse(at));
    return trade;
  }

  private static PayoutPoint payout(String date, int amount) {
    return new PayoutPoint(LocalDate.parse(date), BigDecimal.valueOf(amount));
  }

  private static List<StockDailyClosePrice> prices(Object... dateAndPrice) {
    List<StockDailyClosePrice> result = new ArrayList<>();
    for (int i = 0; i < dateAndPrice.length; i += 2) {
      result.add(
          new StockDailyClosePrice(
              ID,
              LocalDate.parse((String) dateAndPrice[i]),
              BigDecimal.valueOf((Integer) dateAndPrice[i + 1])));
    }
    return result;
  }

  private static NavigableMap<LocalDate, Double> series(Object... dateAndValue) {
    NavigableMap<LocalDate, Double> result = new TreeMap<>();
    for (int i = 0; i < dateAndValue.length; i += 2) {
      result.put(LocalDate.parse((String) dateAndValue[i]), (Double) dateAndValue[i + 1]);
    }
    return result;
  }

  private static StockDailyClosePrice close(String date, String price) {
    return new StockDailyClosePrice(
        UUID.randomUUID(), LocalDate.parse(date), new BigDecimal(price), null);
  }
}
