package net.luversof.api.poe.poe2;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 빌드 XML 에 저장된 트리에서 "찍은 노드 번호"만으로는 알 수 없는 것 — 여러 효과 중 하나를 고르는 노드(1.0 {@code <VariantOverride>})와
 * 퀘스트 보상 노드. 트리를 갈아 끼울 때 이것을 잃으면 고른 효과와 보상(정신력 +100 …)이 통째로 빠져, 새 트리가 실제보다 나쁘게 재진다.
 *
 * @param nodes 켜진 스펙이 찍은 노드(지금 트리에 없는 옛 번호까지)
 * @param effects 노드 → 고른 효과 번호
 */
record Poe2SavedTree(Set<Integer> nodes, Map<Integer, Integer> effects) {

  private static final Pattern ACTIVE = Pattern.compile("<Tree\\b[^>]*\\bactiveSpec=\"(\\d+)\"");
  private static final Pattern SPEC = Pattern.compile("(?s)<Spec\\b([^>]*?)(?:/>|>(.*?)</Spec>)");
  private static final Pattern NODES = Pattern.compile("\\bnodes=\"([^\"]*)\"");
  private static final Pattern VARIANT = Pattern.compile("<VariantOverride\\b[^>]*>");
  private static final Pattern NODE_ID = Pattern.compile("\\bnodeId=\"(\\d+)\"");
  private static final Pattern EFFECT_ID = Pattern.compile("\\beffectId=\"(\\d+)\"");

  static Poe2SavedTree of(String xml) {
    Matcher active = ACTIVE.matcher(xml);
    int want = active.find() ? Integer.parseInt(active.group(1)) : 1;
    String attributes = "";
    String body = "";
    Matcher spec = SPEC.matcher(xml);
    for (int i = 1; i <= want && spec.find(); i++) {
      attributes = spec.group(1);
      body = spec.group(2) == null ? "" : spec.group(2);
    }
    Set<Integer> nodes = new HashSet<>();
    Matcher list = NODES.matcher(attributes);
    if (list.find()) {
      for (String s : list.group(1).split(",")) {
        if (s.trim().matches("\\d{1,9}")) {
          nodes.add(Integer.valueOf(s.trim()));
        }
      }
    }
    Map<Integer, Integer> effects = new HashMap<>();
    Matcher variant = VARIANT.matcher(body);
    while (variant.find()) {
      Matcher node = NODE_ID.matcher(variant.group());
      Matcher effect = EFFECT_ID.matcher(variant.group());
      if (node.find() && effect.find()) {
        effects.put(Integer.valueOf(node.group(1)), Integer.valueOf(effect.group(1)));
      }
    }
    return new Poe2SavedTree(nodes, effects);
  }

  /** 이 빌드가 받은 퀘스트 보상 노드. */
  Set<Integer> questRewards(Map<Integer, Poe2DataService.TreeNodeLite> tree) {
    return nodes.stream()
        .filter(id -> tree.containsKey(id) && tree.get(id).questReward())
        .collect(Collectors.toSet());
  }

  /** 이 빌드에서 켜지지 않은 퀘스트 보상 — 번호 순. */
  List<Poe2.QuestReward> missingRewards(Map<Integer, Poe2DataService.TreeNodeLite> tree) {
    Set<Integer> taken = questRewards(tree);
    return tree.entrySet().stream()
        .filter(e -> e.getValue().questReward() && !taken.contains(e.getKey()))
        .sorted(Map.Entry.comparingByKey())
        .map(e ->
            new Poe2.QuestReward(
                e.getKey(),
                e.getValue().name(),
                e.getValue().nameKo(),
                e.getValue().stats(),
                e.getValue().statsKo()))
        .toList();
  }

  /** 고른 선택지 번호(1부터, 모르면 0) — 0.x 트리는 선택지가 따로 찍는 노드였고 그 번호가 지금의 효과 번호와 같다. */
  int choice(int nodeId, List<Poe2DataService.Choice> choices) {
    Integer saved = effects.get(nodeId);
    for (int i = 0; i < choices.size(); i++) {
      int effect = choices.get(i).effectId();
      if (saved == null ? nodes.contains(effect) : saved == effect) {
        return i + 1;
      }
    }
    return 0;
  }

  /**
   * 찍은 노드 중 고르는 노드마다 {@code <VariantOverride>} — 화면이 고른 것 → 이 빌드가 고른 것 → 첫 선택지(PoB 가 처음 찍을 때와 같다).
   * 없이 넘기면 PoB 는 그 노드의 효과를 0 으로 본다.
   */
  String overrides(
      Collection<Integer> ids,
      Map<Integer, Integer> picks,
      Map<Integer, Poe2DataService.TreeNodeLite> tree) {
    StringBuilder out = new StringBuilder();
    for (Integer id : new TreeSet<>(ids)) {
      List<Poe2DataService.Choice> choices = tree.get(id).choices();
      if (choices.isEmpty()) {
        continue;
      }
      Integer picked = picks == null ? null : picks.get(id);
      int at =
          picked != null && picked >= 1 && picked <= choices.size() ? picked : choice(id, choices);
      out.append("<VariantOverride nodeId=\"")
          .append(id)
          .append("\" effectId=\"")
          .append(choices.get(Math.max(at, 1) - 1).effectId())
          .append("\"/>");
    }
    return out.toString();
  }
}
