package net.luversof.web.dynamiccrud2.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 공통 화면 부품의 원본은 bluesky-web-ui(jte/_components · js/ui.js · js/reorder.js ·
 * jte/ui-messages*.properties)이고, 이 앱의 것은 복사본이다. 복사본이 원본과 다르면 실패한다. 원본을 고친 뒤 {@code mvn test
 * -Dtest=SharedUiCopyTest -Dui.sync=true} 로 복사본을 다시 만든다.
 */
class SharedUiCopyTest {

  private static final Path UI = Path.of("../bluesky-web-ui");
  private static final Path APP = Path.of("src/main");
  private static final boolean SYNC = Boolean.getBoolean("ui.sync");

  @Test
  void componentsAndScriptAreCopiesOfBlueskyWebUi() throws IOException {
    try (Stream<Path> files = Files.list(UI.resolve("jte/_components"))) {
      for (var original : files.toList()) {
        var name = original.getFileName().toString();
        check(
            APP.resolve("jte/_components").resolve(name),
            "<%-- bluesky-web-ui/jte/_components/"
                + name
                + " 복사본. "
                + HOW
                + " --%>\n"
                + read(original));
      }
    }
    for (var script : new String[] {"ui.js", "reorder.js"}) {
      check(
          APP.resolve("resources/static/js").resolve(script),
          "// bluesky-web-ui/js/"
              + script
              + " 복사본. "
              + HOW
              + "\n"
              + read(UI.resolve("js").resolve(script)));
    }
  }

  @Test
  void sharedTextsHaveTheSameValuesHere() throws IOException {
    for (var suffix : new String[] {"", "_en"}) {
      var shared = load(UI.resolve("jte/ui-messages" + suffix + ".properties"));
      var app = load(APP.resolve("resources/messages" + suffix + ".properties"));
      for (var key : shared.stringPropertyNames()) {
        assertThat(app.getProperty(key)).as(key + suffix).isEqualTo(shared.getProperty(key));
      }
    }
  }

  /**
   * 안내 상자는 _components/alert 하나로 그린다. 화면 · 스크립트가 class="alert …" 를 손으로 만들면 모양 · 아이콘 · role 이 갈라진다.
   */
  @Test
  void screensUseTheSharedAlert() throws IOException {
    var raw = Pattern.compile("class(Name)?\\s*=\\s*\"alert\\b");
    try (Stream<Path> files = Files.walk(APP)) {
      var offenders =
          files
              .filter(path -> path.toString().matches(".*\\.(jte|js)$"))
              .filter(path -> !path.startsWith(APP.resolve("jte/_components/alert.jte")))
              .filter(path -> !path.endsWith("ui.js"))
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

  private static final String HOW =
      "여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true";

  /**
   * 구역 카드는 _components/card 로 그린다. div · section 에 class="card" 를 손으로 달면 제목 줄 · 여백이
   * 갈라진다(2026-12-12). 폼 · 대화상자 · 접는 목록처럼 요소 자체가 카드인 곳(form · dialog · details)은 부품이 그 요소가 될 수 없어
   * .card 클래스를 그대로 쓴다.
   */
  @Test
  void screensUseTheSharedCard() throws IOException {
    var raw = Pattern.compile("<(div|section)\\b[^>]*\\sclass=\"(?:[^\"]*\\s)?card[\\s\"]");
    try (Stream<Path> files = Files.walk(APP)) {
      var offenders =
          files
              .filter(path -> path.toString().endsWith(".jte"))
              .filter(path -> !path.endsWith("card.jte"))
              .filter(path -> {
                try {
                  return raw.matcher(read(path)).find();
                } catch (IOException e) {
                  throw new UncheckedIOException(e);
                }
              })
              .toList();
      assertThat(offenders).as("@template._components.card 를 쓴다").isEmpty();
    }
  }

  /** 화면 제목(h1)은 _components/pageHeader 로 그린다(2026-12-12). 화면 낭독기에만 두는 제목(sr-only)은 뺀다. */
  @Test
  void screensUseTheSharedPageHeader() throws IOException {
    try (Stream<Path> files = Files.walk(APP)) {
      var offenders =
          files
              .filter(path -> path.toString().endsWith(".jte"))
              .filter(path -> !path.endsWith("pageHeader.jte"))
              .filter(path -> {
                try {
                  return read(path)
                      .lines()
                      .anyMatch(line -> line.contains("<h1") && !line.contains("sr-only"));
                } catch (IOException e) {
                  throw new UncheckedIOException(e);
                }
              })
              .toList();
      assertThat(offenders).as("@template._components.pageHeader 를 쓴다").isEmpty();
    }
  }

  /**
   * 공용 부품(themeToggle · allToggle · help)의 모양은 bluesky-web-ui/components/icon-help.css 한곳에
   * 둔다(2026-12-13). 앱 main.css 는 자리 맞춤만 덧붙이고 기본 규칙을 다시 쓰지 않는다.
   */
  @Test
  void sharedIconAndHelpStylesAreNotCopiedHere() throws IOException {
    var base = Pattern.compile("(?m)^\\s*\\.(icon-btn|help|help-btn|help-tip)\\s*[{,]");
    assertThat(base.matcher(read(Path.of("src/main/frontend/main.css"))).find())
        .as("공용 icon-help.css 를 쓴다")
        .isFalse();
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

  private static Properties load(Path path) throws IOException {
    var properties = new Properties();
    try (Reader reader = Files.newBufferedReader(path, StandardCharsets.ISO_8859_1)) {
      properties.load(reader);
    }
    return properties;
  }
}
