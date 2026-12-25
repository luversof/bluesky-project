package net.luversof.api.poe.service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * PoB 상주 워커(tools/poe-pob/worker.lua) 풀 — PoE1 · PoE2 엔진 서비스가 하나씩 가진다. HeadlessWrapper 를 한 번만 로드해
 * 두고 재사용해 평가마다 드는 프로세스 기동 · 데이터 로드(2~3초)를 없앤다.
 *
 * <p>⚠ 우리가 만든 기준 캐릭터만 싣는다. 장비 · 주얼이 다 찬 남의 빌드는 앞 빌드가 뒤 빌드 값에 번져 일회용(calc.lua) 으로 재야 한다(worker.lua
 * 머리말).
 */
public final class PobWorkerPool {

  private static final Logger logger = LoggerFactory.getLogger(PobWorkerPool.class);

  private static final String RESULT_MARKER = "@@POB_RESULT@@";
  private static final String ERROR_MARKER = "@@POB_ERROR@@";

  /**
   * 워커가 자신의 Lua 상태를 더 믿을 수 없다고 판단해 스스로 종료할 때 보내는 표식. 빌드 문제가 아니므로 새 워커로 재시도한다(실측: 같은 XML 이 새 워커에선
   * 성공, 여러 빌드를 실은 워커에선 스펙 임포트가 조용히 실패해 클래스가 사이온으로 떨어졌다).
   */
  private static final String FATAL_MARKER = "@@POB_FATAL@@";

  private static final String READY_MARKER = "@@POB_READY@@";
  private static final String REQUEST_END = "@@END@@";

  /** 빌드 자체가 잘못됨(워커는 정상) — 최적화기는 이걸 -1 로 처리해 자연 탈락 */
  public static final class BuildError extends Exception {
    BuildError(String message) {
      super(message);
    }
  }

  /** 워커 프로세스가 죽음/멈춤(재시도 대상) */
  private static final class WorkerFailure extends Exception {
    WorkerFailure(String message) {
      super(message);
    }

    WorkerFailure(String message, Throwable cause) {
      super(message, cause);
    }
  }

  private final String name;
  private final String luajit;
  private final Path script;
  private final Path workDir;
  private final int size;
  private final long evalTimeoutMs;
  private final int recycleAfter;

  private final BlockingQueue<Worker> idle = new LinkedBlockingQueue<>();
  private final AtomicInteger count = new AtomicInteger();

  /** 풀 세대 — {@link #reset()} 로 증가. 이전 세대 워커는 반납 시 폐기된다. */
  private final AtomicInteger generation = new AtomicInteger();

  private final ScheduledExecutorService watchdog;
  private volatile boolean closed;

  /**
   * @param workDir PoB 소스의 src 폴더(워커의 작업 폴더)
   * @param recycleAfter 이만큼 평가한 워커는 버리고 새로 띄운다(Lua 메모리 증가 방지)
   */
  public PobWorkerPool(
      String name,
      String luajit,
      Path script,
      Path workDir,
      int size,
      long evalTimeoutMs,
      int recycleAfter) {
    this.name = name;
    this.luajit = luajit;
    this.script = script;
    this.workDir = workDir;
    this.size = size;
    this.evalTimeoutMs = evalTimeoutMs;
    this.recycleAfter = recycleAfter;
    this.watchdog =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, name + "-pob-worker-watchdog");
          t.setDaemon(true);
          return t;
        });
    PobMemory.SHARED.onShortage(this::evictIdle);
  }

  /**
   * 빌드 XML → 결과 JSON.
   *
   * @return 워커를 띄울 수 없으면 null(부르는 쪽이 일회용 실행으로 폴백)
   * @throws BuildError 빌드 자체의 오류
   * @throws IllegalStateException 새 워커로 다시 해도 실패
   */
  public String eval(String buildXml) throws BuildError {
    if (!Files.exists(script)) {
      return null;
    }
    WorkerFailure last = null;
    // 3회 — 오염된 워커를 버리고 새 워커로 다시 붙는 경로라, 2회면 재시도가 또 다른 오염 워커를 잡아 실패한다(실측 4건).
    for (int attempt = 0; attempt < 3; attempt++) {
      Worker worker = acquire();
      if (worker == null) {
        return null;
      }
      try {
        String json = worker.eval(buildXml);
        if (worker.uses.incrementAndGet() >= recycleAfter) {
          worker.kill();
        } else {
          release(worker);
        }
        return json;
      } catch (BuildError e) {
        // 빌드만 잘못됨 — 워커는 정상이라 반납
        release(worker);
        throw e;
      } catch (WorkerFailure e) {
        worker.kill(); // 죽은 워커는 버리고 재시도
        last = e;
      }
    }
    throw new IllegalStateException("PoB 워커 실패: " + last.getMessage(), last);
  }

  /**
   * 유휴 워커를 모두 내린다 — 데이터 갱신 뒤(워커는 기동 때 PoB 소스/트리 데이터를 메모리에 올려 두므로 파일이 바뀌면 낡은 상태로 계산해 <b>예외 없이 빈
   * 결과</b>를 준다) 또는 큰 배치 뒤 메모리를 돌려줄 때. 평가 중인 워커는 반납할 때 폐기된다.
   */
  public int reset() {
    generation.incrementAndGet();
    return evictIdle();
  }

  /** 쉬는 워커만 내린다 — 평가 중인 워커는 그대로 쓴다. */
  private int evictIdle() {
    int killed = 0;
    Worker worker;
    while ((worker = idle.poll()) != null) {
      worker.kill();
      killed++;
    }
    return killed;
  }

  public void close() {
    closed = true;
    watchdog.shutdownNow();
    reset();
  }

  /** 유휴 워커를 얻거나, 풀 미달이면 새로 만든다. 풀이 꽉 차면 반납될 때까지 대기. 실패하면 null. */
  private Worker acquire() {
    Worker worker = idle.poll();
    if (worker != null) {
      return worker;
    }
    if (!closed && count.get() < size) {
      synchronized (this) {
        if (!closed && count.get() < size) {
          Worker created = startWithinMemory();
          if (created != null) {
            count.incrementAndGet();
            return created;
          }
        }
      }
    }
    try {
      return idle.poll(evalTimeoutMs, TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return null;
    }
  }

  /** 워커 반납 — 데이터 갱신으로 세대가 바뀐 워커는 낡은 게임 데이터를 물고 있으므로 폐기한다. */
  private void release(Worker worker) {
    if (worker.gen != generation.get()) {
      worker.kill();
      return;
    }
    idle.offer(worker);
  }

  /** 메모리 자리를 빌려 띄운다. 이미 도는 워커가 있으면 기다리지 않는다(그 워커가 반납되는 쪽이 빠르다). */
  private Worker startWithinMemory() {
    try {
      if (!PobMemory.SHARED.acquire(PobMemory.WORKER_MB, count.get() > 0 ? 0 : evalTimeoutMs)) {
        return null;
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return null;
    }
    Worker created = start();
    if (created == null) {
      PobMemory.SHARED.release(PobMemory.WORKER_MB);
    }
    return created;
  }

  private Worker start() {
    Process process = null;
    try {
      ProcessBuilder pb = new ProcessBuilder(luajit, script.toString());
      pb.directory(workDir.toFile());
      pb.redirectErrorStream(true);
      process = pb.start();
      Process handle = process;
      BufferedWriter in =
          new BufferedWriter(
              new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
      BufferedReader out =
          new BufferedReader(
              new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
      // HeadlessWrapper 로드 대기 (READY 마커) — 최대 60초, 그 뒤 강제 종료
      ScheduledFuture<?> killTask =
          watchdog.schedule(handle::destroyForcibly, 60, TimeUnit.SECONDS);
      try {
        String line;
        while ((line = out.readLine()) != null) {
          if (line.startsWith(READY_MARKER)) {
            return new Worker(handle, in, out);
          }
          logger.debug("{} PoB worker(start): {}", name, line);
        }
      } finally {
        killTask.cancel(false);
      }
      logger.warn("{} PoB 워커 기동 실패 (READY 없음)", name);
      process.destroyForcibly();
      return null;
    } catch (Exception e) {
      logger.warn("{} PoB 워커 기동 오류", name, e);
      if (process != null) {
        process.destroyForcibly();
      }
      return null;
    }
  }

  private final class Worker {
    final Process process;
    final BufferedWriter stdin;
    final BufferedReader stdout;
    final AtomicInteger uses = new AtomicInteger();

    /** 생성 시점의 풀 세대 — 데이터 갱신으로 세대가 바뀌면 반납 시 폐기한다. */
    final int gen = generation.get();

    volatile boolean timedOut;

    Worker(Process process, BufferedWriter stdin, BufferedReader stdout) {
      this.process = process;
      this.stdin = stdin;
      this.stdout = stdout;
    }

    String eval(String buildXml) throws BuildError, WorkerFailure {
      timedOut = false;
      ScheduledFuture<?> killTask =
          watchdog.schedule(
              () -> {
                timedOut = true;
                process.destroyForcibly();
              },
              evalTimeoutMs,
              TimeUnit.MILLISECONDS);
      try {
        stdin.write(buildXml);
        stdin.write("\n");
        stdin.write(REQUEST_END);
        stdin.write("\n");
        stdin.flush();
        String line;
        while ((line = stdout.readLine()) != null) {
          if (line.startsWith(RESULT_MARKER)) {
            return line.substring(RESULT_MARKER.length());
          }
          if (line.startsWith(ERROR_MARKER)) {
            throw new BuildError(line.substring(ERROR_MARKER.length()));
          }
          if (line.startsWith(FATAL_MARKER)) {
            // 워커가 스스로 종료를 택한 상태 — 빌드가 아니라 워커가 망가진 것이라 새 워커로 재시도한다
            throw new WorkerFailure(line.substring(FATAL_MARKER.length()));
          }
          logger.debug("{} PoB worker: {}", name, line);
        }
        throw new WorkerFailure(timedOut ? "시간 초과" : "스트림 종료(EOF)");
      } catch (BuildError | WorkerFailure e) {
        throw e;
      } catch (Exception e) {
        throw new WorkerFailure("IO 오류: " + e.getMessage(), e);
      } finally {
        killTask.cancel(false);
      }
    }

    void kill() {
      count.decrementAndGet();
      try {
        process.destroyForcibly();
      } catch (Exception ignored) {
        // 무시
      }
      PobMemory.SHARED.release(PobMemory.WORKER_MB);
    }
  }
}
