package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 빌드한 main.css 의 {@code :has()} 규칙은 "아무 요소나" 를 가리키지 않는다.
 *
 * <p>브라우저는 {@code :has()} 규칙들을 한데 묶어, 안쪽이 조금만 바뀌어도 묶음에 걸리는 요소를 다시 계산한다. 하나라도 이름(태그 · 클래스 · 속성) 없이
 * 적으면 묶음 전체가 "아래 전부" 가 된다. 5천 요소 화면에서 한 번에 약 50ms 라 큰 표를 여는 동안 1초 가까이 멈췄다.
 */
class HasSelectorCostTest {

  private static final Pattern RULE = Pattern.compile("([^{}]+)\\{");

  /** 이름 있는 조각: 태그 · 클래스 · 속성 · id. 앞에 {@code :} 가 붙은 가상 클래스 이름은 아니다. */
  private static final Pattern NAMED = Pattern.compile("(?<![:\\w-])[a-zA-Z][\\w-]*|[.#\\[]");

  private static List<String> split(String text, String separators) {
    List<String> parts = new ArrayList<>();
    int depth = 0;
    int from = 0;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '\\') {
        i++;
      } else if (c == '(' || c == '[') {
        depth++;
      } else if (c == ')' || c == ']') {
        depth--;
      } else if (depth == 0 && separators.indexOf(c) >= 0) {
        parts.add(text.substring(from, i));
        from = i + 1;
      }
    }
    parts.add(text.substring(from));
    return parts.stream().map(String::strip).filter(p -> !p.isEmpty()).toList();
  }

  /** {@code name(} 의 괄호 안 글자들. */
  private static List<String> arguments(String selector, String name) {
    List<String> found = new ArrayList<>();
    for (int at = selector.indexOf(name + "(");
        at >= 0;
        at = selector.indexOf(name + "(", at + 1)) {
      int depth = 1;
      int end = at + name.length() + 1;
      while (end < selector.length() && depth > 0) {
        char c = selector.charAt(end++);
        depth += c == '(' ? 1 : c == ')' ? -1 : 0;
      }
      found.add(selector.substring(at + name.length() + 1, end - 1));
    }
    return found;
  }

  private static boolean hasStar(String selector) {
    return split(selector, ", >+~").contains("*");
  }

  private static boolean costly(String selector) {
    if (arguments(selector, ":has").stream().anyMatch(a -> a.contains(":not(") || hasStar(a))) {
      return true;
    }
    List<String> compounds = split(selector, " >+~");
    String target = compounds.getLast();
    if (arguments(target, ":is").stream().anyMatch(a -> a.contains(":has(") && hasStar(a))) {
      return true;
    }
    if (compounds.subList(0, compounds.size() - 1).stream().noneMatch(c -> c.contains(":has("))) {
      return false;
    }
    for (String not : arguments(target, ":not")) {
      target = target.replace(":not(" + not + ")", "");
    }
    return !NAMED.matcher(target).find();
  }

  private static List<String> costlySelectors(String css) {
    return RULE.matcher(css)
        .results()
        .flatMap(r -> split(r.group(1), ",").stream())
        .filter(s -> s.contains(":has(") && costly(s))
        .toList();
  }

  @Test
  void has_규칙은_아무_요소나_가리키지_않는다() throws Exception {
    String css =
        Files.readString(Path.of("src/main/resources/static/main.css"), StandardCharsets.UTF_8);
    assertThat(css).contains(":has(");
    assertThat(costlySelectors(css)).isEmpty();
  }

  @Test
  void 비싼_꼴을_알아본다() {
    for (String bad :
        List.of(
            "a:not(:has(*))",
            "a:has(> *)",
            "a:has(b:checked:not(.c)) p",
            "table:has(tr[data-x]) tbody tr>:first-child",
            ".a:has(>.b)>:not(.b):not(p[x])",
            ".g:is(:where(.group):has(:checked) *)")) {
      assertThat(costlySelectors(bad + "{color:red}")).as(bad).hasSize(1);
    }
    for (String good :
        List.of(
            "a:not(:has(b))",
            "a:has(b[c*=\"d\"])",
            "form:not(:has(option:checked)) [data-x]",
            ".g:has(:checked) .x",
            "td:has(>a.link)",
            ":has(>.poe-tools)")) {
      assertThat(costlySelectors(good + "{color:red}")).as(good).isEmpty();
    }
  }
}
