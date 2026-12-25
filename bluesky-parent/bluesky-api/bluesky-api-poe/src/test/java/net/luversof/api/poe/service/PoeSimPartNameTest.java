package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** 첫 부분이 피해를 안 줘 대신 잰 부분의 한국어 이름 — 딸린 스킬은 젬 데이터에서, 나머지는 정해 둔 이름에서. */
class PoeSimPartNameTest {

  @Test
  void partNameComesFromTheSecondaryEffectOrTheKnownNames() {
    PoeGem gem =
        JsonMapper.builder()
            .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build()
            .readValue(
                """
                {"name":"Pact","secondary":{"name":"Heaven's Scourge","nameKo":"하늘의 재앙"}}
                """,
                PoeGem.class);
    assertThat(PoeSimService.partKo(gem, "Heaven's Scourge")).isEqualTo("하늘의 재앙");
    assertThat(PoeSimService.partKo(gem, "Default Attack")).isEqualTo("기본 공격");
    assertThat(PoeSimService.partKo(gem, "Unknown")).isNull();
    assertThat(PoeSimService.partKo(gem, null)).isNull();
  }
}
