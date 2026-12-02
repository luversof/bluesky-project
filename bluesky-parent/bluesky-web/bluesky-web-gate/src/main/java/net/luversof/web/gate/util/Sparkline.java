package net.luversof.web.gate.util;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 표 한 칸에 들어가는 글자 크기 추세선(스파크라인)의 SVG polyline 좌표. 주식 · 가계부가 함께 쓴다 - 그림은 {@code
 * _components/ui/sparkline.jte}.
 *
 * <p>축 · 툴팁이 없는 선 하나라 서버에서 좌표를 만들어 템플릿이 그대로 그린다(Chart.js 를 표의 행마다 띄우지 않고, 스크립트 · 인라인 스타일이 없어 CSP 에도
 * 맞다).
 */
public final class Sparkline {

  /** 그림 칸 크기(viewBox). 템플릿의 svg 크기와 같아야 한다. */
  public static final int WIDTH = 64;

  public static final int HEIGHT = 18;

  /** 점 수 상한. 6 개월 일별(약 125 점)을 다 찍어도 64px 폭에선 구분이 안 되고 행마다 HTML 만 길어진다. */
  public static final int MAX_POINTS = 48;

  private Sparkline() {}

  /**
   * 값이 둘 이상이면 points("x,y x,y ..."), 아니면 null(그릴 것이 없다). 값이 모두 같으면 가운데 가로선.
   *
   * <p>선 굵기(1.5px)가 위 · 아래 끝에서 잘리지 않게 1px 씩 비운다. 점이 많으면 처음과 마지막을 지키며 고르게 줄인다.
   */
  public static String points(List<BigDecimal> values) {
    if (values == null || values.size() < 2) {
      return null;
    }
    var picked = sample(values);
    double min = Double.MAX_VALUE;
    double max = -Double.MAX_VALUE;
    for (var v : picked) {
      min = Math.min(min, v.doubleValue());
      max = Math.max(max, v.doubleValue());
    }
    double usable = HEIGHT - 2.0;
    var out = new StringBuilder();
    for (int i = 0; i < picked.size(); i++) {
      double x = (double) i * WIDTH / (picked.size() - 1);
      double v = picked.get(i).doubleValue();
      double y = max == min ? HEIGHT / 2.0 : 1 + (max - v) / (max - min) * usable;
      if (i > 0) {
        out.append(' ');
      }
      out.append(String.format(Locale.ROOT, "%.1f,%.1f", x, y));
    }
    return out.toString();
  }

  /** 첫 값 대비 마지막 값의 방향(1 오름 · -1 내림 · 0 같음). 색 고르기용. */
  public static int direction(List<BigDecimal> values) {
    return values == null || values.isEmpty()
        ? 0
        : values.get(values.size() - 1).compareTo(values.get(0));
  }

  private static List<BigDecimal> sample(List<BigDecimal> all) {
    if (all.size() <= MAX_POINTS) {
      return all;
    }
    var out = new ArrayList<BigDecimal>(MAX_POINTS);
    for (int i = 0; i < MAX_POINTS; i++) {
      out.add(all.get((int) Math.round((double) i * (all.size() - 1) / (MAX_POINTS - 1))));
    }
    return out;
  }
}
