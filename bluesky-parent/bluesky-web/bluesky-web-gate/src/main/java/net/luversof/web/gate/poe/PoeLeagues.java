package net.luversof.web.gate.poe;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 고유 아이템이 처음 나온 리그 이름(PoB 의 영어) → 게임 한국어. 두 게임이 같이 쓴다.
 *
 * <p>게임 표(PassiveSkills · ClientStrings · Mods 의 같은 행)에서 한국어가 확인되는 리그만 넣었다. 나머지는 지어내지 않고 영어 그대로
 * 보인다.
 */
public final class PoeLeagues {

  private static final Map<String, String> KO =
      Map.ofEntries(
          Map.entry("Heist", "강탈"),
          Map.entry("Breach", "균열"),
          Map.entry("Legion", "군단"),
          Map.entry("Incursion", "기습"),
          Map.entry("Delve", "탐광"),
          Map.entry("Bestiary", "야수 도감"),
          Map.entry("Settlers of Kalguur", "칼구르의 정착자들"),
          Map.entry("Harvest", "수확"),
          Map.entry("Ritual", "의식"),
          Map.entry("Synthesis", "결합"),
          Map.entry("Delirium", "환영"),
          Map.entry("Mirage", "신기루"),
          Map.entry("Blight", "역병"),
          Map.entry("Expedition", "탐험"),
          Map.entry("Abyss", "심연"),
          Map.entry("Allflame", "올플레임"),
          Map.entry("Betrayal", "배신"),
          Map.entry("Domination", "지배"),
          Map.entry("Ultimatum", "결전"),
          Map.entry("Harbinger", "선구자"),
          Map.entry("Necropolis", "네크로폴리스"),
          Map.entry("Torment", "고통"),
          Map.entry("Beyond", "이계"),
          Map.entry("Crucible", "도가니"),
          Map.entry("Sentinel", "파수꾼"),
          Map.entry("Talisman", "부적"),
          Map.entry("Settlers", "정착자들"),
          Map.entry("Conquerors of Wraeclast", "레이클라스트의 정복자들"),
          Map.entry("Fate of the Vaal", "바알의 운명"),
          Map.entry("Runes of Aldur", "알두르의 룬"));

  private PoeLeagues() {}

  /** 화면 언어에 맞춘 리그 이름. PoB 는 여러 리그를 쉼표로 잇는다("Heist, Delve"). */
  public static String name(String league) {
    return PoeText.isKorean() ? korean(league) : league;
  }

  static String korean(String league) {
    if (league == null) {
      return null;
    }
    return Arrays.stream(league.split(","))
        .map(String::trim)
        .map(l -> KO.getOrDefault(l, l))
        .collect(Collectors.joining(", "));
  }
}
