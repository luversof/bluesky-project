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
  void dynamiccrud2TakesEverySharedComponent() throws IOException {
    var css = Files.readString(DYNAMICCRUD2, StandardCharsets.UTF_8);
    assertThat(css).contains(UI + "components.css\";");
    // 공통 파일에 있는 클래스를 줄 맨 앞에서 그대로 정의하면(.link { · .label, …) 공통을 덮는다.
    // .checkbox.is-dirty 처럼 상태를 덧붙이는 것은 괜찮다.
    var classes = new java.util.TreeSet<String>();
    try (Stream<Path> files = Files.list(GateCss.UI.resolve("components"))) {
      for (Path f : files.toList()) {
        var m =
            Pattern.compile("\\.([a-zA-Z][\\w-]*)")
                .matcher(
                    Files.readString(f, StandardCharsets.UTF_8).replaceAll("(?s)/\\*.*?\\*/", ""));
        while (m.find()) {
          classes.add(m.group(1));
        }
      }
    }
    List<String> redefined = new ArrayList<>();
    for (String c : classes) {
      if (Pattern.compile("(?m)^\\t\\." + Pattern.quote(c) + "\\s*[{,]").matcher(css).find()) {
        redefined.add(c);
      }
    }
    assertThat(redefined).as("dynamiccrud2 main.css 가 공통 클래스를 다시 정의한다").isEmpty();
  }

  /** 색 단추에 자기 :hover 바탕이 없으면 .btn:hover 의 회색 바탕이 이겨, 올리는 순간 흰 글자가 사라진다(gate 삭제 단추, 2026-12-17). */
  @Test
  void everyFilledButtonHasItsOwnHover() throws IOException {
    var css = Files.readString(GateCss.UI.resolve("components/button.css"), StandardCharsets.UTF_8);
    var filled =
        Pattern.compile("(?m)^\\t\\.(btn-[\\w]+) \\{ background-color: var\\(--color-")
            .matcher(css);
    var colors = new java.util.TreeSet<String>();
    while (filled.find()) {
      colors.add(filled.group(1));
    }
    assertThat(colors).contains("btn-primary", "btn-error");
    for (String c : colors) {
      assertThat(css)
          .as("." + c + " 의 :hover 바탕")
          .contains("\t." + c + ":hover { background-color:");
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
