package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 패치로 이름만 바뀐 베이스는 옛 이름으로도 찾는다 — 옛 빌드 코드의 투구가 영어로 남지 않게. */
class Poe2RenamedBaseTest {

  @TempDir Path dir;

  @Test
  void oldBaseNameFindsTheRenamedBase() throws Exception {
    Files.writeString(
        dir.resolve("base-items.json"),
        "{\"patch\":\"\",\"classes\":[],\"items\":[{\"name\":\"Plumed Cap\",\"nameKo\":\"깃털 모자\"}],"
            + "\"renamed\":{\"Armoured Cap\":\"Plumed Cap\",\"Lost Cap\":\"Gone Cap\"}}");
    Poe2DataService data =
        new Poe2DataService(dir.toString(), new Poe2TradeStatDataService(dir.toString()));

    assertThat(data.baseByName("Armoured Cap"))
        .hasValueSatisfying(b -> assertThat(b.nameKo()).isEqualTo("깃털 모자"));
    assertThat(data.baseByName("Lost Cap")).isEmpty();
    assertThat(data.baseByName("Unknown")).isEmpty();
  }
}
