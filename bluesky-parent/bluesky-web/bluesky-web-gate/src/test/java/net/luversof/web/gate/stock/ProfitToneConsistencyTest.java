package net.luversof.web.gate.stock;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 0 에는 방향이 없다 - 손익 색은 StockFormatUtil.amountTone · rateTone 이 정한다. "0 이상이면 이익색" 을 화면마다 다시 짜면 0.00%
 * 가 빨강이 된다.
 */
class ProfitToneConsistencyTest {

  /** 0 을 따로 가르지 않는 두 갈래 색({@code ${x ? "text-profit" : "text-loss"}}). */
  private static final Pattern TWO_WAY =
      Pattern.compile("(?:\\$\\{|= )[^?{}();]{1,60}\\? \"text-profit\" : \"text-loss\"");

  @Test
  void 손익_색을_두_갈래로_직접_정하지_않는다() throws IOException {
    try (Stream<Path> files = Files.walk(Path.of("src/main/jte/stock"))) {
      List<String> raw =
          files
              .filter(path -> path.toString().endsWith(".jte"))
              .filter(path -> TWO_WAY.matcher(read(path)).find())
              .map(Path::toString)
              .toList();
      assertThat(raw).isEmpty();
    }
  }

  @Test
  void 두_갈래_색을_알아본다() {
    assertThat(TWO_WAY.matcher("<b class=\"a ${up ? \"text-profit\" : \"text-loss\"}\">").find())
        .isTrue();
  }

  private static String read(Path path) {
    try {
      return Files.readString(path);
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
