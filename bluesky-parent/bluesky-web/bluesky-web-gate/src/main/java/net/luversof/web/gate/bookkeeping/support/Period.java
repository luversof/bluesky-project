package net.luversof.web.gate.bookkeeping.support;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 통계 · 자산 추이의 기간: 가계부 월(월 시작일을 따른다) start ~ end(양 끝 포함)와 묶는 단위. 화면은 월 · 연 단위로만 고른다 (2026-12-04 화면
 * 개편 - 자유 기간 선택은 없앴다).
 */
public record Period(String preset, YearMonth start, YearMonth end, Unit unit) {

  /** 막대 · 표 한 칸의 단위. 분기 · 연은 달력 기준(가계부 월의 이름으로 묶는다). */
  public enum Unit {
    MONTH,
    QUARTER,
    YEAR
  }

  public static final String CUSTOM = "custom";

  /** 오늘이 속한 가계부 월(api MonthRange.monthOf 와 같은 규칙: 시작일 25 면 10-25 부터 11월). */
  public static YearMonth currentMonth(int startDay) {
    return monthOf(LocalDate.now(), startDay);
  }

  /**
   * 채우는 중인 달: 이번 달과 마지막 내역이 든 달 가운데 앞선 달. 백업을 가끔 올리는 가계부는 지난달도 다 차지 않아, 온전한 달로 치면 평균이 낮고 전년보다 크게 준
   * 것으로 보였다. enteredUntil 이 null 이면 이번 달.
   */
  public static YearMonth filling(YearMonth current, LocalDate enteredUntil, int startDay) {
    if (enteredUntil == null) {
      return current;
    }
    var last = monthOf(enteredUntil, startDay);
    return last.isBefore(current) ? last : current;
  }

  /** 가계부 달의 첫날. 월 시작일이 1일이 아니면 전달 그날부터다(12월 = 11.25 ~ 12.24). */
  public static LocalDate firstDay(YearMonth month, int startDay) {
    return startDay == 1 ? month.atDay(1) : month.minusMonths(1).atDay(startDay);
  }

  /** 그 달에 내역이 들어온 날수. 마지막 날까지 다 찼으면 null. */
  public static Integer filledDays(YearMonth month, LocalDate entered, int startDay) {
    var first = firstDay(month, startDay);
    return entered.plusDays(1).isBefore(firstDay(month.plusMonths(1), startDay))
        ? (int) java.time.temporal.ChronoUnit.DAYS.between(first, entered) + 1
        : null;
  }

  /** 아직 다 차지 않은 첫 달. 채우는 중인 달의 마지막 날까지 들어왔으면 그다음 달. */
  public static YearMonth firstOpen(YearMonth current, LocalDate enteredUntil, int startDay) {
    var filling = filling(current, enteredUntil, startDay);
    return enteredUntil != null
            && filling.isBefore(current)
            && filledDays(filling, enteredUntil, startDay) == null
        ? filling.plusMonths(1)
        : filling;
  }

  public static YearMonth monthOf(LocalDate date, int startDay) {
    var month = YearMonth.from(date);
    return startDay > 1 && date.getDayOfMonth() >= startDay ? month.plusMonths(1) : month;
  }

  public long months() {
    return ChronoUnit.MONTHS.between(start, end) + 1;
  }

  /** 바로 앞 같은 길이(전기 대비). */
  public Period previous() {
    return shift(months());
  }

  private Period shift(long months) {
    return new Period(CUSTOM, start.minusMonths(months), end.minusMonths(months), unit);
  }

  public boolean contains(YearMonth month) {
    return !month.isBefore(start) && !month.isAfter(end);
  }

  /** 이 달이 들어가는 칸 이름: 2026-11 · 2026 Q4 · 2026. */
  public String bucket(YearMonth month) {
    return switch (unit) {
      case MONTH -> month.toString();
      case QUARTER -> month.getYear() + " Q" + ((month.getMonthValue() - 1) / 3 + 1);
      case YEAR -> String.valueOf(month.getYear());
    };
  }

  /** 칸 이름들(앞에서부터). 기간 끝의 칸은 일부 달만 들어갈 수 있다. */
  public List<String> buckets() {
    var result = new ArrayList<String>();
    for (var m = start; !m.isAfter(end); m = m.plusMonths(1)) {
      var b = bucket(m);
      if (result.isEmpty() || !result.get(result.size() - 1).equals(b)) {
        result.add(b);
      }
    }
    return result;
  }

  /** 이름 · 값 쌍 둘을 잇는다(화면이 지켜 둘 파라미터 뒤에 하나 더 붙일 때). */
  public static String[] with(String[] pairs, String... more) {
    var result = java.util.Arrays.copyOf(pairs, pairs.length + more.length);
    System.arraycopy(more, 0, result, pairs.length, more.length);
    return result;
  }
}
