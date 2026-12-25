package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PoeFoulbornDataServiceTest {

  @TempDir Path dir;

  @Test
  void categoryCountsFollowTheQuery() throws Exception {
    Files.writeString(
        dir.resolve("foulborn-mods.json"),
        """
        {"patch":"1","byCategory":{"갑옷":2,"반지":1},"groups":[
          {"token":"Body1","categoryKo":"갑옷","uniqueName":"A","mods":[
            {"id":"a1","en":["life"],"ko":["생명력"]},{"id":"a2","en":["mana"],"ko":["마나"]}]},
          {"token":"Ring1","categoryKo":"반지","uniqueName":"B","mods":[
            {"id":"b1","en":["mana"],"ko":["마나"]}]}]}
        """);
    var service = new PoeFoulbornDataService(dir.toString());

    assertThat(service.byCategory("")).isEqualTo(Map.of("갑옷", 2, "반지", 1));
    assertThat(service.byCategory("생명력")).isEqualTo(Map.of("갑옷", 2, "반지", 0));
  }
}
