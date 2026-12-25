package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

class PoeNamesTest {

  private static final List<String> NAMES = List.of("Oisín\'s Oath", "Phasing", "Phásing");

  @Test
  void 발음부호를_떼고_적은_이름도_찾는다() {
    assertThat(PoeNames.find(NAMES, Function.identity(), "oisin\'s oath"))
        .contains("Oisín\'s Oath");
  }

  @Test
  void 그대로_같은_이름이_먼저다() {
    assertThat(PoeNames.find(NAMES, Function.identity(), "Phásing")).contains("Phásing");
    assertThat(PoeNames.find(NAMES, Function.identity(), "Blind I")).isEmpty();
    assertThat(PoeNames.find(NAMES, Function.identity(), null)).isEmpty();
  }
}
