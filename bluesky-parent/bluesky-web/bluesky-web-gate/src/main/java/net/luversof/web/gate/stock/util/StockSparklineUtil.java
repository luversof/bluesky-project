package net.luversof.web.gate.stock.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.luversof.web.gate.stock.dto.response.StockPriceHistoryPoint;

/**
 * 표 안의 작은 종가 추이선(스파크라인) - SVG polyline 좌표와 기간 등락.
 *
 * <p>2026-12-02 사용자 요청(자산 현황 배치 개선): 종목별 현황 표에서 각 종목이 최근에 어떻게 움직였는지 숫자만으로는 보이지 않았다. 축 · 툴팁이 없는 선
 * 하나라 서버에서 좌표를 만들어 템플릿이 그대로 그린다(Chart.js 를 표의 행마다 띄우지 않는다).
 */
public final class StockSparklineUtil {

  /** 그림 칸 크기(viewBox). 템플릿의 svg 크기와 같아야 한다. */
  public static final int WIDTH = 64;

  public static final int HEIGHT = 18;

  /** 점 수 상한. 6 개월 일별(약 125 점)을 다 찍어도 64px 폭에선 구분이 안 되고 행마다 HTML 만 길어진다. */
  static final int MAX_POINTS = 48;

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

    List<StockPriceHistoryPoint> picked = sample(valid);
    double min = Double.MAX_VALUE;
    double max = -Double.MAX_VALUE;
    for (StockPriceHistoryPoint p : picked) {
      double v = p.closePrice().doubleValue();
      min = Math.min(min, v);
      max = Math.max(max, v);
    }
    // 선 굵기(1.5px)가 위 · 아래 끝에서 잘리지 않게 1px 씩 비운다.
    double usable = HEIGHT - 2.0;
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < picked.size(); i++) {
      double x = picked.size() == 1 ? 0 : (double) i * WIDTH / (picked.size() - 1);
      double v = picked.get(i).closePrice().doubleValue();
      double y = max == min ? HEIGHT / 2.0 : 1 + (max - v) / (max - min) * usable;
      if (i > 0) sb.append(' ');
      sb.append(String.format(Locale.ROOT, "%.1f,%.1f", x, y));
    }
    BigDecimal changePct =
        last.subtract(first)
            .multiply(BigDecimal.valueOf(100))
            .divide(first, 2, RoundingMode.HALF_UP);
    return new Sparkline(
        sb.toString(),
        last.compareTo(first),
        changePct,
        valid.get(0).tradeDate(),
        valid.get(valid.size() - 1).tradeDate());
  }

  /** 처음과 마지막 점은 늘 넣고, 사이는 고르게 건너뛴다. */
  private static List<StockPriceHistoryPoint> sample(List<StockPriceHistoryPoint> all) {
    if (all.size() <= MAX_POINTS) return all;
    List<StockPriceHistoryPoint> out = new ArrayList<>(MAX_POINTS);
    for (int i = 0; i < MAX_POINTS; i++) {
      out.add(all.get((int) Math.round((double) i * (all.size() - 1) / (MAX_POINTS - 1))));
    }
    return out;
  }
}
