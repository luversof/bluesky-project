package net.luversof.web.gate.poe;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** 배경 그림이 없는 PC 에서도 장비 그림판이 높이를 갖고 칸이 보인다(높이 0 으로 장비 전체가 사라졌다). */
class PoeDollPanelTest {

  @Test
  void 크기와_칸_테두리가_배경_그림에_기대지_않는다() throws Exception {
    String jte = Files.readString(Path.of("src/main/jte/poe/htmx/simOptimizeResult.jte"));
    int panel = jte.indexOf("<div class=\"poe-doll ");
    int frame = jte.indexOf("class=\"poe-doll-frame\"");
    int image = jte.indexOf("ui-assets/inventory-panel.png");
    assertThat(jte.substring(panel, jte.indexOf('>', panel))).contains("aspect-ratio:600/515");
    assertThat(frame).as("칸 테두리는 그림보다 먼저 와서 그림 뒤에 깔린다").isBetween(panel, image);
  }
}
