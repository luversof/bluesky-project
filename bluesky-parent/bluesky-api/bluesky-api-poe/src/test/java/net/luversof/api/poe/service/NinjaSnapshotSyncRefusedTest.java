package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class NinjaSnapshotSyncRefusedTest {

  @Test
  void 거절_응답만_하루_쉬게_한다() {
    assertThat(NinjaSnapshotSync.refused("Error: HTTP 403 for https://poe.ninja/")).isTrue();
    assertThat(NinjaSnapshotSync.refused("Error: HTTP 429 for x")).isTrue();
    assertThat(NinjaSnapshotSync.refused("Error: poe.ninja 가 빌드 검색을 자동 요청에 닫았다")).isTrue();
    assertThat(NinjaSnapshotSync.refused("Error: HTTP 500 for x")).isFalse();
    assertThat(NinjaSnapshotSync.refused(null)).isFalse();
  }

  @Test
  void 실패_까닭은_스택이_길어도_오류_줄부터_남긴다() {
    List<String> out =
        List.of("시작", "Error: HTTP 403 for x", "at a", "at b", "at c", "at d", "at e", "at f");
    assertThat(NinjaSnapshotSync.failureLines(out)).first().isEqualTo("Error: HTTP 403 for x");
    assertThat(NinjaSnapshotSync.failureLines(List.of("가", "나"))).containsExactly("가", "나");
  }
}
