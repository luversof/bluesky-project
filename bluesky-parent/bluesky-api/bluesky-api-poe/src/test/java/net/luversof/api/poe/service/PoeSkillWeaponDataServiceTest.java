package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PoeSkillWeaponDataServiceTest {

  @TempDir Path dir;

  @Test
  void standardWeaponIsOneTheSkillCanUse() throws Exception {
    Files.writeString(
        dir.resolve("skill-weapons.json"),
        """
        {"weapons":{
          "Blade Flurry":["Claw","Dagger","One Handed Sword"],
          "Cleave":["One Handed Sword","Two Handed Axe"],
          "Ice Crash of Cadence":["None","Staff","Two Handed Axe","One Handed Mace"],
          "Explosive Concoction":["None"]},
         "requiresShield":[],"requiresDualWield":["Ice Crash of Cadence"]}
        """);
    var weapons = new PoeSkillWeaponDataService(dir.toString());
    List<String> attack = List.of("Attack");

    assertThat(weapons.standardWeapon("Blade Flurry", attack, "Two Hand Axe"))
        .isEqualTo("Imperial Claw");
    assertThat(weapons.standardWeapon("Cleave", attack, "Two Hand Axe")).isEqualTo("Vaal Axe");
    assertThat(weapons.standardWeapon("Cleave", attack, null)).isEqualTo("Vaal Axe");
    // 쌍수여야 하는 스킬에는 양손 무기를 주지 않는다
    assertThat(weapons.standardWeapon("Ice Crash of Cadence", attack, "Two Hand Axe"))
        .isEqualTo("Behemoth Mace");
    assertThat(weapons.standardWeapon("Explosive Concoction", attack, null)).isNull();
    assertThat(weapons.standardWeapon("Unlisted", attack, null)).isEqualTo("Vaal Axe");
    assertThat(weapons.standardWeapon("Fireball", List.of("Spell"), null)).isNull();
  }
}
