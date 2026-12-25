package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class Poe2SimRankingWeaponTest {

  @Test
  void weaponMatchesTheRequirement() {
    assertThat(Poe2SimRankingService.weaponFor("One Hand Mace, Two Hand Mace"))
        .isEqualTo("Fortified Hammer");
    assertThat(Poe2SimRankingService.weaponFor("One Hand Sword, Two Hand Sword"))
        .isEqualTo("Imperial Sword");
    assertThat(Poe2SimRankingService.weaponFor("Dagger")).isEqualTo("Crescent Dagger");
    assertThat(Poe2SimRankingService.weaponFor("Buckler, Targe")).isEqualTo("Desert Buckler");
    assertThat(Poe2SimRankingService.weaponFor("Any Shield")).isEqualTo("Blacksteel Crest Shield");
    assertThat(Poe2SimRankingService.weaponFor("Any Martial Weapon")).isEqualTo("Fortified Hammer");
    assertThat(Poe2SimRankingService.weaponFor("Unarmed")).isNull();
    assertThat(Poe2SimRankingService.weaponFor(null)).isNull();
  }

  @Test
  void dualWieldOnlyWhenOneWeaponIsNotEnough() {
    assertThat(Poe2SimRankingService.dualWield("Dagger & Parrying Shield, Dual Daggers")).isTrue();
    assertThat(Poe2SimRankingService.weaponFor("Dagger & Parrying Shield, Dual Daggers"))
        .isEqualTo("Crescent Dagger");
    assertThat(Poe2SimRankingService.dualWield("Dual Swords")).isTrue();
    assertThat(Poe2SimRankingService.dualWield("Dual Swords, Two Hand Sword")).isFalse();
    assertThat(Poe2SimRankingService.dualWield("Dagger")).isFalse();
  }
}
