package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 목록은 함께 보지만 고치고 지우는 것은 만든 사람만 한다. */
class PoeRegexPresetServiceTest {

  @TempDir Path dir;

  @Test
  void onlyOwnerOverwritesAndDeletes() {
    var service = new PoeRegexPresetService(dir.toString());
    var owner = UUID.randomUUID();
    var other = UUID.randomUUID();
    var mine = service.save(owner, null, "mine", "a", Map.of());

    var copy = service.save(other, mine.id(), "copy", "b", Map.of());
    assertThat(copy.id()).as("남의 것을 고치면 자기 것으로 따로 남는다").isNotEqualTo(mine.id());
    assertThat(service.get(mine.id()).regex()).isEqualTo("a");
    assertThat(service.delete(other, mine.id())).isFalse();
    assertThat(service.list()).hasSize(2);

    assertThat(service.save(owner, mine.id(), "mine", "c", Map.of()).id()).isEqualTo(mine.id());
    assertThat(service.get(mine.id()).regex()).isEqualTo("c");
    assertThat(service.delete(owner, mine.id())).isTrue();
    assertThat(service.list()).hasSize(1);
  }
}
