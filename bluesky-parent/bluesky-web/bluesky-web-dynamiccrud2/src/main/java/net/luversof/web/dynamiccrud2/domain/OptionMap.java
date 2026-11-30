package net.luversof.web.dynamiccrud2.domain;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * options(JSON 칸) 읽기 · 쓰기. 사람이 정하는 설정은 칸을 늘리지 않고 여기 키로 둔다(UDP-6627, 사용자 결정 11-30 - DB 가 쓰는 값만 칸).
 * 키는 각 엔티티의 접근자로만 다룬다. 모르는 키는 그대로 둔다(옛 판 · 새 판이 섞여 돌 때).
 */
final class OptionMap {

  private OptionMap() {}

  static Object get(Map<String, Object> options, String key) {
    return options == null ? null : options.get(key);
  }

  static String string(Map<String, Object> options, String key) {
    var value = get(options, key);
    return value == null ? null : value.toString();
  }

  /** JSON 이 true/false 또는 1/0 이면 그 값, 없으면 null */
  static Boolean bool(Map<String, Object> options, String key) {
    var value = get(options, key);
    if (value instanceof Boolean b) {
      return b;
    }
    return value instanceof Number n ? n.intValue() != 0 : null;
  }

  static Integer integer(Map<String, Object> options, String key) {
    return get(options, key) instanceof Number n ? n.intValue() : null;
  }

  @SuppressWarnings("unchecked")
  static Map<String, Object> map(Map<String, Object> options, String key) {
    return get(options, key) instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
  }

  /** 값을 넣은 새 맵. null · 빈 글자 · 빈 맵이면 키를 지우고, 다 비면 null(칸이 NULL 인 행과 같게) */
  static Map<String, Object> put(Map<String, Object> options, String key, Object value) {
    var map = options == null ? new LinkedHashMap<String, Object>() : new LinkedHashMap<>(options);
    if (value == null
        || (value instanceof String s && s.isBlank())
        || (value instanceof Map<?, ?> m && m.isEmpty())) {
      map.remove(key);
    } else {
      map.put(key, value);
    }
    return map.isEmpty() ? null : map;
  }
}
