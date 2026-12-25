package net.luversof.api.poe.service;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.json.JsonMapper;

/**
 * PoE 일반(베이스) 아이템 검색 서비스. 데이터는 {@code ~/.poe-gamedata/poe1/base-items.json}(파생 산출물, git 미관리)에서
 * 로드한다.
 */
@Service
public class PoeBaseItemDataService {

  private static final Logger logger = LoggerFactory.getLogger(PoeBaseItemDataService.class);

  private record PoeBaseItemData(String patch, List<PoeBaseItem> items) {}

  /**
   * 그룹 칩 UI용 — 한 아이템 종류(key=id, ko=한국어, slot=고유 카테고리와 공유하는 정규 슬롯 토큰). slot 은 탭 전환(일반↔고유) 시 필터 유지를
   * 위한 공통 키 — 예: One/Two Hand Sword 모두 slot="sword".
   */
  public record ClassEntry(String key, String ko, String slot, String en) {}

  /** 아이템 종류 그룹(key=그룹 id, 라벨은 게이트가 메시지로 해석) */
  public record ClassGroup(String key, List<ClassEntry> classes) {}

  /** 큐레이션: PoB 아이템 필터 분류 (그룹 → 소속 itemClass 표시 순서). 데이터에 없는 클래스는 자동 제외. */
  private static final List<Map.Entry<String, List<String>>> CLASS_GROUPS =
      List.of(
          Map.entry(
              "oneHand",
              List.of(
                  "Claw",
                  "Dagger",
                  "Rune Dagger",
                  "Wand",
                  "One Hand Sword",
                  "Thrusting One Hand Sword",
                  "One Hand Axe",
                  "One Hand Mace",
                  "Sceptre")),
          Map.entry(
              "twoHand",
              List.of(
                  "Bow", "Staff", "Warstaff", "Two Hand Sword", "Two Hand Axe", "Two Hand Mace")),
          Map.entry("offhand", List.of("Quiver", "Shield")),
          Map.entry("armour", List.of("Helmet", "Body Armour", "Gloves", "Boots")),
          Map.entry("jewellery", List.of("Amulet", "Ring", "Belt")),
          Map.entry("flask", List.of("LifeFlask", "ManaFlask", "HybridFlask", "UtilityFlask")),
          Map.entry("jewel", List.of("Jewel", "AbyssJewel")));

  /** itemClass → 정규 슬롯 토큰(고유 category 와 공유). 탭 전환 시 필터 유지용. 미지정 클래스는 자기 자신을 슬롯으로. */
  private static final Map<String, String> CLASS_SLOT =
      Map.ofEntries(
          Map.entry("Claw", "claw"),
          Map.entry("Dagger", "dagger"),
          Map.entry("Rune Dagger", "dagger"),
          Map.entry("Wand", "wand"),
          Map.entry("One Hand Sword", "sword"),
          Map.entry("Thrusting One Hand Sword", "sword"),
          Map.entry("Two Hand Sword", "sword"),
          Map.entry("One Hand Axe", "axe"),
          Map.entry("Two Hand Axe", "axe"),
          Map.entry("One Hand Mace", "mace"),
          Map.entry("Two Hand Mace", "mace"),
          Map.entry("Sceptre", "sceptre"),
          Map.entry("Bow", "bow"),
          Map.entry("Staff", "staff"),
          Map.entry("Warstaff", "staff"),
          Map.entry("Quiver", "quiver"),
          Map.entry("Shield", "shield"),
          Map.entry("Helmet", "helmet"),
          Map.entry("Body Armour", "body"),
          Map.entry("Gloves", "gloves"),
          Map.entry("Boots", "boots"),
          Map.entry("Amulet", "amulet"),
          Map.entry("Ring", "ring"),
          Map.entry("Belt", "belt"),
          Map.entry("LifeFlask", "flask"),
          Map.entry("ManaFlask", "flask"),
          Map.entry("HybridFlask", "flask"),
          Map.entry("UtilityFlask", "flask"),
          Map.entry("Jewel", "jewel"),
          Map.entry("AbyssJewel", "jewel"));

  private final Path dataFile;
  private volatile PoeBaseItemData data;

  public PoeBaseItemDataService(
      @Value("${poe.data-dir:${user.home}/.poe-gamedata/poe1}") String dataDir) {
    this.dataFile = Path.of(dataDir, "base-items.json");
    reload();
  }

  /** 데이터 파일을 다시 읽는다 (추출 파이프라인 완료 후 재시작 없이 반영). */
  public synchronized void reload() {
    PoeBaseItemData loaded = new PoeBaseItemData("", List.of());
    if (Files.exists(dataFile)) {
      JsonMapper jsonMapper = JsonMapper.builder().build();
      try (InputStream inputStream = Files.newInputStream(dataFile)) {
        loaded = jsonMapper.readValue(inputStream, PoeBaseItemData.class);
        logger.info("PoE 일반 아이템 데이터 로드: {} ({}개)", dataFile, loaded.items().size());
      } catch (Exception e) {
        logger.warn("PoE 일반 아이템 데이터 로드 실패: {}", dataFile, e);
      }
    } else {
      logger.warn("PoE 일반 아이템 데이터 없음: {} — tools/poe-extract 파이프라인 실행 필요", dataFile);
    }
    this.data = loaded;
  }

  public int totalCount() {
    return data.items().size();
  }

  /** 베이스 전체(제작 에뮬레이터 아이템 가져오기 — 한국어 이름 대조, C485). */
  public List<PoeBaseItem> items() {
    return data.items();
  }

  /** 아이템 종류 id → 한국어 라벨 (표시 순서 유지) */
  public Map<String, String> itemClasses() {
    Map<String, String> classes = new LinkedHashMap<>();
    for (PoeBaseItem item : data.items()) {
      classes.putIfAbsent(
          item.itemClass(), item.itemClassKo() != null ? item.itemClassKo() : item.itemClass());
    }
    return classes;
  }

  /** 베이스 데이터엔 없고 고유에만 있는 분류의 게임 영어 이름(ItemClasses.Name) — PoeUniqueDataService.EXTRA_KO 의 짝. */
  private static final Map<String, String> UNIQUE_ONLY_EN =
      Map.of("Tincture", "Tinctures", "Fishing Rod", "Fishing Rods");

  /** itemClass → 게임 영어 분류 이름(데이터에 없으면 빠짐 — 게이트는 key 로 대신). */
  public Map<String, String> itemClassNames() {
    Map<String, String> names = new LinkedHashMap<>();
    for (PoeBaseItem item : data.items()) {
      if (item.itemClassName() != null) {
        names.putIfAbsent(item.itemClass(), item.itemClassName());
      }
    }
    return names;
  }

  /** 아이템 종류를 PoB식 그룹으로 묶어 반환(데이터에 존재하는 클래스만, 미분류는 other 그룹). */
  public List<ClassGroup> itemClassGroups() {
    Map<String, String> classKo = itemClasses();
    return groupsFor(classKo.keySet(), classKo::get);
  }

  /**
   * 주어진 itemClass 집합을 PoB식 그룹으로 묶는다(고유 아이템도 재사용 — baseType 조인으로 얻은 세부 클래스를 같은 분류/슬롯으로 그룹핑).
   *
   * @param present 표시할 itemClass 들
   * @param koLookup itemClass → 한국어 라벨 (고유는 tincture/fishing 등 베이스에 없는 클래스 폴백 포함)
   */
  public List<ClassGroup> groupsFor(
      java.util.Collection<String> present, java.util.function.Function<String, String> koLookup) {
    Set<String> presentSet = new LinkedHashSet<>(present);
    Map<String, String> classEn = new LinkedHashMap<>(UNIQUE_ONLY_EN);
    classEn.putAll(itemClassNames());
    List<ClassGroup> groups = new ArrayList<>();
    Set<String> placed = new LinkedHashSet<>();
    for (Map.Entry<String, List<String>> group : CLASS_GROUPS) {
      List<ClassEntry> entries = new ArrayList<>();
      for (String cls : group.getValue()) {
        if (presentSet.contains(cls)) {
          entries.add(
              new ClassEntry(
                  cls, koLookup.apply(cls), CLASS_SLOT.getOrDefault(cls, cls), classEn.get(cls)));
          placed.add(cls);
        }
      }
      if (!entries.isEmpty()) {
        groups.add(new ClassGroup(group.getKey(), entries));
      }
    }
    List<ClassEntry> others = new ArrayList<>();
    for (String cls : presentSet) {
      if (!placed.contains(cls)) {
        others.add(
            new ClassEntry(
                cls, koLookup.apply(cls), CLASS_SLOT.getOrDefault(cls, cls), classEn.get(cls)));
      }
    }
    if (!others.isEmpty()) {
      groups.add(new ClassGroup("other", others));
    }
    return groups;
  }

  /** 베이스 이름(소문자) → itemClass (고유 baseType 조인용). */
  public Map<String, String> baseNameToClass() {
    Map<String, String> map = new LinkedHashMap<>();
    for (PoeBaseItem item : data.items()) {
      map.putIfAbsent(item.name().toLowerCase(Locale.ROOT), item.itemClass());
    }
    return map;
  }

  public Optional<PoeBaseItem> findBySlug(String slug) {
    return data.items().stream().filter(item -> item.slug().equals(slug)).findFirst();
  }

  /**
   * 영문 이름 정확 일치 (대소문자 무시) — PoB 임포트 · 고유 baseType 조인용.
   *
   * <p>정확 일치가 없으면 PoB 표기 두 가지를 더 받아 준다(10-09 C209): 발음 구별 기호를 뺀 이름(PoB "Maelstrom Staff" = 게임
   * "Maelström Staff" — 파쇄자), 같은 이름 베이스 3종을 가르는 꼬리(PoB "Two-Toned Boots (Evasion/Energy Shield)" =
   * 회피+에너지 보호막을 가진 "Two-Toned Boots" — 광기의 신호, "Two-Stone Ring (Cold/Lightning)" = 냉기 · 번개 저항 암시 —
   * 선구자의 상징). 예전엔 둘 다 못 찾아 고유 상세에서 베이스 속성 · 요구 사항이 빠졌다.
   */
  public Optional<PoeBaseItem> findByName(String name) {
    return findByName(data.items(), name);
  }

  static Optional<PoeBaseItem> findByName(List<PoeBaseItem> items, String name) {
    if (name == null) {
      return Optional.empty();
    }
    Optional<PoeBaseItem> exact =
        items.stream().filter(item -> item.name().equalsIgnoreCase(name)).findFirst();
    if (exact.isPresent()) {
      return exact;
    }
    java.util.regex.Matcher suffix = VARIANT_SUFFIX.matcher(name);
    String bare = suffix.matches() ? suffix.group(1) : name;
    String key = foldName(bare);
    List<PoeBaseItem> sameName =
        items.stream().filter(item -> foldName(item.name()).equals(key)).toList();
    if (!suffix.matches()) {
      return sameName.stream().findFirst();
    }
    Set<String> wanted = Set.of(suffix.group(2).split("/"));
    return sameName.stream().filter(item -> suffixMatches(item, wanted)).findFirst();
  }

  /**
   * "이름 (Armour/Evasion)" · "이름 (Cold/Lightning)" — PoB 가 같은 이름 베이스를 가르는 꼬리(두 가지 색 장화 3종 · 쌍보석 반지
   * 3종).
   */
  private static final java.util.regex.Pattern VARIANT_SUFFIX =
      java.util.regex.Pattern.compile("(.+?) \\(([A-Za-z ]+(?:/[A-Za-z ]+)+)\\)");

  private static final Set<String> DEFENCES = Set.of("Armour", "Evasion", "Energy Shield");

  /** 방어 유형 꼬리는 그 방어 수치를 가진 베이스, 그 밖(원소)은 암시 옵션 영어 줄에 낱말이 다 들어 있는 베이스. */
  private static boolean suffixMatches(PoeBaseItem item, Set<String> words) {
    if (DEFENCES.containsAll(words)) {
      return defenceTypes(item).equals(words);
    }
    String implicits =
        item.implicits() == null
            ? ""
            : String.join(" ", item.implicits().stream().map(PoeBaseItem.ModLine::en).toList())
                .toLowerCase(Locale.ROOT);
    return words.stream().allMatch(w -> implicits.contains(w.toLowerCase(Locale.ROOT)));
  }

  private static String foldName(String s) {
    return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "")
        .toLowerCase(Locale.ROOT);
  }

  private static Set<String> defenceTypes(PoeBaseItem item) {
    PoeBaseItem.Armour a = item.armour();
    if (a == null) {
      return Set.of();
    }
    Set<String> types = new java.util.HashSet<>();
    if (a.armourMax() > 0) {
      types.add("Armour");
    }
    if (a.evasionMax() > 0) {
      types.add("Evasion");
    }
    if (a.energyShieldMax() > 0) {
      types.add("Energy Shield");
    }
    return types;
  }

  /**
   * 접두/접미가 붙은 이름에서 베이스를 찾아낸다 — <b>매직/노멀 아이템 임포트용</b>.
   *
   * <p>PoB 의 {@code ItemClass:BuildRaw} 는 유니크/레어에만 베이스를 별도 줄로 쓰고, 매직·노멀은 {@code 접두 + 베이스 + 접미} 를
   * <b>한 줄</b>로만 쓴다(Item.lua:1466-1471). 그래서 이름 정확 일치로는 절대 안 잡히고, 베이스가 없으면 플라스크 회복량·방어 수치·요구 사항·베이스
   * 링크가 전부 빠진다(빌드의 플라스크는 거의 다 매직이다).
   *
   * <p>PoB 자신도 같은 상황에서 이름 안에 들어 있는 베이스를 찾아 쓴다(Item.lua bestMatch). 여기서도 <b>가장 긴</b> 후보를 고른다 — "Life
   * Flask" 와 "Divine Life Flask" 가 동시에 걸리면 후자가 맞다.
   */
  public Optional<PoeBaseItem> findBaseWithinName(String name) {
    if (name == null || name.isBlank()) {
      return Optional.empty();
    }
    String lower = name.toLowerCase(Locale.ROOT);
    return data.items().stream()
        .filter(item -> containsWord(lower, item.name().toLowerCase(Locale.ROOT)))
        .max(java.util.Comparator.comparingInt(item -> item.name().length()));
  }

  /** 단어 경계 포함 여부 — "Ring" 이 "Ringmail Gloves" 안에서 잡히는 일을 막는다. */
  private static boolean containsWord(String haystack, String needle) {
    int from = 0;
    while (true) {
      int at = haystack.indexOf(needle, from);
      if (at < 0) {
        return false;
      }
      boolean leftOk = at == 0 || !Character.isLetterOrDigit(haystack.charAt(at - 1));
      int end = at + needle.length();
      boolean rightOk =
          end == haystack.length() || !Character.isLetterOrDigit(haystack.charAt(end));
      if (leftOk && rightOk) {
        return true;
      }
      from = at + 1;
    }
  }

  /** query: 이름 · 고정 옵션(한/영, PoeSearchText.search), itemClass: all 또는 클래스 id */
  public List<PoeBaseItem> search(String query, String itemClass) {
    return PoeSearchText.search(
        data.items().stream()
            .filter(item ->
                itemClass == null || "all".equals(itemClass) || itemClass.equals(item.itemClass())),
        query,
        item ->
            new PoeSearchText.Text(
                Arrays.asList(item.name(), item.nameKo()),
                Arrays.asList(item.itemClassName(), item.itemClassKo()),
                item.implicits() == null
                    ? List.of()
                    : item.implicits().stream()
                        .flatMap(l -> java.util.stream.Stream.of(l.en(), l.ko()))
                        .toList()));
  }
}
