package net.luversof.web.dynamiccrud2.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;

/** 가이드(12-03): 설정(관리 화면) 탭은 관리 권한일 때만, 아니면 사용 화면 안내만 - 관리 쪽으로 가는 링크도 없다 */
class GuideSetupTabTest {

  private static final TemplateEngine JTE = TemplateEngine.createPrecompiled(ContentType.Html);

  private static String render(String template, boolean setup) {
    var out = new StringOutput();
    JTE.render(template, Map.of("setup", setup), out);
    return out.toString();
  }

  @ParameterizedTest
  @ValueSource(strings = {"menu/guideKo.jte", "menu/guideEn.jte"})
  void setupTabOnlyForManagers(String template) {
    var manager = render(template, true);
    assertThat(manager)
        .contains(
            "<div id=\"setup\"",
            "aria-controls=\"setup\"",
            "<section id=\"search\">",
            "href=\"#history\"");
    assertThat(manager)
        .contains("<div id=\"use-screen\" role=\"tabpanel\"")
        .containsPattern("id=\"use-screen\"[^>]*hidden");

    var user = render(template, false);
    assertThat(user)
        .doesNotContain(
            "id=\"setup\"",
            "aria-controls=\"setup\"",
            "<section id=\"search\">",
            "href=\"#history\"",
            "href=\"#netcopy\"",
            "href=\"#json\"");
    assertThat(user)
        .contains("<div id=\"use-screen\" role=\"tabpanel\"", "aria-controls=\"use-excel\"")
        .doesNotContainPattern("id=\"use-screen\"[^>]*hidden");
  }
}
