package net.luversof.web.gate.stock.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import net.luversof.core.calendar.KoreanHolidays;
import net.luversof.core.calendar.KrxTradingDays;
import net.luversof.web.gate.stock.dto.view.RecordDateBuyByView;

/**
 * 월배당 ETF 의 분배금 지급 기준일과 그 분배금을 받으려면 언제까지 사야 하는지(2026-10-20 자율 개선).
 *
 * <p>적립식으로 매달 사는데, 기준일 하루 전(배당락일)에 사면 그 달 분배금을 못 받는다 &mdash; 국내 주식 · ETF 는 체결 다음 다음 거래일(T+2)에 결제돼
 * 기준일에 주주로 올라 있으려면 <b>기준일의 2 거래일 전</b>까지 사야 한다.
 *
 * <p>기준일 규칙(실측 2026-10-20, 지급 이력 2025-09 ~ 2026-10 의 월중 9 종목 · 월말 12 종목이 모두 따른다):
 *
 * <ul>
 *   <li>월중 = 그 달 15 일, 거래일이 아니면 그 앞 거래일(2026-08-15 토 &rarr; 08-14, 2026-02-15 일 &rarr; 02-13).
 *   <li>월말 = 그 달 마지막 거래일(2026-05-31 일 &rarr; 05-29, 2025-12-31 휴장 &rarr; 12-30).
 * </ul>
 *
 * <p>거래일은 {@link KrxTradingDays} 가 정한다. 공휴일 표가 없는 해는 주말 · 휴장일만 빼므로 {@link
 * RecordDateBuyByView#holidaysCovered()} 로 밝힌다.
 */
public final class KrxRecordDateUtil {

  /** 결제일(T+2) - 기준일에 주주로 오르려면 그만큼 앞서 사야 한다. */
  public static final int SETTLEMENT_TRADING_DAYS = 2;

  private static final int MID_MONTH_DAY = 15;

  private KrxRecordDateUtil() {}

  /** 오늘까지 지난(오늘 포함) 가장 최근 기준일. 이번 달 기준일이 아직이면 앞 달 것. 규칙 없는 시기는 null. */
  public static LocalDate latestRecordDateOnOrBefore(LocalDate today, String payoutWindow) {
    if (today == null) {
      return null;
    }
    LocalDate record = recordDate(YearMonth.from(today), payoutWindow);
    if (record != null && record.isAfter(today)) {
      record = recordDate(YearMonth.from(today).minusMonths(1), payoutWindow);
    }
    return record;
  }

  /** 지급 시기({@code MID_MONTH} · {@code MONTH_END})의 그 달 기준일. 다른 시기는 규칙이 없어 null. */
  public static LocalDate recordDate(YearMonth month, String payoutWindow) {
    if (month == null) {
      return null;
    }
    if ("MID_MONTH".equals(payoutWindow)) {
      return KrxTradingDays.previousOrSameTradingDay(month.atDay(MID_MONTH_DAY));
    }
    if ("MONTH_END".equals(payoutWindow)) {
      return KrxTradingDays.previousOrSameTradingDay(month.atEndOfMonth());
    }
    return null;
  }

  /**
   * 월중 · 월말 두 지급 창의 다음 매수 마감, 먼저 닥치는 것부터(정할 수 없는 창은 뺀다). 날짜만 보는 판정이라 18 시 이후 "오늘 마감" 을 지난 것으로 치지
   * 않는다 - 화면은 {@link #nextBuyByAllWindows(LocalDateTime)} 를 쓴다(검토 지적 2026-10-28).
   */
  public static List<RecordDateBuyByView> nextBuyByAllWindows(LocalDate today) {
    return nextBuyByAllWindows(today, false);
  }

  /**
   * 한국 시각 기준. 마감일 당일 {@link #LAST_BUY_TIME} 이 지났으면 그날은 더 살 수 없으니 다음 달 기준일을 보인다 - 2026-10-28 18:34 에
   * "10/28(수)까지 매수 · 오늘 마감" 이 그대로 떠 있었다(12차 자율).
   */
  public static List<RecordDateBuyByView> nextBuyByAllWindows(LocalDateTime nowInKorea) {
    return nextBuyByAllWindows(
        nowInKorea.toLocalDate(), !nowInKorea.toLocalTime().isBefore(LAST_BUY_TIME));
  }

  /** 그날 마지막으로 살 수 있는 시각 - 시간외 단일가가 18:00 에 끝난다(정규장 15:30 뒤에도 시간외로 사면 같은 T+2 결제라 그 기준일에 든다). */
  static final LocalTime LAST_BUY_TIME = LocalTime.of(18, 0);

  private static List<RecordDateBuyByView> nextBuyByAllWindows(
      LocalDate today, boolean todayClosed) {
    return Stream.of("MID_MONTH", "MONTH_END")
        .map(window -> nextBuyBy(today, window, todayClosed))
        .filter(Objects::nonNull)
        .sorted(Comparator.comparing(RecordDateBuyByView::buyByDate))
        .toList();
  }

  /**
   * 오늘 사서 받을 수 있는 가장 가까운 기준일과 그 매수 마감일. 이번 달 마감이 지났으면 다음 달 것이다.
   *
   * @return 지급 시기에 규칙이 없으면 null
   */
  public static RecordDateBuyByView nextBuyBy(LocalDate today, String payoutWindow) {
    return nextBuyBy(today, payoutWindow, false);
  }

  /** {@code todayClosed} 면 오늘이 마감일인 기준일은 건너뛴다(오늘 더 살 수 없다). */
  static RecordDateBuyByView nextBuyBy(LocalDate today, String payoutWindow, boolean todayClosed) {
    if (today == null || recordDate(YearMonth.from(today), payoutWindow) == null) {
      return null;
    }
    YearMonth month = YearMonth.from(today);
    for (int i = 0; i < 3; i++, month = month.plusMonths(1)) {
      LocalDate record = recordDate(month, payoutWindow);
      LocalDate buyBy = KrxTradingDays.minusTradingDays(record, SETTLEMENT_TRADING_DAYS);
      if (buyBy.isAfter(today) || (buyBy.isEqual(today) && !todayClosed)) {
        boolean covered =
            KoreanHolidays.covered(record.getYear()) && KoreanHolidays.covered(buyBy.getYear());
        return new RecordDateBuyByView(
            payoutWindow, record, buyBy, ChronoUnit.DAYS.between(today, buyBy), covered);
      }
    }
    return null;
  }
}
