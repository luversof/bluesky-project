package net.luversof.core.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;

/**
 * 한국거래소가 여는 날의 계산. 화면(gate)과 예측 · 수익률(api-stock)이 함께 쓴다(2026-12-22) - 예전에는 api 가 주말만 빼, 12 월 말 기준일과
 * 배당락일이 하루씩 늦고 성탄절 뒤 첫 아침 예측이 장중으로 갈렸다.
 *
 * <p>거래일 = 주말 · 공휴일({@link KoreanHolidays}) · 거래소 휴장일(근로자의 날 5 월 1 일 · 연말 휴장 = 12 월 마지막 평일)이 아닌 날.
 * 공휴일 표가 없는 해는 주말 · 휴장일만 뺀다.
 */
public final class KrxTradingDays {

  private KrxTradingDays() {}

  /** 거래소가 여는 날인가. */
  public static boolean isTradingDay(LocalDate date) {
    if (date == null) {
      return false;
    }
    DayOfWeek day = date.getDayOfWeek();
    if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
      return false;
    }
    if ((date.getMonthValue() == 5 && date.getDayOfMonth() == 1)
        || date.equals(yearEndClosure(date.getYear()))) {
      return false;
    }
    return KoreanHolidays.holidayName(date, Locale.KOREAN) == null;
  }

  /**
   * 연말 휴장일 = 12 월의 마지막 평일(2026-10-20 검토 반영). 12 월 31 일이 주말이면 그 앞 금요일에 쉰다 - 시세 행으로 확인: 2022-12-30(31
   * 일 토) · 2023-12-29 · 2017-12-29(31 일 일) 에 거래가 없다. 31 일로 박아 두면 2028 · 2033 · 2034 년 월말 기준일과 마감이
   * 하루씩 늦게 나온다.
   */
  static LocalDate yearEndClosure(int year) {
    LocalDate day = LocalDate.of(year, 12, 31);
    while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
      day = day.minusDays(1);
    }
    return day;
  }

  /** 그날이 거래일이면 그날, 아니면 그 앞 거래일. */
  public static LocalDate previousOrSameTradingDay(LocalDate date) {
    LocalDate day = date;
    while (!isTradingDay(day)) {
      day = day.minusDays(1);
    }
    return day;
  }

  /** {@code count} 거래일 앞(그날은 세지 않는다). */
  public static LocalDate minusTradingDays(LocalDate date, int count) {
    LocalDate day = date;
    int left = count;
    while (left > 0) {
      day = day.minusDays(1);
      if (isTradingDay(day)) {
        left--;
      }
    }
    return day;
  }

  /** {@code count} 거래일 뒤(그날은 세지 않는다). */
  public static LocalDate plusTradingDays(LocalDate date, int count) {
    LocalDate day = date;
    int left = count;
    while (left > 0) {
      day = day.plusDays(1);
      if (isTradingDay(day)) {
        left--;
      }
    }
    return day;
  }

  /** {@code from} 다음 날부터 {@code to} 까지 거래일 수(to 가 앞이면 0). 기준일 &rarr; 지급일 지연을 잰다. */
  public static int tradingDaysBetween(LocalDate from, LocalDate to) {
    int count = 0;
    for (LocalDate day = from.plusDays(1); !day.isAfter(to); day = day.plusDays(1)) {
      if (isTradingDay(day)) {
        count++;
      }
    }
    return count;
  }

  /** 배당락일 - 기준일의 앞 거래일. 결제가 2 거래일 뒤라 그날 산 주식은 기준일 명부에 못 오른다. 기준일이 휴장일이면 그 앞 거래일의 명부를 쓴다. */
  public static LocalDate exDividendDate(LocalDate recordDate) {
    return minusTradingDays(previousOrSameTradingDay(recordDate), 1);
  }
}
