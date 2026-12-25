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
  void bigNumbersAndChangesAreShortened() {
    assertThat(PoeText.shortNumber(3_053_299.5)).isEqualTo("3.05M");
    assertThat(PoeText.shortNumber(84_995)).isEqualTo("85.0k");
    assertThat(PoeText.roughNumber(84_995)).isEqualTo("85k");
    assertThat(PoeText.roughNumber(7_324L)).isEqualTo("7,324");
    assertThat(PoeText.shortNumber(null)).isEqualTo("-");
    assertThat(PoeText.pctChange(100d, 106.6)).isEqualTo("+6.6%");
    assertThat(PoeText.pctChange(100d, 100.01)).isEqualTo("0.0%");
    assertThat(PoeText.pctChange(0d, 5d)).isEqualTo("-");
  }

  @Test
  void zeroIsHiddenOnlyWhereItMeansNothing() {
    assertThat(PoeText.isEmptyStat("missingfireresist", "0")).isTrue();
    assertThat(PoeText.isEmptyStat("totaldps", "0")).isTrue();
    assertThat(PoeText.isEmptyStat("fireresist", "0")).isFalse();
    assertThat(PoeText.isEmptyStat("fireresistovercap", "37")).isFalse();
    assertThat(PoeText.isEmptyStat("critmultiplier", "x3.7")).isFalse();
  }

  @Test
  void savedValueShowsOnlyWhenItDiffers() {
    assertThat(PoeText.savedIfDifferent("life", "4,000", "4,010")).isNull();
    assertThat(PoeText.savedIfDifferent("life", "4,000", "5,000")).isEqualTo("4,000");
    assertThat(PoeText.savedIfDifferent("fireresist", "75%", "60")).isEqualTo("75%");
    assertThat(PoeText.savedIfDifferent("fireresist", "75%", "75.4")).isNull();
    assertThat(PoeText.savedIfDifferent("speed", null, "2.7")).isNull();
  }

  @Test
  void textValuesKeepWhatTheApiFormatted() {
    assertThat(PoeText.stat("chaosresist", "-25")).isEqualTo("-25%");
    assertThat(PoeText.stat("chaosresist", "75%")).isEqualTo("75%");
    assertThat(PoeText.stat("effectivemovementspeedmod", "1.5")).isEqualTo("+50%");
    assertThat(PoeText.stat("critmultiplier", "x3.7")).isEqualTo("x3.7");
    assertThat(PoeText.stat("speed", "2.7")).isEqualTo("2.7");
  }

  @Test
  void 변화의_글자색은_보이는_값과_맞는다() {
    assertThat(PoeText.changeTone(100d, 107d)).isEqualTo("text-success");
    assertThat(PoeText.changeTone(100d, 98d)).isEqualTo("text-error");
    assertThat(PoeText.changeTone(100d, 100.01)).isEqualTo("text-base-content/60"); // "0.0%"
    assertThat(PoeText.changeTone(0d, 5d)).isEqualTo("text-base-content/60"); // "-"
  }
}
