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

  /** 첫 부분이 피해를 안 주는 스킬은 대신 잰 부분의 이름을 함께 보인다 — 레벨 표 · 딸린 스킬 어느 쪽에 있어도 찾는다. */
  @Test
  void partNameIsFoundInTheGemData() {
    Poe2.Gem gem =
        tools.jackson.databind.json.JsonMapper.builder()
            .build()
            .readValue(
                """
                {"name":"Slam","levels":[{"level":20,
                  "statSets":[{"label":"Second Slam","labelKo":"2차 강타"}],
                  "grantedSkills":[null,{"statSets":[{"label":"Explosion","labelKo":"폭파"}]}]}],
                 "grantedSkills":[{"label":"Artillery","labelKo":"포대"}]}
                """,
                Poe2.Gem.class);
    assertThat(Poe2SimRankingService.partKo(gem, "Second Slam")).isEqualTo("2차 강타");
    assertThat(Poe2SimRankingService.partKo(gem, "Explosion")).isEqualTo("폭파");
    assertThat(Poe2SimRankingService.partKo(gem, "Artillery")).isEqualTo("포대");
    assertThat(Poe2SimRankingService.partKo(gem, "Unknown")).isNull();
    assertThat(Poe2SimRankingService.partKo(gem, null)).isNull();
    assertThat(Poe2SimRankingService.templateXml(gem, null, "0_4")).contains("bestPart=\"true\"");
  }
}
