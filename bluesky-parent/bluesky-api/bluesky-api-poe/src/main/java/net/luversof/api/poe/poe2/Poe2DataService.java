package net.luversof.api.poe.poe2;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import net.luversof.api.poe.service.PoeGameNames;
import net.luversof.api.poe.service.PoeNames;
import net.luversof.api.poe.service.PoeSearchText;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * PoE2 정적 게임 데이터 — {@code ~/.poe-gamedata/poe2/*.json}(tools/poe2-extract 산출물, git 미관리)을 부팅 시 읽는다.
 * 파일이 없으면 빈 데이터로 정상 기동하고 {@link #reload()} 로 다시 읽는다(추출 후 재시작 없이 반영).
 *
 * <p>PoE1 서비스와 따로 둔 까닭: PoE1 서비스엔 PoE1 규칙(젬 색 3종·태그 묶음·삿된·문신)이 박혀 있고 데이터 모양도 다르다. PoE1 코드는 건드리지
 * 않는다.
 */
@Service
public class Poe2DataService {

  private static final Logger logger = LoggerFactory.getLogger(Poe2DataService.class);

  private final Path dataDir;
  private final JsonMapper jsonMapper =
      JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

  private volatile Poe2.GemData gems = new Poe2.GemData("", List.of());
  private volatile Poe2.BaseItemData bases =
      new Poe2.BaseItemData("", List.of(), List.of(), null, null);
  private volatile Poe2.ModData mods = new Poe2.ModData("", List.of(), Map.of(), List.of());
  private volatile Poe2.AugmentData augments = new Poe2.AugmentData("", List.of());
  private volatile Poe2.UniqueData uniques = new Poe2.UniqueData("", List.of());
  private volatile String loadedAt = "";

  /**
   * multipleChoiceOption = 전직 선택지(PoB isMultipleChoiceOption) — 전직 포인트로 안 센다(10-03 C38).
   * freeAllocate = 공짜 노드(PoB 트리 isFreeAllocate — 블러드 메이지 Sanguimancy · 스피릿 워커 Sacred Unity · 키타바의
   * 대장장이 Smith's Masterwork) — CountAllocNodes 가 세지 않는다(10-03 C49: 실빌드 4개가 "전직 9 / 8"). 전직이 아닌 공짜
   * 노드는 퀘스트 보상이다(1.0 — 어디에도 이어지지 않고 혼자 찍힌다). choices = 여러 효과 중 하나를 고르는 노드의 선택지(PoB
   * isMultipleChoiceVariant). sinisterSlot = 심연 주얼 홈 순번 1..5(목소리가 1..N 을 공짜로 준다, 0 = 아님, C39).
   */
  public record TreeNodeLite(
      String name,
      String nameKo,
      String kind,
      String ascendancy,
      boolean multipleChoiceOption,
      boolean freeAllocate,
      int sinisterSlot,
      // 엔진(PoB-PoE2 릴리스)이 읽는 트리에 없는 노드 — 재계산에서 효과가 빠진다(10-29 R4, parse-tree2 engineMissing)
      boolean engineMissing,
      java.util.List<Choice> choices,
      // 퀘스트 보상 노드만 채운다(안 켠 보상 안내) — 나머지는 빈 목록
      java.util.List<String> stats,
      java.util.List<String> statsKo) {

    public TreeNodeLite(
        String name,
        String nameKo,
        String kind,
        String ascendancy,
        boolean multipleChoiceOption,
        boolean freeAllocate,
        int sinisterSlot,
        boolean engineMissing) {
      this(
          name,
          nameKo,
          kind,
          ascendancy,
          multipleChoiceOption,
          freeAllocate,
          sinisterSlot,
          engineMissing,
          java.util.List.of(),
          java.util.List.of(),
          java.util.List.of());
    }

    public boolean questReward() {
      return freeAllocate && ascendancy == null;
    }
  }

  private static java.util.List<String> rewardLines(
      tools.jackson.databind.JsonNode node, String key) {
    return node.path("freeAllocate").asBoolean(false)
            && node.path("ascendancy").asString("").isEmpty()
        ? node.path(key).valueStream().map(s -> s.asString()).toList()
        : java.util.List.of();
  }

  /** 여러 효과 중 하나를 고르는 노드의 선택지 — effectId 는 PoB {@code <VariantOverride effectId>}. */
  public record Choice(int effectId, String name, String nameKo) {}

  /** classAscendancies = 직업 → 전직 id 목록(트리 JSON 순서 — 시뮬 전직 셀렉트의 직업별 묶음). */
  public record TreeIndex(
      java.util.Map<Integer, TreeNodeLite> nodes,
      java.util.Map<String, String> classKo,
      java.util.Map<String, String> ascendancyKo,
      java.util.Map<String, java.util.List<String>> classAscendancies,
      // PoB <Spec classId> = 트리 classes 의 integerId(워리어 6, 위치 1 — 순번이 아니다), 직업 시작 노드(트리 평가, 10-01)
      java.util.Map<String, Integer> classIntegerId,
      java.util.Map<String, Integer> classStartNode) {}

  /** 패시브 트리 색인(빌드 요약용) — 노드 id → 이름·종류, 직업·전직 한국어. 트리 JSON 은 2MB 라 처음 쓸 때 읽는다. */
  private volatile TreeIndex treeIndex;

  // 데이터 파일이 없을 때의 기본값 - 파일이 있으면 그 값(parse-tree2 가 PoB 최신 트리로 적는다)
  private volatile String treeVersion = "1_0";

  /** 영문 이름 → 한글(10-25 Q172) — 젬 · 젬이 주는 스킬 · 트리 노드 · 고유 순. 처음 쓸 때 만들고 reload 때 버린다. */
  private volatile Map<String, String> nameKoIndex;

  /** 옵션 번역 사전(빌드 요약용) — 처음 쓸 때 만들고 reload 때 버린다. */
  private volatile Poe2ModTranslator modTranslator;

  /**
   * PoB 고유 아이템 원문(work/pob-unique-db.json — 첫 줄 = 이름) — 엔진에 아이템으로 넣을 때 쓴다. 트리 평가(주얼 끼우기, 10-03
   * C73)와 다듬기(고유 고정)가 같이 쓴다. 없으면 null.
   */
  private volatile java.util.Map<String, String> uniqueRawByTitle;

  // 같은 이름의 고유가 여럿(Grand Spectrum 생명력 · 정신력 · 저항) — 이름별 원문 전부(C73: 이름 하나로만 찾으면 마지막 것만 나왔다)
  private volatile java.util.Map<String, java.util.List<String>> uniqueRawsByTitle =
      java.util.Map.of();

  /** 고유 하나의 원문 — 같은 이름이 여럿이면 그 고유의 첫 옵션 줄(숫자 빼고)을 담은 것. 없으면 이름으로 찾은 것. */
  public String uniqueRaw(Poe2.Unique u) {
    if (u == null) {
      return null;
    }
    String first = uniqueRaw(u.name()); // 캐시를 채운다
    java.util.List<String> all = uniqueRawsByTitle.getOrDefault(u.name(), java.util.List.of());
    if (all.size() > 1 && u.explicits() != null && !u.explicits().isEmpty()) {
      String want = u.explicits().get(0).replaceAll("[0-9().+-]", "").trim();
      for (String raw : all) {
        if (raw.replaceAll("[0-9().+-]", "").contains(want)) {
          return raw;
        }
      }
    }
    return first;
  }

  public String uniqueRaw(String title) {
    java.util.Map<String, String> map = uniqueRawByTitle;
    if (map == null) {
      map = new java.util.HashMap<>();
      java.util.Map<String, java.util.List<String>> all = new java.util.HashMap<>();
      Path file = dataDir.resolve("work").resolve("pob-unique-db.json");
      try {
        for (tools.jackson.databind.JsonNode u :
            jsonMapper.readTree(java.nio.file.Files.readString(file))) {
          String raw = u.path("raw").asString("");
          String first = raw.replace("\r\n", "\n").split("\n", 2)[0].trim();
          if (!first.isEmpty()) {
            map.put(first, raw);
            all.computeIfAbsent(first, k -> new java.util.ArrayList<>()).add(raw);
          }
        }
      } catch (Exception e) {
        logger.warn("PoE2 고유 DB 로드 실패: {}", file, e);
      }
      uniqueRawsByTitle = all;
      uniqueRawByTitle = map;
    }
    return title == null ? null : map.get(title);
  }

  private final Poe2TradeStatDataService tradeStats;

  public Poe2DataService(
      @Value("${poe2.data-dir:${user.home}/.poe-gamedata/poe2}") String dataDir,
      Poe2TradeStatDataService tradeStats) {
    this.dataDir = Path.of(dataDir);
    this.tradeStats = tradeStats;
    reload();
  }

  /** 모든 데이터 파일을 다시 읽는다. 없는 파일은 빈 데이터로 둔다. */
  public synchronized void reload() {
    gems = read("gems.json", Poe2.GemData.class, new Poe2.GemData("", List.of()));
    bases =
        read(
            "base-items.json",
            Poe2.BaseItemData.class,
            new Poe2.BaseItemData("", List.of(), List.of(), null, null));
    mods =
        read("mods.json", Poe2.ModData.class, new Poe2.ModData("", List.of(), Map.of(), List.of()));
    augments = read("augments.json", Poe2.AugmentData.class, new Poe2.AugmentData("", List.of()));
    rareWords = read("rare-name-words.json", RareWords.class, RareWords.EMPTY);
    uniques = read("uniques.json", Poe2.UniqueData.class, new Poe2.UniqueData("", List.of()));
    treeIndex = null;
    nameKoIndex = null;
    modTranslator = null;
    keywordIdsByTemplate = null;
    affixNameKo = null;
    loadedAt = OffsetDateTime.now().withNano(0).toString();
    logger.info(
        "PoE2 데이터 로드: {} (젬 {} · 베이스 {} · 옵션 풀 {} · 증강물 {} · 고유 {}, patch {})",
        dataDir,
        gems.gems().size(),
        bases.items().size(),
        mods.pools().size(),
        augments.items().size(),
        uniques.items().size(),
        patch());
  }

  private <T> T read(String file, Class<T> type, T empty) {
    Path path = dataDir.resolve(file);
    if (!Files.exists(path)) {
      logger.warn("PoE2 데이터 없음: {} — tools/poe2-extract/run-all2.mjs 실행 필요", path);
      return empty;
    }
    try (InputStream in = Files.newInputStream(path)) {
      return jsonMapper.readValue(in, type);
    } catch (Exception e) {
      logger.warn("PoE2 데이터 로드 실패: {}", path, e);
      return empty;
    }
  }

  public String patch() {
    for (String p :
        List.of(gems.patch(), bases.patch(), mods.patch(), augments.patch(), uniques.patch())) {
      if (p != null && !p.isBlank()) {
        return p;
      }
    }
    return "";
  }

  public Poe2.Meta meta() {
    return new Poe2.Meta(
        patch(),
        gems.gems().size(),
        bases.items().size(),
        mods.pools().size(),
        augments.items().size(),
        uniques.items().size(),
        Files.exists(dataDir.resolve("passive-tree.json")),
        loadedAt,
        tradeStats.league());
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  // ─────────────────────────── 젬 ───────────────────────────

  public List<Poe2.Gem> searchGems(String query, String kind, String color, String tag) {
    return PoeSearchText.search(
            gems.gems().stream()
                .filter(g -> blank(kind) || kind.equals(g.kind()))
                .filter(g -> blank(color) || color.equals(g.color()))
                .filter(g -> blank(tag) || (g.tags() != null && g.tags().contains(tag))),
            query,
            g ->
                new PoeSearchText.Text(
                    Arrays.asList(g.name(), g.nameKo()),
                    List.of(),
                    Arrays.asList(
                        PoeSearchText.oneLine(g.tags()),
                        PoeSearchText.oneLine(g.tagsKo()),
                        g.description(),
                        g.descriptionKo(),
                        g.supportText(),
                        g.supportTextKo())))
        .stream()
        .map(Poe2.Gem::withoutLevels)
        .toList();
  }

  public Optional<Poe2.Gem> gem(String slug) {
    return gems.gems().stream().filter(g -> g.slug().equals(slug)).findFirst();
  }

  /** 젬 태그 목록(영문 키 · 한국어) — 많이 쓰인 순. */
  public List<Poe2.ModLine> gemTags() {
    java.util.Map<String, String> ko = new java.util.LinkedHashMap<>();
    java.util.Map<String, Integer> count = new java.util.HashMap<>();
    for (Poe2.Gem g : gems.gems()) {
      if (g.tags() == null) {
        continue;
      }
      for (int i = 0; i < g.tags().size(); i++) {
        String t = g.tags().get(i);
        ko.putIfAbsent(t, g.tagsKo() != null && i < g.tagsKo().size() ? g.tagsKo().get(i) : t);
        count.merge(t, 1, Integer::sum);
      }
    }
    return ko.entrySet().stream()
        .sorted(
            Comparator.comparingInt(
                (java.util.Map.Entry<String, String> e) -> -count.get(e.getKey())))
        .map(e -> new Poe2.ModLine(e.getKey(), e.getValue()))
        .toList();
  }

  /**
   * 젬 태그를 PoE1 젬 화면과 같은 묶음(유형 · 원소·피해 · 전달 · 특성 · 기타)으로 — 10-01.
   *
   * <p>예전엔 많이 쓰인 30개만 한 줄로 보여 나머지 23개(갑주 · 늑대인간 · 기원 등)는 칩이 없었다. 묶음 기준은 PoE1
   * PoeGemDataService.TAG_GROUPS 와 같은 뜻으로 PoE2 태그에 맞췄다. 데이터에 없는 태그는 빠지고, 어디에도 없는 새 태그는 "other".
   */
  public List<Poe2.TagGroup> gemTagGroups() {
    java.util.Map<String, Poe2.ModLine> byKey = new java.util.LinkedHashMap<>();
    for (Poe2.ModLine t : gemTags()) {
      byKey.put(t.en(), t);
    }
    List<Poe2.TagGroup> out = new java.util.ArrayList<>();
    for (java.util.Map.Entry<String, List<String>> g : GEM_TAG_GROUPS) {
      List<Poe2.ModLine> tags =
          g.getValue().stream().map(byKey::remove).filter(java.util.Objects::nonNull).toList();
      if (!tags.isEmpty()) {
        out.add(new Poe2.TagGroup(g.getKey(), tags));
      }
    }
    if (!byKey.isEmpty()) {
      out.add(new Poe2.TagGroup("other", List.copyOf(byKey.values())));
    }
    return out;
  }

  private static final List<java.util.Map.Entry<String, List<String>>> GEM_TAG_GROUPS =
      List.of(
          java.util.Map.entry(
              "type",
              List.of(
                  "Attack",
                  "Spell",
                  "Minion",
                  "Companion",
                  "Aura",
                  "Curse",
                  "Mark",
                  "Herald",
                  "Warcry",
                  "Banner",
                  "Totem",
                  "Invocation",
                  "Command",
                  "Meta",
                  "Persistent",
                  "Buff",
                  "Shapeshift",
                  "Bear",
                  "Werewolf",
                  "Wyvern")),
          java.util.Map.entry("damage", List.of("Physical", "Fire", "Cold", "Lightning", "Chaos")),
          java.util.Map.entry(
              "delivery",
              List.of(
                  "Projectile",
                  "Melee",
                  "AoE",
                  "Nova",
                  "Strike",
                  "Slam",
                  "Chaining",
                  "Channelling",
                  "Travel",
                  "Ammunition",
                  "Grenade",
                  "Orb",
                  "Storm",
                  "Wind",
                  "Hazard",
                  "Remnant",
                  "Plant",
                  "Detonator")),
          java.util.Map.entry(
              "trait",
              List.of(
                  "Duration",
                  "Trigger",
                  "Support",
                  "Lineage",
                  "Repeatable",
                  "Sustained",
                  "Payoff",
                  "Conditional",
                  "Staged",
                  "Merging")));

  // ─────────────────────────── 베이스 ───────────────────────────

  public List<Poe2.ItemClass> itemClasses() {
    return bases.classes();
  }

  public List<Poe2.BaseItem> searchBases(String query, String itemClass, String category) {
    List<Poe2.BaseItem> found =
        PoeSearchText.search(
            bases.items().stream()
                .filter(b -> blank(itemClass) || itemClass.equals(b.itemClass()))
                .filter(b -> blank(category) || category.equals(b.category())),
            query,
            b ->
                new PoeSearchText.Text(
                    Arrays.asList(b.name(), b.nameKo()),
                    Arrays.asList(b.itemClass(), b.itemClassKo()),
                    b.implicits() == null
                        ? List.of()
                        : b.implicits().stream()
                            .flatMap(l -> java.util.stream.Stream.of(l.en(), l.ko()))
                            .toList()));
    // 목록에 없고 이름이 정확히 숨김 베이스면 그것 하나(10-08 C176) — 게이트 고유 툴팁이 베이스를 이름 검색으로 찾는다(해질녘 Glacial Fortress)
    if (!blank(query)
        && blank(itemClass)
        && blank(category)
        && found.stream().noneMatch(b -> query.equalsIgnoreCase(b.name()))) {
      return hiddenExact(query).map(List::of).orElse(found);
    }
    return found;
  }

  private Optional<Poe2.BaseItem> hiddenExact(String name) {
    return bases.hiddenItems() == null
        ? Optional.empty()
        : bases.hiddenItems().stream().filter(b -> b.name().equalsIgnoreCase(name)).findFirst();
  }

  /**
   * 이름 정확 조회 — 목록 베이스, 없으면 숨김 베이스(고유 전용 Glacial Fortress 등, 10-08 C176). 고유 툴팁 · 빌드 아이템이 베이스 수치를
   * 그린다.
   */
  public Optional<Poe2.BaseItem> baseExact(String name) {
    if (blank(name)) {
      return Optional.empty();
    }
    Optional<Poe2.BaseItem> found =
        bases.items().stream().filter(b -> b.name().equalsIgnoreCase(name)).findFirst();
    if (found.isEmpty()) {
      found = hiddenExact(name);
    }
    // 옛 빌드 코드의 베이스(Armoured Cap → Plumed Cap) — 새 이름은 옛 이름이 아니라 한 번만 돈다
    String now = found.isPresent() || bases.renamed() == null ? null : bases.renamed().get(name);
    return now == null ? found : baseExact(now);
  }

  /** 거래소가 이 베이스 이름(한국어)을 아는가(10-08 C174) — 사전에 이름 목록이 없으면 null. */
  public Boolean tradable(String type) {
    return tradeStats.tradable(type);
  }

  public Optional<Poe2.BaseItem> base(String slug) {
    Optional<Poe2.BaseItem> found =
        bases.items().stream().filter(b -> b.slug().equals(slug)).findFirst();
    // 숨김 베이스 상세(검색 폴백으로 목록에 뜬 것을 눌렀을 때 404 가 나지 않게, 10-08 C176)
    if (found.isPresent() || bases.hiddenItems() == null) {
      return found;
    }
    return bases.hiddenItems().stream().filter(b -> b.slug().equals(slug)).findFirst();
  }

  public Optional<Poe2.BaseItem> baseByName(String name) {
    return baseExact(name);
  }

  // ─────────────────────────── 옵션 ───────────────────────────

  public List<Poe2.ModPoolSummary> modPools(String itemClass) {
    return mods.pools().stream()
        .filter(p -> blank(itemClass) || itemClass.equals(p.itemClass()))
        .map(p ->
            new Poe2.ModPoolSummary(
                p.key(),
                p.itemClass(),
                p.itemClassKo(),
                p.category(),
                p.variant(),
                p.variantKo(),
                p.bases() == null ? 0 : p.bases().size(),
                p.groups() == null ? 0 : p.groups().size(),
                p.bases() == null ? List.of() : p.bases()))
        .toList();
  }

  public Optional<Poe2.ModPool> modPool(String key) {
    return mods.pools().stream().filter(p -> p.key().equals(key)).findFirst();
  }

  /** 베이스 이름이 속한 옵션 풀. */
  public Optional<Poe2.ModPool> modPoolForBase(String baseName) {
    return mods.pools().stream()
        .filter(p -> p.bases() != null && p.bases().contains(baseName))
        .findFirst();
  }

  // ─────────────────────────── 증강물 ───────────────────────────

  /** itemClass 를 주면 그 아이템에 넣을 수 있는 증강물만, 효과도 그 아이템에 듣는 것만 남긴다(찾는 말도 남은 효과에서만 찾는다). */
  public List<Poe2.Augment> searchAugments(String query, String kind, String itemClass) {
    return PoeSearchText.search(
        augments.items().stream()
            .filter(a -> blank(kind) || kind.equals(a.kind()))
            .filter(a ->
                blank(itemClass)
                    || !(Boolean.TRUE.equals(a.noJewellery()) && JEWELLERY.contains(itemClass)))
            .map(a -> blank(itemClass) ? a : a.withEffects(effectsOn(a, itemClass)))
            .filter(a -> blank(itemClass) || !a.effects().isEmpty()),
        query,
        a ->
            new PoeSearchText.Text(
                Arrays.asList(a.name(), a.nameKo()),
                Arrays.asList(a.kind(), a.kindKo()),
                a.effects() == null
                    ? List.of()
                    : a.effects().stream()
                        .flatMap(e ->
                            PoeSearchText.join(
                                e.lines(), e.linesKo(), e.bondedLines(), e.bondedLinesKo())
                                .stream())
                        .toList()));
  }

  private static final List<String> JEWELLERY = List.of("Amulet", "Ring", "Belt");

  static List<Poe2.AugmentEffect> effectsOn(Poe2.Augment a, String itemClass) {
    return a.effects() == null
        ? List.of()
        : a.effects().stream().filter(e -> appliesTo(e, itemClass)).toList();
  }

  /** 효과가 그 아이템 종류에 들어가는가 — 분류에 대상 클래스가 적혀 있으면 그것으로, 없으면(모든 장비·방어구·무도 무기) 분류 이름으로. */
  static boolean appliesTo(Poe2.AugmentEffect e, String itemClass) {
    String t = Objects.toString(e.target(), "");
    // '무기'(Martial Or Caster Weapon) · Martial Weapon Wand or Staff 는 대상 클래스에 지팡이류만 적혀 있고 무도 무기는 Id
    // 로만 뜻한다
    //   (SoulCoreStatCategories) — 대상 클래스만 보면 한손 철퇴 · 창 · 활 거르기에서 알두르 룬 · 지콴의 영혼 핵 등 23개가 빠졌다(10-29
    // A1)
    if (t.startsWith("Martial") && !NON_MARTIAL.contains(itemClass)) {
      return true;
    }
    if (e.targetClasses() != null && !e.targetClasses().isEmpty()) {
      return e.targetClasses().contains(itemClass);
    }
    return switch (t) {
      case "All" -> true;
      case "Armour" -> ARMOUR.contains(itemClass);
      case "Martial Weapon" -> !NON_MARTIAL.contains(itemClass);
      default -> t.equals(itemClass);
    };
  }

  private static final List<String> ARMOUR =
      List.of(
          "Helmet",
          "Body Armour",
          "Gloves",
          "Boots",
          "TowerShield",
          "Targe",
          "CrestShield",
          "Buckler",
          "Focus");

  /** 무도 무기가 아닌 장착 대상 — 방어구 · 시전 무기 · 장신구. */
  private static final List<String> NON_MARTIAL =
      List.of(
          "Helmet",
          "Body Armour",
          "Gloves",
          "Boots",
          "TowerShield",
          "Targe",
          "CrestShield",
          "Buckler",
          "Focus",
          "Wand",
          "Staff",
          "Sceptre",
          "Amulet",
          "Ring",
          "Belt");

  public Optional<Poe2.Augment> augment(String slug) {
    return augments.items().stream().filter(a -> a.slug().equals(slug)).findFirst();
  }

  // ─────────────────────────── 고유 ───────────────────────────

  public List<Poe2.Unique> searchUniques(String query, String itemClass) {
    return PoeSearchText.search(
        uniques.items().stream().filter(u -> blank(itemClass) || itemClass.equals(u.itemClass())),
        query,
        Poe2DataService::searchText);
  }

  private static PoeSearchText.Text searchText(Poe2.Unique u) {
    List<String> lines =
        new ArrayList<>(
            PoeSearchText.join(u.implicits(), u.implicitsKo(), u.explicits(), u.explicitsKo()));
    if (u.variants() != null) {
      u.variants()
          .forEach(v ->
              lines.addAll(
                  PoeSearchText.join(
                      v.implicits(), v.implicitsKo(), v.explicits(), v.explicitsKo())));
    }
    return new PoeSearchText.Text(
        Arrays.asList(u.name(), u.nameKo(), u.baseType(), u.baseTypeKo()),
        Arrays.asList(u.itemClass(), u.itemClassKo()),
        lines);
  }

  /** 이름 안에 든 가장 긴 베이스 이름(매직 아이템 "Vivid Rusted Cuirass of the Whelpling" → Rusted Cuirass). */
  public Optional<Poe2.BaseItem> baseWithinName(String name) {
    if (name == null) {
      return Optional.empty();
    }
    return bases.items().stream()
        .filter(b -> name.contains(b.name()))
        .max(Comparator.comparingInt(b -> b.name().length()));
  }

  public Optional<Poe2.Unique> uniqueByName(String name) {
    return PoeNames.find(uniques.items(), Poe2.Unique::name, name);
  }

  // 레어 이름 낱말(tools/poe2-extract/rare-names2.mjs — 게임 Words 접두 · 접미, 10-04 C144)
  // classWords = 종류 → 그 종류에 생기는 낱말(10-20 C499, Words SpawnWeight_Tags). 옛 파일엔 없어 null
  private record RareWords(
      Map<String, String> prefix,
      Map<String, String> suffix,
      Map<String, String> bases, // 장비 베이스 표 밖 베이스(기습 리그의 팔 · 다리). 옛 파일엔 없어 null
      Map<String, ClassWords> classWords) {
    static final RareWords EMPTY = new RareWords(Map.of(), Map.of(), Map.of(), Map.of());
  }

  private record ClassWords(List<String> prefix, List<String> suffix) {}

  private volatile RareWords rareWords = RareWords.EMPTY;

  private volatile Map<String, String> affixNameKo;

  /** 옵션 이름(접두 · 접미) → 한국어, 없으면 null — 마법 아이템 이름(10-04 C145, PoE1 짝). */
  public String affixNameKo(String en) {
    Map<String, String> m = affixNameKo;
    if (m == null) {
      Map<String, String> built = new HashMap<>();
      for (Poe2.ModPool pool : mods.pools()) {
        for (Poe2.ModGroup g : pool.groups()) {
          for (Poe2.ModTier t : g.tiers()) {
            if (t.name() != null && t.nameKo() != null && !t.nameKo().isBlank()) {
              built.putIfAbsent(t.name(), t.nameKo());
            }
          }
        }
      }
      m = Map.copyOf(built);
      affixNameKo = m;
    }
    return en == null ? null : m.get(en);
  }

  /** 그 종류의 무작위 레어 이름 {영, 한}(10-20 C499, 제작 에뮬레이터) — 낱말표가 없으면 null. */
  public String[] randomRareName(String itemClass, java.util.random.RandomGenerator rng) {
    RareWords w = rareWords;
    ClassWords cw = w.classWords() == null ? null : w.classWords().get(itemClass);
    if (cw == null || cw.prefix() == null || cw.suffix() == null) {
      return null;
    }
    if (cw.prefix().isEmpty() || cw.suffix().isEmpty()) {
      return null;
    }
    String en =
        cw.prefix().get(rng.nextInt(cw.prefix().size()))
            + " "
            + cw.suffix().get(rng.nextInt(cw.suffix().size()));
    String ko = rareNameKo(en);
    return new String[] {en, ko == null ? en : ko};
  }

  /** 장비 베이스 표 밖 베이스(기습 리그의 팔 · 다리)의 한국어. 없으면 null(PoE1 extraBaseWithin 짝). */
  public String extraBaseKo(String name) {
    Map<String, String> bases = rareWords.bases();
    return bases == null || name == null ? null : bases.get(name);
  }

  /** 레어 이름 "Mind Reach" → "마음의 역량"(두 낱말 모두 표에 있을 때만, 아니면 null). */
  public String rareNameKo(String name) {
    if (name == null) {
      return null;
    }
    int space = name.indexOf(' ');
    if (space <= 0 || space != name.lastIndexOf(' ')) {
      return null;
    }
    RareWords w = rareWords;
    String p = w.prefix() == null ? null : w.prefix().get(name.substring(0, space));
    String s = w.suffix() == null ? null : w.suffix().get(name.substring(space + 1));
    return p != null && s != null ? p + " " + s : null;
  }

  /**
   * 영문 이름의 한글 — 젬 → 젬이 주는 스킬(보조 · 메타가 주는 Doom Blast 등) → 트리 노드(핵심노드 · 트리가 주는 스킬) → 고유. 없으면 null. 시뮬
   * 스킬 상자 · 아키타입 미리보기가 젬 목록에만 기대 보조 · 트리가 주는 스킬과 핵심노드가 영어로 남았다(10-25 Q172).
   */
  public String nameKo(String en) {
    if (en == null || en.isBlank()) {
      return null;
    }
    Map<String, String> idx = nameKoIndex;
    if (idx == null) {
      Map<String, String> m = new HashMap<>();
      java.util.function.BiConsumer<String, String> put =
          (k, v) -> {
            if (k != null && v != null && !v.isBlank()) {
              m.putIfAbsent(k.toLowerCase(Locale.ROOT), v);
            }
          };
      for (Poe2.Gem g : gems.gems()) {
        put.accept(g.name(), g.nameKo());
      }
      for (Poe2.Gem g : gems.gems()) {
        if (g.grantedSkills() != null) {
          for (Poe2.GrantedSkill s : g.grantedSkills()) {
            put.accept(s.name(), s.nameKo());
          }
        }
      }
      for (TreeNodeLite n : treeIndex().nodes().values()) {
        put.accept(n.name(), n.nameKo());
      }
      for (Poe2.Unique u : uniques.items()) {
        put.accept(u.name(), u.nameKo());
      }
      // 게임 ActiveSkills 표(영어 · 한국어 DisplayedName, Id 로 짝) — 젬 · 트리 · 고유 어디에도 없는 스킬(진이 주는 'Ruzhan's
      // Brand' 등,
      //   10-25 Q208). 틀 이름('Companion: {0}')은 빼서 한/영이 섞이지 않게
      PoeGameNames.forEach(dataDir, "ActiveSkills", "DisplayedName", put);
      // 묶은 야수 · 망령 — 스킬 이름이 'Companion: <몬스터>' 꼴이다. 몬스터 이름만으로 넣으면 같은 이름의 스킬 · 노드와 섞이므로 앞머리를 붙여 넣는다
      for (String head : List.of("Companion", "Spectre")) {
        String headKo = m.get(head.toLowerCase(Locale.ROOT));
        if (headKo != null) {
          PoeGameNames.forEach(
              dataDir,
              "MonsterVarieties",
              "Name",
              (en1, ko1) -> put.accept(head + ": " + en1, headKo + ": " + ko1));
        }
      }
      idx = Map.copyOf(m);
      nameKoIndex = idx;
    }
    return idx.get(en.toLowerCase(Locale.ROOT));
  }

  public Optional<Poe2.Gem> gemByName(String name) {
    return PoeNames.find(gems.gems(), Poe2.Gem::name, name);
  }

  /**
   * 게임 아이템 id(PoB 의 gemId) — PoB 의 젬 이름이 지금 게임과 다를 때("Rapid Attacks III" → "Frantic Rapid
   * Attacks").
   */
  public Optional<Poe2.Gem> gemById(String id) {
    return id == null || id.isBlank()
        ? Optional.empty()
        : gems.gems().stream().filter(g -> id.equals(g.id())).findFirst();
  }

  /** 옵션 번역 사전 — 옵션 풀 등급을 먼저(검증된 풀 문구가 이긴다), 이어서 베이스 암시·고유(변형 포함)·증강물 효과. */
  @SuppressWarnings("unchecked")
  // 옵션 틀(§ 정규화, 번역과 같은 규칙) → 강조 용어 Id — 빌드 요약 레어 툴팁의 Alt 설명(10-04 C132)
  private volatile Map<String, List<String>> keywordIdsByTemplate;

  /** 영문 옵션 줄들의 강조 용어 정의(등장 순 · 중복 제거). 옵션 풀 등급에서 찾고, 없으면 빈 목록. */
  public List<Poe2.Keyword> keywordsFor(List<String> lines) {
    Map<String, List<String>> index = keywordIdsByTemplate;
    if (index == null) {
      Map<String, List<String>> map = new HashMap<>();
      for (Poe2.ModPool pool : mods.pools()) {
        for (Poe2.ModGroup g : pool.groups()) {
          for (Poe2.ModTier tier : g.tiers()) {
            if (tier.kw() == null || tier.text() == null) {
              continue;
            }
            for (int i = 0; i < tier.text().size() && i < tier.kw().size(); i++) {
              if (tier.kw().get(i) != null && !tier.kw().get(i).isEmpty()) {
                map.putIfAbsent(Poe2ModTranslator.template(tier.text().get(i)), tier.kw().get(i));
              }
            }
          }
        }
      }
      index = Map.copyOf(map);
      keywordIdsByTemplate = index;
    }
    Map<String, Poe2.Keyword> dict = mods.keywords() == null ? Map.of() : mods.keywords();
    java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
    for (String line : lines) {
      List<String> found = line == null ? null : index.get(Poe2ModTranslator.template(line));
      if (found != null) {
        ids.addAll(found);
      }
    }
    return ids.stream().map(dict::get).filter(java.util.Objects::nonNull).toList();
  }

  public Poe2ModTranslator modTranslator() {
    Poe2ModTranslator t = modTranslator;
    if (t != null) {
      return t;
    }
    List<List<String>[]> pairs = new ArrayList<>();
    for (Poe2.ModPool pool : mods.pools()) {
      for (Poe2.ModGroup g : pool.groups()) {
        for (Poe2.ModTier tier : g.tiers()) {
          pairs.add(new List[] {tier.text(), tier.textKo()});
        }
      }
    }
    for (Poe2.BaseItem b : bases.items()) {
      if (b.implicits() != null) {
        pairs.add(
            new List[] {
              b.implicits().stream().map(Poe2.ModLine::en).toList(),
              b.implicits().stream().map(l -> l.ko() == null ? "" : l.ko()).toList()
            });
      }
    }
    for (Poe2.Unique u : uniques.items()) {
      pairs.add(new List[] {u.implicits(), u.implicitsKo()});
      pairs.add(new List[] {u.explicits(), u.explicitsKo()});
      if (u.variants() != null) {
        for (Poe2.UniqueVariant v : u.variants()) {
          pairs.add(new List[] {v.implicits(), v.implicitsKo()});
          pairs.add(new List[] {v.explicits(), v.explicitsKo()});
        }
      }
    }
    for (Poe2.Augment a : augments.items()) {
      if (a.effects() != null) {
        for (Poe2.AugmentEffect e : a.effects()) {
          pairs.add(new List[] {e.lines(), e.linesKo()});
        }
      }
    }
    // 풀 밖 옵션(타락 · 에센스 · 영혼 핵 · 무기 국소 …) — 맨 마지막(먼저 넣은 쌍이 이긴다, 10-04 C133)
    if (mods.extra() != null) {
      for (Poe2.ModPair p : mods.extra()) {
        pairs.add(new List[] {p.text(), p.textKo()});
      }
    }
    t = Poe2ModTranslator.of(pairs, dataDir.resolve("stat-lines.json"));
    logger.info("PoE2 옵션 번역 사전: {}개", t.size());
    modTranslator = t;
    return t;
  }

  /** 로드된 트리의 버전("1_0") — 엔진에 넘기는 빌드 XML 의 treeVersion. */
  public String treeVersion() {
    treeIndex();
    return treeVersion;
  }

  /** 트리 색인 — 없거나 못 읽으면 빈 색인(빌드 요약은 영문 이름으로 폴백). */
  public TreeIndex treeIndex() {
    TreeIndex idx = treeIndex;
    if (idx != null) {
      return idx;
    }
    synchronized (this) {
      if (treeIndex != null) {
        return treeIndex;
      }
      java.util.Map<Integer, TreeNodeLite> nodes = new java.util.HashMap<>();
      java.util.Map<String, String> classKo = new java.util.HashMap<>();
      java.util.Map<String, String> ascKo = new java.util.HashMap<>();
      java.util.Map<String, java.util.List<String>> classAsc = new java.util.LinkedHashMap<>();
      java.util.Map<String, Integer> classInt = new java.util.HashMap<>();
      java.util.Map<String, Integer> classStart = new java.util.HashMap<>();
      Path path = dataDir.resolve("passive-tree.json");
      if (Files.exists(path)) {
        try (InputStream in = Files.newInputStream(path)) {
          tools.jackson.databind.JsonNode root = jsonMapper.readTree(in);
          treeVersion = root.path("treeVersion").asString(treeVersion);
          for (tools.jackson.databind.JsonNode c : root.path("classes")) {
            classKo.put(
                c.path("name").asString(), c.path("nameKo").asString(c.path("name").asString()));
            java.util.List<String> ids = new java.util.ArrayList<>();
            for (tools.jackson.databind.JsonNode a : c.path("ascendancies")) {
              ascKo.put(
                  a.path("id").asString(), a.path("nameKo").asString(a.path("name").asString()));
              ids.add(a.path("id").asString());
            }
            classAsc.put(c.path("name").asString(), java.util.List.copyOf(ids));
            if (c.has("integerId")) {
              classInt.put(c.path("name").asString(), c.path("integerId").asInt());
            }
            if (c.has("startNodeId")) {
              classStart.put(c.path("name").asString(), c.path("startNodeId").asInt());
            }
          }
          for (java.util.Map.Entry<String, tools.jackson.databind.JsonNode> e :
              root.path("nodes").properties()) {
            tools.jackson.databind.JsonNode n = e.getValue();
            nodes.put(
                Integer.valueOf(e.getKey()),
                new TreeNodeLite(
                    n.path("name").asString(),
                    n.path("nameKo").isNull() ? null : n.path("nameKo").asString(null),
                    n.path("kind").asString(),
                    n.path("ascendancy").isNull() ? null : n.path("ascendancy").asString(null),
                    n.path("multipleChoiceOption").asBoolean(false),
                    n.path("freeAllocate").asBoolean(false),
                    n.path("sinisterSlot").asInt(0),
                    n.path("engineMissing").asBoolean(false),
                    // 능력치 노드의 선택지(힘 · 민첩 · 지능)는 저장 형식이 따로다(AttributeOverride)
                    "attribute".equals(n.path("kind").asString())
                        ? java.util.List.of()
                        : n.path("options")
                            .valueStream()
                            .map(o ->
                                new Choice(
                                    o.path("id").asInt(),
                                    o.path("name").asString(),
                                    o.path("nameKo").asString(null)))
                            .toList(),
                    rewardLines(n, "stats"),
                    rewardLines(n, "statsKo")));
          }
        } catch (Exception e) {
          logger.warn("PoE2 트리 색인 로드 실패: {}", path, e);
        }
      }
      treeIndex = new TreeIndex(nodes, classKo, ascKo, classAsc, classInt, classStart);
      return treeIndex;
    }
  }

  public Optional<Poe2.Unique> unique(String slug) {
    return uniques.items().stream().filter(u -> u.slug().equals(slug)).findFirst();
  }

  /**
   * 고유가 있는 아이템 종류(영문 키 · 한국어) — 목록 화면 칩.
   *
   * <p>분류(category)와 순서는 베이스 목록 칩과 같게 베이스 클래스에서 가져온다(10-01: 고유의 category 는 부위 이름 boots·wand 라 화면이
   * 분류별 줄로 묶을 때 대부분 "기타"로 떨어졌고, 순서도 데이터에 처음 나온 순이었다). 베이스에 없는 클래스만 고유 값 그대로 뒤에 붙인다.
   */
  public List<Poe2.ItemClass> uniqueClasses() {
    java.util.Map<String, Poe2.ItemClass> fromUniques = new java.util.LinkedHashMap<>();
    for (Poe2.Unique u : uniques.items()) {
      if (u.itemClass() != null) {
        fromUniques.putIfAbsent(
            u.itemClass(),
            new Poe2.ItemClass(
                u.itemClass(),
                u.itemClassKo() == null ? u.itemClass() : u.itemClassKo(),
                u.category(),
                null));
      }
    }
    List<Poe2.ItemClass> out = new java.util.ArrayList<>();
    for (Poe2.ItemClass c : bases.classes()) {
      Poe2.ItemClass u = fromUniques.remove(c.key());
      if (u != null) {
        out.add(new Poe2.ItemClass(c.key(), u.ko(), c.category(), c.en(), c.tipEn(), c.tipKo()));
      }
    }
    out.addAll(fromUniques.values());
    return List.copyOf(out);
  }
}
