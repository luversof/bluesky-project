package net.luversof.api.poe.service;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;

/**
 * 임포트한 빌드의 영문 모드 라인 → 한국어. 모드 풀 · 게임 문장표 · 고유 데이터의 영/한 짝으로 사전({@link StatLineDictionary})을 만든다. 못
 * 찾으면 영문 그대로.
 */
@Service
public class PoeModTranslateService {

  private static final Logger logger = LoggerFactory.getLogger(PoeModTranslateService.class);
  private static final String CLUSTER_GRANT_EN = "Added Small Passive Skills grant: ";
  private static final String CLUSTER_GRANT_KO = "추가된 소형 패시브 스킬 효과: ";

  private final PoeModPoolDataService poeModPoolDataService;
  private final PoeModDataService poeModDataService;
  private volatile StatLineDictionary dictionary = new StatLineDictionary();
  // 스킬 · 보조 젬 영문 이름 → 한국어("Grants Level 20 X Skill" 처럼 이름이 자리인 줄)
  private volatile Map<String, String> skillNames = Map.of();
  // 정규화 en → 리마인더 Id(전체 풀 mods.json 의 tier.rem, 10-04 C131) — 빌드 화면 레어 아이템 툴팁의 회색 부연
  private volatile Map<String, List<String>> reminderIds = Map.of();

  private final PoeTreeGraphService poeTreeGraphService;
  private final PoeUniqueDataService poeUniqueDataService;
  private final PoeGemDataService poeGemDataService;
  private final Path dataDir;

  public PoeModTranslateService(
      PoeModPoolDataService poeModPoolDataService,
      PoeModDataService poeModDataService,
      PoeTreeGraphService poeTreeGraphService,
      PoeUniqueDataService poeUniqueDataService,
      PoeGemDataService poeGemDataService,
      @Value("${poe.data-dir:${user.home}/.poe-gamedata/poe1}") String dataDir) {
    this.poeUniqueDataService = poeUniqueDataService;
    this.poeGemDataService = poeGemDataService;
    this.dataDir = Path.of(dataDir);
    this.poeModPoolDataService = poeModPoolDataService;
    this.poeModDataService = poeModDataService;
    this.poeTreeGraphService = poeTreeGraphService;
  }

  // "Allocates 주요 스킬"(성유 목걸이 등) — 이름이 바뀌는 자리라 § 사전으로 못 옮긴다. 게임 문구는 "X 할당"(고유 데이터 · 금단 줄과 같은 어순,
  // 10-04
  // C135)
  private static final Pattern ALLOCATES = Pattern.compile("^Allocates (\\D.*)$");
  // PoB 아이템 텍스트의 주얼 머리줄 — 문구는 게임 ClientStrings JewelItemLimit · JewelRadiusLabel · JewelRadius*
  private static final Map<String, String> JEWEL_RADIUS =
      Map.of(
          "Small", "작게",
          "Medium", "중간",
          "Large", "대형",
          "Very Large", "매우 넓은 반경",
          "Massive", "거대한 반경",
          "Variable", "변수");
  private static final Pattern LIMITED = Pattern.compile("^Limited to: (\\d+)( Historic)?$");
  // 이름이 자리인 문장 — 게임 문장표 "장착된 젬에 {0}레벨 {1} 보조 효과 적용", 고유 "20레벨 X 부여"
  private static final Pattern SUPPORTED =
      Pattern.compile("^Socketed Gems are Supported by Level (\\d+) (.+)$");
  private static final Pattern GRANTS = Pattern.compile("^Grants Level (\\d+) (.+?)(?: Skill)?$");
  // PoB 가 아직 옛 문구로 적는 줄 → 지금 게임의 한국어(PlayerItemRarity)
  private static final String[][] LEGACY = {
    {"30% increased Rarity of Items found", "아이템 희귀도 +30%"},
    {"30% reduced Rarity of Items found", "아이템 희귀도 -30%"},
    {"30% increased Rarity of Items found during Effect", "효과를 받는 동안 아이템 희귀도 +30%"},
  };

  /** 이름 · 머리줄처럼 문장 사전으로 못 옮기는 줄. 모르면 null. */
  private String special(String line) {
    Matcher limited = LIMITED.matcher(line);
    if (limited.matches()) {
      return "중복 사용 제한: " + limited.group(1) + (limited.group(2) != null ? " 역사적인 순간" : "");
    }
    if (line.startsWith("Radius: ")) {
      String radius = JEWEL_RADIUS.get(line.substring("Radius: ".length()));
      return radius == null ? null : "적용 반경: " + radius;
    }
    Matcher supported = SUPPORTED.matcher(line);
    if (supported.matches()) {
      String name = skillNames.get(supported.group(2) + " Support");
      return name == null ? null : "장착된 젬에 " + supported.group(1) + "레벨 " + name + " 효과 적용";
    }
    Matcher grants = GRANTS.matcher(line);
    if (grants.matches()) {
      String name = skillNames.get(grants.group(2));
      return name == null ? null : grants.group(1) + "레벨 " + name + " 부여";
    }
    return allocates(line);
  }

  private String allocates(String enLine) {
    Matcher m = ALLOCATES.matcher(enLine);
    if (!m.matches() || !poeTreeGraphService.hasData()) {
      return null;
    }
    String name = m.group(1);
    for (PoeTreeGraphService.TreeNode n : poeTreeGraphService.allNodes()) {
      if (name.equalsIgnoreCase(n.name()) && n.nameKo() != null && !n.nameKo().isBlank()) {
        return n.nameKo() + " 할당";
      }
    }
    return null;
  }

  @PostConstruct
  public void build() {
    StatLineDictionary map = new StatLineDictionary();
    Map<String, List<String>> remMap = new HashMap<>();
    // ① 큐레이션 풀(mod-pool.json) 먼저 — putIfAbsent 라 먼저 넣은 쪽이 이긴다. 검증된 번역을 유지한다.
    if (poeModPoolDataService.hasData()) {
      for (PoeModPoolDataService.ModFamily family : poeModPoolDataService.families()) {
        for (PoeModPoolDataService.ModTier tier : family.tiers()) {
          registerPairs(map, tier.en(), tier.ko());
        }
      }
    }
    int curated = map.size();
    // ② 전체 풀(mods.json)로 빈 자리를 채운다. 큐레이션 풀은 시뮬 후보만 담고 있어 플라스크·주얼 등
    //    거기 없는 모드는 임포트한 빌드에서 영문으로 남았다(실측: 매직 플라스크 모드 2줄 전부 영문).
    if (poeModDataService.hasData()) {
      for (PoeModDataService.ModFamily family : poeModDataService.allFamilies()) {
        for (PoeModDataService.ModTier tier : family.tiers()) {
          registerPairs(map, tier.en(), tier.ko());
          // 최소롤 표기도 같은 문장이라 사전에 넣어두면 롤 값이 낮은 줄까지 잡힌다
          registerPairs(map, tier.enMin(), tier.koMin());
          registerReminders(remMap, tier.en(), tier.rem());
          registerReminders(remMap, tier.enMin(), tier.rem());
        }
      }
      // ③ 풀 밖 옵션(플라스크 · 작업대 · 엘드리치 …) — 맨 마지막(putIfAbsent 라 위 번역이 이긴다, 10-04 C135)
      for (PoeModDataService.ExtraPair pair : poeModDataService.extraPairs()) {
        registerPairs(map, pair.en(), pair.ko());
        registerPairs(map, pair.enMin(), pair.koMin());
        registerReminders(remMap, pair.en(), pair.rem());
        registerReminders(remMap, pair.enMin(), pair.rem());
      }
    }
    // ④ 게임 문장표 전체(팅크 · 군 주얼 · 고유 전용 …) ⑤ 고유 데이터(문장표에 이름 자리로만 있는 줄 — "영원한 제국의 지배를 받음")
    map.addFile(dataDir.resolve("stat-lines.json"));
    for (PoeUniqueItem unique : poeUniqueDataService.search(null, null, null)) {
      registerUniqueLines(map, unique.implicits(), unique.implicitsKo());
      registerUniqueLines(map, unique.explicits(), unique.explicitsKo());
      if (unique.variants() != null) {
        for (PoeUniqueVariant variant : unique.variants()) {
          registerUniqueLines(map, variant.implicits(), variant.implicitsKo());
          registerUniqueLines(map, variant.explicits(), variant.explicitsKo());
        }
      }
    }
    for (String[] legacy : LEGACY) {
      map.add(legacy[0], legacy[1]);
    }
    Map<String, String> names = new HashMap<>();
    PoeGameNames.forEach(dataDir, "ActiveSkills", "DisplayedName", names::putIfAbsent);
    for (PoeGem gem : poeGemDataService.search(null, null, null, null)) {
      if (gem.nameKo() != null) {
        names.putIfAbsent(gem.name(), gem.nameKo());
      }
    }
    this.skillNames = Map.copyOf(names);
    this.dictionary = map;
    this.reminderIds = Map.copyOf(remMap);
    logger.info(
        "PoE 모드 번역 사전 구축: {}개 (큐레이션 {} + 전체 풀 보강 {})", map.size(), curated, map.size() - curated);
  }

  private static void registerUniqueLines(
      StatLineDictionary map, List<String> en, List<String> ko) {
    if (en == null || ko == null || en.size() != ko.size()) {
      return;
    }
    for (int i = 0; i < en.size(); i++) {
      map.addIfSameNumbers(en.get(i), ko.get(i));
    }
  }

  private void registerReminders(
      Map<String, List<String>> remMap, List<String> en, List<List<String>> rem) {
    if (en == null || rem == null) {
      return;
    }
    for (int i = 0; i < en.size() && i < rem.size(); i++) {
      if (en.get(i) == null || rem.get(i) == null || rem.get(i).isEmpty()) {
        continue;
      }
      remMap.putIfAbsent(StatLineDictionary.key(en.get(i)), List.copyOf(rem.get(i)));
    }
  }

  /** 영문 모드 라인의 인게임 리마인더(회색 부연) 문구 — 없으면 빈 목록(10-04 C131). */
  public List<PoeReminderText> reminders(String enLine) {
    if (enLine == null || enLine.isBlank() || reminderIds.isEmpty()) {
      return List.of();
    }
    List<String> ids = reminderIds.get(StatLineDictionary.key(enLine));
    if (ids == null) {
      return List.of();
    }
    Map<String, PoeReminderText> text = poeModDataService.reminderText();
    return ids.stream().map(text::get).filter(java.util.Objects::nonNull).toList();
  }

  private void registerPairs(StatLineDictionary map, List<String> en, List<String> ko) {
    if (en == null || ko == null) {
      return;
    }
    for (int i = 0; i < en.size() && i < ko.size(); i++) {
      map.add(en.get(i), ko.get(i));
    }
  }

  /** 영문 모드 라인 → 한국어 (실패 시 원문 반환) */
  public String translate(String enLine) {
    String ko = translateOrNull(enLine);
    return ko == null ? enLine : ko;
  }

  private String translateOrNull(String enLine) {
    if (enLine == null || enLine.isBlank()) {
      return null;
    }
    // 스킬 군 주얼 인챈트 "Added Small Passive Skills grant: X" — 게임 틀 ClientStrings
    // StatDescripotionTreeExpansionJewelGrantedSmallStat
    // "추가된 소형 패시브 스킬 효과: {0}" 에 X 번역을 넣는다(10-29 R8 — 트리 주얼을 장비 목록에 넣자 영어 줄 254개가 드러났다)
    if (enLine.startsWith(CLUSTER_GRANT_EN)) {
      String inner = translateOrNull(enLine.substring(CLUSTER_GRANT_EN.length()));
      return inner == null ? null : CLUSTER_GRANT_KO + inner;
    }
    String ko = dictionary.translate(enLine);
    return ko != null ? ko : special(enLine);
  }

  public List<String> translate(List<String> enLines) {
    return enLines == null
        ? null
        : StatLineDictionary.translateLines(enLines, this::translateOrNull);
  }
}
