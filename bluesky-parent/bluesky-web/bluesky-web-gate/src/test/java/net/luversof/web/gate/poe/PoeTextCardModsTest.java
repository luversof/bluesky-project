package net.luversof.web.gate.poe;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 장비 카드의 세 줄 요약은 안내 줄 말고 고른 옵션으로 채운다. */
class PoeTextCardModsTest {

  @Test
  void 빈_줄과_중복_제한_타락은_빼고_잇는다() {
    assertThat(PoeText.cardMods(List.of("중복 사용 제한: 1", "할당 폭풍파괴자", "", "할당 기후 변화", "타락")))
        .isEqualTo("할당 폭풍파괴자 / 할당 기후 변화");
    assertThat(PoeText.cardMods(List.of("Limited to: 1", "+10% to Fire Resistance", "Corrupted")))
        .isEqualTo("+10% to Fire Resistance");
  }
}
