package net.luversof.web.dynamiccrud2.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 공통 화면 부품의 원본은 bluesky-web-ui(jte/_components · js/ui.js · jte/ui-messages*.properties)이고, 이 앱의 것은
 * 복사본이다. 복사본이 원본과 다르면 실패한다. 원본을 고친 뒤 {@code mvn test -Dtest=SharedUiCopyTest -Dui.sync=true} 로 복사본을
 * 다시 만든다.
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
    check(
        APP.resolve("resources/static/js/ui.js"),
        "// bluesky-web-ui/js/ui.js 복사본. " + HOW + "\n" + read(UI.resolve("js/ui.js")));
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

  private static final String HOW =
      "여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true";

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
