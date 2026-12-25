package net.luversof.web.gate.poe.dto;

import java.util.List;

/** 헤드리스 엔진 재계산 결과 — API {@code /api/poe/build/recalculate} 응답 매핑용. */
public record EngineResult(
    List<PoeBuild.PlayerStat> stats,
    long durationMs,
    boolean mainSkillCostWarning,
    List<Named> unappliedSupportNames,
    List<Named> costWarningSkills) {

  /** 켜 둔 오라 · 전령이 최대 마나를 넘겨 점유한 양(없으면 0, 키는 API 가 소문자로 준다) — 이때는 마나 스킬이 모두 비용 경고에 걸린다. */
  public long manaShort() {
    return stats.stream()
        .filter(s -> "manaunreserved".equals(s.key()))
        .mapToLong(s -> Math.max(0, Math.round(-Double.parseDouble(s.value().replace(",", "")))))
        .findFirst()
        .orElse(0);
  }
}
