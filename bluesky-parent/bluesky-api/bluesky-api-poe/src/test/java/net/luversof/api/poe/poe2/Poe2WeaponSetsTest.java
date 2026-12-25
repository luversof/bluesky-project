package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 켜진 무기 세트 바꾸기 — PoB 0.25 가 저장 형식을 바꿔 새 형식에선 세트가 안 바뀌고 같은 값이 두 번 나온 적이 있다. */
class Poe2WeaponSetsTest {

  private static final String OLD =
      "<Items activeItemSet=\"1\" useSecondWeaponSet=\"true\"><ItemSet useSecondWeaponSet=\"true\""
          + " id=\"1\"><Slot name=\"Weapon 1 Swap\" itemId=\"3\"/></ItemSet></Items>";
  private static final String NEW =
      "<Items activeItemSet=\"1\" weaponSet=\"2\"><ItemSet id=\"1\" title=\"Default\""
          + " weaponSet=\"2\"/></Items>";

  @Test
  void bothSaveFormatsSwitch() {
    for (String xml : new String[] {OLD, NEW}) {
      assertThat(Poe2WeaponSets.saved(xml)).isEqualTo(2);
      String first = Poe2WeaponSets.withSet(xml, 1);
      assertThat(Poe2WeaponSets.saved(first)).isEqualTo(1);
      assertThat(first).contains("weaponSet=\"1\"").doesNotContain("\"2\"").doesNotContain("true");
      assertThat(Poe2WeaponSets.saved(Poe2WeaponSets.withSet(first, 2))).isEqualTo(2);
    }
    assertThat(Poe2WeaponSets.withSet(NEW, 1)).contains("title=\"Default\"").contains("/></Items>");
    assertThat(Poe2WeaponSets.withSet(OLD, 1)).contains("<Slot name=\"Weapon 1 Swap\"");
  }

  /** 활성 세트 속성이 아예 없는 빌드도 바뀐다(예전엔 조용히 그대로였다). */
  @Test
  void missingAttributeIsAdded() {
    assertThat(
            Poe2WeaponSets.saved(
                Poe2WeaponSets.withSet("<Items><ItemSet id=\"1\"></ItemSet></Items>", 2)))
        .isEqualTo(2);
  }
}
