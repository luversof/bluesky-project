package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;

/** 왼쪽 메뉴에서 두 항목이 같은 아이콘을 쓰거나, 언어를 바꾸면 아이콘이 달라지는 일을 막는다. */
class MenuIconDistinctTest {

  @Test
  void 주식_메뉴는_저마다_다른_아이콘을_쓰고_언어에_따라_바뀌지_않는다() throws IOException {
    Properties application = load("/application.properties");
    Properties korean = load("/uiMessage_ko.properties");
    Properties english = load("/uiMessage.properties");
    String fallback = render("", "");
    Map<String, String> codeByIcon = new HashMap<>();

    for (int i = 0; ; i++) {
      String code =
          application.getProperty("bluesky.web.common.menu.stock[" + i + "].message-code");
      if (code == null) {
        break;
      }
      String icon = render(code, korean.getProperty(code));
      assertThat(icon).as(code + " 아이콘이 없다").isNotEqualTo(fallback);
      assertThat(render(code, english.getProperty(code))).as(code + " 영어").isEqualTo(icon);
      assertThat(codeByIcon.put(icon, code)).as(code + " 와 같은 아이콘을 쓰는 메뉴").isNull();
    }
    assertThat(codeByIcon).hasSizeGreaterThan(5);
  }

  private static String render(String messageCode, String name) {
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html)
        .render(
            "_components/menuIcon.jte",
            Map.of("messageCode", messageCode, "name", name, "cssClass", "h-5 w-5"),
            output);
    return output.toString().strip();
  }

  private static Properties load(String path) throws IOException {
    Properties properties = new Properties();
    try (InputStream in = MenuIconDistinctTest.class.getResourceAsStream(path)) {
      properties.load(in);
    }
    return properties;
  }
}
