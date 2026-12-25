package net.luversof.api.poe.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tools.jackson.databind.json.JsonMapper;

/**
 * 영문 옵션 줄 → 한국어 사전(PoE1 · PoE2 공용). 숫자(와 "(20-30)" 범위)를 자리로 비워 찾고, 실제 숫자를 한국어 틀의 제자리에 넣는다.
 *
 * <p>자리는 <b>순서가 아니라 값</b>으로 맞춘다. 한국어는 "힘 100당 피해 3% 증가" 처럼 순서가 뒤집혀서, 순서대로 넣으면 "힘 3당 피해 100% 증가" 가
 * 된다(2026-12-25, 실빌드의 숫자 둘 이상인 줄 402개 중 113개가 틀렸다). 값이 같아 가릴 수 없는 줄("5% per 5")은 나중에 온 확실한 짝이 밀어낸다.
 */
public final class StatLineDictionary {

  private static final Logger logger = LoggerFactory.getLogger(StatLineDictionary.class);

  private static final String NUM = "-?\\d+(?:\\.\\d+)?";
  private static final Pattern NUMBER = Pattern.compile(NUM);
  private static final Pattern VALUE =
      Pattern.compile(
          "\\(\\s*("
              + NUM
              + ")\\s*[-~]\\s*("
              + NUM
              + ")\\s*\\)|("
              + NUM
              + ")~("
              + NUM
              + ")|"
              + NUM);
  private static final char SLOT = '§';
  // 한국어 틀의 자리 = 사용자 영역 글자 하나(SLOT_BASE + 영문 숫자 번호)
  private static final char SLOT_BASE = '\uE000';

  private record Entry(String ko, boolean certain) {}

  /** 줄에 나온 값 하나 — key = 비교용("20-30" · "7"), start/end = 줄에서의 자리, inRange = "3~5" 의 한 부분인가. */
  private record Value(String key, int start, int end, boolean inRange) {}

  private final Map<String, Entry> entries = new HashMap<>();

  public int size() {
    return entries.size();
  }

  /** 영/한 한 쌍. 먼저 넣은 쌍이 이긴다. 숫자를 맞출 수 없으면 넣지 않는다. */
  public void add(String en, String ko) {
    add(en, ko, false);
  }

  /** 숫자가 양쪽에서 똑같을 때만 넣는다 — 줄바꿈 자리가 서로 다른 여러 줄 문장이 엉뚱한 반쪽과 짝지어지지 않게. */
  public void addIfSameNumbers(String en, String ko) {
    add(en, ko, true);
  }

  private void add(String en, String ko, boolean strict) {
    if (en == null || ko == null || en.isBlank() || ko.isBlank() || en.equals(ko)) {
      return;
    }
    List<Value> enValues = values(en, null);
    List<Value> koValues = values(ko, enValues);
    int[] slotOf = new int[koValues.size()];
    boolean[] used = new boolean[enValues.size()];
    List<Integer> koLeft = new ArrayList<>();
    for (int k = 0; k < slotOf.length; k++) {
      slotOf[k] = -1;
      for (int e = 0; e < used.length; e++) {
        if (!used[e] && enValues.get(e).key().equals(koValues.get(k).key())) {
          used[e] = true;
          slotOf[k] = e;
          break;
        }
      }
      if (slotOf[k] < 0) {
        koLeft.add(k);
      }
    }
    List<Integer> enLeft = new ArrayList<>();
    for (int e = 0; e < used.length; e++) {
      if (!used[e]) {
        enLeft.add(e);
      }
    }
    if (strict && !(enLeft.isEmpty() && koLeft.isEmpty())) {
      return;
    }
    if (enLeft.isEmpty()) {
      // 굴림 범위는 글자 그대로의 숫자일 수 없다 — 여러 줄 문장의 다른 반쪽이다
      if (koLeft.stream().anyMatch(k -> koValues.get(k).inRange())) {
        return;
      }
    } else {
      if (enLeft.size() != koLeft.size()) {
        return;
      }
      for (int i = 0; i < enLeft.size(); i++) {
        slotOf[koLeft.get(i)] = enLeft.get(i);
      }
    }
    // 남은 한국어 숫자("1초마다" · "최근 4초 이내")는 글자 그대로 둔다
    StringBuilder template = new StringBuilder();
    int at = 0;
    for (int k = 0; k < slotOf.length; k++) {
      Value v = koValues.get(k);
      template.append(ko, at, v.start());
      template.append(
          slotOf[k] < 0
              ? ko.substring(v.start(), v.end())
              : String.valueOf((char) (SLOT_BASE + slotOf[k])));
      at = v.end();
    }
    template.append(ko.substring(at));
    Entry entry =
        new Entry(
            template.toString(),
            enLeft.size() <= 1 && distinct(enValues) && sameCount(enValues, koValues));
    entries.merge(key(en), entry, (old, now) -> !old.certain() && now.certain() ? now : old);
  }

  /** 영문 한 줄 → 한국어. 사전에 없으면 null. */
  public String translate(String en) {
    if (en == null || en.isBlank()) {
      return null;
    }
    Entry entry = entries.get(key(en));
    if (entry == null) {
      return null;
    }
    List<Value> values = values(en, null);
    StringBuilder out = new StringBuilder();
    for (char c : entry.ko().toCharArray()) {
      int slot = c - SLOT_BASE;
      if (slot >= 0 && slot < values.size()) {
        out.append(en, values.get(slot).start(), values.get(slot).end());
      } else {
        out.append(c);
      }
    }
    return out.toString();
  }

  /**
   * 여러 줄 — PoB 는 긴 옵션 하나를 두세 줄로 쪼개 적어서, 한 줄로 못 찾으면 다음 줄과 합쳐 다시 찾는다. 맞으면 첫 줄에 한국어 · 나머지는 빈 문자열(길이 ·
   * 순서 유지 — 줄별 종류 · 부연과 맞춘다).
   *
   * @param translate 한 줄 번역(모르면 null). 끝내 모르는 줄은 영문 그대로 남는다
   */
  public static List<String> translateLines(List<String> en, UnaryOperator<String> translate) {
    List<String> out = new ArrayList<>(en.size());
    while (out.size() < en.size()) {
      int from = out.size();
      String ko = null;
      int width = 1;
      for (; width <= 3 && from + width <= en.size(); width++) {
        ko = translate.apply(String.join(" ", en.subList(from, from + width)));
        if (ko != null) {
          break;
        }
      }
      out.add(ko != null ? ko : en.get(from));
      for (int k = 1; ko != null && k < width; k++) {
        out.add("");
      }
    }
    return out;
  }

  /** 숫자를 자리로 비운 찾기 열쇠(대소문자 무시). */
  public static String key(String line) {
    return VALUE.matcher(line.trim()).replaceAll(String.valueOf(SLOT)).toLowerCase(Locale.ROOT);
  }

  private static final JsonMapper JSON = JsonMapper.builder().build();

  /** 게임의 옵션 문장 짝 파일 — {"lines": [[영문, 한국어], …]}(tools 의 parse-stat-lines). */
  private record StatLines(List<List<String>> lines) {}

  /** 게임 문장표(stat-lines.json)를 더한다. 파일이 없으면(예전에 뽑은 데이터) 그대로 둔다. */
  public void addFile(Path file) {
    if (!Files.exists(file)) {
      logger.info("옵션 문장표 없음: {} — 데이터 갱신을 실행하면 생긴다", file);
      return;
    }
    try {
      for (List<String> pair : JSON.readValue(Files.readString(file), StatLines.class).lines()) {
        add(pair.get(0), pair.get(1));
      }
    } catch (IOException | RuntimeException e) {
      logger.warn("옵션 문장표 로드 실패: {}", file, e);
    }
  }

  /**
   * 줄의 값들. 한국어 줄(against != null)의 "3~5" · "(3~5)" 는 영문에 같은 범위가 있을 때만 하나로 보고, 아니면("3 to 5") 두 값이다.
   */
  private static List<Value> values(String line, List<Value> against) {
    List<Value> out = new ArrayList<>();
    Matcher m = VALUE.matcher(line);
    while (m.find()) {
      String low = m.group(1) != null ? m.group(1) : m.group(3);
      if (low == null) {
        out.add(new Value(m.group(), m.start(), m.end(), false));
        continue;
      }
      String range = low + "-" + (m.group(2) != null ? m.group(2) : m.group(4));
      if (against == null || against.stream().anyMatch(v -> v.key().equals(range))) {
        out.add(new Value(range, m.start(), m.end(), true));
        continue;
      }
      Matcher n = NUMBER.matcher(line).region(m.start(), m.end());
      while (n.find()) {
        out.add(new Value(n.group(), n.start(), n.end(), true));
      }
    }
    return out;
  }

  private static boolean distinct(List<Value> values) {
    return new HashSet<>(values.stream().map(Value::key).toList()).size() == values.size();
  }

  /** 영문 값이 한국어에 더 많이 나오면("1초마다 생명력 1 재생") 어느 쪽이 그 값인지 모른다. */
  private static boolean sameCount(List<Value> en, List<Value> ko) {
    return en.stream().allMatch(e -> ko.stream().filter(k -> k.key().equals(e.key())).count() <= 1);
  }
}
