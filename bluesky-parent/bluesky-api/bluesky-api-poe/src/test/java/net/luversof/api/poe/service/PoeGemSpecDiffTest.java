package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.luversof.api.poe.service.PoeGemSpecDiff.Change;
import net.luversof.api.poe.service.PoeGemSpecDiff.Line;
import net.luversof.api.poe.service.PoeGemSpecDiff.Spec;
import net.luversof.api.poe.service.PoeGemSpecDiff.SpecFile;

class PoeGemSpecDiffTest {

  private static Spec spec(Map<String, Double> fields, Double damage, List<Line> lines) {
    return new Spec(fields, damage, lines, List.of(new Line("+1 to radius", "반경 +1")));
  }

  @Test
  void 바뀐_수치_피해_문장만_돌려준다() {
    Spec before =
        spec(
            Map.of("critChance", 6.0, "costMana", 26.0),
            100.0,
            List.of(
                new Line("Base duration is 3 seconds", "기본 지속시간 3초"),
                new Line("Fires 3 Projectiles", "투사체 3개 발사"),
                new Line("Old line", "옛 문장")));
    Spec after =
        spec(
            Map.of("critChance", 7.0, "costMana", 26.0, "cooldown", 1.5),
            110.0,
            List.of(
                new Line("Base duration is 4 seconds", "기본 지속시간 4초"),
                new Line("Fires 3 Projectiles", "투사체 3개 발사"),
                new Line("New line", "새 문장")));

    Map<String, List<Change>> out =
        PoeGemSpecDiff.compare(
            new SpecFile("3.29", Map.of("A", before, "Same", before, "OnlyOld", before)),
            new SpecFile("3.30", Map.of("A", after, "Same", before, "OnlyNew", after)));

    assertThat(out).containsOnlyKeys("A");
    assertThat(out.get("A"))
        .containsExactlyInAnyOrder(
            new Change("field", "critChance", "6", "7", "6", "7"),
            new Change("field", "cooldown", null, "1.5", null, "1.5"),
            new Change("damage", null, null, "+10.0", null, "+10.0"),
            new Change(
                "line",
                null,
                "Base duration is 3 seconds",
                "Base duration is 4 seconds",
                "기본 지속시간 3초",
                "기본 지속시간 4초"),
            new Change("line", null, null, "New line", null, "새 문장"),
            new Change("line", null, "Old line", null, "옛 문장", null));
  }

  @Test
  void 작은_피해_차이는_넘긴다() {
    Spec before = spec(Map.of(), 100.0, List.of());
    Spec after = spec(Map.of(), 100.3, List.of());
    assertThat(
            PoeGemSpecDiff.compare(
                new SpecFile("a", Map.of("A", before)), new SpecFile("b", Map.of("A", after))))
        .isEmpty();
  }

  @Test
  void rawMarkupAndRewordedEnglishAreNotChanges() {
    var before =
        new PoeGemSpecDiff.Spec(
            Map.of(),
            null,
            List.of(
                new PoeGemSpecDiff.Line("[Sacrifice|Sacrifices] 12% of [Life]", "생명력의 12%를 희생"),
                new PoeGemSpecDiff.Line("Deals 5% more damage", "피해 5% 증폭")),
            List.of());
    var after =
        new PoeGemSpecDiff.Spec(
            Map.of(),
            null,
            List.of(
                new PoeGemSpecDiff.Line("Sacrifices 12% of Life", null),
                new PoeGemSpecDiff.Line("5% more damage dealt", "피해 5% 증폭")),
            List.of());

    assertThat(PoeGemSpecDiff.diff(before, after)).isEmpty();
  }
}
