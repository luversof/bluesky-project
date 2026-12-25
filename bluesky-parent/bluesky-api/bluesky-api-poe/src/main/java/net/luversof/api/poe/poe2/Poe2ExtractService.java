package net.luversof.api.poe.poe2;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import net.luversof.api.poe.service.ExtractResume;

/**
 * PoE2 데이터 추출 — tools/poe2-extract/run-all2.mjs 를 백그라운드로 돌리고(패치 확인 → 테이블 → 파서), 끝나면 {@link
 * Poe2DataService#reload()} 로 바로 반영한다. 한 번에 하나만.
 */
@Service
public class Poe2ExtractService {

  private static final Logger logger = LoggerFactory.getLogger(Poe2ExtractService.class);
  private static final int LOG_LINES = 200;

  /**
   * 추출 상태 — PoE1 관리 화면과 같은 항목을 보이려고 실행 가능 여부 · ImageMagick · 결과(SUCCESS/FAILED/IDLE)를 함께 준다(10-12
   * C261).
   */
  public record Status(
      boolean running,
      String startedAt,
      String finishedAt,
      Integer exitCode,
      List<String> log,
      boolean available,
      boolean imageMagickInstalled,
      // PoB-PoE2 계산 엔진(LuaJIT + 소스) — PoE1 관리 화면 "PoB 엔진" 줄 짝
      boolean engineAvailable,
      String status,
      // 2 이상이면 배포로 끊긴 갱신을 이어서 다시 돈 실행(로그는 앞줄이 밀려나 따로 싣는다)
      int attempt) {}

  /**
   * 데이터 버전 — 현재 로드된 데이터 · 추출 설정 · 패치 서버의 최신(PoE1 VersionInfo 짝, 10-12 C261). 한국 IP 는 패치 서버가 카카오 CDN
   * 번호 (0.5.5.4.2)를 주므로 비교는 GGG 식으로 옮긴 번호(4.5.5.4)로 하고 카카오 번호는 따로 싣는다.
   */
  public record VersionInfo(
      String dataPatch,
      String configPatch,
      String latestPatch,
      boolean upToDate,
      String configCdnVersion,
      String latestCdnVersion,
      String pobVersion) {}

  private static final java.util.regex.Pattern PATCH_PATTERN =
      java.util.regex.Pattern.compile("\"patch\"\\s*:\\s*\"([^\"]+)\"");
  private static final java.util.regex.Pattern CDN_VERSION_PATTERN =
      java.util.regex.Pattern.compile("\"cdnVersion\"\\s*:\\s*\"([^\"]+)\"");
  // 앞자리를 못박지 않는다 — 1.0 출시 때 "0." · "4." 만 알아봐 최신 버전을 못 읽었다(12-16)
  private static final java.util.regex.Pattern PATCH_URL =
      java.util.regex.Pattern.compile(
          "(kakaogames\\.com/[^/]+)?/patch/(\\d+\\.\\d+\\.\\d+\\.\\d+(?:\\.\\d+)?)/");
  private static final long LATEST_TTL_MS = 10 * 60 * 1000L;
  private volatile String[] cachedLatest;
  private volatile long cachedLatestAt;

  private final Path extractDir;
  private final Poe2DataService dataService;
  private final AtomicBoolean running = new AtomicBoolean();

  /** 갱신이 끊겼을 때 이어서 다시 하는 최대 횟수(사용자가 누른 실행 포함) */
  private static final int RESUME_MAX_ATTEMPTS = 3;

  private final ExtractResume resume;
  private volatile Process currentProcess;
  private final Deque<String> log = new ArrayDeque<>();
  private volatile String startedAt;
  private volatile String finishedAt;
  private volatile Integer exitCode;
  private volatile int attempt = 1;

  private final net.luversof.api.poe.service.PoeExtractService poeExtractService;
  private final Poe2PobEngineService engine;
  private final Poe2CraftService craft;

  public Poe2ExtractService(
      @Value("${poe2.extract-dir:tools/poe2-extract}") String extractDir,
      @Value("${poe2.data-dir:${user.home}/.poe-gamedata/poe2}") String dataDir,
      Poe2DataService dataService,
      net.luversof.api.poe.service.PoeExtractService poeExtractService,
      Poe2PobEngineService engine,
      Poe2CraftService craft) {
    this.extractDir = Path.of(extractDir);
    this.resume = ExtractResume.inDataDir(Path.of(dataDir));
    this.dataService = dataService;
    this.poeExtractService = poeExtractService;
    this.engine = engine;
    this.craft = craft;
  }

  public synchronized Status status() {
    String result = exitCode == null ? "IDLE" : exitCode == 0 ? "SUCCESS" : "FAILED";
    return new Status(
        running.get(),
        startedAt,
        finishedAt,
        exitCode,
        List.copyOf(log),
        isAvailable(),
        poeExtractService.isImageMagickInstalled(),
        engine.available(),
        result,
        attempt);
  }

  /** 이 서버에서 추출 스크립트를 돌릴 수 있는가(PoE1 isAvailable 짝). */
  public boolean isAvailable() {
    return java.nio.file.Files.exists(extractDir.resolve("run-all2.mjs"));
  }

  /** 데이터 버전 — 현재(gems.json) · 설정(config.json) · 최신(패치 서버). */
  public VersionInfo version() {
    String data = dataService.meta().patch();
    String config = configValue(PATCH_PATTERN);
    String[] latest = latest();
    String latestPatch = latest == null ? null : latest[0];
    return new VersionInfo(
        data,
        config,
        latestPatch,
        latestPatch != null && latestPatch.equals(data),
        configValue(CDN_VERSION_PATTERN),
        latest == null ? null : latest[1],
        engine.pobVersion());
  }

  private String configValue(java.util.regex.Pattern pattern) {
    try {
      java.util.regex.Matcher m =
          pattern.matcher(java.nio.file.Files.readString(extractDir.resolve("config.json")));
      return m.find() ? m.group(1) : null;
    } catch (Exception e) {
      return null;
    }
  }

  /**
   * 패치 서버(patch.pathofexile2.com:13060)에 [1,6] 을 보내 받은 CDN 주소에서 최신 번호 — run-all2.mjs patchServer 와
   * 같은 규칙. 반환 {GGG 식 번호, 카카오 번호 또는 null}, 실패면 직전 캐시(없으면 null). 10분 캐시.
   */
  private String[] latest() {
    long now = System.currentTimeMillis();
    String[] cached = cachedLatest;
    if (cached != null && now - cachedLatestAt < LATEST_TTL_MS) {
      return cached;
    }
    try (java.net.Socket socket = new java.net.Socket()) {
      socket.connect(new java.net.InetSocketAddress("patch.pathofexile2.com", 13060), 5000);
      socket.setSoTimeout(5000);
      socket.getOutputStream().write(new byte[] {1, 6});
      socket.getOutputStream().flush();
      byte[] buf = new byte[1024];
      int total = 0;
      java.io.InputStream in = socket.getInputStream();
      // 응답은 280바이트 남짓(주소 두 번) — 끝(EOF)이나 주소 두 개가 다 올 때까지 읽는다(앞부분만 끊으면 주소가 잘린다)
      while (total < buf.length) {
        int n;
        try {
          n = in.read(buf, total, buf.length - total);
        } catch (java.net.SocketTimeoutException e) {
          break;
        }
        if (n < 0) {
          break;
        }
        total += n;
        if (total >= 200) {
          break;
        }
      }
      for (int off = 0; off <= 1; off++) {
        String text = new String(buf, off, Math.max(0, total - off), StandardCharsets.UTF_16LE);
        String[] parsed = parsePatchUrl(text);
        if (parsed != null) {
          return remember(parsed, now);
        }
      }
    } catch (Exception e) {
      logger.debug("PoE2 패치 서버 조회 실패", e);
    }
    return cached;
  }

  /** 패치 서버 응답의 주소 → {GGG 식 번호, 카카오 번호 또는 null}. 앞서 해보기 때만 카카오 0.x ↔ GGG 4.x, 1.0 부터는 같은 번호. */
  static String[] parsePatchUrl(String text) {
    java.util.regex.Matcher m = PATCH_URL.matcher(text);
    if (!m.find()) {
      return null;
    }
    String version = m.group(2);
    if (m.group(1) == null) {
      return new String[] {version, null};
    }
    String[] p = version.split("\\.");
    String major = "0".equals(p[0]) ? "4" : p[0];
    return new String[] {major + "." + p[1] + "." + p[2] + "." + p[3], version};
  }

  private String[] remember(String[] value, long now) {
    cachedLatest = value;
    cachedLatestAt = now;
    return value;
  }

  public boolean isRunning() {
    return running.get();
  }

  /** 추출 시작 — 이미 돌고 있으면 false. */
  public boolean start() {
    return start(1);
  }

  private boolean start(int attempt) {
    if (!running.compareAndSet(false, true)) {
      return false;
    }
    resume.begin(attempt, "");
    synchronized (this) {
      log.clear();
      startedAt = OffsetDateTime.now().withNano(0).toString();
      finishedAt = null;
      exitCode = null;
      this.attempt = attempt;
    }
    if (attempt > 1) {
      append("[poe2] 배포로 끊긴 갱신을 이어서 다시 실행합니다(" + attempt + "번째)");
    }
    Thread thread =
        new Thread(
            () -> {
              int code = -1;
              try {
                ProcessBuilder pb = new ProcessBuilder("node", "run-all2.mjs");
                pb.directory(extractDir.toFile());
                pb.redirectErrorStream(true);
                Process process = pb.start();
                currentProcess = process;
                process.getOutputStream().close();
                try (BufferedReader reader =
                    new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                  String line;
                  while ((line = reader.readLine()) != null) {
                    append(line);
                  }
                }
                code = process.waitFor();
                if (code == 0) {
                  append("[poe2] 엔진 소스 반영: 파일 " + engine.syncSource() + "개");
                  dataService.reload();
                  craft.reload();
                  append("[poe2] 데이터 다시 읽음");
                }
              } catch (Exception e) {
                logger.warn("PoE2 추출 실패", e);
                code = -1; // 추출은 됐어도 반영에 실패하면 성공으로 보이지 않게
                append("추출 실패: " + e.getMessage());
              } finally {
                currentProcess = null;
                resume.finish();
                synchronized (this) {
                  exitCode = code;
                  finishedAt = OffsetDateTime.now().withNano(0).toString();
                }
                running.set(false);
              }
            },
            "poe2-extract");
    thread.setDaemon(true);
    thread.start();
    return true;
  }

  /** 배포로 끊긴 갱신이 남아 있으면 이전 pod 가 내려간 뒤 이어서 다시 실행한다. */
  @EventListener(ApplicationReadyEvent.class)
  public void resumeInterrupted() {
    if (isAvailable()) {
      resume.resumeWhenStale(RESUME_MAX_ATTEMPTS, (attempt, args) -> start(attempt));
    }
  }

  /** 앱이 내려간다 — 갱신을 멈추고 표시를 남긴다. node 를 그대로 두면 고아로 남아 다음 실행과 같은 파일을 동시에 쓴다. */
  @PreDestroy
  public void stopForShutdown() {
    Process process = currentProcess;
    if (process != null && process.isAlive()) {
      resume.interrupted();
      process.descendants().forEach(ProcessHandle::destroy);
      process.destroy();
    }
  }

  private synchronized void append(String line) {
    log.addLast(line);
    while (log.size() > LOG_LINES) {
      log.removeFirst();
    }
  }
}
