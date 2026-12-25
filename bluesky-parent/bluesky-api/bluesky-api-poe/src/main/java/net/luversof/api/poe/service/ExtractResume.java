package net.luversof.api.poe.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 데이터 갱신이 배포(pod 교체)로 끊기면 다음 기동이 이어서 다시 돌리게 하는 표시 파일.
 *
 * <p>갱신을 시작하면 데이터 폴더(pod 가 바뀌어도 남는 곳)에 표시를 쓰고, 도는 동안 heartbeat 마다 수정 시각을 새로 쓴다. 성공이든 실패든 끝까지 돌면
 * 지운다. 새로 뜬 앱은 표시가 남아 있고 수정 시각이 staleAfter 보다 오래됐으면(이전 프로세스가 죽었다) 같은 인자로 다시 시작한다. 끊긴 갱신은 데이터 파일을
 * 일부만 새것으로 남기므로 그대로 두면 안 된다. 갱신 자체가 프로세스를 죽이는 경우 끝없이 반복하지 않게 횟수를 센다.
 */
public final class ExtractResume {

  private static final Logger logger = LoggerFactory.getLogger(ExtractResume.class);

  public record Pending(int attempt, String args) {}

  private final Path file;
  private final Duration heartbeat;
  private final Duration staleAfter;
  private ScheduledExecutorService ticker;
  private volatile boolean interrupted;

  /** 데이터 폴더/work/extract-running. 45초는 배포 때 이전 pod 가 더 사는 시간(minReadySeconds 10초 + 종료 대기)을 넘긴다. */
  public static ExtractResume inDataDir(Path dataDir) {
    return new ExtractResume(
        dataDir.resolve("work").resolve("extract-running"),
        Duration.ofSeconds(10),
        Duration.ofSeconds(45));
  }

  public ExtractResume(Path file, Duration heartbeat, Duration staleAfter) {
    this.file = file;
    this.heartbeat = heartbeat;
    this.staleAfter = staleAfter;
  }

  /** 갱신 시작. attempt 는 몇 번째 실행인지(사용자가 누르면 1, 이어서 하면 이전 + 1). */
  public synchronized void begin(int attempt, String args) {
    interrupted = false;
    try {
      Files.createDirectories(file.getParent());
      write(attempt, args);
    } catch (IOException e) {
      logger.warn("갱신 재개 표시를 쓰지 못했다 — 끊기면 이어서 하지 못한다: {}", file, e);
      return;
    }
    removeClaims();
    stopTicker();
    ticker =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "extract-heartbeat");
          t.setDaemon(true);
          return t;
        });
    long ms = heartbeat.toMillis();
    ticker.scheduleAtFixedRate(this::touch, ms, ms, TimeUnit.MILLISECONDS);
  }

  /**
   * 앱이 내려가는 중이라 갱신을 끊는다 — finish 가 표시를 지우지 않아 다음 기동이 이어서 한다.
   *
   * <p>정상 종료(배포)는 횟수에 넣지 않는다. 횟수는 갱신이 프로세스를 죽이는 경우를 막는 것인데, 배포가 세 번 겹치자 갱신을 포기해 데이터가 반만 새것으로 남았다.
   */
  public synchronized void interrupted() {
    interrupted = true;
    pending()
        .ifPresent(p -> {
          try {
            write(p.attempt() - 1, p.args());
          } catch (IOException e) {
            logger.warn("갱신 재개 표시를 고쳐 쓰지 못했다: {}", file, e);
          }
        });
  }

  private void write(int attempt, String args) throws IOException {
    Files.writeString(file, "attempt=" + attempt + "\nargs=" + args + "\n", StandardCharsets.UTF_8);
  }

  /** 갱신이 끝났다(성공 · 실패). 종료 중에 끊긴 것이면 표시를 남긴다. */
  public synchronized void finish() {
    stopTicker();
    if (!interrupted) {
      discard();
    }
  }

  public Optional<Pending> pending() {
    try {
      int attempt = 1;
      String args = "";
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        if (line.startsWith("attempt=")) {
          attempt = Integer.parseInt(line.substring(8).trim());
        } else if (line.startsWith("args=")) {
          args = line.substring(5);
        }
      }
      return Optional.of(new Pending(attempt, args));
    } catch (IOException | NumberFormatException e) {
      return Optional.empty();
    }
  }

  /** 표시를 쓴 프로세스가 더는 갱신 시각을 새로 쓰지 않는가(죽었다). */
  public boolean isStale() {
    try {
      Instant modified = Files.getLastModifiedTime(file).toInstant();
      return modified.plus(staleAfter).isBefore(Instant.now());
    } catch (IOException e) {
      return false;
    }
  }

  public void discard() {
    try {
      Files.deleteIfExists(file);
    } catch (IOException e) {
      logger.warn("갱신 재개 표시를 지우지 못했다: {}", file, e);
    }
  }

  /**
   * 기동할 때 부른다. 끊긴 갱신이 있으면 이전 프로세스가 죽은 것을 확인한 뒤(배포 중에는 이전 pod 가 잠시 더 산다) start(다음 횟수, 인자)를 부른다. 이전
   * 실행이 그 사이 정상으로 끝나면 아무것도 하지 않는다. maxAttempts 번째까지 했으면 포기하고 표시를 지운다.
   */
  public Thread resumeWhenStale(int maxAttempts, BiConsumer<Integer, String> start) {
    Thread thread =
        new Thread(
            () -> {
              try {
                while (true) {
                  Optional<Pending> pending = pending();
                  if (pending.isEmpty()) {
                    return;
                  }
                  if (!isStale()) {
                    Thread.sleep(heartbeat.toMillis());
                    continue;
                  }
                  Pending p = pending.get();
                  // 로컬 앱과 k8s pod 가 같은 데이터 폴더를 본다 — 표시를 먼저 가져간 쪽만 실행한다
                  if (!claim()) {
                    return;
                  }
                  if (p.attempt() >= maxAttempts) {
                    logger.warn("데이터 갱신이 {}번 끊겨 더 이어서 하지 않는다: {}", p.attempt(), file);
                    return;
                  }
                  logger.info("끊긴 데이터 갱신을 이어서 다시 실행한다({}번째): {}", p.attempt() + 1, file);
                  start.accept(p.attempt() + 1, p.args());
                  return;
                }
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              }
            },
            "extract-resume");
    thread.setDaemon(true);
    thread.start();
    return thread;
  }

  /** 표시를 이름을 바꿔 가져온다. 다른 프로세스가 먼저 가져갔으면 false. */
  private boolean claim() {
    // 이름 바꾸기는 Windows 에서 여러 곳이 동시에 성공했다. 새 파일 만들기(CREATE_NEW)는 어디서나 한 곳만 성공한다.
    // 끊긴 표시마다 수정 시각이 달라 claim 파일 이름이 겹치지 않는다
    try {
      Path claim =
          file.resolveSibling(
              file.getFileName() + ".claim-" + Files.getLastModifiedTime(file).toMillis());
      Files.createFile(claim);
      Files.deleteIfExists(file);
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  private void removeClaims() {
    try (var siblings = Files.list(file.getParent())) {
      siblings
          .filter(p -> p.getFileName().toString().startsWith(file.getFileName() + ".claim-"))
          .forEach(p -> {
            try {
              Files.deleteIfExists(p);
            } catch (IOException e) {
              logger.debug("claim 파일을 지우지 못했다: {}", p, e);
            }
          });
    } catch (IOException e) {
      logger.debug("claim 파일 목록을 읽지 못했다: {}", file.getParent(), e);
    }
  }

  private void touch() {
    try {
      Files.setLastModifiedTime(file, FileTime.from(Instant.now()));
    } catch (IOException e) {
      logger.debug("갱신 재개 표시 시각을 새로 쓰지 못했다: {}", file, e);
    }
  }

  private void stopTicker() {
    if (ticker != null) {
      ticker.shutdownNow();
      ticker = null;
    }
  }
}
