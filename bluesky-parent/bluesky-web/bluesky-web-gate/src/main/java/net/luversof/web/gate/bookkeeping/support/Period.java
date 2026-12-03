package net.luversof.web.gate.bookkeeping.support;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.web.util.UriComponentsBuilder;

/**
 * 분석 화면 공통 기간: 가계부 월(월 시작일을 따른다) start ~ end(양 끝 포함)와 묶는 단위.
 *
 * <p>preset 이 있으면 그것으로, "custom" 이면 start · end 로 정한다. 선택은 주소 파라미터(preset · start · end · unit)로 남아
 * 새로고침 · 공유에도 그대로다.
 */
public record Period(String preset, YearMonth start, YearMonth end, Unit unit) {

  /** 막대 · 표 한 칸의 단위. 분기 · 연은 달력 기준(가계부 월의 이름으로 묶는다). */
  public enum Unit {
    MONTH,
    QUARTER,
    YEAR
  }

  public static final String CUSTOM = "custom";

  /** 전체: 첫 자료 달부터 이번 달까지(화면이 자료를 받은 뒤 startingAt 으로 줄인다). */
  public static final String ALL = "all";

  /** 화면에 늘어놓는 순서. */
  public static final List<String> PRESETS =
      List.of("thisMonth", "lastMonth", "last3", "last6", "last12", "thisYear", "lastYear", ALL);

  /** api 통계 한 번에 받을 수 있는 최대 길이(20년). */
  public static final int MAX_MONTHS = 240;

  /**
   * shortcut: "전체" 는 최근 228개월(19년)까지만 본다 - 전년 동기 비교(12개월 앞) · 시작 잔액(1개월 앞)까지 api 한 번 상한(240개월) 안에
   * 들게. 전기 대비(같은 길이 앞)는 전체에서 받지 않는다. 19년보다 오래된 자료가 생기면 api 에 첫 내역 달을 더하고 이 상한을 없앤다.
   */
  public static final int ALL_MONTHS = MAX_MONTHS - 12;

  /**
   * 주소 파라미터로 기간을 정한다. 틀린 값은 버리고 fallback 프리셋을 쓴다.
   *
   * @param current 오늘이 속한 가계부 월
   */
  public static Period of(
      String preset, String start, String end, String unit, YearMonth current, String fallback) {
    var u = parseUnit(unit);
    if (CUSTOM.equals(preset)) {
      var s = BookkeepingView.parseMonth(start);
      var e = BookkeepingView.parseMonth(end);
      if (s != null && e != null) {
        if (s.isAfter(e)) {
          var t = s;
          s = e;
          e = t;
        }
        if (ChronoUnit.MONTHS.between(s, e) + 1 > MAX_MONTHS) {
          s = e.minusMonths(MAX_MONTHS - 1L);
        }
        return new Period(CUSTOM, s, e, u);
      }
    }
    var p = preset != null && PRESETS.contains(preset) ? preset : fallback;
    return switch (p) {
      case "lastMonth" -> new Period(p, current.minusMonths(1), current.minusMonths(1), u);
      case "last3" -> new Period(p, current.minusMonths(2), current, u);
      case "last6" -> new Period(p, current.minusMonths(5), current, u);
      case "last12" -> new Period(p, current.minusMonths(11), current, u);
      case "thisYear" -> new Period(p, YearMonth.of(current.getYear(), 1), current, u);
      case "lastYear" ->
          new Period(
              p,
              YearMonth.of(current.getYear() - 1, 1),
              YearMonth.of(current.getYear() - 1, 12),
              u);
      case ALL -> new Period(ALL, current.minusMonths(ALL_MONTHS - 1L), current, u);
      default -> new Period("thisMonth", current, current, u);
    };
  }

  /** 오늘이 속한 가계부 월(api MonthRange.monthOf 와 같은 규칙: 시작일 25 면 10-25 부터 11월). */
  public static YearMonth currentMonth(int startDay) {
    return monthOf(LocalDate.now(), startDay);
  }

  public static YearMonth monthOf(LocalDate date, int startDay) {
    var month = YearMonth.from(date);
    return startDay > 1 && date.getDayOfMonth() >= startDay ? month.plusMonths(1) : month;
  }

  static Unit parseUnit(String value) {
    for (var u : Unit.values()) {
      if (u.name().equals(value)) {
        return u;
      }
    }
    return Unit.MONTH;
  }

  public boolean isAll() {
    return ALL.equals(preset);
  }

  /** 전체 기간을 첫 자료 달부터로 줄인다. 전체가 아니거나 자료가 없거나(null) 시작보다 앞이면 그대로. */
  public Period startingAt(YearMonth first) {
    if (!isAll() || first == null || !first.isAfter(start)) {
      return this;
    }
    return new Period(preset, first.isAfter(end) ? end : first, end, unit);
  }

  /** 같은 길이로 앞(-1) · 뒤(1)로 옮긴 기간의 주소. */
  public String shiftHref(String path, int direction, String... pairs) {
    return shift(-months() * direction).href(path, pairs);
  }

  public long months() {
    return ChronoUnit.MONTHS.between(start, end) + 1;
  }

  /** 바로 앞 같은 길이(전기 대비). */
  public Period previous() {
    return shift(months());
  }

  /** 1년 전 같은 기간(전년 동기 대비). */
  public Period yearAgo() {
    return shift(12);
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

  /** 화면에 적는 기간: 한 달이면 "2026년 11월", 아니면 "2026년 1월 ~ 2026년 11월". */
  public String label() {
    return start.equals(end)
        ? BookkeepingView.monthLabel(start)
        : BookkeepingView.monthLabel(start) + " ~ " + BookkeepingView.monthLabel(end);
  }

  /** 이 기간을 그대로 가리키는 주소. pairs 는 이름 · 값 순서이고 값이 null 이거나 빈 것은 뺀다. */
  public String href(String path, String... pairs) {
    var builder = UriComponentsBuilder.fromPath(path).queryParam("preset", preset);
    if (CUSTOM.equals(preset)) {
      builder.queryParam("start", start.toString()).queryParam("end", end.toString());
    }
    builder.queryParam("unit", unit.name());
    for (int i = 0; i + 1 < pairs.length; i += 2) {
      if (pairs[i + 1] != null && !pairs[i + 1].isEmpty()) {
        builder.queryParam(pairs[i], pairs[i + 1]);
      }
    }
    return builder.encode().toUriString();
  }

  /** 이름 · 값 쌍 둘을 잇는다(화면이 지켜 둘 파라미터 뒤에 하나 더 붙일 때). */
  public static String[] with(String[] pairs, String... more) {
    var result = java.util.Arrays.copyOf(pairs, pairs.length + more.length);
    System.arraycopy(more, 0, result, pairs.length, more.length);
    return result;
  }

  /** 프리셋만 바꾼 주소(단위 · 나머지 파라미터는 그대로). */
  public String presetHref(String path, String newPreset, String... pairs) {
    return new Period(newPreset, start, end, unit).href(path, pairs);
  }

  /** 단위만 바꾼 주소. */
  public String unitHref(String path, Unit newUnit, String... pairs) {
    return new Period(preset, start, end, newUnit).href(path, pairs);
  }
}
