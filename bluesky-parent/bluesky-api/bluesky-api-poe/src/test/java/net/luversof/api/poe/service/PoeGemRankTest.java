package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class PoeGemRankTest {

  @Test
  void 무기_한글_이름을_채우고_맨손과_모르는_베이스는_비워_둔다() {
    var ranking = List.of(rank("Thicket Bow"), rank(null), rank("Unknown Base"));

    var filled = PoeGemRank.withWeaponKo(ranking, w -> "Thicket Bow".equals(w) ? "덤불 활" : null);

    assertThat(filled).extracting(PoeGemRank::weaponKo).containsExactly("덤불 활", null, null);
    assertThat(filled)
        .extracting(PoeGemRank::weapon)
        .containsExactly("Thicket Bow", null, "Unknown Base");
  }

  private static PoeGemRank rank(String weapon) {
    return new PoeGemRank(
        "slug", "Gem", "젬", "green", List.of(), weapon, 1, 1, 1, null, "Second Slam", "2차 강타");
  }
}
