package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** poe.ninja 무기 구성 라벨 → 무기 후보 제약. 못 알아보면 제약 없이 넘어가 실빌드와 다른 무기를 고른다. */
class PoeWeaponModeTest {

  @Test
  void everyLabelNinjaSendsMapsToAWeaponClass() {
    for (String mode : List.of("Two Handed Sword", "Two Handed Axe", "Two Handed Mace")) {
      assertThat(PoeOptimizeService.weaponModeClasses(mode))
          .containsExactlyInAnyOrder("Two Hand Sword", "Two Hand Axe", "Two Hand Mace");
    }
    assertThat(PoeOptimizeService.weaponModeClasses("Dual Claw")).containsExactly("Claw");
    assertThat(PoeOptimizeService.weaponModeClasses("Mace / Shield")).contains("Sceptre");
    assertThat(PoeOptimizeService.weaponModeClasses("Unarmed")).isEmpty();
  }
}
