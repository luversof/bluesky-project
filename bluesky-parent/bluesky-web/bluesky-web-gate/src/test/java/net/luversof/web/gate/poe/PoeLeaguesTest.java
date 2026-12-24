package net.luversof.web.gate.poe;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PoeLeaguesTest {

  @Test
  void 확인된_리그만_한국어로_옮기고_나머지는_영어_그대로() {
    assertThat(PoeLeagues.korean("Heist")).isEqualTo("강탈");
    assertThat(PoeLeagues.korean("Heist, Warbands")).isEqualTo("강탈, Warbands");
    assertThat(PoeLeagues.korean(null)).isNull();
  }
}
