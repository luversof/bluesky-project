package net.luversof.web.gate.poe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 고유 아이템 검색이 카드에 안 보이는 변형의 옵션 때문에 맞았을 때, 그 변형과 줄(두 게임 공용).
 *
 * <p>카드는 기본 변형의 옵션만 보인다 — 그대로 두면 "화염 저항" 을 찾았는데 화염 저항이 없는 카드가 까닭 없이 나온다. 맞는 규칙은 API 의
 * PoeSearchText.search 와 같다(낱말이 모두 한 줄에, 이름에 있는 낱말은 빼고).
 *
 * @param name 변형 이름(지금 언어) — 맞은 줄에 이미 들어 있으면 null
 * @param lines 맞은 줄(지금 언어)
 * @param others 같은 검색에 맞은 다른 변형 수
 */
public record PoeVariantHit(String name, List<String> lines, int others) {

  /** 변형 하나 — ko 와 en 은 같은 차례의 줄. */
  public record Variant(String name, List<String> ko, List<String> en) {}

  /** 카드에 이미 보이는 글로 맞았거나 변형도 안 맞으면 null. */
  public static PoeVariantHit find(
      String query, List<String> names, List<String> shownLines, List<Variant> variants) {
    if (query == null || norm(query).length() < 2) {
      return null;
    }
    String context = String.join("\n", names.stream().map(PoeVariantHit::norm).toList());
    if (context.contains(norm(query))) {
      return null;
    }
    List<String> words =
        Arrays.stream(query.replace((char) 0x00A0, ' ').trim().split("\\s+"))
            .map(PoeVariantHit::norm)
            .filter(w -> !context.contains(w))
            .toList();
    if (words.isEmpty() || shownLines.stream().anyMatch(l -> matches(words, l))) {
      return null;
    }
    PoeVariantHit first = null;
    int count = 0;
    for (Variant v : variants) {
      List<String> hit = hitLines(words, v);
      if (!hit.isEmpty()) {
        count++;
        first = first == null ? new PoeVariantHit(v.name(), hit, 0) : first;
      }
    }
    if (first == null) {
      return null;
    }
    // 변형 이름이 그 옵션 줄 자체인 고유가 많다 — 같은 글을 두 번 보이지 않는다
    String name = norm(first.name());
    boolean repeated = first.lines().stream().anyMatch(l -> norm(l).contains(name));
    return new PoeVariantHit(repeated ? null : first.name(), first.lines(), count - 1);
  }

  private static List<String> hitLines(List<String> words, Variant v) {
    List<String> ko = v.ko() == null ? List.of() : v.ko();
    List<String> en = v.en() == null ? List.of() : v.en();
    List<String> shown = PoeText.lines(ko, en);
    List<String> out = new ArrayList<>();
    for (List<String> side : List.of(ko, en)) {
      for (int i = 0; i < side.size(); i++) {
        if (matches(words, side.get(i))) {
          String line = side.size() == shown.size() ? shown.get(i) : side.get(i);
          if (!out.contains(line)) {
            out.add(line);
          }
        }
      }
    }
    return out;
  }

  private static boolean matches(List<String> words, String line) {
    String n = norm(line);
    return words.stream().allMatch(n::contains);
  }

  private static String norm(String s) {
    return Objects.toString(s, "").toLowerCase(Locale.ROOT).replaceAll("[\\s\\u00A0]+", "");
  }
}
