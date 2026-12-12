package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 공통 화면 부품의 원본은 bluesky-web-ui(jte/_components)이고, gate 의 {@code _components/} 에 있는 같은 이름 파일은
 * 복사본이다. gate 는 CSS 를 모두 공용으로 쓰지만 jte 부품은 아래 목록만 가져온다 - gate 자신의 부품({@code _components/ui/})과 겹치는
 * 것은 하나로 합칠 때 목록에 더한다(2026-12-12 card 를 합쳐 ui/card · ui/tableCard 를 지웠다). 복사본이 원본과 다르면 실패한다. 원본을 고친
 * 뒤 {@code mvn test -Dtest=SharedUiCopyTest -Dui.sync=true} 로 다시 만든다.
 */
class SharedUiCopyTest {

  private static final Path UI = Path.of("../bluesky-web-ui");
  private static final Path APP = Path.of("src/main");
  private static final boolean SYNC = Boolean.getBoolean("ui.sync");
  private static final String HOW =
      "여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true";

  /** gate 가 가져오는 공용 부품. card 는 help 를 부른다. */
  private static final List<String> COMPONENTS =
      List.of(
          "alert.jte",
          "btnIcon.jte",
          "card.jte",
          "emptyState.jte",
          "help.jte",
          "helpIcon.jte",
          "pageHeader.jte");

  /** 원본의 문구 함수(dynamiccrud2 Msg.t)는 gate 메시지를 읽는 같은 이름 함수로 바꿔 복사한다. */
  private static final String MSG_ORIGINAL = "net.luversof.web.dynamiccrud2.config.Msg";

  private static final String MSG_GATE = "net.luversof.web.gate.util.Msg";

  @Test
  void componentsAreCopiesOfBlueskyWebUi() throws IOException {
    for (var name : COMPONENTS) {
      var original =
          read(UI.resolve("jte/_components").resolve(name)).replace(MSG_ORIGINAL, MSG_GATE);
      check(
          APP.resolve("jte/_components").resolve(name),
          "<%-- bluesky-web-ui/jte/_components/" + name + " 복사본. " + HOW + " --%>\n" + original);
    }
  }

  /**
   * 안내 상자는 _components/alert 하나로 그린다. 화면 · 스크립트가 class="alert …" 를 손으로 만들면 모양 · 아이콘 · role 이 갈라진다
   * (2026-12-12 사용자: 중복 UI 를 공통화). 공통 CSS 견본 화면(dev/)은 클래스를 그대로 보여 주는 곳이라 뺀다.
   */
  @Test
  void screensUseTheSharedAlert() throws IOException {
    var raw = Pattern.compile("class(Name)?\\s*=\\s*\"alert\\b");
    try (Stream<Path> files =
        Stream.concat(Files.walk(APP.resolve("jte")), Files.walk(APP.resolve("frontend/src")))) {
      var offenders =
          files
              .filter(path -> path.toString().matches(".*\\.(jte|ts)$"))
              .filter(path -> !path.endsWith("alert.jte"))
              .filter(path -> !path.startsWith(APP.resolve("jte/dev")))
              .filter(path -> !path.equals(APP.resolve("jte/dev.jte")))
              .filter(path -> {
                try {
                  return raw.matcher(read(path)).find();
                } catch (IOException e) {
                  throw new UncheckedIOException(e);
                }
              })
              .toList();
      assertThat(offenders).as("@template._components.alert 를 쓴다").isEmpty();
    }
  }

  private static void check(Path copy, String expected) throws IOException {
    if (SYNC) {
      Files.writeString(copy, expected, StandardCharsets.UTF_8);
      return;
    }
    assertThat(Files.exists(copy) ? read(copy) : null).as(copy.toString()).isEqualTo(expected);
  }

  private static String read(Path path) throws IOException {
    return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
  }
}
