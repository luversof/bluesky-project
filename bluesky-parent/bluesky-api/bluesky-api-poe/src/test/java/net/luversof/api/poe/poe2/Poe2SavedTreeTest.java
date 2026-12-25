package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class Poe2SavedTreeTest {

  private static final Map<Integer, Poe2DataService.TreeNodeLite> TREE =
      Map.of(
          1,
          node("normal", null, false, List.of()),
          2,
          node("normal", null, true, List.of()),
          3,
          node("notable", "Deadeye", true, List.of()),
          4,
          node(
              "notable",
              "Deadeye",
              false,
              List.of(
                  new Poe2DataService.Choice(41, "Far Shot", null),
                  new Poe2DataService.Choice(42, "Point Blank", null))));

  private static Poe2DataService.TreeNodeLite node(
      String kind, String ascendancy, boolean free, List<Poe2DataService.Choice> choices) {
    return new Poe2DataService.TreeNodeLite(
        "n",
        null,
        kind,
        ascendancy,
        false,
        free,
        0,
        false,
        choices,
        List.of("+30 to Spirit"),
        List.of());
  }

  private static Poe2SavedTree tree(String nodes, String body) {
    return Poe2SavedTree.of(
        "<Tree activeSpec=\"2\"><Spec nodes=\"9\"/><Spec title=\"b\" nodes=\""
            + nodes
            + "\">"
            + body
            + "</Spec></Tree>");
  }

  @Test
  void 켜진_스펙의_퀘스트_보상만_이어_준다() {
    assertThat(tree("1,2,3", "").questRewards(TREE)).containsExactly(2);
    assertThat(tree("1,2,3", "").missingRewards(TREE)).isEmpty();
    assertThat(tree("1,3", "").missingRewards(TREE))
        .extracting(Poe2.QuestReward::id)
        .containsExactly(2);
  }

  @Test
  void 고른_효과는_새_저장_형식과_옛_선택지_노드에서_모두_읽는다() {
    var choices = TREE.get(4).choices();
    assertThat(
            tree("4", "<Overrides><VariantOverride nodeId=\"4\" effectId=\"42\"/></Overrides>")
                .choice(4, choices))
        .isEqualTo(2);
    assertThat(tree("4,42", "").choice(4, choices)).isEqualTo(2);
    assertThat(tree("4", "").choice(4, choices)).isZero();
  }

  @Test
  void 화면이_고른_것이_먼저고_모르면_첫_선택지다() {
    assertThat(tree("4,42", "").overrides(List.of(1, 4), Map.of(4, 1), TREE))
        .isEqualTo("<VariantOverride nodeId=\"4\" effectId=\"41\"/>");
    assertThat(tree("4,42", "").overrides(List.of(4), Map.of(4, 9), TREE))
        .contains("effectId=\"42\"");
    assertThat(tree("", "").overrides(List.of(4), Map.of(), TREE)).contains("effectId=\"41\"");
  }
}
