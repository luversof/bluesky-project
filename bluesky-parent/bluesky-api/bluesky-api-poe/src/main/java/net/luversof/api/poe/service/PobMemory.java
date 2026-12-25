package net.luversof.api.poe.service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * PoB 엔진 프로세스가 나눠 쓰는 메모리 예산(MB) — PoE1 · PoE2 의 일회용 실행과 상주 워커가 함께 쓴다.
 *
 * <p>프로세스 수를 코어 수로만 정하면 컨테이너 메모리 상한을 넘는다: 32 코어 · 6GB 파드에서 PoE1 가이드가 28개를 띄워 앱째 OOMKilled 됐다(12-25
 * 실측). 띄우기 전에 그 프로세스가 쓸 만큼 빌리고, 끝나면 돌려준다.
 */
public final class PobMemory {

  /** calc.lua 1회(실빌드 최대 361 · 394MB). */
  public static final int CALC_MB = 400;

  /** PoE2 가이드 한 조각(692 ~ 919MB). */
  public static final int GUIDE2_MB = 850;

  /** 상주 워커(빌드 20여 개 뒤 1,167MB 에서 멈춘다). */
  static final int WORKER_MB = 1150;

  /** 힙 밖에서 JVM 이 쓰는 몫(메타스페이스 · 스레드 등). */
  private static final int JVM_EXTRA_MB = 512;

  /** 메모리 상한은 프로세스 하나에 하나뿐이라 두 게임이 같은 예산을 쓴다. */
  public static final PobMemory SHARED =
      new PobMemory(
          budgetMb(PoePobEngineService.totalPhysicalMemoryMb(), Runtime.getRuntime().maxMemory()));

  private final int budget;
  private final Semaphore free;
  private final List<Runnable> evictors = new CopyOnWriteArrayList<>();

  PobMemory(int budgetMb) {
    this.budget = budgetMb;
    this.free = new Semaphore(budgetMb, true);
  }

  /** 총 메모리(컨테이너면 그 상한)에서 JVM 몫을 뺀 값. 작은 기계에서도 하나는 돈다. */
  static int budgetMb(long totalMb, long maxHeapBytes) {
    long left = totalMb - maxHeapBytes / (1024 * 1024) - JVM_EXTRA_MB;
    return (int) Math.clamp(left, WORKER_MB, 1_000_000);
  }

  /** 이 크기의 프로세스를 동시에 몇 개까지 띄울 수 있나. */
  public int fits(int mb) {
    return Math.max(1, budget / mb);
  }

  /** 모자랄 때 부른다 — 쉬는 워커를 내려 자리를 돌려주는 일. */
  void onShortage(Runnable evictIdle) {
    evictors.add(evictIdle);
  }

  /** mb 만큼 빌린다. 모자라면 쉬는 워커를 내리고 timeoutMs 까지 기다린다. */
  public boolean acquire(int mb, long timeoutMs) throws InterruptedException {
    int need = Math.min(mb, budget);
    long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
    if (free.tryAcquire(need, 0, TimeUnit.MILLISECONDS)) {
      return true;
    }
    while (true) {
      // 기다리는 동안 배치가 끝나 워커가 쉬게 될 수 있어 되풀이해 내린다
      evictors.forEach(Runnable::run);
      long leftMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
      if (free.tryAcquire(need, Math.clamp(leftMs, 0, 2000), TimeUnit.MILLISECONDS)) {
        return true;
      }
      if (leftMs <= 0) {
        return false;
      }
    }
  }

  public void release(int mb) {
    free.release(Math.min(mb, budget));
  }
}
