package net.luversof.web.gate.poe.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class EngineResultTest {

  /** API 응답 그대로 — 스탯 키는 소문자다. */
  private static long manaShort(String value) {
    return JsonMapper.builder()
        .build()
        .readValue(
            "{\"stats\":[{\"key\":\"mana\",\"value\":\"875\"},{\"key\":\"manaunreserved\",\"value\":\"%s\"}],\"durationMs\":1,\"mainSkillCostWarning\":true}"
                .formatted(value),
            EngineResult.class)
        .manaShort();
  }

  @Test
  void 최대_마나를_넘겨_점유한_만큼만_모자란_마나로_본다() {
    assertThat(manaShort("-39")).isEqualTo(39);
    assertThat(manaShort("120")).isZero();
    assertThat(manaShort("-1,170")).isEqualTo(1170);
  }
}
