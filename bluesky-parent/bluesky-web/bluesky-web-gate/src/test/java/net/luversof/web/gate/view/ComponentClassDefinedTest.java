package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 화면이 쓰는 공용 부품 클래스(btn-* · badge-* · progress …)는 빌드된 main.css 에 있어야 한다. daisyUI 를 걷어내고 같은 이름으로 다시
 * 만들 때 progress 가 빠져, 진행 막대가 브라우저 기본 모양(회색 바탕에 초록)으로 나왔다(2026-12-25).
 */
class ComponentClassDefinedTest {

  private static final Pattern CLASS_ATTR = Pattern.compile("\\bclass=\"([^\"]*)\"");
  private static final Pattern COMPONENT =
      Pattern.compile(
          "(?<![\\w:-])((?:btn|badge|checkbox|toggle|textarea|input|select|progress|loading|tab|alert)(?:-[a-z]+)*)(?![\\w-])");

  /** 기본 모양이 곧 그 모양이라 규칙이 없어도 되는 것. */
  private static final Set<String> SAME_AS_DEFAULT =
      Set.of("badge-ghost", "loading-spinner", "loading-md");

  @Test
  void 쓰는_부품_클래스는_모두_CSS_에_있다() throws IOException {
    String css =
        Files.readString(
            Path.of("src", "main", "resources", "static", "main.css"), StandardCharsets.UTF_8);
    Set<String> used = new TreeSet<>();
    try (Stream<Path> walk = Files.walk(Path.of("src", "main", "jte"))) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        Matcher attr = CLASS_ATTR.matcher(Files.readString(p, StandardCharsets.UTF_8));
        while (attr.find()) {
          Matcher c = COMPONENT.matcher(attr.group(1).replaceAll("\\$\\{[^}]*}", " "));
          while (c.find()) {
            used.add(c.group(1));
          }
        }
      }
    }
    assertThat(used).as("클래스를 못 읽었다").contains("btn", "btn-sm", "badge", "progress");

    used.removeAll(SAME_AS_DEFAULT);
    used.removeIf(c -> Pattern.compile("\\." + c + "(?![\\w-])").matcher(css).find());
    assertThat(used).as("화면은 쓰는데 main.css 에 없는 부품 클래스").isEmpty();
  }
}
