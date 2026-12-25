package net.luversof.api.poe.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 게임 표 이름 짝과 poe.ninja 장비 · 무기 구성 이름의 한국어. */
class PoeGameNamesTest {

  private static final Map<String, String> CLASSES =
      Map.of(
          "Gloves", "장갑",
          "Shields", "방패",
          "Staves", "지팡이",
          "Wands", "마법봉",
          "One Hand Maces", "한손 철퇴",
          "Two Hand Swords", "양손 검");

  @Test
  void equipmentNamesUseTheGameItemClassNames() {
    assertThat(PoeGameNames.equipmentKo("Rare Gloves", CLASSES)).isEqualTo("레어 장갑");
    assertThat(PoeGameNames.equipmentKo("Magic Flask", CLASSES)).isEqualTo("매직 플라스크");
    assertThat(PoeGameNames.equipmentKo("Rare Staff", CLASSES)).isEqualTo("레어 지팡이");
    assertThat(PoeGameNames.equipmentKo("Two Handed Sword", CLASSES)).isEqualTo("양손 검");
    assertThat(PoeGameNames.equipmentKo("Mace / Shield", CLASSES)).isEqualTo("철퇴 / 방패");
    assertThat(PoeGameNames.equipmentKo("Dual Wand", CLASSES)).isEqualTo("쌍수 마법봉");
    assertThat(PoeGameNames.equipmentKo("Unarmed", CLASSES)).isEqualTo("맨손");
    assertThat(PoeGameNames.equipmentKo("Headhunter", CLASSES)).isNull();
    assertThat(PoeGameNames.equipmentKo("Mace / Unknown", CLASSES)).isNull();
  }

  @Test
  void logLinesKeepUnknownWordsAndPreferTheLongestName() {
    Map<String, String> names =
        Map.of(
            "Haste", "가속",
            "Herald of Ash", "재의 전령",
            "Herald", "전령",
            "Death's Oath", "죽음의 서약",
            "Titan Greaves", "거신 각반");
    assertThat(PoeGameNames.localize("오라 채택: Herald of Ash → 864,931", names))
        .isEqualTo("오라 채택: 재의 전령 → 864,931");
    assertThat(PoeGameNames.localize("장화 = 레어 Titan Greaves, Haste|Death's Oath · EHP 1", names))
        .isEqualTo("장화 = 레어 거신 각반, 가속|죽음의 서약 · EHP 1");
    assertThat(PoeGameNames.localize("Molten Herald $1", names)).isEqualTo("Molten 전령 $1");
  }

  @Test
  void tableNamesPairByIdAndSkipTemplates(@TempDir Path dir) throws Exception {
    write(
        dir,
        "English",
        "[{'Id':'a','Name':'Alpha'},{'Id':'b','Name':'Beta: {0}'},{'Id':'c','Name':'Gamma'}]");
    write(
        dir, "Korean", "[{'Id':'c','Name':''},{'Id':'b','Name':'베타: {0}'},{'Id':'a','Name':'알파'}]");
    Map<String, String> out = new HashMap<>();
    PoeGameNames.forEach(dir, "Names", "Name", out::put);
    PoeGameNames.forEach(dir, "Missing", "Name", out::put);
    assertThat(out).containsExactly(Map.entry("Alpha", "알파"));
  }

  private static void write(Path dir, String language, String json) throws Exception {
    Path tables = Files.createDirectories(dir.resolve("work/tables/" + language));
    Files.writeString(tables.resolve("Names.json"), json.replace('\'', '"'));
  }
}
