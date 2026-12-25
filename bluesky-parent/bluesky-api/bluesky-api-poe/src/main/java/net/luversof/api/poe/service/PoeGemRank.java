package net.luversof.api.poe.service;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * 시뮬레이터 젬 DPS 랭킹 한 건(PoE1 gem-ranking.json · PoE2 gem-ranking2.json). 템플릿 빌드(레벨 90, 트리/지원 젬 없음, 태그별
 * 표준 무기)에 젬 하나를 끼워 PoB 엔진으로 계산한 기준 성능이다 — 절대값이 아니라 상대 비교용. weapon = 쥐여 준 기준 무기 베이스(없으면 null).
 * weaponKo 는 파일에 없고 조회할 때 채운다.
 */
public record PoeGemRank(
    String slug,
    String name,
    String nameKo,
    String color,
    List<String> tagsKo,
    String weapon,
    double dps,
    double averageDamage,
    double speed,
    String weaponKo,
    // 첫 부분이 피해를 안 줘 대신 잰 부분(PoE2 구르기 강타 → 2차 강타). 없으면 null
    String part,
    String partKo) {

  /** 무기 베이스의 한글 이름을 채운 목록. baseKo 는 영문 이름 → 한글(없으면 null). */
  public static List<PoeGemRank> withWeaponKo(
      List<PoeGemRank> ranking, UnaryOperator<String> baseKo) {
    return ranking.stream()
        .map(r ->
            r.weapon() == null
                ? r
                : new PoeGemRank(
                    r.slug(),
                    r.name(),
                    r.nameKo(),
                    r.color(),
                    r.tagsKo(),
                    r.weapon(),
                    r.dps(),
                    r.averageDamage(),
                    r.speed(),
                    baseKo.apply(r.weapon()),
                    r.part(),
                    r.partKo()))
        .toList();
  }
}
