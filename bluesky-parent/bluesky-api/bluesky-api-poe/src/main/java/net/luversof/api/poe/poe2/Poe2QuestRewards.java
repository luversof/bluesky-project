package net.luversof.api.poe.poe2;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 옛 PoB-PoE2 코드의 퀘스트 보상 — PoB 0.27 이 보상을 설정(Config)에서 1.0 패시브 트리의 노드로 옮기면서, 0.x 트리 빌드의 보상(정신력 +100
 * · 생명력 · 저항 …)을 말없이 버린다. 0.26 의 규칙 그대로 "Quest Rewards" 사용자 옵션 묶음으로 되살린다.
 *
 * <p>실빌드 60개 실측(12-25, 엔진 재계산 ÷ PoB 저장값의 중앙값): 정신력 0.53 → 1.00, EHP 0.81 → 1.00, 생명력 0.94 → 1.00.
 */
final class Poe2QuestRewards {

  /** 묶음 제목 — PoB 가 저장할 때 남겨 주므로 "이미 되살린 빌드" 표시도 된다. */
  private static final String TITLE = "Quest Rewards";

  /**
   * PoB 0.26 은 고정 보상을 켜진 것으로 보고, 끈 것만 {@code boolean="false"} 로 저장했다(이름 = 저장된 Input 이름, XML 표기).
   */
  private record Reward(String input, String stat) {}

  private static final List<Reward> FIXED =
      List.of(
          new Reward("questAct 1ClearfellBeira", "+10% to Cold Resistance"),
          new Reward("questAct 1FreythornKing In The Mists", "+30 to Spirit"),
          new Reward("questAct 1Ogham ManorCandlemass", "+20 to maximum Life"),
          new Reward(
              "questAct 2Spires of DesharSisters of Garukhan Shrine",
              "+10% to Lightning Resistance"),
          new Reward("questAct 3Azak BogIgnagduk", "+30 to Spirit"),
          new Reward("questAct 3Jiquani's MachinariumBlackjaw", "+10% to Fire Resistance"),
          new Reward("questAct 4Eye of HinekoraSilent Hall", "5% increased Maximum Mana"),
          new Reward("questInterlude 2Khari CrossingMolten Shrine", "5% increased maximum Life"),
          new Reward("questInterlude 3Kriar VillageLythara", "+40 to Spirit"));

  private static final Pattern TREE_VERSION =
      Pattern.compile("<Spec\\b[^>]*\\btreeVersion=\"([^\"]*)\"");
  private static final Pattern CONFIG_SET =
      Pattern.compile("(?s)(<ConfigSet\\b[^>]*(?<!/)>)(.*?)(</ConfigSet>)");
  private static final Pattern CONFIG =
      Pattern.compile("(?s)(<Config\\b[^>]*(?<!/)>)(.*?)(</Config>)");
  private static final Pattern INPUT = Pattern.compile("<Input\\b[^>]*>");
  private static final Pattern NAME = Pattern.compile("\\bname=\"([^\"]*)\"");
  private static final Pattern STRING = Pattern.compile("\\bstring=\"([^\"]*)\"");

  private Poe2QuestRewards() {}

  /** 버려질 보상을 되살린 XML — 새 트리 빌드 · 퀘스트 설정이 없는 빌드 · 이미 되살린 빌드는 그대로. */
  static String restore(String xml) {
    if (!xml.contains("name=\"quest") || xml.contains("title=\"" + TITLE + "\"")) {
      return xml;
    }
    Matcher tree = TREE_VERSION.matcher(xml);
    while (tree.find()) {
      if (!tree.group(1).startsWith("0_")) {
        return xml; // 1.0 트리는 보상이 노드로 찍혀 있다
      }
    }
    Pattern sets = xml.contains("<ConfigSet") ? CONFIG_SET : CONFIG;
    return sets.matcher(xml)
        .replaceAll(
            m -> Matcher.quoteReplacement(m.group(1) + withRewards(m.group(2)) + m.group(3)));
  }

  private static String withRewards(String inputs) {
    StringBuilder lines = new StringBuilder();
    StringBuilder custom = new StringBuilder();
    java.util.Set<String> off = new java.util.HashSet<>();
    String kept = inputs;
    Matcher m = INPUT.matcher(inputs);
    while (m.find()) {
      String tag = m.group();
      Matcher name = NAME.matcher(tag);
      if (!name.find()) {
        continue;
      }
      Matcher value = STRING.matcher(tag);
      if (name.group(1).equals("customMods") && value.find()) {
        // PoB 는 묶음이 하나라도 있으면 옛 customMods 입력을 버린다 — 같은 내용의 묶음으로 옮긴다
        custom.append(block("Default", value.group(1)));
        kept = kept.replace(tag, "");
      } else if (name.group(1).startsWith("quest")) {
        if (tag.contains("boolean=\"false\"")) {
          off.add(name.group(1).replace("&apos;", "'").replace("&#39;", "'"));
        } else if (value.find() && !value.group(1).equals("None")) {
          lines.append(value.group(1)).append('\n');
        }
      }
    }
    for (Reward r : FIXED) {
      if (!off.contains(r.input())) {
        lines.append(r.stat()).append('\n');
      }
    }
    return kept + custom + block(TITLE, lines.toString());
  }

  private static String block(String title, String text) {
    return "<CustomModifierBlock title=\""
        + title
        + "\" enabled=\"true\">"
        + text
        + "</CustomModifierBlock>";
  }
}
