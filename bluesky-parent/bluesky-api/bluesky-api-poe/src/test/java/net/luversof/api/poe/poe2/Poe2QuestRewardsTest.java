package net.luversof.api.poe.poe2;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class Poe2QuestRewardsTest {

  private static String build(String tree, String inputs) {
    return "<PathOfBuilding2><Tree><Spec treeVersion=\""
        + tree
        + "\" nodes=\"1\"/></Tree><Config activeConfigSet=\"1\"><ConfigSet id=\"1\">"
        + inputs
        + "</ConfigSet></Config></PathOfBuilding2>";
  }

  private static final String CHOICE =
      "<Input name=\"questInterlude 2QimahSeven Pillars\" string=\"3% increased Movement Speed\"/>";

  @Test
  void 옛_트리_빌드는_고정_보상과_고른_보상을_되살린다() {
    String out = Poe2QuestRewards.restore(build("0_5", CHOICE));

    assertThat(out)
        .contains("<CustomModifierBlock title=\"Quest Rewards\" enabled=\"true\">")
        .contains("+40 to Spirit", "+20 to maximum Life", "\">3% increased Movement Speed\n");
    assertThat(out.split("\\+30 to Spirit", -1)).hasSize(3);
    assertThat(Poe2QuestRewards.restore(out)).as("두 번 넣지 않는다").isEqualTo(out);
  }

  @Test
  void 끈_보상과_고르지_않은_보상은_넣지_않는다() {
    String out =
        Poe2QuestRewards.restore(
            build(
                "0_5",
                "<Input name=\"questAct 3Jiquani&apos;s MachinariumBlackjaw\" boolean=\"false\"/>"
                    + "<Input name=\"questAct 3Venom CryptsVenom Draught\" string=\"None\"/>"));

    assertThat(out).contains("+10% to Cold Resistance").doesNotContain("Fire Resistance", ">None");
  }

  @Test
  void 옛_사용자_옵션은_묶음으로_옮겨_잃지_않는다() {
    String out =
        Poe2QuestRewards.restore(
            build("0_5", "<Input name=\"customMods\" string=\"+7 to Strength\"/>" + CHOICE));

    assertThat(out)
        .contains("title=\"Default\" enabled=\"true\">+7 to Strength</CustomModifierBlock>")
        .doesNotContain("name=\"customMods\"");
  }

  @Test
  void 새_트리나_퀘스트_설정이_없는_빌드는_그대로다() {
    String fresh = build("1_0", CHOICE);
    String none = build("0_5", "<Input name=\"misc_buffMode\" string=\"EFFECTIVE\"/>");

    assertThat(Poe2QuestRewards.restore(fresh)).isEqualTo(fresh);
    assertThat(Poe2QuestRewards.restore(none)).isEqualTo(none);
  }
}
