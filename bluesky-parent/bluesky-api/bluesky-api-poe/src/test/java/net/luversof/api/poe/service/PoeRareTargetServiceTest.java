package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PoeRareTargetServiceTest {

  @Test
  void 이미_범위인_문장은_괄호로_묶는다() {
    assertThat(PoeRareTargetService.mergeRange("생명력 +100", "생명력 +114", "", "~", ""))
        .isEqualTo("생명력 +100~114");
    assertThat(PoeRareTargetService.mergeRange("물리 피해 3~6 추가", "물리 피해 4~7 추가", "", "~", ""))
        .isEqualTo("물리 피해 (3~4)~(6~7) 추가");
  }
}
