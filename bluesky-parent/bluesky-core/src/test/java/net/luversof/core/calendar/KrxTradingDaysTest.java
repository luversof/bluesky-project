package net.luversof.core.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/**
 * 거래일 셈 - 지급일(기준일 + 2 거래일) · 기준일 → 지급일 지연 · 배당락일. 마감(minusTradingDays) 과 기준일 규칙은
 * view/RecordDateBuyByTest 가 보지만 이들은 바로 보는 시험이 없어 2026-10-22 에 더했다. 주말 · 한글날(2026-10-09 금) · 연말
 * 휴장(12 월 마지막 평일) · 신정을 건넌다.
 */
class KrxTradingDaysTest {

  private static LocalDate d(String iso) {
    return LocalDate.parse(iso);
  }

  @Test
  void 거래일_더하기는_주말과_휴일을_건너뛴다() {
    assertThat(KrxTradingDays.plusTradingDays(d("2026-10-15"), 2))
        .as("목 + 2 = 월(주말 건넘)")
        .isEqualTo(d("2026-10-19"));
    assertThat(KrxTradingDays.plusTradingDays(d("2026-10-08"), 1))
        .as("한글날(금) 건넘")
        .isEqualTo(d("2026-10-12"));
    assertThat(KrxTradingDays.plusTradingDays(d("2026-12-30"), 1))
        .as("12-31 연말 휴장 · 01-01 신정 건넘")
        .isEqualTo(d("2027-01-04"));
    assertThat(KrxTradingDays.plusTradingDays(d("2026-10-15"), 0))
        .as("0 이면 그날")
        .isEqualTo(d("2026-10-15"));
  }

  @Test
  void 거래일_수는_다음_날부터_끝날까지() {
    assertThat(KrxTradingDays.tradingDaysBetween(d("2026-10-15"), d("2026-10-19"))).isEqualTo(2);
    assertThat(KrxTradingDays.tradingDaysBetween(d("2026-10-08"), d("2026-10-12")))
        .as("한글날 빼고")
        .isEqualTo(1);
    assertThat(KrxTradingDays.tradingDaysBetween(d("2026-10-15"), d("2026-10-15"))).isZero();
    assertThat(KrxTradingDays.tradingDaysBetween(d("2026-10-19"), d("2026-10-15")))
        .as("끝이 앞이면 0")
        .isZero();
  }

  @Test
  void 배당락일은_휴장일을_건너뛴_앞_거래일이다() {
    assertThat(KrxTradingDays.exDividendDate(LocalDate.of(2026, 12, 30)))
        .isEqualTo(LocalDate.of(2026, 12, 29));
    // 월요일 기준일의 앞 금요일이 성탄절이면 목요일
    assertThat(KrxTradingDays.exDividendDate(LocalDate.of(2026, 12, 28)))
        .isEqualTo(LocalDate.of(2026, 12, 24));
    assertThat(KrxTradingDays.exDividendDate(LocalDate.of(2026, 12, 31)))
        .as("기준일이 휴장일이면 12-30 명부")
        .isEqualTo(LocalDate.of(2026, 12, 29));
  }
}
