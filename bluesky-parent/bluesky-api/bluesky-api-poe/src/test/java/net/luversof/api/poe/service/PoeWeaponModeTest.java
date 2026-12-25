package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** poe.ninja 무기 구성 라벨 → 무기 후보 제약. 못 알아보면 제약 없이 넘어가 실빌드와 다른 무기를 고른다. */
class PoeWeaponModeTest {

  @Test
  void everyLabelNinjaSendsMapsToAWeaponClass() {
    assertThat(PoeOptimizeService.weaponModeClasses("Two Handed Sword"))
        .containsExactly("Two Hand Sword");
    assertThat(PoeOptimizeService.weaponModeClasses("Two Handed Axe"))
        .containsExactly("Two Hand Axe");
    assertThat(PoeOptimizeService.weaponModeClasses("Two Handed Mace"))
        .containsExactly("Two Hand Mace");
    assertThat(PoeOptimizeService.weaponModeClasses("Dual Claw")).containsExactly("Claw");
    assertThat(PoeOptimizeService.weaponModeClasses("Mace / Shield")).contains("Sceptre");
    assertThat(PoeOptimizeService.weaponModeClasses("Unarmed")).isEmpty();
  }
}
