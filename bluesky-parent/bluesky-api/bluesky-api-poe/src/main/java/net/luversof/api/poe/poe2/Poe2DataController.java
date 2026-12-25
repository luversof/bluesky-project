package net.luversof.api.poe.poe2;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import net.luversof.api.poe.service.NinjaSnapshotSync;

/**
 * PoE2 게임 데이터 · 시뮬레이터
 *
 * <p>정적 게임 데이터 조회와 시뮬레이터 · 빌드 작업(게이트가 httpexchange 로 호출). PoE1 은 /api/poe - 경로 · 서비스를 섞지 않는다.
 */
@RestController
@RequestMapping(value = "/api/poe2", produces = MediaType.APPLICATION_JSON_VALUE)
public class Poe2DataController {

  private final Poe2DataService data;
  private final Poe2ExtractService extract;
  private final Poe2BuildService build;
  private final Poe2NinjaService ninja;
  private final Poe2NinjaSyncService ninjaSync;
  private final Poe2RefineService refine;
  private final Poe2SimService sim;
  private final Poe2SimRankingService ranking;
  private final Poe2CommonGapsService commonGaps;

  public Poe2DataController(
      Poe2DataService data,
      Poe2ExtractService extract,
      Poe2BuildService build,
      Poe2NinjaService ninja,
      Poe2NinjaSyncService ninjaSync,
      Poe2RefineService refine,
      Poe2SimService sim,
      Poe2SimRankingService ranking,
      Poe2CommonGapsService commonGaps) {
    this.data = data;
    this.extract = extract;
    this.build = build;
    this.ninja = ninja;
    this.ninjaSync = ninjaSync;
    this.refine = refine;
    this.sim = sim;
    this.ranking = ranking;
    this.commonGaps = commonGaps;
  }

  /**
   * 시뮬레이터 선택지 조회
   *
   * <p>시뮬레이터 폼 선택지 — 목록은 게임 데이터 전부(액티브 스킬·전직), 순서는 poe.ninja 스냅샷 집계(고른 전직 → 스킬 순서, 고른 스킬 → 전직 순서).
   * 인원은 내보내지 않는다. 스냅샷은 새 버전이 나오면 Poe2NinjaSyncService 가 다시 받는다.
   */
  @GetMapping("/sim/options")
  public Poe2NinjaService.Options simOptions(
      @RequestParam(required = false, defaultValue = "") String ascendancy,
      @RequestParam(required = false, defaultValue = "") String skill) {
    return ninja.options(ascendancy, skill);
  }

  /**
   * 시뮬레이터 미리보기 조회
   *
   * <p>(전직, 스킬) 아키타입, 전직이 비었으면 스킬 단위 집계(poe.ninja 스냅샷). 없으면 null.
   */
  @GetMapping("/sim/archetype")
  public Poe2NinjaService.Archetype simArchetype(
      @RequestParam(required = false, defaultValue = "") String ascendancy,
      @RequestParam String skill) {
    // 한글 이름은 미리보기 응답에서 채운다(10-25 Q172)
    Poe2NinjaService.Archetype a = ninja.localize(ninja.findOrSkill(ascendancy, skill));
    if (a == null || a.start() == null) {
      return a;
    }
    // 출발점 코드는 무거워 미리보기엔 싣지 않는다 — 수치(DPS · EHP)는 싣는다(10-14 C325: 미리보기 "실빌드에서 출발하기" 단추가 대표 실빌드 수치를
    // 보인다)
    Poe2NinjaService.RealStart st = a.start();
    return new Poe2NinjaService.Archetype(
        a.ascendancy(),
        a.mainSkill(),
        a.sample(),
        a.medianLevel(),
        a.medianLife(),
        a.medianEs(),
        a.medianEhp(),
        a.medianDps(),
        a.lean(),
        a.topKeystones(),
        a.topCoSkills(),
        a.facetTotal(),
        a.topItems(),
        a.topAnointed(),
        new Poe2NinjaService.RealStart(
            st.level(),
            st.dps(),
            st.ehp(),
            st.life(),
            st.es(),
            st.measured(),
            st.medianDps(),
            st.medianEhp(),
            null),
        a.ascendancyKo(),
        a.mainSkillKo());
  }

  /**
   * poe.ninja 동기화 상태 조회
   *
   * <p>저장본 · 현재 버전, 마지막 갱신 · 엔진 단계.
   */
  @GetMapping("/ninja/sync")
  public NinjaSnapshotSync.Status ninjaSyncStatus() {
    return ninjaSync.status();
  }

  /**
   * poe.ninja 동기화 실행
   *
   * <p>지금 버전을 확인하고 바뀌었으면 수집한다(요청 안에서 돈다 - 수 분 걸릴 수 있다). 새로 받았으면 true.
   */
  @PostMapping("/ninja/sync")
  public boolean ninjaSyncNow() {
    return ninjaSync.syncBuilds();
  }

  /**
   * 시뮬레이션 시작
   *
   * <p>이미 (시뮬 · 자동 다듬기가) 돌고 있으면 false. scenario = None | Boss | Pinnacle | Uber | keep.
   */
  @PostMapping(value = "/sim/start", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public boolean simStart(
      @RequestParam String skill,
      @RequestParam(required = false, defaultValue = "") String ascendancy,
      @RequestParam(required = false, defaultValue = "Pinnacle") String scenario,
      // 고정 고유 slug(방어구·장신구) — 10-01
      @RequestParam(required = false) String unique,
      // 내 트리에서 출발(10-02): 직업 · 노드(콤마) · 능력치 선택(노드:1|2|3,…). 전직은 ascendancy 를 쓴다
      @RequestParam(required = false) String treeClass,
      @RequestParam(required = false, defaultValue = "") String treeNodes,
      @RequestParam(required = false, defaultValue = "") String treeAttrs,
      // 무기 세트 전용 노드 "노드:1|2,…"(10-02)
      @RequestParam(required = false, defaultValue = "") String treeSets) {
    Poe2SimService.UserTree tree = null;
    if (treeClass != null && !treeClass.isBlank()) {
      java.util.List<Integer> ids = new java.util.ArrayList<>();
      for (String s : treeNodes.split(",")) {
        try {
          if (!s.isBlank()) {
            ids.add(Integer.valueOf(s.trim()));
          }
        } catch (NumberFormatException ignored) {
          // 숫자가 아닌 조각은 버린다
        }
      }
      java.util.Map<Integer, Integer> picks = new java.util.HashMap<>();
      for (String s : treeAttrs.split(",")) {
        String[] kv = s.trim().split(":");
        try {
          if (kv.length == 2) {
            picks.put(Integer.valueOf(kv[0]), Integer.valueOf(kv[1]));
          }
        } catch (NumberFormatException ignored) {
          // 숫자가 아닌 조각은 버린다
        }
      }
      tree = new Poe2SimService.UserTree(treeClass.trim(), ascendancy, ids, picks, pairs(treeSets));
    }
    return sim.start(skill, ascendancy, scenario, unique, tree);
  }

  /**
   * 시뮬레이션 중지
   *
   * <p>돌고 있지 않으면 false(PoE1 /api/poe/optimize/cancel 짝, 10-12 C269).
   */
  @PostMapping("/sim/stop")
  public boolean simStop() {
    return sim.cancel();
  }

  /**
   * 시뮬레이션 상태 조회
   *
   * @return 진행 상태
   */
  @GetMapping("/sim/status")
  public Poe2SimService.SimStatus simStatus() {
    return sim.status();
  }

  // ── 결과 이력·젬 DPS 랭킹 — PoE1 /api/poe/optimize/history·result 와 /api/poe/sim/{start,status,ranking}
  // 에 대응 ──

  /**
   * 시뮬레이션 결과 이력 조회
   *
   * <p>최신순, 최대 30.
   */
  @GetMapping("/sim/history")
  public List<Poe2SimService.HistoryEntry> simHistory() {
    return sim.history();
  }

  /**
   * 시뮬레이션 결과 조회
   *
   * <p>이력 한 건 전체. 없으면 404.
   */
  @GetMapping("/sim/result")
  public Poe2SimService.SimResult simResult(@RequestParam long id) {
    Poe2SimService.SimResult r = sim.historyResult(id);
    if (r == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    return r;
  }

  /**
   * 시뮬레이션 결과 이력 삭제
   *
   * <p>삭제했으면 true.
   */
  @org.springframework.web.bind.annotation.DeleteMapping("/sim/history/{id}")
  public boolean deleteSimHistory(@PathVariable long id) {
    return sim.deleteHistory(id);
  }

  /**
   * 젬 DPS 랭킹 배치 시작
   *
   * <p>이미 (랭킹 · 시뮬 · 다듬기가) 돌고 있으면 false.
   */
  @PostMapping("/sim/ranking/start")
  public boolean simRankingStart() {
    return ranking.start();
  }

  /**
   * 젬 DPS 랭킹 배치 상태 조회
   *
   * @return 진행 상태
   */
  @GetMapping("/sim/ranking/status")
  public Poe2SimRankingService.RankingStatus simRankingStatus() {
    return ranking.status();
  }

  /**
   * 랭킹 시즌 목록 조회
   *
   * <p>보관된 랭킹 시즌, 새 것 먼저(10-02 시즌 비교).
   */
  @GetMapping("/sim/ranking/seasons")
  public java.util.List<String> rankingSeasons() {
    return ranking.seasons();
  }

  /**
   * 시즌 간 젬 스펙 변경 조회
   *
   * <p>from 시즌 대비 to 시즌에 스펙(20레벨 · 품질 20)이 바뀐 젬만, slug → 바뀐 점. 스펙 보관본이 없는 시즌이면 빈 맵.
   */
  @GetMapping("/sim/ranking/spec-changes")
  public java.util.Map<String, java.util.List<net.luversof.api.poe.service.PoeGemSpecDiff.Change>>
      rankingSpecChanges(@RequestParam String from, @RequestParam String to) {
    return ranking.specChanges(from, to);
  }

  /**
   * 젬 DPS 랭킹 조회
   *
   * <p>season 을 주면 그 시즌 보관본(없으면 빈 목록), 없으면 지금 랭킹(10-02).
   */
  @GetMapping("/sim/ranking")
  public Poe2SimRankingService.RankingData simRanking(
      @RequestParam(required = false) String season) {
    Poe2SimRankingService.RankingData found =
        season == null || season.isBlank()
            ? ranking.ranking()
            : ranking
                .rankingOf(season)
                .orElse(new Poe2SimRankingService.RankingData("", java.util.List.of()));
    return new Poe2SimRankingService.RankingData(
        found.patch(),
        net.luversof.api.poe.service.PoeGemRank.withWeaponKo(
            found.ranking(), w -> data.baseExact(w).map(Poe2.BaseItem::nameKo).orElse(null)));
  }

  /**
   * poe.ninja 아키타입 목록 조회
   *
   * <p>실빌드 아키타입(전직 × 메인 스킬) 전체. 시뮬레이터 화면용. 실빌드 출발점 코드는 무거워 여기선 뺀다(real-start 로 한 건씩).
   */
  @GetMapping("/ninja/overview")
  public Poe2NinjaService.Overview ninjaOverview() {
    Poe2NinjaService.Overview o = ninja.overview();
    return new Poe2NinjaService.Overview(
        o.league(),
        o.globalMedianDps(),
        o.globalMedianEhp(),
        o.archetypes().stream()
            .map(a ->
                a.start() == null
                    ? a
                    : new Poe2NinjaService.Archetype(
                        a.ascendancy(),
                        a.mainSkill(),
                        a.sample(),
                        a.medianLevel(),
                        a.medianLife(),
                        a.medianEs(),
                        a.medianEhp(),
                        a.medianDps(),
                        a.lean(),
                        a.topKeystones(),
                        a.topCoSkills(),
                        a.facetTotal(),
                        a.topItems(),
                        a.topAnointed(),
                        new Poe2NinjaService.RealStart(
                            a.start().level(),
                            a.start().dps(),
                            a.start().ehp(),
                            a.start().life(),
                            a.start().es(),
                            a.start().measured(),
                            a.start().medianDps(),
                            a.start().medianEhp(),
                            null)))
            .toList());
  }

  /**
   * poe.ninja 아키타입 조회
   *
   * <p>출발점 코드 포함. 없으면 null.
   */
  @GetMapping("/ninja/archetype")
  public Poe2NinjaService.Archetype ninjaArchetype(
      @RequestParam String ascendancy, @RequestParam String skill) {
    return ninja.find(ascendancy, skill);
  }

  /**
   * 빌드 자동 다듬기 시작
   *
   * <p>가이드 교체안(고유 · 보조젬) 중 가장 이득이 큰 것을 실제로 적용하고 다시 재기를 반복한다. 이미 돌고 있으면 false.
   */
  @PostMapping(
      value = "/build/refine/start",
      consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public boolean startRefine(@RequestParam String code) {
    return refine.start(code);
  }

  /**
   * 빌드 자동 다듬기 상태 조회
   *
   * @return 진행 상태
   */
  @GetMapping("/build/refine/status")
  public Poe2RefineService.Status refineStatus() {
    return refine.status();
  }

  /**
   * PoB 코드로 빌드 요약
   *
   * <p>PoB(PoE2) 코드는 수 KB ~ 수십 KB 라 form 본문으로 받는다(URL 쿼리는 헤더 한도 8KB 에 걸린다).
   */
  @PostMapping(value = "/build/import", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public Poe2.BuildSummary importBuild(@RequestParam String code) {
    try {
      return build.summarize(code);
    } catch (IllegalArgumentException e) {
      // ResponseStatusException 은 공통 예외 처리기가 500 으로 바꾼다 — 4xx 는 상태를 실은 BlueskyException 으로(WARN 로그)
      // PoE1 코드면 오류 코드를 따로(10-29 R9 — 게이트가 PoE1 빌드 화면으로 안내한다)
      throw new io.github.luversof.boot.exception.BlueskyException(
          Poe2BuildService.POE1_CODE.equals(e.getMessage())
              ? "POE2_BUILD_IS_POE1"
              : "POE2_INVALID_BUILD_CODE",
          400);
    }
  }

  /**
   * 패시브 트리 평가
   *
   * <p>찍은 노드로 엔진 계산(10-01). nodes = 콤마 구분 노드 id, skill = 젬 영문 이름(선택).
   */
  @PostMapping(value = "/tree/eval", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public Poe2.TreeEval treeEval(
      @RequestParam String className,
      @RequestParam(required = false) String ascendancy,
      @RequestParam(required = false, defaultValue = "") String nodes,
      @RequestParam(required = false) String skill,
      // 능력치 노드 선택 "노드:1|2|3,…"(1 힘 · 2 민첩 · 3 지능)
      @RequestParam(required = false, defaultValue = "") String attrs,
      // 무기 세트 전용 노드 "노드:1|2,…"(10-02)
      @RequestParam(required = false, defaultValue = "") String sets,
      // 꽂은 고유 주얼 "칸:slug,…"(10-03 C73)
      @RequestParam(required = false, defaultValue = "") String jewels) {
    java.util.Map<Integer, String> jewelMap = new java.util.LinkedHashMap<>();
    for (String s : jewels.split(",")) {
      String[] kv = s.trim().split(":", 2);
      try {
        if (kv.length == 2 && !kv[1].isBlank()) {
          jewelMap.put(Integer.valueOf(kv[0]), kv[1].trim());
        }
      } catch (NumberFormatException ignored) {
        // 숫자가 아닌 조각은 버린다
      }
    }
    java.util.Map<Integer, Integer> picks = new java.util.HashMap<>();
    for (String s : attrs.split(",")) {
      String[] kv = s.trim().split(":");
      try {
        if (kv.length == 2) {
          picks.put(Integer.valueOf(kv[0]), Integer.valueOf(kv[1]));
        }
      } catch (NumberFormatException ignored) {
        // 숫자가 아닌 조각은 버린다
      }
    }
    java.util.List<Integer> ids = new java.util.ArrayList<>();
    for (String s : nodes.split(",")) {
      try {
        if (!s.isBlank()) {
          ids.add(Integer.valueOf(s.trim()));
        }
      } catch (NumberFormatException ignored) {
        // 숫자가 아닌 조각은 버린다
      }
    }
    try {
      return build.treeEval(className, ascendancy, ids, skill, picks, pairs(sets), jewelMap);
    } catch (IllegalArgumentException e) {
      throw new io.github.luversof.boot.exception.BlueskyException("POE2_INVALID_TREE", 400);
    }
  }

  /** "노드:값,…" → 맵(숫자가 아닌 조각은 버린다) — 능력치 선택·무기 세트 노드가 같이 쓴다. */
  static java.util.Map<Integer, Integer> pairs(String text) {
    java.util.Map<Integer, Integer> out = new java.util.HashMap<>();
    for (String s : (text == null ? "" : text).split(",")) {
      String[] kv = s.trim().split(":");
      try {
        if (kv.length == 2) {
          out.put(Integer.valueOf(kv[0]), Integer.valueOf(kv[1]));
        }
      } catch (NumberFormatException ignored) {
        // 숫자가 아닌 조각은 버린다
      }
    }
    return out;
  }

  /**
   * 빌드 엔진 재계산
   *
   * <p>PoB-PoE2 로 다시 계산해 저장값과 대조하고 인게임 경고를 낸다. 요약과 따로 부른다(약 2초라 요약을 먼저 보인다).
   */
  @PostMapping(value = "/build/recalc", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public Poe2.BuildRecalc recalcBuild(@RequestParam String code) {
    try {
      return build.recalc(code);
    } catch (IllegalArgumentException e) {
      throw new io.github.luversof.boot.exception.BlueskyException("POE2_INVALID_BUILD_CODE", 400);
    }
  }

  /**
   * 빌드에 없는 공통 특성 조회
   *
   * <p>닌자 공통 특성 중 이 빌드에 없는 것(10-14 C318). 엔진 계산 없음. 아키타입이 집계 대상이 아니면 n = 0.
   */
  @PostMapping(value = "/build/common-gaps", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public Poe2CommonGapsService.CommonGaps commonGaps(@RequestParam String code) {
    try {
      return commonGaps.gaps(code);
    } catch (IllegalArgumentException e) {
      throw new io.github.luversof.boot.exception.BlueskyException("POE2_INVALID_BUILD_CODE", 400);
    }
  }

  /**
   * 업그레이드 가이드 레어 목표 조회
   *
   * <p>가이드 뒤에 따로 부른다(10-02). set = 가이드와 같은 무기 세트(없으면 주 세트).
   */
  @PostMapping(value = "/build/guide/rares", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public Poe2.GuideRares guideRares(
      @RequestParam String code, @RequestParam(required = false) Integer set) {
    try {
      return build.guideRares(code, set);
    } catch (IllegalArgumentException e) {
      throw new io.github.luversof.boot.exception.BlueskyException("POE2_INVALID_BUILD_CODE", 400);
    }
  }

  /**
   * 업그레이드 가이드 조회
   *
   * <p>PoB-PoE2 비교 계산기로 칸 · 보조젬 · 패시브 기여와 고유 교체 상위를 낸다(약 3초).
   */
  @PostMapping(value = "/build/guide", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public Poe2.BuildGuide guideBuild(
      @RequestParam String code, @RequestParam(required = false) Integer set) {
    try {
      return build.guide(code, set);
    } catch (IllegalArgumentException e) {
      throw new io.github.luversof.boot.exception.BlueskyException("POE2_INVALID_BUILD_CODE", 400);
    }
  }

  private static <T> T found(java.util.Optional<T> value, String what) {
    return value.orElseThrow(
        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, what + " 을(를) 찾지 못했습니다"));
  }

  /**
   * 데이터 메타 조회
   *
   * <p>PoE2 데이터의 버전 · 개수 · 로드 시각.
   *
   * @return 메타 정보
   */
  @GetMapping("/meta")
  public Poe2.Meta meta() {
    return data.meta();
  }

  // 젬
  /**
   * 젬 검색
   *
   * @param q 이름 검색어(선택)
   * @param kind 젬 종류(선택)
   * @param color 색(선택)
   * @param tag 태그(선택)
   * @return 젬 목록
   */
  @GetMapping("/gems/search")
  public List<Poe2.Gem> gems(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String kind,
      @RequestParam(required = false) String color,
      @RequestParam(required = false) String tag) {
    return data.searchGems(q, kind, color, tag);
  }

  /**
   * 젬 태그 목록 조회
   *
   * @return 태그
   */
  @GetMapping("/gems/tags")
  public List<Poe2.ModLine> gemTags() {
    return data.gemTags();
  }

  /**
   * 젬 태그 묶음 조회
   *
   * <p>필터 칩용.
   *
   * @return 태그 묶음
   */
  @GetMapping("/gems/tag-groups")
  public List<Poe2.TagGroup> gemTagGroups() {
    return data.gemTagGroups();
  }

  /**
   * 젬 조회
   *
   * @param slug 젬 slug
   * @return 젬, 없으면 404
   */
  @GetMapping("/gems/{slug}")
  public Poe2.Gem gem(@PathVariable String slug) {
    return found(data.gem(slug), "젬 " + slug);
  }

  // 베이스 아이템
  /**
   * 베이스 아이템 분류 목록 조회
   *
   * @return 아이템 분류
   */
  @GetMapping("/base-items/classes")
  public List<Poe2.ItemClass> itemClasses() {
    return data.itemClasses();
  }

  /**
   * 베이스 아이템 검색
   *
   * <p>목록에는 키워드 정의를 싣지 않는다(상세에서 받는다).
   *
   * @param q 이름 검색어(선택)
   * @param itemClass 아이템 분류(선택)
   * @param category 대분류(선택)
   * @return 베이스 아이템 목록
   */
  @GetMapping("/base-items/search")
  public List<Poe2.BaseItem> bases(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String itemClass,
      @RequestParam(required = false) String category) {
    // 목록엔 키워드 정의를 싣지 않는다 — 툴팁은 상세 응답으로 그린다(10-04 C117: 고유 목록 응답이 0.75→2.6MB 로 늘었었다)
    return data.searchBases(q, itemClass, category).stream()
        .map(Poe2.BaseItem::withoutKeywords)
        .toList();
  }

  /**
   * 베이스 아이템 조회
   *
   * <p>거래소에서 찾을 수 있는 베이스인지(tradable)도 담는다.
   *
   * @param slug 베이스 slug
   * @return 베이스 아이템, 없으면 404
   */
  @GetMapping("/base-items/{slug}")
  public Poe2.BaseItem base(@PathVariable String slug) {
    // 거래소가 아는 베이스인가(10-08 C174, PoE1 짝) — 게이트 베이스 상세 "거래소에서 찾기" 단추 여부
    return found(
        data.base(slug).map(b -> b.withTradable(data.tradable(b.nameKo()))), "베이스 " + slug);
  }

  // 옵션
  /**
   * 옵션 풀 목록 조회
   *
   * @param itemClass 아이템 분류(선택)
   * @return 옵션 풀 요약
   */
  @GetMapping("/mods/pools")
  public List<Poe2.ModPoolSummary> modPools(@RequestParam(required = false) String itemClass) {
    return data.modPools(itemClass);
  }

  /**
   * 옵션 풀 조회
   *
   * @param key 옵션 풀 키
   * @return 옵션 풀, 없으면 404
   */
  @GetMapping("/mods/pool")
  public Poe2.ModPool modPool(@RequestParam String key) {
    return found(data.modPool(key), "옵션 풀 " + key);
  }

  /**
   * 베이스 이름으로 옵션 풀 조회
   *
   * @param name 베이스 이름
   * @return 옵션 풀, 없으면 404
   */
  @GetMapping("/mods/for-base")
  public Poe2.ModPool modPoolForBase(@RequestParam String name) {
    return found(data.modPoolForBase(name), "옵션 풀(베이스 " + name + ")");
  }

  // 증강물
  /**
   * 증강물 검색
   *
   * <p>룬 · 영혼 핵 등.
   *
   * @param q 이름 검색어(선택)
   * @param kind 종류(선택)
   * @param itemClass 꽂을 아이템 분류(선택)
   * @return 증강물 목록
   */
  @GetMapping("/augments/search")
  public List<Poe2.Augment> augments(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String kind,
      @RequestParam(required = false) String itemClass) {
    return data.searchAugments(q, kind, itemClass);
  }

  /**
   * 증강물 조회
   *
   * @param slug 증강물 slug
   * @return 증강물, 없으면 404
   */
  @GetMapping("/augments/{slug}")
  public Poe2.Augment augment(@PathVariable String slug) {
    return found(data.augment(slug), "증강물 " + slug);
  }

  // 고유
  /**
   * 고유 아이템 분류 목록 조회
   *
   * @return 아이템 분류
   */
  @GetMapping("/uniques/classes")
  public List<Poe2.ItemClass> uniqueClasses() {
    return data.uniqueClasses();
  }

  /**
   * 고유 아이템 검색
   *
   * <p>분류를 주지 않은 전체 목록에는 키워드 정의를 싣지 않는다.
   *
   * @param q 이름 검색어(선택)
   * @param itemClass 아이템 분류(선택)
   * @return 고유 아이템 목록
   */
  @GetMapping("/uniques/search")
  public List<Poe2.Unique> uniques(
      @RequestParam(required = false) String q, @RequestParam(required = false) String itemClass) {
    //   분류를 지정한 작은 목록(트리 주얼)은 남긴다 — 트리 꽂은 주얼 칸이 Alt 설명을 그린다(10-04 C126)
    return data.searchUniques(q, itemClass).stream()
        .map(u ->
            u.forList(
                data.baseExact(u.baseType()).orElse(null),
                itemClass != null && !itemClass.isBlank()))
        .toList();
  }

  /**
   * 고유 아이템 조회
   *
   * @param slug 고유 아이템 slug
   * @return 고유 아이템, 없으면 404
   */
  @GetMapping("/uniques/{slug}")
  public Poe2.Unique unique(@PathVariable String slug) {
    return found(data.unique(slug), "고유 아이템 " + slug);
  }

  // 데이터 관리
  /**
   * 데이터 다시 읽기
   *
   * <p>PoE2 데이터 파일을 다시 읽는다(재시작 없이 갱신 반영).
   *
   * @return 다시 읽은 뒤의 메타 정보
   */
  @PostMapping("/reload")
  public Poe2.Meta reload() {
    data.reload();
    return data.meta();
  }

  /**
   * 데이터 추출 상태 조회
   *
   * @return 진행 상태 · 로그
   */
  @GetMapping("/extract/status")
  public Poe2ExtractService.Status extractStatus() {
    return extract.status();
  }

  /**
   * 데이터 버전 조회
   *
   * <p>현재 · 설정 · 패치 서버 최신(PoE1 /api/poe/extract/version 짝, 10-12 C261).
   */
  @GetMapping("/extract/version")
  public Poe2ExtractService.VersionInfo extractVersion() {
    return extract.version();
  }

  /**
   * 데이터 추출 시작
   *
   * <p>이미 돌고 있으면 시작하지 않는다.
   *
   * @return started(시작했으면 true)
   */
  @PostMapping("/extract/start")
  public Map<String, Boolean> extractStart() {
    return Map.of("started", extract.start());
  }
}
