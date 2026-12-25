package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PobMemoryTest {

  @Test
  void 예산은_상한에서_JVM_몫을_뺀_값이다() {
    // 6GB 파드 · 힙 1.5GB — 예전엔 32 코어라고 28개를 띄워 앱째 죽었다
    int budget = PobMemory.budgetMb(6144, 1536L * 1024 * 1024);
    assertThat(budget).isEqualTo(4096);
    assertThat(new PobMemory(budget).fits(PobMemory.CALC_MB)).isEqualTo(10);
    // 아무리 작아도 워커 하나는 돈다
    assertThat(PobMemory.budgetMb(1024, 1024L * 1024 * 1024)).isEqualTo(PobMemory.WORKER_MB);
  }

  @Test
  void 모자라면_쉬는_워커를_내려_자리를_만든다() throws Exception {
    PobMemory memory = new PobMemory(1200);
    assertThat(memory.acquire(1000, 0)).isTrue();
    assertThat(memory.acquire(400, 0)).isFalse();
    boolean[] idle = {true};
    memory.onShortage(() -> {
      if (idle[0]) {
        idle[0] = false;
        memory.release(1000);
      }
    });
    assertThat(memory.acquire(400, 0)).isTrue();
    assertThat(idle[0]).isFalse();
  }

  @Test
  void 예산보다_큰_요청은_예산만큼만_빌린다() throws Exception {
    PobMemory memory = new PobMemory(500);
    assertThat(memory.acquire(900, 0)).isTrue();
    assertThat(memory.acquire(100, 0)).isFalse();
    memory.release(900);
    assertThat(memory.acquire(500, 0)).isTrue();
  }
}
