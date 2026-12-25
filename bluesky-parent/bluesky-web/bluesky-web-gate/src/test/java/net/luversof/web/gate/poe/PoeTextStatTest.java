package net.luversof.web.gate.poe;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 능력치 값의 단위 — 저항 76 · 이동 속도 1.5 처럼 단위 없이 보이면 무엇인지 알 수 없다. */
class PoeTextStatTest {

  @Test
  void percentStatsGetAUnitAndMovementBecomesAnIncrease() {
    assertThat(PoeText.stat("FireResist", 75.4)).isEqualTo("75%");
    assertThat(PoeText.stat("critchance", 45.7)).isEqualTo("45.7%");
    assertThat(PoeText.stat("EffectiveMovementSpeedMod", 1.25)).isEqualTo("+25%");
    assertThat(PoeText.stat("EffectiveMovementSpeedMod", 0.875)).isEqualTo("-12.5%");
    assertThat(PoeText.stat("Life", 3903)).isEqualTo("3,903");
    assertThat(PoeText.stat("Speed", 2.7)).isEqualTo("2.70");
  }

  @Test
  void textValuesKeepWhatTheApiFormatted() {
    assertThat(PoeText.stat("chaosresist", "-25")).isEqualTo("-25%");
    assertThat(PoeText.stat("chaosresist", "75%")).isEqualTo("75%");
    assertThat(PoeText.stat("effectivemovementspeedmod", "1.5")).isEqualTo("+50%");
    assertThat(PoeText.stat("critmultiplier", "x3.7")).isEqualTo("x3.7");
    assertThat(PoeText.stat("speed", "2.7")).isEqualTo("2.7");
  }
}
