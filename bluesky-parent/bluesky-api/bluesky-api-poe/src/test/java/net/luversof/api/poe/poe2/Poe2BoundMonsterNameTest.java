package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 묶은 야수 · 망령 스킬('Companion: 몬스터')의 한국어 이름 — 젬 이름 + 몬스터 이름. 몬스터 이름만으로는 찾지 않는다. */
class Poe2BoundMonsterNameTest {

  @TempDir Path dir;

  @Test
  void companionNameJoinsGemAndMonsterNames() throws Exception {
    Files.writeString(
        dir.resolve("gems.json"),
        "{\"patch\":\"\",\"gems\":[{\"slug\":\"companion\",\"name\":\"Companion\",\"nameKo\":\"반려수\"}]}");
    write("English", "Pack Werewolf");
    write("Korean", "무리 늑대인간");
    Poe2DataService data =
        new Poe2DataService(dir.toString(), new Poe2TradeStatDataService(dir.toString()));

    assertThat(data.nameKo("Companion: Pack Werewolf")).isEqualTo("반려수: 무리 늑대인간");
    assertThat(data.nameKo("Companion: Unknown Beast")).isNull();
    assertThat(data.nameKo("Pack Werewolf")).isNull();
  }

  private void write(String language, String name) throws Exception {
    Path tables = Files.createDirectories(dir.resolve("work/tables/" + language));
    Files.writeString(
        tables.resolve("MonsterVarieties.json"), "[{\"Id\":\"wolf\",\"Name\":\"" + name + "\"}]");
  }
}
