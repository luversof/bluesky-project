package net.luversof.web.gate.board;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.board.domain.BoardArticle;

class BoardArticleSafeContentTest {

  private static String safe(String content) {
    return BoardArticle.builder().content(content).build().safeContent();
  }

  @Test
  void stripsScriptsAndKeepsFormatting() {
    assertThat(safe("<img src=x onerror=alert(1)><script>alert(1)</script>"))
        .doesNotContain("onerror", "script", "alert");
    assertThat(safe("<a href=\"javascript:alert(1)\">x</a>")).doesNotContain("javascript");
    assertThat(safe("<p><b>굵게</b></p>\n# 제목")).isEqualTo("<p><b>굵게</b></p>\n# 제목");
    assertThat(safe(null)).isEmpty();
  }
}
