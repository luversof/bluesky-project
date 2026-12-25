package net.luversof.api.poe.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import net.luversof.api.poe.service.PoeBuild;
import net.luversof.api.poe.service.PoeOptimizeService;
import net.luversof.api.poe.service.PoePobEngineService;
import net.luversof.api.poe.service.PoePobImportService;

/**
 * PoE1 빌드
 *
 * <p>PoB 공유 코드 임포트와 헤드리스 엔진 재계산.
 */
@RestController
@RequestMapping(value = "/api/poe/build", produces = MediaType.APPLICATION_JSON_VALUE)
public class PoeBuildController {

  private final PoePobImportService poePobImportService;
  private final PoePobEngineService poePobEngineService;
  private final PoeOptimizeService poeOptimizeService;
  private final net.luversof.api.poe.service.PoeMercenaryService poeMercenaryService;

  private final net.luversof.api.poe.service.PoeGemDataService poeGemDataService;

  public PoeBuildController(
      PoePobImportService poePobImportService,
      PoePobEngineService poePobEngineService,
      PoeOptimizeService poeOptimizeService,
      net.luversof.api.poe.service.PoeMercenaryService poeMercenaryService,
      net.luversof.api.poe.service.PoeGemDataService poeGemDataService) {
    this.poePobImportService = poePobImportService;
    this.poePobEngineService = poePobEngineService;
    this.poeOptimizeService = poeOptimizeService;
    this.poeMercenaryService = poeMercenaryService;
    this.poeGemDataService = poeGemDataService;
  }

  /**
   * PoB 코드로 빌드 요약
   *
   * <p>형식 오류는 400.
   */
  @PostMapping("/import")
  public PoeBuild importBuild(@RequestParam String code) {
    try {
      return poePobImportService.importCode(code);
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST, e.getMessage());
    }
  }

  /**
   * 헤드리스 엔진 사용 가능 여부 조회
   *
   * <p>LuaJIT + PoB 엔진. 게이트 admin · 빌드 화면 표시용.
   */
  @GetMapping("/available")
  public boolean available() {
    return poePobEngineService.isAvailable();
  }

  /**
   * 트리 노드로 스탯 계산
   *
   * <p>트리 에디터에서 찍은 노드 그대로 실계산한다 - 탐색 없이 엔진 1회.
   */
  @PostMapping("/tree-stats")
  public PoeOptimizeService.TreeEvaluation treeStats(
      @RequestParam(defaultValue = "0") int classId,
      @RequestParam(required = false) String ascendancy,
      @RequestParam String nodes,
      @RequestParam(required = false) String gem,
      @RequestParam(required = false) String masteries,
      @RequestParam(required = false) String jewels,
      @RequestParam(required = false) String clusters,
      @RequestParam(required = false) String tattoos,
      // 성유 주요 스킬 id — nodes 에 끼우면 PoB 가 미연결 노드로 보고 해제하므로 별도 인자(Allocates 아이템으로 변환)
      @RequestParam(required = false) Integer anoint) {
    java.util.Set<Integer> nodeIds =
        java.util.Arrays.stream(nodes.split(","))
            .map(String::trim)
            .filter(s -> s.matches("\\d+"))
            .map(Integer::valueOf)
            .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    if (nodeIds.isEmpty() && anoint == null) {
      // 성유만 있는 트리도 유효한 계산 대상이다(목걸이 성유는 트리 없이도 스탯을 준다)
      throw new ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST, "nodes 가 비어 있습니다");
    }
    // masteries = "노드:효과,노드:효과" — 마스터리는 고른 효과까지 넘겨야 PoB 계산에 반영된다
    java.util.Map<Integer, Integer> masteryEffects = new java.util.LinkedHashMap<>();
    if (masteries != null && !masteries.isBlank()) {
      for (String pair : masteries.split(",")) {
        String[] kv = pair.trim().split(":");
        if (kv.length == 2 && kv[0].matches("\\d+") && kv[1].matches("\\d+")) {
          masteryEffects.put(Integer.valueOf(kv[0]), Integer.valueOf(kv[1]));
        }
      }
    }
    // jewels = "소켓노드:유니크slug,..." — 소켓 노드가 할당돼 있어야만 실제 장착된다
    java.util.Map<Integer, String> jewelSlugs = new java.util.LinkedHashMap<>();
    if (jewels != null && !jewels.isBlank()) {
      for (String pair : jewels.split(",")) {
        String[] kv = pair.trim().split(":", 2);
        if (kv.length == 2 && kv[0].matches("\\d+") && !kv[1].isBlank()) {
          jewelSlugs.put(Integer.valueOf(kv[0]), kv[1].trim());
        }
      }
    }
    // clusters = "소켓:크기:노드수:스킬키,..." — 프론트가 생성한 서브트리를 PoB 도 같게 만들려면 주얼 자체가 필요하다
    java.util.List<PoeOptimizeService.ClusterSpec> clusterSpecs = new java.util.ArrayList<>();
    if (clusters != null && !clusters.isBlank()) {
      for (String entry : clusters.split(",")) {
        String[] parts = entry.trim().split(":");
        if (parts.length >= 3 && parts[0].matches("[0-9]+") && parts[2].matches("[0-9]+")) {
          // 5번째 필드 = 주요 스킬 이름들('|' 구분). 이름은 PoB 가 트리에서 찾는 영문 원문 그대로여야 한다.
          java.util.List<String> notables =
              parts.length > 4 && !parts[4].isBlank()
                  ? java.util.Arrays.stream(parts[4].split("\\|"))
                      .map(String::trim)
                      .filter(s -> !s.isEmpty())
                      .toList()
                  : java.util.List.of();
          clusterSpecs.add(
              new PoeOptimizeService.ClusterSpec(
                  Integer.parseInt(parts[0]),
                  parts[1],
                  Integer.parseInt(parts[2]),
                  parts.length > 3 ? parts[3] : "",
                  notables,
                  // 6번째 필드 = 주얼 슬롯 수(중첩 클러스터를 꽂을 자리)
                  parts.length > 5 && parts[5].matches("[0-9]+") ? Integer.parseInt(parts[5]) : 0));
        }
      }
    }
    // tattoos = "노드:문신영문명,..." — 그 패시브를 문신 노드로 통째 교체한다(할당된 노드만 유효)
    java.util.Map<Integer, String> tattooDns = new java.util.LinkedHashMap<>();
    if (tattoos != null && !tattoos.isBlank()) {
      for (String pair : tattoos.split(",")) {
        String[] kv = pair.trim().split(":", 2);
        if (kv.length == 2 && kv[0].matches("[0-9]+") && !kv[1].isBlank()) {
          tattooDns.put(Integer.valueOf(kv[0]), kv[1].trim());
        }
      }
    }
    try {
      return poeOptimizeService.evaluateTree(
          classId,
          ascendancy,
          nodeIds,
          gem,
          masteryEffects,
          jewelSlugs,
          clusterSpecs,
          tattooDns,
          anoint);
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw new ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST, e.getMessage());
    }
  }

  /**
   * PoB 코드로 스탯 재계산
   *
   * <p>헤드리스 엔진 실계산 스탯.
   *
   * <p>PoB 코드 재계산. mercCode(루미너리 용병 빌드 PoB 코드)가 있으면 용병의 오라·저주를 파티 탭으로 넣고 계산한다(수여된 기사 작위는 사용자 트리에서
   * 자동 반영).
   */
  @PostMapping("/recalculate")
  public PoePobEngineService.EngineResult recalculate(
      @RequestParam String code, @RequestParam(required = false) String mercCode) {
    try {
      String buildXml = poePobImportService.decodeToXml(code);
      if (mercCode != null && !mercCode.isBlank()) {
        buildXml =
            net.luversof.api.poe.service.PoeMercenaryService.withParty(
                buildXml,
                poeMercenaryService.export(
                    mercCode,
                    net.luversof.api.poe.service.PoeMercenaryService.hasBestowedKnighthood(
                        buildXml)));
      }
      return poePobEngineService
          .recalculate(buildXml)
          .withNames(name ->
              poeGemDataService
                  .findByPobName(name)
                  .map(net.luversof.api.poe.service.PoeGem::nameKo)
                  .orElse(null));
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw new ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST, e.getMessage());
    }
  }

  /**
   * 엔진 초기화
   *
   * <p>상주 워커·결과 캐시를 비운다. 데이터 갱신으로 PoB 소스/트리 파일이 바뀌면 이미 떠 있는 워커는 낡은 상태로 계산해 예외 없이 빈 결과를 돌려주므로, 갱신
   * 파이프라인이 재계산을 쓰기 전에 호출한다.
   */
  @PostMapping("/engine/reset")
  public java.util.Map<String, Object> resetEngine() {
    poePobEngineService.reset();
    return java.util.Map.of("reset", true);
  }
}
