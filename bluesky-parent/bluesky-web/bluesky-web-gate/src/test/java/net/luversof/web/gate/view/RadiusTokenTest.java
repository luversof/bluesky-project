package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 모서리 둥글기는 토큰 두 개로만 정한다(2026-12-03 사용자: dynamiccrud2 처럼 덜 둥글게): 카드 · 상자는 rounded-box(8px), 단추 · 입력칸
 * · 안쪽 칸은 rounded-field(4px). 화면이 rounded-xl · rounded-2xl · rounded-3xl 을 직접 쓰면 토큰을 바꿔도 따라오지 않아
 * 여기서 막는다.
 */
class RadiusTokenTest {

  private static final List<Path> ROOTS =
      List.of(Path.of("src/main/jte"), Path.of("src/main/frontend/src"));

  private static final Pattern RAW = Pattern.compile("(?<![\\w-])rounded-(?:xl|2xl|3xl)(?![\\w-])");

  @Test
  void screensUseRadiusTokens() throws IOException {
    List<String> found = new ArrayList<>();
    for (Path root : ROOTS) {
      try (Stream<Path> walk = Files.walk(root)) {
        for (Path p :
            walk.filter(x -> x.toString().endsWith(".jte") || x.toString().endsWith(".ts"))
                .toList()) {
          var lines = Files.readAllLines(p, StandardCharsets.UTF_8);
          for (int i = 0; i < lines.size(); i++) {
            if (RAW.matcher(lines.get(i)).find()) {
              found.add(p + ":" + (i + 1));
            }
          }
        }
      }
    }
    assertThat(found).as("rounded-box · rounded-field 를 쓴다").isEmpty();
  }

  @Test
  void tokensMatchDynamicCrud2() throws IOException {
    var css = Files.readString(Path.of("src/main/frontend/main.css"), StandardCharsets.UTF_8);
    assertThat(css).contains("--radius-box: 0.5rem;").contains("--radius-field: 0.25rem;");
    // 사이드바 메뉴 항목도 카드와 같은 8px(2026-12-03 사용자)
    assertThat(css)
        .containsPattern(
            "\\.stock-sidebar \\.sidebar-link \\{\\s*border-radius: var\\(--radius-box\\);");
    // 아이콘 칩도 8px(2026-12-04 사용자)
    assertThat(css).containsPattern("\\.stat-chip \\{[^}]*border-radius: var\\(--radius-box\\);");
    // 배지도 8px(2026-12-04 사용자, 예전 알약 모양)
    assertThat(css).containsPattern("\\.badge \\{[^}]*border-radius: var\\(--radius-box\\);");
  }
}
