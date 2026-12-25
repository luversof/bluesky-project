package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class Poe2NinjaKeystoneTest {

  @Test
  void 지금_트리에_없는_핵심노드는_미리보기에서_뺀다() {
    var kept = new Poe2NinjaService.Count("Resonance", 40, "공명");
    var removed = new Poe2NinjaService.Count("Dance with Death", 60, null);

    assertThat(Poe2NinjaService.inCurrentTree(List.of(removed, kept))).containsExactly(kept);
    assertThat(Poe2NinjaService.inCurrentTree(null)).isNull();
  }
}
