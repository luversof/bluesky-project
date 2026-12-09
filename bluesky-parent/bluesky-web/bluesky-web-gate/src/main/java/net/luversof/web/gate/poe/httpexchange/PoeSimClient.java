package net.luversof.web.gate.poe.httpexchange;

import org.springframework.http.MediaType;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

import net.luversof.web.gate.poe.dto.PoeJobStatus;

/** bluesky-api-poe 젬 DPS 랭킹 배치 잡 클라이언트. */
@HttpExchange(url = "/api/poe/sim", accept = MediaType.APPLICATION_JSON_VALUE)
public interface PoeSimClient {

  @PostExchange("/start")
  void start();

  @GetExchange("/status")
  PoeJobStatus.Sim status();

  @GetExchange("/ranking")
  PoeJobStatus.SimRanking ranking();

  /** 그 시즌 보관 랭킹(10-02) — 없으면 빈 목록. */
  @GetExchange("/ranking")
  PoeJobStatus.SimRanking ranking(
      @org.springframework.web.bind.annotation.RequestParam String season);

  /** 보관된 랭킹 시즌(새 것 먼저). */
  @GetExchange("/ranking/seasons")
  java.util.List<String> rankingSeasons();

  /** from 시즌 대비 to 시즌에 스펙이 바뀐 젬(slug → 바뀐 점, 12-10). 스펙 보관본이 없으면 빈 맵. */
  @GetExchange("/ranking/spec-changes")
  java.util.Map<String, java.util.List<PoeJobStatus.SpecChange>> rankingSpecChanges(
      @org.springframework.web.bind.annotation.RequestParam String from,
      @org.springframework.web.bind.annotation.RequestParam String to);
}
