package net.luversof.api.poe.controller;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import net.luversof.api.poe.service.PoeBaseItem;
import net.luversof.api.poe.service.PoeBaseItemDataService;
import net.luversof.api.poe.service.PoeGemRank;
import net.luversof.api.poe.service.PoeSimService;

/**
 * PoE1 젬 DPS 랭킹
 *
 * <p>젬 DPS 랭킹 배치 작업(시작 / 상태 / 랭킹).
 */
@RestController
@RequestMapping(value = "/api/poe/sim", produces = MediaType.APPLICATION_JSON_VALUE)
public class PoeSimController {

  private final PoeSimService poeSimService;
  private final PoeBaseItemDataService baseItems;

  public PoeSimController(PoeSimService poeSimService, PoeBaseItemDataService baseItems) {
    this.poeSimService = poeSimService;
    this.baseItems = baseItems;
  }

  public record SimStatus(
      boolean available,
      boolean running,
      String status,
      int progressDone,
      int progressTotal,
      List<String> logLines) {}

  public record SimRanking(String patch, List<PoeGemRank> ranking) {}

  /**
   * 젬 DPS 랭킹 배치 시작
   *
   * <p>진행은 /status 로 본다.
   */
  @PostMapping("/start")
  public void start() {
    poeSimService.start();
  }

  /**
   * 젬 DPS 랭킹 배치 상태 조회
   *
   * <p>상태 · 진행률 · 로그.
   *
   * @return 작업 상태
   */
  @GetMapping("/status")
  public SimStatus status() {
    return new SimStatus(
        poeSimService.isAvailable(),
        poeSimService.isRunning(),
        poeSimService.lastStatus().name(),
        poeSimService.progressDone(),
        poeSimService.progressTotal(),
        poeSimService.logTail());
  }

  /**
   * 젬 DPS 랭킹 조회
   *
   * <p>season 을 주면 그 시즌 보관본(없으면 빈 목록), 없으면 지금 랭킹(10-02 시즌 비교).
   */
  @GetMapping("/ranking")
  public SimRanking ranking(
      @org.springframework.web.bind.annotation.RequestParam(required = false) String season) {
    if (season != null && !season.isBlank()) {
      return poeSimService
          .rankingOf(season)
          .map(s -> simRanking(s.patch(), s.ranking()))
          .orElse(new SimRanking("", List.of()));
    }
    return simRanking(poeSimService.rankingPatch(), poeSimService.ranking());
  }

  private SimRanking simRanking(String patch, List<PoeGemRank> ranking) {
    return new SimRanking(
        patch,
        PoeGemRank.withWeaponKo(
            ranking, w -> baseItems.findByName(w).map(PoeBaseItem::nameKo).orElse(null)));
  }

  /**
   * 랭킹 시즌 목록 조회
   *
   * <p>보관된 랭킹 시즌, 새 것 먼저(예: ["3.29", "3.28"]).
   */
  @GetMapping("/ranking/seasons")
  public List<String> rankingSeasons() {
    return poeSimService.rankingSeasons();
  }

  /**
   * 시즌 간 젬 스펙 변경 조회
   *
   * <p>from 시즌 대비 to 시즌에 스펙(20레벨 · 품질 20)이 바뀐 젬만, slug → 바뀐 점. 스펙 보관본이 없는 시즌이면 빈 맵.
   */
  @GetMapping("/ranking/spec-changes")
  public java.util.Map<String, List<net.luversof.api.poe.service.PoeGemSpecDiff.Change>>
      rankingSpecChanges(
          @org.springframework.web.bind.annotation.RequestParam String from,
          @org.springframework.web.bind.annotation.RequestParam String to) {
    return poeSimService.specChanges(from, to);
  }
}
