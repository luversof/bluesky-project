package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** poe.ninja 조회가 닫혀도 저장된 실빌드로 시뮬레이터가 돈다. */
class Poe2NinjaMemberCodeTest {

  @Test
  void 저장_코드가_있는_후보만_남기고_하나도_없으면_그대로_둔다() {
    List<String> pool = List.of("없음1", "있음1", "없음2", "있음2");

    assertThat(Poe2SimService.storedFirst(pool, b -> b.startsWith("있음")))
        .containsExactly("있음1", "있음2");
    assertThat(Poe2SimService.storedFirst(pool, b -> false)).isEqualTo(pool);
  }
}
