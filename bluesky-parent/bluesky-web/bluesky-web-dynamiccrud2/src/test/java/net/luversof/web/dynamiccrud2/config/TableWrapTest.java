package net.luversof.web.dynamiccrud2.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 표는 가로로 밀어 보는 틀(overflow-x-auto · overflow-auto · table-scroll) 바로 안에 둔다. 없으면 휴대폰에서 화면 전체가 옆으로
 * 넘친다.
 */
class TableWrapTest {

  private static final Pattern WRAPPED =
      Pattern.compile(
          "<div class=\"[^\"]*\\b(overflow(-x)?-auto|table-scroll)\\b[^\"]*\"[^>]*>\\s*$");

  @Test
  void everyTableSitsInAScrollingBox() throws Exception {
    var bare = new ArrayList<String>();
    try (var files = Files.walk(Path.of("src/main/jte"))) {
      for (var file : files.filter(f -> f.toString().endsWith(".jte")).toList()) {
        var text = Files.readString(file).replaceAll("(?s)<%--.*?--%>", "");
        for (var at = text.indexOf("<table"); at >= 0; at = text.indexOf("<table", at + 1)) {
          if (!WRAPPED.matcher(text.substring(0, at)).find()) {
            bare.add(file + ": " + text.substring(at, Math.min(text.length(), at + 80)));
          }
        }
      }
    }
    assertThat(bare).isEmpty();
  }

  @Test
  void timeIsShownWithoutTheZoneLetters() {
    assertThat(Msg.time(Instant.parse("2026-01-02T03:04:05.678Z")))
        .matches("2026-01-0\\d \\d\\d:04");
  }
}
