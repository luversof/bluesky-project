package net.luversof.web.gate.bookkeeping.support;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/** 작은 추이선(SVG polyline points). 서버에서 그려 스크립트 · 인라인 스타일이 없다(CSP). */
public final class Sparkline {

  /** viewBox 폭 · 높이. */
  public static final int W = 64;

  public static final int H = 20;

  private Sparkline() {}

  /**
   * 값이 두 개 이상이고 모두 같지 않으면 points("x,y x,y ..."), 아니면 null(그릴 것이 없다).
   *
   * <p>위아래 1px 여백을 둔다 - 선 두께가 잘리지 않게.
   */
  public static String points(List<BigDecimal> values) {
    if (values.size() < 2) {
      return null;
    }
    var min = values.stream().reduce(BigDecimal::min).orElseThrow().doubleValue();
    var max = values.stream().reduce(BigDecimal::max).orElseThrow().doubleValue();
    if (max == min) {
      return null;
    }
    var out = new StringBuilder();
    for (int i = 0; i < values.size(); i++) {
      double x = (double) i * W / (values.size() - 1);
      double y = 1 + (max - values.get(i).doubleValue()) * (H - 2) / (max - min);
      if (i > 0) {
        out.append(' ');
      }
      out.append(String.format(Locale.ROOT, "%.1f,%.1f", x, y));
    }
    return out.toString();
  }

  /** 오르면 1, 내리면 -1, 같으면 0(색 고르기). */
  public static int direction(List<BigDecimal> values) {
    return values.isEmpty() ? 0 : values.get(values.size() - 1).compareTo(values.get(0));
  }
}
