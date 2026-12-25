package net.luversof.web.gate.poe;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.poe.dto.PoeBaseItem;
import net.luversof.web.gate.poe.dto.PoeModItemClass;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

class PoeCraftTargetTest {

  private static final JsonMapper JSON =
      JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();

  private static PoeBaseItem base(String itemClass, String name, int dex) {
    return JSON.readValue(
        "{\"itemClass\":\"%s\",\"name\":\"%s\",\"reqStr\":0,\"reqDex\":%d,\"reqInt\":0}"
            .formatted(itemClass, name, dex),
        PoeBaseItem.class);
  }

  private static final List<PoeModItemClass> CLASSES =
      List.of(
          JSON.readValue(
              "{\"itemClass\":\"Boots\",\"variants\":[{\"key\":\"dex_armour\"},{\"key\":\"two\",\"bases\":[\"Two-Toned Boots\"]}]}",
              PoeModItemClass.class),
          JSON.readValue("{\"itemClass\":\"Ring\"}", PoeModItemClass.class));

  @Test
  void 베이스_목록이_먼저고_없으면_요구_능력치로_변형을_고른다() {
    assertThat(PoeCraftTarget.of(base("Boots", "Two-Toned Boots", 10), CLASSES).url())
        .isEqualTo("/poe/craft?itemClass=Boots&variant=two&base=Two-Toned+Boots");
    assertThat(PoeCraftTarget.of(base("Boots", "Rawhide Boots", 10), CLASSES).variantKey())
        .isEqualTo("dex_armour");
    assertThat(PoeCraftTarget.of(base("Ring", "Iron Ring", 0), CLASSES).url())
        .isEqualTo("/poe/craft?itemClass=Ring&base=Iron+Ring");
  }

  @Test
  void 제작_대상이_아니면_null() {
    assertThat(PoeCraftTarget.of(base("Boots", "맨발", 0), CLASSES)).isNull();
    assertThat(PoeCraftTarget.of(base("Map", "지도", 0), CLASSES)).isNull();
  }
}
