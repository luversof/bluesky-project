package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class Poe2TreeLinkTest {

  @Test
  void 가는_길_노드는_뒤에_다른_칸이_있어도_할당_칸에_붙는다() {
    assertThat(
            Poe2BuildService.withPath(
                "/poe2/tree?skill=Spark#c=Monk&n=1,2&t=0_5&j=2:x", List.of("3", "4")))
        .isEqualTo("/poe2/tree?skill=Spark#c=Monk&n=1,2,3,4&t=0_5&j=2:x");
    assertThat(Poe2BuildService.withPath("/poe2/tree#c=Monk", List.of("3")))
        .isEqualTo("/poe2/tree#c=Monk&n=3");
  }

  @Test
  void 주_스킬은_주_묶음의_켜진_액티브_젬에서_고른다() {
    List<Poe2.BuildSkill> skills =
        List.of(
            new Poe2.BuildSkill(null, true, false, List.of(gem("Spark", false, true))),
            new Poe2.BuildSkill(
                null,
                true,
                true,
                List.of(
                    gem("Comet", false, false),
                    gem("Scattershot", true, true),
                    gem("Orb", false, true),
                    gem("Ice Nova", false, true))));
    assertThat(Poe2BuildService.mainSkill(skills, 2)).isEqualTo("Ice Nova");
    assertThat(Poe2BuildService.mainSkill(skills, 9)).isEqualTo("Ice Nova");
    assertThat(Poe2BuildService.mainSkill(List.of(), 1)).isNull();
  }

  private static Poe2.BuildGem gem(String name, boolean support, boolean enabled) {
    return new Poe2.BuildGem(name, null, null, 1, 0, support, enabled, null, null);
  }
}
