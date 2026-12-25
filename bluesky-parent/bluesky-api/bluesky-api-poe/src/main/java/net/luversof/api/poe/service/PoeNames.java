package net.luversof.api.poe.service;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/** 영문 이름 대조 — PoB 는 "Oisin\'s Oath" · "Doppelganger Guise" 처럼 발음부호를 떼고 적고, 게임 데이터에는 부호가 있다. */
public final class PoeNames {

  private PoeNames() {}

  /** 대조 키 — 발음부호 · 대소문자 무시. */
  public static String key(String name) {
    return Normalizer.normalize(name, Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "")
        .toLowerCase(Locale.ROOT)
        .trim();
  }

  /** 이름이 같은 첫 항목. 그대로 같은 것이 먼저고, 없으면 발음부호를 떼고 찾는다. */
  public static <T> Optional<T> find(Collection<T> items, Function<T, String> nameOf, String name) {
    if (name == null) {
      return Optional.empty();
    }
    Optional<T> exact =
        items.stream().filter(item -> name.equalsIgnoreCase(nameOf.apply(item))).findFirst();
    if (exact.isPresent()) {
      return exact;
    }
    boolean plain = isAscii(name);
    String key = key(name);
    return items.stream()
        .filter(item -> nameOf.apply(item) != null)
        // 둘 다 부호가 없으면 위에서 이미 갈렸다(수백 개를 매번 정규화하지 않는다)
        .filter(item -> !(plain && isAscii(nameOf.apply(item))))
        .filter(item -> key.equals(key(nameOf.apply(item))))
        .findFirst();
  }

  private static boolean isAscii(String s) {
    return s.chars().allMatch(c -> c < 128);
  }
}
