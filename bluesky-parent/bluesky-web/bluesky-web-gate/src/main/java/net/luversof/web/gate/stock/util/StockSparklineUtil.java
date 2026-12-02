package net.luversof.web.gate.stock.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import net.luversof.web.gate.stock.dto.response.StockPriceHistoryPoint;

/**
 * 종목별 현황 표의 종가 추이선 - 좌표(공통 {@link net.luversof.web.gate.util.Sparkline})와 기간 등락.
 *
 * <p>2026-12-02 사용자 요청(자산 현황 배치 개선): 종목별 현황 표에서 각 종목이 최근에 어떻게 움직였는지 숫자만으로는 보이지 않았다.
 */
public final class StockSparklineUtil {

  private StockSparklineUtil() {}

  /**
   * @param points svg polyline 의 points 값
   * @param trend 기간 첫 종가 대비 마지막 종가의 방향(1 오름 · -1 내림 · 0 같음)
   * @param changePct 기간 등락률(%)
   */
  public record Sparkline(
      String points, int trend, BigDecimal changePct, LocalDate from, LocalDate to) {}

  /** 종가가 둘 미만이거나 첫 종가가 0 이하면 선을 그을 수 없다 - null. */
  public static Sparkline of(List<StockPriceHistoryPoint> history) {
    if (history == null) return null;
    List<StockPriceHistoryPoint> valid = new ArrayList<>();
    for (StockPriceHistoryPoint p : history) {
      if (p != null && p.closePrice() != null && p.tradeDate() != null) valid.add(p);
    }
    if (valid.size() < 2) return null;
    BigDecimal first = valid.get(0).closePrice();
    BigDecimal last = valid.get(valid.size() - 1).closePrice();
    if (first.signum() <= 0) return null;

    BigDecimal changePct =
        last.subtract(first)
            .multiply(BigDecimal.valueOf(100))
            .divide(first, 2, RoundingMode.HALF_UP);
    return new Sparkline(
        net.luversof.web.gate.util.Sparkline.points(
            valid.stream().map(StockPriceHistoryPoint::closePrice).toList()),
        last.compareTo(first),
        changePct,
        valid.get(0).tradeDate(),
        valid.get(valid.size() - 1).tradeDate());
  }
}
