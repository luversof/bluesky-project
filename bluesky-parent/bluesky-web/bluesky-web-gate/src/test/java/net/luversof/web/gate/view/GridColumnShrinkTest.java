package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** 열을 정하지 않은 격자가 안의 넓은 표 때문에 휴대폰 화면을 옆으로 밀지 않게 하는 공용 규칙(2026-12-22 시황 분석 390px 창에 598px). */
class GridColumnShrinkTest {

  @Test
  void 열을_정하지_않은_격자도_창_너비까지_줄어든다() throws IOException {
    assertThat(GateCss.source()).contains(".grid { grid-auto-columns: minmax(0, 1fr); }");
  }
}
