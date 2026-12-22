package net.luversof.web.gate;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** htmx 는 칸 값이 틀리면 요청을 조용히 막는다 - 까닭(브라우저 안내)을 보여 주게 켜 둔다. */
class HtmxConfigTest {

  @Test
  void 틀린_칸을_알려_준다() throws Exception {
    assertThat(Files.readString(Path.of("src/main/jte/_layout/defaultLayout.jte")))
        .contains("\"reportValidityOfForms\":true");
  }
}
