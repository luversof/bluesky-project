package net.luversof.web.gate.stock.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.dto.response.StockPriceHistoryPoint;

class StockSparklineUtilTest {

  private static StockPriceHistoryPoint p(int day, long close) {
    return new StockPriceHistoryPoint(
        LocalDate.of(2026, 6, 1).plusDays(day), BigDecimal.valueOf(close));
  }

  @Test
  void 오른_종목은_오름이고_가장_높은_점이_위_끝이다() {
    var s = StockSparklineUtil.of(List.of(p(0, 100), p(1, 150), p(2, 120)));
    assertThat(s.trend()).isEqualTo(1);
    assertThat(s.changePct()).isEqualByComparingTo("20.00");
    // x 는 0 · 32 · 64, y 는 가장 낮은 100 이 아래 끝(17) · 가장 높은 150 이 위 끝(1).
    // 120 은 1 + (150 - 120) / 50 x 16 = 10.6.
    assertThat(s.points()).isEqualTo("0.0,17.0 32.0,1.0 64.0,10.6");
    assertThat(s.from()).isEqualTo(LocalDate.of(2026, 6, 1));
    assertThat(s.to()).isEqualTo(LocalDate.of(2026, 6, 3));
  }

  @Test
  void 내린_종목과_그대로인_종목() {
    assertThat(StockSparklineUtil.of(List.of(p(0, 100), p(1, 80))).trend()).isEqualTo(-1);
    var flat = StockSparklineUtil.of(List.of(p(0, 100), p(1, 100)));
    assertThat(flat.trend()).isZero();
    assertThat(flat.points()).as("값이 같으면 가운데 가로선").isEqualTo("0.0,9.0 64.0,9.0");
  }

  @Test
  void 점이_많으면_처음과_끝을_지키며_줄인다() {
    List<StockPriceHistoryPoint> many = new ArrayList<>();
    for (int i = 0; i < 125; i++) many.add(p(i, 1000 + i));
    var s = StockSparklineUtil.of(many);
    String[] pts = s.points().split(" ");
    assertThat(pts).hasSize(net.luversof.web.gate.util.Sparkline.MAX_POINTS);
    assertThat(pts[0]).isEqualTo("0.0,17.0");
    assertThat(pts[pts.length - 1]).isEqualTo("64.0,1.0");
    assertThat(s.to()).as("기간 끝은 줄이기 전 마지막 날").isEqualTo(LocalDate.of(2026, 6, 1).plusDays(124));
  }

  @Test
  void 그을_수_없으면_null() {
    assertThat(StockSparklineUtil.of(null)).isNull();
    assertThat(StockSparklineUtil.of(List.of(p(0, 100)))).isNull();
    assertThat(StockSparklineUtil.of(List.of(p(0, 0), p(1, 100))))
        .as("첫 종가 0 은 등락률을 못 낸다")
        .isNull();
    var withNull = new ArrayList<StockPriceHistoryPoint>();
    withNull.add(p(0, 100));
    withNull.add(new StockPriceHistoryPoint(LocalDate.of(2026, 6, 2), null));
    assertThat(StockSparklineUtil.of(withNull)).as("값 없는 점은 뺀다 - 남은 점이 하나").isNull();
  }
}
