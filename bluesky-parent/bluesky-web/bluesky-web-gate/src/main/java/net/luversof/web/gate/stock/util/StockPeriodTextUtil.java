package net.luversof.web.gate.stock.util;

import java.time.LocalDate;
import java.time.Period;

import net.luversof.web.gate.stock.support.StockViewSupport;

/** 기간의 길이를 짧게 적는다: "6년 6개월" · "2년" · "3개월" · 한 달이 안 되면 "12일". */
public final class StockPeriodTextUtil {

  private StockPeriodTextUtil() {}

  /** start 부터 end 전날까지. 한쪽을 모르거나 하루도 안 되면 빈 글자. */
  public static String between(LocalDate start, LocalDate endExclusive) {
    if (start == null || endExclusive == null || !start.isBefore(endExclusive)) {
      return "";
    }
    Period period = Period.between(start, endExclusive);
    return text(period.getYears(), period.getMonths(), period.getDays());
  }

  static String text(int years, int months, long days) {
    if (years == 0 && months == 0) {
      return StockViewSupport.msg("stock.asset.status.cell.holding.days", String.valueOf(days));
    }
    if (years == 0) {
      return StockViewSupport.msg("stock.asset.status.cell.holding.months", String.valueOf(months));
    }
    return months == 0
        ? StockViewSupport.msg("stock.asset.status.cell.holding.years.only", String.valueOf(years))
        : StockViewSupport.msg(
            "stock.asset.status.cell.holding.years", String.valueOf(years), String.valueOf(months));
  }
}
