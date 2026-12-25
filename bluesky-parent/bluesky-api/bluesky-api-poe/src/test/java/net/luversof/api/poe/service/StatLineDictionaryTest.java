package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 옵션 줄 사전 — 한국어에서 숫자 순서가 뒤집혀도 제자리에 들어간다(2026-12-25). */
class StatLineDictionaryTest {

  private final StatLineDictionary dictionary = new StatLineDictionary();

  @Test
  void 순서가_뒤집힌_문장도_값으로_자리를_맞춘다() {
    dictionary.add("2% increased Damage per 15 Strength", "힘 15당 피해 2% 증가");
    assertThat(dictionary.translate("3% increased Damage per 100 Strength"))
        .isEqualTo("힘 100당 피해 3% 증가");
  }

  @Test
  void 값이_같아_모르는_짝은_확실한_짝이_밀어낸다() {
    dictionary.add("5% increased Damage per 5 Strength", "힘 5당 피해 5% 증가");
    dictionary.add("2% increased Damage per 15 Strength", "힘 15당 피해 2% 증가");
    dictionary.add("1% increased Damage per 9 Strength", "나중 문장 9당 1%");
    assertThat(dictionary.translate("3% increased Damage per 100 Strength"))
        .isEqualTo("힘 100당 피해 3% 증가");
  }

  @Test
  void 한국어에만_있는_숫자는_그대로_둔다() {
    dictionary.add("Regenerate 128 Life per second", "1초마다 생명력 128 재생");
    assertThat(dictionary.translate("Regenerate 64.5 Life per second"))
        .isEqualTo("1초마다 생명력 64.5 재생");
    dictionary.add("Regenerate 1 Mana per second", "1초마다 마나 1 재생");
    dictionary.add("Regenerate 7 Mana per second", "1초마다 마나 7 재생");
    assertThat(dictionary.translate("Regenerate 3 Mana per second")).isEqualTo("1초마다 마나 3 재생");
  }

  @Test
  void 범위는_한_자리로_따로_적은_최소_최대는_두_자리로() {
    dictionary.add("Adds 3 to 5 Fire Damage", "화염 피해 3~5 추가");
    assertThat(dictionary.translate("Adds 10 to 20 Fire Damage")).isEqualTo("화염 피해 10~20 추가");
    assertThat(dictionary.translate("Adds (1-2) to (3-4) Fire Damage"))
        .isEqualTo("화염 피해 (1-2)~(3-4) 추가");
    dictionary.add("(45-50)% increased Armour", "방어도 45~50% 증가");
    assertThat(dictionary.translate("47% increased armour")).isEqualTo("방어도 47% 증가");
  }

  @Test
  void 숫자가_다르면_고유_줄은_넣지_않는다() {
    dictionary.addIfSameNumbers("it and your Class' starting location", "스킬 하나당 25% 증가");
    assertThat(dictionary.translate("it and your Class' starting location")).isNull();
    dictionary.addIfSameNumbers("Commissioned (10-20) coins", "주화 (10-20)개");
    assertThat(dictionary.translate("Commissioned 12 coins")).isEqualTo("주화 12개");
  }

  @Test
  void 숫자_개수를_못_맞추면_넣지_않는다() {
    dictionary.add("10% chance to gain 3 Charges", "10%의 확률로 충전 획득");
    assertThat(dictionary.translate("10% chance to gain 3 Charges")).isNull();
  }

  @Test
  void 굴림_범위가_한국어에만_있으면_다른_반쪽이라_넣지_않는다() {
    dictionary.add("containing Corrupted Jewels", "효과 (13-127)% 증가");
    assertThat(dictionary.translate("containing Corrupted Jewels")).isNull();
    dictionary.add("if you've Blocked Recently", "최근 4초 이내 막은 경우");
    assertThat(dictionary.translate("if you've Blocked Recently")).isEqualTo("최근 4초 이내 막은 경우");
  }

  @Test
  void 쪼개진_줄은_합쳐_찾고_나머지_줄은_비운다() {
    dictionary.add("10% increased Damage per nearby Enemy", "주변 적 하나당 피해 10% 증가");
    assertThat(
            StatLineDictionary.translateLines(
                List.of("Unknown", "7% increased Damage", "per nearby Enemy", "Last"),
                dictionary::translate))
        .containsExactly("Unknown", "주변 적 하나당 피해 7% 증가", "", "Last");
  }
}
