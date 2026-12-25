package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** PoE1 검색어 비교(10-02 C23) — 대소문자 · 공백 무시, PoE2 와 같은 규칙. */
class PoeSearchTextTest {

  @Test
  void 공백_없이_쳐도_띄어_쓴_한국어_이름을_찾는다() {
    String q = PoeSearchText.query("가시나무갑옷");
    assertThat(PoeSearchText.matches(q, "Bramblejack", "가시나무 갑옷")).isTrue();
  }

  @Test
  void 띄어_쳐도_붙여_쓴_이름을_찾는다() {
    String q = PoeSearchText.query("가시 나무");
    assertThat(PoeSearchText.matches(q, "가시나무 갑옷")).isTrue();
  }

  @Test
  void 영어는_대소문자를_가리지_않는다() {
    assertThat(PoeSearchText.matches(PoeSearchText.query("BRAMBLE"), "Bramblejack")).isTrue();
    assertThat(PoeSearchText.matches(PoeSearchText.query("bramble jack"), "Bramblejack")).isTrue();
  }

  @Test
  void 없는_말은_못_찾고_null_이름은_건너뛴다() {
    String q = PoeSearchText.query("없는이름");
    assertThat(PoeSearchText.matches(q, "Bramblejack", null, "가시나무 갑옷")).isFalse();
  }

  private record Item(String name, String kind, List<String> lines) {}

  private static List<String> found(String query) {
    return PoeSearchText.search(
            Stream.of(
                new Item("불꽃 반지", "반지", List.of("화염 피해 10% 증가", "냉기 저항 +20%")),
                new Item("새벽", "장화", List.of("화염 저항 +(20-30)%", "이동 속도 15% 증가")),
                new Item("화염 저항석", "주얼", List.of())),
            query,
            i -> new PoeSearchText.Text(List.of(i.name()), List.of(i.kind()), i.lines()))
        .stream()
        .map(Item::name)
        .toList();
  }

  @Test
  void 이름이_맞는_것이_먼저고_옵션은_낱말이_한_줄에_다_있어야_한다() {
    assertThat(found("화염 저항")).containsExactly("화염 저항석", "새벽");
    assertThat(found("저항 화염")).containsExactly("새벽", "화염 저항석");
    assertThat(found("장화 이동 속도")).containsExactly("새벽");
    assertThat(found("이동 저항")).isEmpty();
  }

  @Test
  void 한_글자는_이름과_분류에서만_찾고_빈_검색어면_전부다() {
    assertThat(found("불")).containsExactly("불꽃 반지");
    assertThat(found("피")).isEmpty();
    assertThat(found("  ")).hasSize(3);
  }

  @Test
  void 빈_검색어는_거르지_않는다() {
    assertThat(PoeSearchText.query(null)).isNull();
    assertThat(PoeSearchText.query("   ")).isNull();
    assertThat(PoeSearchText.query(" ")).isNull();
    assertThat(PoeSearchText.matches(null, "아무거나")).isTrue();
  }
}
