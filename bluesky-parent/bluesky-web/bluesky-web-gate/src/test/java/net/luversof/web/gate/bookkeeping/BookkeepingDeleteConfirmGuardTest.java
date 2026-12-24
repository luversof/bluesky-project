package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** 지우기 폼은 확인을 받는다: data-confirm(common.ts), 또는 두 단계(펼치기 · 확인 칸). */
class BookkeepingDeleteConfirmGuardTest {

  private static final Pattern FORM =
      Pattern.compile("<form [^\n]*action=\"[^\"]*/(delete|remove)\"[^\n]*");

  @Test
  void deleteFormsAskFirst() throws IOException {
    var asked = 0;
    var missing = new ArrayList<String>();
    try (var files = Files.walk(Path.of("src/main/jte/bookkeeping"))) {
      for (var file : files.filter(f -> f.toString().endsWith(".jte")).toList()) {
        var name = file.getFileName().toString();
        if (name.equals("entryModal.jte") || name.equals("settingsBook.jte")) {
          continue; // 두 단계로 지운다
        }
        var forms = FORM.matcher(Files.readString(file));
        while (forms.find()) {
          if (forms.group().contains("data-confirm=")) {
            asked++;
          } else {
            missing.add(name + ": " + forms.group());
          }
        }
      }
    }
    assertThat(missing).isEmpty();
    assertThat(asked).as("검사가 폼을 실제로 찾는다").isGreaterThanOrEqualTo(5);
  }
}
