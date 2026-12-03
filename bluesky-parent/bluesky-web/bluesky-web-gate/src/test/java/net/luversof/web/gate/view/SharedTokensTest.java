package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 색 · 둥글기 토큰은 공통 파일 bluesky-web-ui/tokens.css 한 곳에만, 단추 · 입력칸 같은 공통 컴포넌트는
 * bluesky-web-ui/components/ 에만 둔다(2026-12-04 사용자: 공통 CSS 모듈). 앱 main.css 가 다시 적으면 공통 파일을 고쳐도 그 앱만
 * 따라오지 않는다 - 예전엔 dynamiccrud2 가 gate 값을 베껴 와 둘이 따로 바뀌었다.
 */
class SharedTokensTest {

  private static final String UI = "@import \"../../../../bluesky-web-ui/";

  private static final Path DYNAMICCRUD2 =
      Path.of("../bluesky-web-dynamiccrud2/src/main/frontend/main.css");

  /** 줄 맨 앞(들여쓰기 하나)에서 이 클래스 자체를 정의하는 규칙. 다른 선택자 안(예: PoE 범위)에서 덮는 것은 괜찮다. */
  private static Pattern defines(String selector) {
    return Pattern.compile("(?m)^\\t" + Pattern.quote(selector) + "\\s*\\{");
  }

  @Test
  void appsImportSharedTokensInsteadOfRedefining() throws IOException {
    for (Path main : new Path[] {GateCss.MAIN, DYNAMICCRUD2}) {
      var css = Files.readString(main, StandardCharsets.UTF_8);
      assertThat(css).as(main.toString()).contains(UI + "tokens.css\";");
      assertThat(css)
          .as(main + " - 토큰은 bluesky-web-ui/tokens.css 에서 고친다")
          .doesNotContain("--radius-box:")
          .doesNotContain("--radius-field:");
    }
  }

  @Test
  void gateTakesEveryComponentFromSharedFiles() throws IOException {
    var main = Files.readString(GateCss.MAIN, StandardCharsets.UTF_8).replace("\r\n", "\n");
    assertThat(main).contains(UI + "components.css\";");
    // 인쇄(@media print) 같은 상황별 덮어쓰기는 괜찮다 - 컴포넌트 층만 본다
    int start = main.indexOf("\n@layer components {");
    var css = main.substring(start, main.indexOf("\n}\n", start));
    for (String sel : new String[] {".btn", ".card", ".badge", ".table", ".tooltip", ".checkbox"}) {
      assertThat(css)
          .as("gate main.css 가 " + sel + " 를 다시 정의한다 - bluesky-web-ui/components/ 에서 고친다")
          .doesNotContainPattern(defines(sel));
    }
  }

  @Test
  void dynamiccrud2TakesSharedComponentsItImports() throws IOException {
    var css = Files.readString(DYNAMICCRUD2, StandardCharsets.UTF_8);
    for (String file : new String[] {"button", "card", "badge", "table", "input", "alert"}) {
      assertThat(css).contains(UI + "components/" + file + ".css\";");
    }
    for (String sel :
        new String[] {
          ".btn",
          ".card",
          ".badge",
          ".table",
          ".alert",
          ".input, .select, .textarea",
          ".input-sm, .select-sm"
        }) {
      assertThat(css)
          .as("dynamiccrud2 main.css 가 " + sel + " 를 다시 정의한다 - 공통 파일을 쓴다")
          .doesNotContainPattern(defines(sel));
    }
  }

  /** 카드 표면을 덮는 유틸리티 - 유틸리티 층이 공통 .card 를 이겨, 붙인 화면만 다른 카드가 된다(gate 카드가 그랬다, 2026-12-04). */
  private static final Set<String> CARD_SURFACE =
      Set.of(
          "bg-base-100",
          "border",
          "border-base-200",
          "border-base-300",
          "rounded-box",
          "shadow-sm");

  private static final Pattern CLASS_ATTR = Pattern.compile("class=\"([^\"]*)\"");

  @Test
  void cardMarkupLeavesSurfaceToSharedCard() throws IOException {
    List<String> bad = new ArrayList<>();
    for (Path root :
        new Path[] {Path.of("src/main/jte"), Path.of("../bluesky-web-dynamiccrud2/src/main/jte")}) {
      try (Stream<Path> walk = Files.walk(root)) {
        for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
          var m = CLASS_ATTR.matcher(Files.readString(p, StandardCharsets.UTF_8));
          while (m.find()) {
            var tokens = Arrays.asList(m.group(1).split("\\s+"));
            if (tokens.contains("card") && tokens.stream().anyMatch(CARD_SURFACE::contains)) {
              bad.add(p + ": " + m.group(1));
            }
          }
        }
      }
    }
    assertThat(bad)
        .as("카드 바탕 · 선 · 그림자는 공통 .card(bluesky-web-ui/components/card.css) 가 맡는다")
        .isEmpty();
  }
}
