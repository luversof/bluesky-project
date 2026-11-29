package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 좌측 메뉴 화면 틀은 {@code _components/sidebar/frame.jte} 한 벌이다(2026-11-30 주식 · PoE 두 벌과 가계부를 모았다). 레이아웃이
 * 메뉴 · 접기 단추 · 하단 dock 마크업을 다시 짜면 또 갈라진다.
 */
class SidebarFrameConsistencyTest {

  private static final Path JTE = Path.of("src/main/jte");

  @Test
  void 좌측_메뉴_레이아웃은_공통_틀을_쓰고_마크업을_다시_짜지_않는다() throws IOException {
    for (var layout :
        List.of(
            "_layout/stockLayout.jte", "_layout/poeLayout.jte", "_layout/bookkeepingLayout.jte")) {
      var src = Files.readString(JTE.resolve(layout), StandardCharsets.UTF_8);
      assertThat(src).as(layout).contains("@template._components.sidebar.frame(");
      assertThat(src)
          .as(layout + " - 메뉴 · 접기 단추 · dock 은 틀이 그린다")
          .doesNotContain("stock-sidebar")
          .doesNotContain("data-sidebar-collapse-toggle")
          .doesNotContain("<nav class=\"dock");
    }
  }

  @Test
  void 메뉴_한_줄과_dock_한_칸은_공통_조각으로_그린다() throws IOException {
    for (var file :
        List.of(
            "_components/navmenu.jte",
            "_components/navdock.jte",
            "_layout/bookkeepingLayout.jte")) {
      var src = Files.readString(JTE.resolve(file), StandardCharsets.UTF_8);
      assertThat(src).as(file).doesNotContain("sidebar-link").doesNotContain("dock-label");
    }
  }
}
