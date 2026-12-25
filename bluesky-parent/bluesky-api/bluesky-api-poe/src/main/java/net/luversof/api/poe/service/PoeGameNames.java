package net.luversof.api.poe.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tools.jackson.databind.json.JsonMapper;

/** 추출한 게임 표(work/tables)의 이름 짝 — PoE1 · PoE2 가 같은 모양이라 함께 쓴다. */
public final class PoeGameNames {

  private static final Logger logger = LoggerFactory.getLogger(PoeGameNames.class);

  private PoeGameNames() {}

  /**
   * 표의 (영어, 한국어) 이름 짝을 행 Id 로 맞춰 넘긴다. 표가 없으면(예전에 뽑은 데이터) 아무것도 안 넘긴다. 틀 이름('Companion: {0}')은 뺀다.
   */
  public static void forEach(
      Path dataDir, String table, String column, BiConsumer<String, String> put) {
    Path enFile = dataDir.resolve("work/tables/English/" + table + ".json");
    Path koFile = dataDir.resolve("work/tables/Korean/" + table + ".json");
    if (!Files.exists(enFile) || !Files.exists(koFile)) {
      return;
    }
    try {
      JsonMapper mapper = JsonMapper.builder().build();
      Map<String, String> koById = new HashMap<>();
      for (var r : mapper.readTree(Files.readString(koFile))) {
        koById.put(r.path("Id").asString(""), r.path(column).asString(""));
      }
      for (var r : mapper.readTree(Files.readString(enFile))) {
        String en = r.path(column).asString("");
        String ko = koById.get(r.path("Id").asString(""));
        if (!en.isBlank() && !en.contains("{") && ko != null && !ko.isBlank()) {
          put.accept(en, ko);
        }
      }
    } catch (IOException | RuntimeException e) {
      logger.info("{} 이름 표를 못 읽음 — 그 이름은 영어로 남는다: {}", table, e.toString());
    }
  }

  /**
   * poe.ninja 의 장비 · 무기 구성 이름("Rare Gloves" · "Two Handed Sword" · "Mace / Shield" · "Dual Wand")의
   * 한국어. 모르는 낱말이 있으면 null.
   *
   * @param classKo 게임 ItemClasses 의 영어 이름(복수형) → 한국어
   */
  public static String equipmentKo(String name, Map<String, String> classKo) {
    for (var rarity : Map.of("Rare ", "레어 ", "Magic ", "매직 ", "Dual ", "쌍수 ").entrySet()) {
      if (name.startsWith(rarity.getKey())) {
        String ko = itemClassKo(name.substring(rarity.getKey().length()), classKo);
        return ko == null ? null : rarity.getValue() + ko;
      }
    }
    String[] hands = name.split(" / ");
    if (hands.length == 2) {
      String main = itemClassKo(hands[0], classKo);
      String off = itemClassKo(hands[1], classKo);
      return main == null || off == null ? null : main + " / " + off;
    }
    return itemClassKo(name, classKo);
  }

  /** 대문자로 시작하는 낱말이 이어진 구간 — 게임 이름 후보("Yoke of Suffering" · "Death's Oath"). */
  private static final Pattern NAME_RUN =
      Pattern.compile("[A-Z][\\w'-]*(?:,? (?:(?:of|the|and|to|in|on|a|with|for) )*[A-Z][\\w'-]*)*");

  /** 문장 속 영문 게임 이름을 한국어로 바꾼다 — 각 구간에서 사전에 있는 가장 긴 이름부터. 모르는 말은 그대로 둔다. */
  public static String localize(String line, Map<String, String> koByName) {
    return NAME_RUN
        .matcher(line)
        .replaceAll(run -> Matcher.quoteReplacement(localizeRun(run.group(), koByName)));
  }

  private static String localizeRun(String run, Map<String, String> koByName) {
    String[] words = run.split(" ");
    StringBuilder out = new StringBuilder();
    for (int from = 0; from < words.length; ) {
      int to = words.length;
      String ko = null;
      while (to > from && ko == null) {
        String name = String.join(" ", Arrays.copyOfRange(words, from, to));
        boolean comma = name.endsWith(","); // 목록의 쉼표는 이름이 아니다
        ko = koByName.get(comma ? name.substring(0, name.length() - 1) : name);
        if (ko != null && comma) {
          ko += ",";
        }
        to--;
      }
      out.append(out.isEmpty() ? "" : " ").append(ko == null ? words[from] : ko);
      from = ko == null ? from + 1 : to + 1;
    }
    return out.toString();
  }

  private static String itemClassKo(String name, Map<String, String> classKo) {
    switch (name) {
      case "Unarmed":
        return "맨손";
      case "No Major God", "No Minor God":
        return "선택 안 함";
      case "Flask":
        return "플라스크";
      case "Staff":
        return classKo.get("Staves");
      default:
        String key = name.replace("Handed", "Hand");
        String ko = classKo.getOrDefault(key, classKo.get(key + "s"));
        if (ko != null) {
          return ko;
        }
        // "Mace / Shield" 처럼 손을 안 적은 무기 — 한손 무기다
        String oneHand = classKo.get("One Hand " + key + "s");
        return oneHand == null ? null : oneHand.replace("한손 ", "");
    }
  }
}
