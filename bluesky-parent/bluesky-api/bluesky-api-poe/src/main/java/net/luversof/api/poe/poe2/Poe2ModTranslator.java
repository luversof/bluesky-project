package net.luversof.api.poe.poe2;

import java.nio.file.Path;
import java.util.List;

import net.luversof.api.poe.service.StatLineDictionary;

/**
 * PoE2 영문 옵션 줄 → 한국어 (빌드 요약의 희귀·마법 장비 옵션). PoE1 PoeModTranslateService 와 같은 방식: 데이터에 이미 있는 영/한 쌍(옵션
 * 풀 등급·고유 옵션·증강물 효과·베이스 암시)을 {@link StatLineDictionary} 에 넣는다. 못 찾으면 null(화면은 영문 유지).
 */
public final class Poe2ModTranslator {

  // 반경 주얼 "… in Radius also grant X" — 게임 틀 ClientStrings ModStatJewelAddToNotable ·
  // ModStatJewelAddToSmall(10-30 R9 후속 —
  //   트리 주얼을 장비 목록에 넣자 시간을 잃은 주얼 줄 200여 개가 영어로 드러났다). 사전에 통째로 있는 줄(투사체 속도 등)이 먼저다
  private static final String[][] RADIUS_GRANT = {
    {"Notable Passive Skills in Radius also grant ", "반경 내 주요 패시브 스킬이 {0}도 부여"},
    {"Small Passive Skills in Radius also grant ", "반경 내 소형 패시브 스킬이 {0}도 부여"},
  };
  private final StatLineDictionary dictionary = new StatLineDictionary();

  private Poe2ModTranslator() {}

  /** 영/한 줄 목록 쌍들로 사전을 만든다(먼저 넣은 쌍이 이긴다 — 옵션 풀을 먼저 넘길 것). 게임 문장표가 남은 줄을 채운다. */
  public static Poe2ModTranslator of(List<List<String>[]> pairs, Path statLines) {
    Poe2ModTranslator translator = of(pairs);
    translator.dictionary.addFile(statLines);
    return translator;
  }

  static Poe2ModTranslator of(List<List<String>[]> pairs) {
    Poe2ModTranslator translator = new Poe2ModTranslator();
    for (List<String>[] pair : pairs) {
      List<String> en = pair[0];
      List<String> ko = pair[1];
      if (en == null || ko == null) {
        continue;
      }
      for (int i = 0; i < en.size() && i < ko.size(); i++) {
        translator.dictionary.add(en.get(i), ko.get(i));
      }
    }
    return translator;
  }

  public int size() {
    return dictionary.size();
  }

  /** 영문 한 줄 → 한국어(못 찾으면 null). */
  public String translate(String en) {
    if (en == null || en.isBlank()) {
      return null;
    }
    String ko = dictionary.translate(en);
    if (ko != null) {
      return ko;
    }
    for (String[] grant : RADIUS_GRANT) {
      if (en.startsWith(grant[0])) {
        String inner = translate(en.substring(grant[0].length()));
        return inner == null ? null : grant[1].replace("{0}", inner);
      }
    }
    return null;
  }

  /** 숫자를 비운 찾기 열쇠. */
  static String template(String s) {
    return StatLineDictionary.key(s);
  }
}
