package net.luversof.api.poe.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * PoE1 목록 검색어 비교(10-02 C23) — PoE2({@code Poe2DataService.norm})와 같은 규칙: 대소문자 · 공백 무시 부분 일치.
 *
 * <p>PoE1 은 공백을 그대로 비교해 "가시나무갑옷" 이 "가시나무 갑옷" 을 못 찾았다(PoE2 는 찾음). 한국어 이름은 띄어쓰기가 사람마다 달라 공백을 빼고 맞댄다.
 */
public final class PoeSearchText {

  private PoeSearchText() {}

  /** 검색어 정규화 — 비었거나 공백뿐이면 null(= 거르지 않음). */
  public static String query(String raw) {
    String normalized = norm(raw);
    return normalized.isEmpty() ? null : normalized;
  }

  /** 정규화한 검색어가 이름 중 하나에 들어 있는가(검색어가 null 이면 늘 참). */
  public static boolean matches(String normalizedQuery, String... names) {
    if (normalizedQuery == null) {
      return true;
    }
    for (String name : names) {
      if (name != null && norm(name).contains(normalizedQuery)) {
        return true;
      }
    }
    return false;
  }

  /**
   * 검색 대상 글(null 은 무시한다).
   *
   * @param names 이름들 — 검색어 전체가 들어 있으면 앞에 나온다
   * @param context 분류처럼 이름은 아니지만 줄마다 함께 볼 글
   * @param lines 옵션 · 태그 · 설명 줄
   */
  public record Text(List<String> names, List<String> context, List<String> lines) {}

  /**
   * 목록 검색(두 게임 공용) — 이름이 맞는 것 먼저, 그다음 옵션이 맞는 것.
   *
   * <p>옵션은 띄어 쓴 낱말이 모두 <b>한 줄</b> 안에 있어야 맞다("화염 저항" 이 "화염 피해" 와 "냉기 저항" 을 가진 아이템에 걸리지 않게). 이름 · 분류에
   * 있는 낱말은 줄에 없어도 된다("장화 이동 속도"). 한 글자 검색어는 거의 모든 줄에 걸려 이름과 분류에서만 찾는다. 빈 검색어면 전부.
   */
  public static <T> List<T> search(Stream<T> items, String raw, Function<T, Text> textOf) {
    String whole = query(raw);
    if (whole == null) {
      return items.toList();
    }
    List<String> words =
        Arrays.stream(raw.replace((char) 0x00A0, ' ').trim().split("\\s+"))
            .map(PoeSearchText::norm)
            .toList();
    List<T> byName = new ArrayList<>();
    List<T> byText = new ArrayList<>();
    items.forEach(item -> {
      Text text = textOf.apply(item);
      if (matches(whole, text.names().toArray(String[]::new))) {
        byName.add(item);
      } else if (matchesWords(words, whole.length() > 1, text)) {
        byText.add(item);
      }
    });
    byName.addAll(byText);
    return byName;
  }

  private static boolean matchesWords(List<String> words, boolean withLines, Text text) {
    String context =
        Stream.concat(text.names().stream(), text.context().stream())
            .filter(Objects::nonNull)
            .map(PoeSearchText::norm)
            .reduce("", (a, b) -> a + "\n" + b);
    List<String> rest = words.stream().filter(w -> !context.contains(w)).toList();
    if (rest.isEmpty()) {
      return true;
    }
    return withLines
        && text.lines().stream()
            .filter(Objects::nonNull)
            .map(PoeSearchText::norm)
            .anyMatch(line -> rest.stream().allMatch(line::contains));
  }

  /** null 목록도 받아 하나로 잇는다. */
  @SafeVarargs
  public static List<String> join(List<String>... parts) {
    return Arrays.stream(parts).filter(Objects::nonNull).flatMap(List::stream).toList();
  }

  /** 태그처럼 짧은 낱말들을 한 줄로 — "화염 투사체" 가 두 태그를 함께 가진 젬을 찾게. */
  public static String oneLine(List<String> words) {
    return words == null ? null : String.join(" ", words);
  }

  /** 소문자 + 모든 공백 문자 제거. */
  static String norm(String text) {
    if (text == null) {
      return "";
    }
    String lower = text.toLowerCase(Locale.ROOT);
    StringBuilder out = new StringBuilder(lower.length());
    for (int i = 0; i < lower.length(); i++) {
      char c = lower.charAt(i);
      if (!Character.isWhitespace(c) && c != (char) 0x00A0) {
        out.append(c);
      }
    }
    return out.toString();
  }
}
