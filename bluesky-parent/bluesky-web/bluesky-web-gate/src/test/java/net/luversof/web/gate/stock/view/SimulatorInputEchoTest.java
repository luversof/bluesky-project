package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** 범위를 벗어난 값을 넣고 칸을 벗어나면 계산에 쓴 값이 칸에 보인다(칸 999 · 결과 100년으로 갈라졌다). */
class SimulatorInputEchoTest {

  private static String read(String name) throws Exception {
    return Files.readString(Path.of("src/main/frontend/src/stock/" + name)).replaceAll("\\s+", " ");
  }

  @Test
  void 지속가능성_시뮬레이터는_입력을_마치면_칸을_다시_채운다() throws Exception {
    assertThat(read("stockSimulator.ts"))
        .contains("render({ skipForm: event.type !== \"change\" })");
  }

  @Test
  void 적립식_복리는_수익률과_기간을_자른_값으로_다시_적는다() throws Exception {
    String change = read("compoundSimulator.ts").split("form.addEventListener\\(\"change\"", 2)[1];
    String handler = change.substring(0, change.indexOf("update();"));
    assertThat(handler)
        .contains("rateInput.value = String(", "yearsInput.value = String(", "COMPOUND_MAX_YEARS");
  }
}
