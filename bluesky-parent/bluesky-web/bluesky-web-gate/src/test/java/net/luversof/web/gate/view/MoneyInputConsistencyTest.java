package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** 금액 · 수량 칸은 공용 부품(_components/ui/moneyInput)만 쓴다 - 직접 쓴 칸은 쉼표가 찍히지 않는다. */
class MoneyInputConsistencyTest {

  private static final Path JTE = Path.of("src/main/jte");

  private static final Pattern INPUT = Pattern.compile("<input\\b(?:\\$\\{[^}]*}|[^>])*>");

  private static final Pattern NAME = Pattern.compile("\\sname=\"([^\"]*)");

  private static final Pattern NOT_TYPED =
      Pattern.compile("type=\"(?:hidden|radio|checkbox|date|month|search)\"");

  /** 금액 · 수량으로 보는 칸 이름. 비율(…Pct)은 뺀다. */
  private static final Pattern MONEY =
      Pattern.compile(
          "(?i)amount|price|spending|saving|goal|balance|income|principal|budget|initial|contribution|cash|quantity|^rate\\.");

  @Test
  void 가계부와_주식의_금액_칸은_공용_부품을_쓴다() throws IOException {
    List<String> raw = new ArrayList<>();
    int used = 0;
    for (String area : List.of("bookkeeping", "stock")) {
      try (Stream<Path> files = Files.walk(JTE.resolve(area))) {
        for (Path file : files.filter(f -> f.toString().endsWith(".jte")).toList()) {
          String source = Files.readString(file);
          used += source.split("_components\\.ui\\.moneyInput\\(", -1).length - 1;
          Matcher inputs = INPUT.matcher(source);
          while (inputs.find()) {
            String tag = inputs.group();
            Matcher name = NAME.matcher(tag);
            if (name.find()
                && !NOT_TYPED.matcher(tag).find()
                && !name.group(1).endsWith("Pct")
                && MONEY.matcher(name.group(1)).find()) {
              raw.add(JTE.relativize(file) + ": " + name.group(1));
            }
          }
        }
      }
    }
    assertThat(raw).as("moneyInput 으로 바꿀 칸").isEmpty();
    assertThat(used).as("moneyInput 을 쓰는 자리").isGreaterThanOrEqualTo(21);
  }
}
