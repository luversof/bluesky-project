package net.luversof.api.stock.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.api.stock.domain.StockDailyClosePrice;
import net.luversof.api.stock.service.PeriodReturnCalculator.PayoutPoint;
import net.luversof.api.stock.service.PeriodReturnCalculator.PeriodReturn;
import net.luversof.core.calendar.KrxTradingDays;

/** 기간 수익률(사용자 결정 2026-09-21: 가격 · 합산을 1 · 3 · 6 · 12 개월로). */
class PeriodReturnCalculatorTest {

  private static final UUID ITEM = UUID.randomUUID();
  private static final LocalDate TODAY = LocalDate.of(2026, 9, 21);

  private static StockDailyClosePrice price(String date, String close) {
    return new StockDailyClosePrice(ITEM, LocalDate.parse(date), new BigDecimal(close));
  }

  private static PayoutPoint payout(String recordDate, String amount) {
    return new PayoutPoint(LocalDate.parse(recordDate), new BigDecimal(amount));
  }

  @Test
  void 가격과_합산을_따로_낸다() {
    // 한 달 전 10,000 원 -> 오늘 9,800 원(-2%), 그 사이 분배금 300 원을 9,900 원에 다시 샀다 => 0.98 x (1 + 300/9,900)
    List<StockDailyClosePrice> prices =
        List.of(
            price("2026-08-21", "10000"), price("2026-09-15", "9900"), price("2026-09-21", "9800"));
    List<PayoutPoint> payouts = List.of(payout("2026-09-15", "300"));

    PeriodReturn result = PeriodReturnCalculator.compute(prices, payouts, TODAY, 1);

    assertThat(result).isNotNull();
    assertThat(result.months()).isEqualTo(1);
    assertThat(result.baseDate()).isEqualTo(LocalDate.of(2026, 8, 21));
    assertThat(result.priceReturnPct()).as("분배금을 뺀 순수 가격 변화").isEqualByComparingTo("-2.00");
    assertThat(result.totalReturnPct())
        .as("분배금을 다시 투자한 합산 - 커버드콜은 이 값으로 견줘야 한다")
        .isEqualByComparingTo("0.97");
  }

  /** 월배당 ETF 와 지수 비교가 같은 ETF 의 1 년 수익률을 다르게 적었다(2026-12-23) - 두 계산기가 같은 값을 내야 한다. */
  @Test
  void 지수_비교와_같은_총수익률을_낸다() {
    List<StockDailyClosePrice> prices =
        List.of(
            price("2026-06-19", "10000"),
            price("2026-07-14", "9000"),
            price("2026-08-14", "7000"),
            price("2026-09-14", "8000"),
            price("2026-09-21", "8500"));
    List<PayoutPoint> payouts =
        List.of(
            payout("2026-07-15", "200"), payout("2026-08-17", "250"), payout("2026-09-15", "150"));

    BigDecimal index =
        IndexComparisonCalculator.returnPct(
            IndexComparisonCalculator.totalReturn(prices, payouts), TODAY.minusMonths(3), TODAY);

    assertThat(
            PeriodReturnCalculator.compute(prices, payouts, TODAY, 3)
                .totalReturnPct()
                .setScale(1, java.math.RoundingMode.HALF_UP))
        .isEqualByComparingTo(index);
  }

  /** 기준일이 휴장일이면 그 전 마지막 거래일과 견준다. */
  @Test
  void 기준일이_휴장일이면_직전_거래일을_쓴다() {
    List<StockDailyClosePrice> prices =
        List.of(
            price("2026-08-14", "10000"),
            price("2026-08-24", "10500"),
            price("2026-09-21", "11000"));

    PeriodReturn result = PeriodReturnCalculator.compute(prices, List.of(), TODAY, 1);

    assertThat(result.baseDate())
        .as("8/21 은 자료에 없으니 8/14 와 견준다")
        .isEqualTo(LocalDate.of(2026, 8, 14));
    assertThat(result.priceReturnPct()).isEqualByComparingTo("10.00");
  }

  @Test
  void 이력이_기간을_못_덮으면_아무_값도_내지_않는다() {
    List<StockDailyClosePrice> prices =
        List.of(price("2026-09-07", "10000"), price("2026-09-21", "10500"));

    assertThat(PeriodReturnCalculator.compute(prices, List.of(), TODAY, 1))
        .as("열흘치로 1 개월 수익률을 적으면 거짓이 된다")
        .isNull();
    assertThat(PeriodReturnCalculator.compute(prices, List.of(), TODAY, 12)).isNull();
  }

  /**
   * 배당락일(기준일 하루 전 평일)이 기초일인 분배금은 이미 기초 가격에 반영돼 있다 - 두 번 세면 안 된다.
   *
   * <p>기초일 금요일 8/21 · 기준일 월요일 8/24 면 배당락일이 8/21 이라 기초 가격이 이미 떨어져 있다(예전엔 기준일로 세어 더했다).
   */
  @Test
  void 배당락일이_기초일인_분배금은_세지_않는다() {
    List<StockDailyClosePrice> prices =
        List.of(price("2026-08-21", "10000"), price("2026-09-21", "10000"));
    List<PayoutPoint> sameDay = List.of(payout("2026-08-24", "500"));
    List<PayoutPoint> nextDay = List.of(payout("2026-08-25", "500"));

    assertThat(PeriodReturnCalculator.compute(prices, sameDay, TODAY, 1).totalReturnPct())
        .isEqualByComparingTo("0.00");
    assertThat(PeriodReturnCalculator.compute(prices, nextDay, TODAY, 1).totalReturnPct())
        .isEqualByComparingTo("5.00");
  }

  @Test
  void 기말_뒤의_분배금도_세지_않는다() {
    List<StockDailyClosePrice> prices =
        List.of(price("2026-08-21", "10000"), price("2026-09-18", "10000"));
    // 마지막 종가(9/18 금) 뒤의 배당락일(기준일 9/22 화 -> 9/21 월) - 아직 가격에 반영되지 않았다.
    List<PayoutPoint> later = List.of(payout("2026-09-22", "500"));
    // 기준일 9/21 월이면 배당락일이 9/18 금 = 기말이라 기말 가격에 이미 떨어져 있다 - 세야 한다.
    List<PayoutPoint> exOnLast = List.of(payout("2026-09-21", "500"));

    assertThat(PeriodReturnCalculator.compute(prices, later, TODAY, 1).totalReturnPct())
        .isEqualByComparingTo("0.00");
    assertThat(PeriodReturnCalculator.compute(prices, exOnLast, TODAY, 1).totalReturnPct())
        .isEqualByComparingTo("5.00");
  }

  @Test
  void 배당락일은_기준일_하루_전_평일이다() {
    assertThat(KrxTradingDays.exDividendDate(LocalDate.of(2026, 10, 20)))
        .isEqualTo(LocalDate.of(2026, 10, 19));
    assertThat(KrxTradingDays.exDividendDate(LocalDate.of(2026, 10, 19)))
        .as("월요일 기준일은 금요일")
        .isEqualTo(LocalDate.of(2026, 10, 16));
  }

  @Test
  void 값이_모자라면_비운다() {
    assertThat(PeriodReturnCalculator.compute(null, List.of(), TODAY, 1)).isNull();
    assertThat(
            PeriodReturnCalculator.compute(
                List.of(price("2026-08-21", "10000")), List.of(), TODAY, 1))
        .as("한 점으로는 변화를 낼 수 없다")
        .isNull();
    assertThat(
            PeriodReturnCalculator.compute(
                List.of(price("2026-08-21", "0"), price("2026-09-21", "100")), List.of(), TODAY, 1))
        .as("기초가 0 이면 나눌 수 없다")
        .isNull();
    assertThat(
            PeriodReturnCalculator.compute(
                List.of(price("2026-08-21", "10000"), price("2026-09-21", "10000")),
                List.of(),
                TODAY,
                0))
        .isNull();
  }

  /**
   * 원주가가 오늘까지 있으면 원주가로 잰다(2026-10-02). 실측 종목코드 12 개월: 기초 원주가 N · 수정 8,840, 오늘 N. 수정 종가로는 가격 +96.95%
   * 에 분배금까지 더해 두 번 센 합산, 원주가로는 가격 +54.28%.
   */
  @Test
  void 원주가가_오늘까지_있으면_원주가로_잰다() {
    List<StockDailyClosePrice> adjusted =
        List.of(price("2025-09-19", "8840"), price("2026-09-21", "17410"));
    List<StockDailyClosePrice> raw =
        List.of(price("2025-09-19", "11285"), price("2026-09-21", "17410"));
    List<PayoutPoint> payouts = List.of(payout("2026-03-15", "2700"));

    PeriodReturn byRaw =
        PeriodReturnCalculator.compute(
            PeriodReturnCalculator.preferRaw(raw, adjusted), payouts, TODAY, 12);
    assertThat(byRaw.priceReturnPct()).isEqualByComparingTo("54.28");
    // 17,410 / 11,285 x (1 + 2,700 / 17,410) = 78.20%
    assertThat(byRaw.totalReturnPct()).isEqualByComparingTo("78.20");

    // 원주가에 오늘이 없으면(아직 안 받았다) 기말이 어긋나므로 예전대로 수정 종가
    List<StockDailyClosePrice> rawWithoutToday = List.of(price("2025-09-19", "11285"));
    assertThat(PeriodReturnCalculator.preferRaw(rawWithoutToday, adjusted)).isSameAs(adjusted);
    assertThat(PeriodReturnCalculator.preferRaw(List.of(), adjusted)).isSameAs(adjusted);
  }
}
