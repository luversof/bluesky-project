package net.luversof.web.gate.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class TemplateUtilTest {

  @Test
  void 긴_열_제목만_휴대폰_최소_폭을_받는다() {
    assertThat(TemplateUtil.headerWidthClass(null, true)).isEmpty();
    assertThat(TemplateUtil.headerWidthClass("1234567890", true)).isEmpty();
    assertThat(TemplateUtil.headerWidthClass("12345678901", true)).isEqualTo("th-phone-1");
    assertThat(TemplateUtil.headerWidthClass("12345678901", false)).isEmpty();
    assertThat(TemplateUtil.headerWidthClass("a".repeat(17), false)).isEqualTo("th-phone-2");
    assertThat(TemplateUtil.headerWidthClass("a".repeat(33), false)).isEqualTo("th-phone-3");
  }

  @Test
  void 폭_class_가_스타일에_있다() throws Exception {
    assertThat(Files.readString(Path.of("src/main/frontend/main.css")))
        .contains("th.th-phone-1", "th.th-phone-2", "th.th-phone-3");
  }
}
