package net.luversof.api.poe.service;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.json.JsonMapper;

/**
 * 시뮬레이터 1단계 — 젬 DPS 랭킹 배치.
 *
 * <p>모든 액티브 젬을 동일한 템플릿 빌드(레벨 90 사이온, 트리·지원 젬 없음, 태그별 표준 무기 지급)에 하나씩 끼워 PoB 엔진으로 병렬 평가하고, DPS 내림차순
 * 랭킹을 {@code ~/.poe-gamedata/poe1/sim/gem-ranking.json} 에 저장한다. 진행 상태는 관리 탭 추출 파이프라인과 같은 폴링 패턴으로
 * 노출한다. 결과는 조건이 통제된 상대 비교값이다 (오라/커스 등 비피해 스킬은 자연히 하위).
 */
@Service
public class PoeSimService {

  private static final Logger logger = LoggerFactory.getLogger(PoeSimService.class);
  private static final int LOG_LIMIT = 200;

  public enum Status {
    IDLE,
    SUCCESS,
    FAILED
  }

  private record PoeGemRankingData(String patch, List<PoeGemRank> ranking) {}

  private final PoeGemDataService poeGemDataService;
  private final PoePobEngineService poePobEngineService;
  private final PoeSkillWeaponDataService skillWeapons;
  private final Path rankingFile;
  private final PoeRankingSeasons seasons;
  private final String treeVersion;
  private final int parallelism;

  private final AtomicBoolean running = new AtomicBoolean(false);
  private final AtomicInteger completedCount = new AtomicInteger();
  private volatile int totalCount;
  private volatile Status lastStatus = Status.IDLE;
  private final Deque<String> logLines = new ArrayDeque<>();

  private volatile PoeGemRankingData data = new PoeGemRankingData("", List.of());

  public PoeSimService(
      PoeGemDataService poeGemDataService,
      PoePobEngineService poePobEngineService,
      PoeSkillWeaponDataService skillWeapons,
      @Value("${poe.data-dir:${user.home}/.poe-gamedata/poe1}") String dataDir,
      @Value("${poe.sim.tree-version:3_30}") String treeVersion,
      @Value("${poe.sim.parallelism:6}") int parallelism) {
    this.poeGemDataService = poeGemDataService;
    this.poePobEngineService = poePobEngineService;
    this.skillWeapons = skillWeapons;
    this.rankingFile = Path.of(dataDir, "sim", "gem-ranking.json");
    // 시즌 보관(10-02) — 시즌이 바뀌어도 이전 시즌 랭킹이 남아 비교할 수 있게
    this.seasons = new PoeRankingSeasons(Path.of(dataDir, "sim", "ranking-seasons"));
    this.treeVersion = treeVersion;
    // 병렬성 미지정(≤0)이면 엔진 워커 풀 크기와 일치시킨다 — 설정 기본값이 0(자동)이라
    // 그대로 쓰면 newFixedThreadPool(0) 이 "maximumPoolSize must be positive" 로 터진다(실측: 타 PC 젬 랭킹 전건 실패).
    // 최적화기(PoeOptimizeService)와 같은 규칙. 워커 풀은 코어/RAM 자동 산정이라 다른 PC 에서도 그대로 동작한다.
    this.parallelism = parallelism > 0 ? parallelism : poePobEngineService.poolSize();
    reload();
  }

  /** 랭킹 파일을 다시 읽는다 (배치 완료 후 재시작 없이 반영). */
  public synchronized void reload() {
    PoeGemRankingData loaded = new PoeGemRankingData("", List.of());
    if (Files.exists(rankingFile)) {
      JsonMapper jsonMapper = JsonMapper.builder().build();
      try (InputStream inputStream = Files.newInputStream(rankingFile)) {
        loaded = jsonMapper.readValue(inputStream, PoeGemRankingData.class);
        logger.info("PoE 젬 랭킹 로드: {} ({}개)", rankingFile, loaded.ranking().size());
      } catch (Exception e) {
        logger.warn("PoE 젬 랭킹 로드 실패: {}", rankingFile, e);
      }
    }
    this.data = loaded;
    seasons.seedFrom(rankingFile, loaded.patch());
  }

  /** 보관된 시즌(새 것 먼저) — 10-02. */
  public List<String> rankingSeasons() {
    return seasons.seasons();
  }

  /** 그 시즌의 랭킹(패치 · 목록). 없으면 빈 값. */
  public java.util.Optional<PoeGemRankingSnapshot> rankingOf(String season) {
    return seasons
        .read(season)
        .map(json -> {
          try {
            PoeGemRankingData d =
                JsonMapper.builder().build().readValue(json, PoeGemRankingData.class);
            return new PoeGemRankingSnapshot(d.patch(), d.ranking());
          } catch (RuntimeException e) {
            logger.warn("PoE 젬 랭킹 시즌 해석 실패: {}", season, e);
            return null;
          }
        });
  }

  /** 두 시즌 사이에 스펙이 바뀐 젬(slug → 바뀐 점, 12-10). 어느 시즌이든 스펙 보관본이 없으면 빈 맵. */
  public java.util.Map<String, List<PoeGemSpecDiff.Change>> specChanges(String from, String to) {
    return seasons.specChanges(from, to);
  }

  /** 시즌 랭킹 한 벌(밖으로 내보내는 모양). */
  public record PoeGemRankingSnapshot(String patch, List<PoeGemRank> ranking) {}

  public boolean isAvailable() {
    return poePobEngineService.isAvailable() && poeGemDataService.hasData();
  }

  public boolean isRunning() {
    return running.get();
  }

  public Status lastStatus() {
    return lastStatus;
  }

  public int progressDone() {
    return completedCount.get();
  }

  public int progressTotal() {
    return totalCount;
  }

  public String rankingPatch() {
    return data.patch();
  }

  public List<PoeGemRank> ranking() {
    return data.ranking();
  }

  public synchronized List<String> logTail() {
    return List.copyOf(logLines);
  }

  private synchronized void log(String line) {
    logLines.addLast(line);
    while (logLines.size() > LOG_LIMIT) {
      logLines.removeFirst();
    }
  }

  /** 랭킹 배치를 시작한다 (이미 실행 중이면 무시). */
  public void start() {
    if (!isAvailable() || !running.compareAndSet(false, true)) {
      return;
    }
    synchronized (this) {
      logLines.clear();
    }
    completedCount.set(0);
    Thread thread = new Thread(this::runBatch, "poe-sim-ranking");
    thread.setDaemon(true);
    thread.start();
  }

  private void runBatch() {
    long startedAt = System.currentTimeMillis();
    try {
      java.util.Set<String> seenNames = new java.util.HashSet<>();
      List<PoeGem> activeGems =
          poeGemDataService.search(null, "active", "all", null).stream()
              .filter(gem -> !gem.levels().isEmpty())
              // dat 에 같은 이름의 젬이 중복 수록된 경우(변형 등) 첫 항목만 평가
              .filter(gem -> seenNames.add(gem.name()))
              .toList();
      totalCount = activeGems.size();
      log("액티브 젬 " + totalCount + "개 평가 시작 (병렬 " + parallelism + ")");

      List<PoeGemRank> ranking = new ArrayList<>();
      ExecutorService executor = Executors.newFixedThreadPool(parallelism);
      try {
        List<java.util.concurrent.Future<PoeGemRank>> futures = new ArrayList<>();
        for (PoeGem gem : activeGems) {
          futures.add(executor.submit(() -> evaluate(gem)));
        }
        for (java.util.concurrent.Future<PoeGemRank> future : futures) {
          PoeGemRank rank = future.get();
          if (rank != null) {
            ranking.add(rank);
          }
          int done = completedCount.incrementAndGet();
          if (done % 25 == 0) {
            log(done + "/" + totalCount + " 완료");
          }
        }
      } finally {
        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);
      }

      ranking.sort(Comparator.comparingDouble(PoeGemRank::dps).reversed());
      Files.createDirectories(rankingFile.getParent());
      JsonMapper jsonMapper = JsonMapper.builder().build();
      String rankingJson =
          jsonMapper.writeValueAsString(new PoeGemRankingData(poeGemDataService.patch(), ranking));
      Files.writeString(rankingFile, rankingJson, StandardCharsets.UTF_8);
      seasons.archive(poeGemDataService.patch(), rankingJson);
      reload();
      log(
          "완료: "
              + ranking.size()
              + "개, "
              + (System.currentTimeMillis() - startedAt) / 1000
              + "초 → "
              + rankingFile);
      lastStatus = Status.SUCCESS;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      lastStatus = Status.FAILED;
      log("중단됨: " + e.getMessage());
    } catch (Exception e) {
      lastStatus = Status.FAILED;
      log("실패: " + e);
      logger.warn("PoE 젬 랭킹 배치 실패", e);
    } finally {
      running.set(false);
    }
  }

  /** 젬 하나 평가 — 실패해도 배치 전체는 계속한다 */
  private PoeGemRank evaluate(PoeGem gem) {
    try {
      // 도끼를 쓸 수 있으면 도끼로 — 예전 시즌 랭킹이 도끼로 잰 값이라 그래야 견줄 수 있다
      String weapon = skillWeapons.standardWeapon(gem.name(), gem.tags(), "Two Hand Axe");
      PoePobEngineService.TemplateResult r =
          poePobEngineService.calculateTemplate(templateXml(gem, weapon));
      Map<String, Double> values = r.values();
      return new PoeGemRank(
          gem.slug(),
          gem.name(),
          gem.nameKo(),
          gem.color(),
          gem.tagsKo(),
          weapon,
          values.getOrDefault("CombinedDPS", 0d),
          values.getOrDefault("AverageDamage", 0d),
          values.getOrDefault("Speed", 0d),
          null,
          r.part(),
          partKo(gem, r.part()));
    } catch (Exception e) {
      log("평가 실패: " + gem.name() + " — " + e.getMessage());
      return null;
    }
  }

  /** PoB 가 돌려준 부분 이름 → 인게임 한국어. 딸린 스킬은 젬 데이터에 있고, 나머지는 젬 설명에 나오는 이름이다. */
  private static final Map<String, String> PART_KO =
      Map.of("Default Attack", "기본 공격", "Frozen Sweep", "얼어붙은 휩쓸기", "Combust", "발화");

  /** 대신 잰 부분의 한국어 이름 — 없으면 null(화면은 영문 그대로). */
  static String partKo(PoeGem gem, String part) {
    if (part == null) {
      return null;
    }
    return gem.secondary() != null && part.equals(gem.secondary().name())
        ? gem.secondary().nameKo()
        : PART_KO.get(part);
  }

  /** 템플릿 빌드 XML — 모든 젬에 동일 조건 (레벨 90 사이온, 젬 20/20, 트리 없음) */
  private String templateXml(PoeGem gem, String weapon) {
    StringBuilder items = new StringBuilder("<Items activeItemSet=\"1\">");
    StringBuilder slots = new StringBuilder();
    if (weapon != null) {
      // 맨몸 레벨 90 은 명중률이 바닥이라 공격 젬이 일괄 불리해진다 — 명중 보정 포함
      String weaponText =
          "Rarity: RARE\nSim Weapon\n"
              + weapon
              + "\nItem Level: 84\nImplicits: 0\nAdds 60 to 120 Physical Damage\n+2000 to Accuracy"
              + " Rating\n";
      items.append("<Item id=\"1\">\n").append(weaponText).append("</Item>");
      slots.append("<Slot name=\"Weapon 1\" itemId=\"1\"/>");
      String offHand =
          skillWeapons.requiresDualWield(gem.name())
              ? weaponText
              : skillWeapons.requiresShield(gem.name())
                  ? "Rarity: RARE\nSim Shield\nColossal Tower Shield\nItem Level: 84\nImplicits: 0\n"
                  : null;
      if (offHand != null) {
        items.append("<Item id=\"2\">\n").append(offHand).append("</Item>");
        slots.append("<Slot name=\"Weapon 2\" itemId=\"2\"/>");
      }
      items.append("<ItemSet id=\"1\">").append(slots).append("</ItemSet>");
    }
    items.append("</Items>");
    return "<PathOfBuilding>"
        + "<Build"
        // 첫 부분이 피해를 안 주면 때리는 부분을 잰다(common.lua). 바알 젬은 일반 젬 값이 나와 뺀다
        + (gem.isVaal() ? "" : " bestPart=\"true\"")
        + " level=\"90\" targetVersion=\"3_0\" className=\"Scion\" ascendClassName=\"None\""
        + " mainSocketGroup=\"1\"/>"
        + "<Skills activeSkillSet=\"1\"><SkillSet id=\"1\">"
        + "<Skill mainActiveSkill=\"1\" enabled=\"true\" slot=\"Body Armour\">"
        + "<Gem nameSpec=\""
        + gem.name()
        + "\" level=\"20\" quality=\"20\" enabled=\"true\"/>"
        + "</Skill></SkillSet></Skills>"
        + "<Tree activeSpec=\"1\"><Spec treeVersion=\""
        + treeVersion
        + "\" classId=\"0\" ascendClassId=\"0\" nodes=\"\"/></Tree>"
        + items
        + "</PathOfBuilding>";
  }
}
