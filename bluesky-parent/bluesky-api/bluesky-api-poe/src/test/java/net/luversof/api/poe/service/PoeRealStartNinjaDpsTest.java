package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 실빌드 출발점에 poe.ninja 중앙값을 붙인다 — 엔진 값이 훨씬 낮은 빌드(오라 지원)를 화면이 알린다. */
class PoeRealStartNinjaDpsTest {

  @TempDir Path dir;

  @Test
  void ninjaMedianComesFromTheArchetypeOfTheSameKey() throws Exception {
    Path ninja = Files.createDirectories(dir.resolve("ninja"));
    Files.writeString(
        ninja.resolve("ninja-start-builds.json"),
        "{\"Champion|Smite\":{\"medianDps\":1700,\"code\":\"x\"},"
            + "\"Slayer|Cleave\":{\"medianDps\":5,\"code\":\"y\"}}");
    Files.writeString(
        ninja.resolve("ninja-archetypes.json"),
        "{\"archetypes\":[{\"ascendancy\":\"Champion\",\"mainSkill\":\"Smite\",\"medianDPS\":3200000}]}");
    PoeRealStartService service = new PoeRealStartService(dir.toString());

    assertThat(service.find("Champion", "Smite").ninjaDps()).isEqualTo(3_200_000d);
    assertThat(service.find("Slayer", "Cleave").ninjaDps()).isNull();
  }
}
