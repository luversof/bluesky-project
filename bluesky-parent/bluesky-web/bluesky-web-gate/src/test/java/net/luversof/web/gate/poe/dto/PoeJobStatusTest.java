package net.luversof.web.gate.poe.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PoeJobStatusTest {

  @Test
  void 도는_것을_본_화면은_배포로_pod_가_바뀌어도_결과가_나올_때까지_묻는다() {
    assertThat(PoeJobStatus.keepWatching(true, false, "RUNNING")).isTrue();
    assertThat(PoeJobStatus.keepWatching(false, true, "IDLE"))
        .as("새 pod 는 이어서 돌기 전까지 IDLE")
        .isTrue();
    assertThat(PoeJobStatus.keepWatching(false, true, "SUCCESS")).isFalse();
    assertThat(PoeJobStatus.keepWatching(false, true, "FAILED")).isFalse();
    assertThat(PoeJobStatus.keepWatching(false, false, "IDLE")).as("그냥 연 화면").isFalse();
  }
}
