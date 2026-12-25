package net.luversof.web.gate.poe;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class PoeVariantHitTest {

  private static final List<PoeVariantHit.Variant> VARIANTS =
      List.of(
          new PoeVariantHit.Variant("냉기", List.of("냉기 저항 +5%"), List.of("+5% to Cold Resistance")),
          new PoeVariantHit.Variant(
              "불의 새벽", List.of("화염 저항 +5%"), List.of("+5% to Fire Resistance")),
          new PoeVariantHit.Variant(
              "모든 원소", List.of("화염 저항 및 냉기 저항"), List.of("Fire Resistance and Cold Resistance")));

  private static PoeVariantHit find(String query) {
    return PoeVariantHit.find(query, List.of("새벽 주얼"), List.of("번개 저항 +5%"), VARIANTS);
  }

  @Test
  void 안_보이는_변형이_맞으면_그_변형과_줄을_준다() {
    PoeVariantHit hit = find("주얼 화염 저항");
    assertThat(hit.name()).isEqualTo("불의 새벽");
    assertThat(hit.lines()).hasSize(1);
    assertThat(hit.others()).isEqualTo(1);
    assertThat(find("fire resistance").name()).isEqualTo("불의 새벽");
    assertThat(find("냉기").name()).isNull();
  }

  @Test
  void 이름이나_보이는_옵션으로_맞았거나_안_맞으면_없다() {
    assertThat(find("새벽")).isNull();
    assertThat(find("번개 저항")).isNull();
    assertThat(find("카오스 저항")).isNull();
    assertThat(find("화")).isNull();
    assertThat(find(null)).isNull();
  }
}
