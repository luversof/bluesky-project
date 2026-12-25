package net.luversof.api.poe.poe2;

import java.util.List;
import java.util.Map;

/**
 * PoE2 표시용 레코드 — tools/poe2-extract 파서가 만든 ~/.poe-gamedata/poe2/*.json 과 필드 이름을 맞춘다.
 *
 * <p>⚠ 비어 있을 수 있는 숫자는 래퍼 타입이다 — Jackson 3 은 primitive 필드에 null/부재가 오면
 * 실패한다(FAIL_ON_NULL_FOR_PRIMITIVES).
 */
public final class Poe2 {

  private Poe2() {}

  // ─────────────────────────── 젬 ───────────────────────────

  /**
   * @param kind skill | support | meta
   * @param color str | dex | int | white
   */
  public record Gem(
      String id,
      String slug,
      String name,
      String nameKo,
      String kind,
      String color,
      Integer tier,
      Integer maxLevel,
      String gemType,
      String weaponRequirements,
      Integer reqStr,
      Integer reqDex,
      Integer reqInt,
      List<String> tags,
      List<String> tagsKo,
      String description,
      String descriptionKo,
      String supportText,
      String supportTextKo,
      List<String> family,
      List<String> familyKo,
      Boolean lineage,
      String icon,
      String image,
      Integer castTimeMs,
      // 설명 · 레벨 문장의 강조 용어 정의(KeywordPopups, 인게임 Alt — 10-04 C111). 목록 사본엔 없다
      List<Keyword> keywords,
      List<GemLevel> levels,
      // 퀄리티로 인한 추가 효과(퀄리티 20% 값, PoB2 스킬 qualityStats, 10-08 C195) — 목록 사본엔 없다
      List<String> qualityStatLines,
      List<String> qualityStatLinesKo,
      // 필요 무기 한국어(게임 ClientStrings · ItemClasses, 10-09 C228). 못 옮기면 null
      String weaponRequirementsKo,
      // 주 스탯 묶음 머리글(추가 묶음이 있을 때, 10-09 C236). 없으면 null
      String statSetLabel,
      String statSetLabelKo,
      // 젬이 덤으로 주는 스킬(10-10 C249). 없으면 null
      List<GrantedSkill> grantedSkills) {

    /** 목록용 — 레벨별 수치를 뺀 사본(전체 젬 목록 응답이 수 MB 가 되지 않게). */
    public Gem withoutLevels() {
      return new Gem(
          id,
          slug,
          name,
          nameKo,
          kind,
          color,
          tier,
          maxLevel,
          gemType,
          weaponRequirements,
          reqStr,
          reqDex,
          reqInt,
          tags,
          tagsKo,
          description,
          descriptionKo,
          supportText,
          supportTextKo,
          family,
          familyKo,
          lineage,
          icon,
          image,
          castTimeMs,
          null,
          null,
          null,
          null,
          weaponRequirementsKo,
          statSetLabel,
          statSetLabelKo,
          grantedSkills);
    }
  }

  /** 강조 용어 하나 — 인게임 툴팁에서 Alt 로 보는 용어 · 정의(PoE2 KeywordPopups, 영 · 한). */
  public record Keyword(String term, String termKo, String def, String defKo) {}

  /** 젬 한 레벨 — 비용(costType: Mana 등) · 정신력 예약 · 재사용 대기 · 치명타 확률(%) · 스탯 문장(영/한). */
  public record GemLevel(
      Integer level,
      Integer cost,
      String costType,
      Integer reservation,
      Integer cooldownMs,
      Double critChance,
      List<String> statLines,
      List<String> statLinesKo,
      // 요구 캐릭터 레벨 — PoB Data/Skills levelRequirement(tools/poe2-extract/parse-gems2.mjs, 10-01)
      Integer requiredLevel,
      // 공격 스킬 배율(인게임 "공격 피해: 기본 수치의 95%" · "공격 속도: 기본 수치의 90%", 10-08 C200 — 게임
      // GrantedEffectStatSetsPerLevel.BaseMultiplier ·
      // GrantedEffectsPerLevel.AttackSpeedMultiplier, PoB2 Export 식). 없으면 null
      Integer attackDamagePct,
      Integer attackSpeedPct,
      // 보조 젬 소모 · 점유 배율 %(PoB2 manaMultiplier · reservationMultiplier, 10-09 C231). 없으면 null
      Integer costMultiplierPct,
      Integer reservationMultiplierPct,
      // 추가 스탯 묶음(PoE2 GrantedEffects.AdditionalStatSets — 머리글 "폭파" 등, 10-09 C236). 없으면 null
      List<GemStatSet> statSets,
      // 젬이 덤으로 주는 스킬의 이 레벨 수치(10-10 C249 — Gem.grantedSkills 와 같은 순서, 그 레벨 행이 없으면 null)
      List<GrantedSkillLevel> grantedSkills,
      // 재사용 사용 횟수(GrantedEffectsPerLevel.StoredUses — 인게임 '3.50s (3 uses)', 10-23 Q53). 재사용이 있고 2
      // 이상일 때만
      Integer cooldownUses,
      // 둘째 소모(GrantedEffects.CostTypes[1] · GrantedEffectsPerLevel.CostAmounts[1] — 인게임 '마나 41, 1초당
      // 마나 6', 10-29
      // R10). 없으면 null
      Integer cost2,
      String costType2) {}

  /** 추가 스탯 묶음 한 개(10-09 C236) — 머리글(GrantedEffectLabels) · 치명타 · 공격 피해 · 스탯 줄. */
  public record GemStatSet(
      String label,
      String labelKo,
      Double critChance,
      Integer attackDamagePct,
      List<String> statLines,
      List<String> statLinesKo) {}

  /**
   * 젬이 덤으로 주는 스킬(10-10 C249 — GemEffects.AdditionalGrantedEffects, poe2db 세차게 흐르는 전류 칸). 머리글 =
   * label, 없으면 name.
   */
  public record GrantedSkill(
      String label,
      String labelKo,
      String name,
      String nameKo,
      String description,
      String descriptionKo,
      Boolean copiesLevel,
      Integer castTimeMs,
      // 메타 젬의 보조형 효과(10-10 C250 — 이름 없음, 머리글 "보조")
      Boolean support) {}

  /** 부여 스킬의 레벨별 수치(10-10 C249). */
  public record GrantedSkillLevel(
      Integer cost,
      String costType,
      Integer cooldownMs,
      Double critChance,
      Integer attackDamagePct,
      List<String> statLines,
      List<String> statLinesKo,
      // 부여 스킬의 추가 스탯 묶음(poe2db 촉진시키는 방출 "화염" · "번개" · "냉기"). 없으면 null
      List<GemStatSet> statSets,
      // 재사용 사용 횟수(Q53, GemLevel 과 같은 규칙)
      Integer cooldownUses) {}

  public record GemData(String patch, List<Gem> gems) {}

  // ─────────────────────────── 트리 평가(10-01) ───────────────────────────

  /** 트리 평가 한 줄 — 키는 빌드 재계산(BuildRecalcRow)과 같은 PoB 스탯 이름. */
  public record TreeEvalRow(String key, Double value) {}

  /**
   * 패시브 트리 평가 — 찍은 노드(+전직)로 레벨 90 캐릭터를 PoB-PoE2 엔진에 넣은 계산(PoE1 트리 "트리 계산"과 같은 자리). 스킬을 고르면 시뮬 랭킹과
   * 같은 표준 무기로 그 스킬 DPS 까지, 안 고르면 방어·능력치만.
   */
  public record TreeEval(
      String className,
      String ascendancy,
      String skill,
      int nodes,
      List<TreeEvalRow> rows,
      String error,
      long elapsedMs,
      // 무기 세트 전용 노드가 있으면 세트 II 를 켠 계산(rows = 세트 I) — 10-02, 없으면 null
      List<TreeEvalRow> rowsSet2,
      String skillKo,
      // 스킬에 쥐여 준 표준 무기(없으면 null)
      String weapon,
      String weaponKo,
      // 첫 부분이 피해를 안 줘 대신 잰 부분(젬 랭킹과 같다). 없으면 null
      String part,
      String partKo) {}

  // ─────────────────────────── 베이스 아이템 ───────────────────────────

  public record ModLine(String en, String ko) {}

  /** 젬 태그 묶음(key = 묶음 id, 이름은 게이트가 PoE1 과 같은 메시지 poe.gemgroup.* 로) — 10-01. */
  public record TagGroup(String key, List<ModLine> tags) {}

  public record Armour(
      Integer armour,
      Integer evasion,
      Integer energyShield,
      Double movementPenalty,
      Integer block,
      // 룬 수호(Runic Ward, 0.4 룬벼림 베이스 — PoB2 베이스 armour.Ward, 10-08 C185). 없으면 null
      Integer ward) {}

  public record Weapon(
      // 물리 피해(원소 · 카오스만 있는 무기는 0 — 10-30 R14)
      Integer damageMin,
      Integer damageMax,
      Double critChance,
      Double attacksPerSecond,
      Integer range,
      Integer reloadTime,
      // 베이스 원소 피해(PoB 베이스 weapon — 달 단검 냉기 11-26 · 단조 망치 물리 5-9 + 화염 5-9, 10-30 R14). 없으면 null
      List<ElementalDamage> elemental,
      // 베이스 카오스 피해(교단 활 7-19 등, 10-30 R14). 없으면 null
      Integer chaosMin,
      Integer chaosMax) {}

  /** 베이스 원소 피해 한 종류(Fire · Cold · Lightning, 10-30 R14). */
  public record ElementalDamage(String type, Integer min, Integer max) {}

  public record Flask(
      Integer type,
      Integer lifePerUse,
      Integer manaPerUse,
      Double recoverySeconds,
      // 충전 최대 · 사용당 소모(PoB2 베이스, 10-08 C189) — 없으면 null
      Integer maxCharges,
      Integer perCharge,
      // 호신부 버프 줄(PoB2 베이스 charm.buff — 인게임 파란 줄, 10-08 C189). 없으면 null
      List<ModLine> buffLines) {}

  public record BaseItem(
      String name,
      String nameKo,
      String slug,
      String itemClass,
      String itemClassKo,
      String category,
      Integer dropLevel,
      Integer reqLevel,
      Integer reqStr,
      Integer reqDex,
      Integer reqInt,
      Integer width,
      Integer height,
      Armour armour,
      Weapon weapon,
      Flask flask,
      List<ModLine> implicits,
      List<String> tags,
      String subType,
      String icon,
      String image,
      // 암시 줄의 강조 용어 정의(KeywordPopups, 인게임 Alt — 10-04 C113)
      List<Keyword> keywords,
      // 거래소가 이 베이스를 아는가(10-08 C174, 상세 응답에만 채운다) — null = 모름
      Boolean tradable,
      // 정신력(셉터 베이스 속성, 10-08 C188) — 없으면 null
      Integer spirit) {

    /** 상세 응답용 — 거래소 사전 대조 결과를 실은 사본. */
    public BaseItem withTradable(Boolean t) {
      return new BaseItem(
          name,
          nameKo,
          slug,
          itemClass,
          itemClassKo,
          category,
          dropLevel,
          reqLevel,
          reqStr,
          reqDex,
          reqInt,
          width,
          height,
          armour,
          weapon,
          flask,
          implicits,
          tags,
          subType,
          icon,
          image,
          keywords,
          t,
          spirit);
    }

    /** 목록용 — 키워드 정의를 뺀 사본(10-04 C117). */
    public BaseItem withoutKeywords() {
      return new BaseItem(
          name,
          nameKo,
          slug,
          itemClass,
          itemClassKo,
          category,
          dropLevel,
          reqLevel,
          reqStr,
          reqDex,
          reqInt,
          width,
          height,
          armour,
          weapon,
          flask,
          implicits,
          tags,
          subType,
          icon,
          image,
          null,
          tradable,
          spirit);
    }
  }

  /** en = 게임 영어 분류 이름(옛 데이터면 null — 화면은 key 로 대신). */
  /** tipEn · tipKo = 툴팁 종류 줄(10-23 Q39 — ItemClassCategories.Text 단수, 없으면 null). */
  public record ItemClass(
      String key, String ko, String category, String en, String tipEn, String tipKo) {

    public ItemClass(String key, String ko, String category, String en) {
      this(key, ko, category, en, null, null);
    }
  }

  /**
   * hiddenItems = PoB 숨김 베이스(고유 전용 · 내부, 10-08 C176) — 목록 · 검색엔 안 나오고 이름 정확 조회만(고유 툴팁의 베이스 수치). 옛
   * 데이터면 null. renamed = 패치로 이름만 바뀐 베이스(옛 이름 → 지금 이름), 옛 데이터면 null.
   */
  public record BaseItemData(
      String patch,
      List<ItemClass> classes,
      List<BaseItem> items,
      List<BaseItem> hiddenItems,
      Map<String, String> renamed) {}

  // ─────────────────────────── 옵션 ───────────────────────────

  public record ModTier(
      String id,
      String name,
      String nameKo,
      Integer level,
      Integer weight,
      List<String> text,
      List<String> textKo,
      // text 줄별 강조 용어 Id(mods.json keywords 사전 키 — 10-04 C132). 없으면 null
      List<List<String>> kw) {}

  /** 같은 계열(ModType)의 등급 사다리 — tiers[0] 이 1등급(레벨이 가장 높은 것). gen = prefix | suffix. */
  public record ModGroup(
      String modType,
      String gen,
      List<ModTier> tiers,
      // 게임 옵션 그룹(Mods.Families — 같은 그룹은 한 아이템에 하나, 10-29 R6-1). 없으면 null
      List<Integer> grp) {}

  /** 옵션 풀 — 같은 아이템 종류에서 스폰 태그 조합이 같은 베이스 묶음(갑옷은 방어 속성별로 갈린다). */
  public record ModPool(
      String key,
      String itemClass,
      String itemClassKo,
      String category,
      String variant,
      String variantKo,
      List<String> bases,
      List<ModGroup> groups) {}

  /** 풀 목록용 요약(옵션 본문 없이). */
  public record ModPoolSummary(
      String key,
      String itemClass,
      String itemClassKo,
      String category,
      String variant,
      String variantKo,
      int baseCount,
      int groupCount,
      // 이 풀의 베이스 이름(C528 — 묶음 풀 '잿빛 지팡이 · 불저항 지팡이' 의 베이스 고르기 · 검색)
      List<String> bases) {}

  public record ModData(
      String patch,
      List<ModPool> pools,
      Map<String, Keyword> keywords,
      // 풀 밖 옵션의 영 · 한 쌍(타락 · 에센스 · 영혼 핵 · 무기 국소 …) — 빌드 요약 번역 사전 보강(10-04 C133)
      List<ModPair> extra) {}

  public record ModPair(List<String> text, List<String> textKo) {}

  // ─────────────────────────── 증강물(룬 · 영혼 핵 · 우상 …) ───────────────────────────

  public record AugmentEffect(
      String target,
      String targetKo,
      List<String> targetClasses,
      List<String> lines,
      List<String> linesKo,
      // 결속 효과(인게임 "결속됨:" — SoulCoreStats.BondedStats, 10-09 C238). 없으면 null
      List<String> bondedLines,
      List<String> bondedLinesKo,
      // 분류 영어 표시(10-23 Q80 — SoulCoreStatCategories.Display 'All Equipment' · 'Weapon'). target 은
      // 걸러 내기 열쇠(분류 Id)라 따로. 없으면 null
      String targetEn) {}

  public record Augment(
      String name,
      String nameKo,
      String slug,
      String kind,
      String kindKo,
      Integer level,
      Integer limit,
      String limitText,
      String limitTextKo,
      Integer stackSize,
      List<AugmentEffect> effects,
      String icon,
      String image,
      // 장신구에 못 박음(SoulCores.CanSocketInJewellery=false, 10-29 A2) — 없으면 null(박을 수 있음)
      Boolean noJewellery) {

    Augment withEffects(List<AugmentEffect> effects) {
      return new Augment(
          name,
          nameKo,
          slug,
          kind,
          kindKo,
          level,
          limit,
          limitText,
          limitTextKo,
          stackSize,
          effects,
          icon,
          image,
          noJewellery);
    }
  }

  public record AugmentData(String patch, List<Augment> items) {}

  // ─────────────────────────── 고유 아이템 ───────────────────────────

  public record UniqueVariant(
      Integer index,
      String name,
      String nameKo,
      List<String> implicits,
      List<String> implicitsKo,
      List<String> explicits,
      List<String> explicitsKo,
      // 기본과 용어가 다른 변형만 자기 키워드 정의(빈 목록 = 없음), null 이면 고유 keywords 그대로(10-04 C117)
      List<Keyword> keywords) {}

  public record Unique(
      String name,
      String nameKo,
      String slug,
      String baseType,
      String baseTypeKo,
      String itemClass,
      String itemClassKo,
      String category,
      Integer requiredLevel,
      List<String> implicits,
      List<String> implicitsKo,
      List<String> explicits,
      List<String> explicitsKo,
      List<UniqueVariant> variants,
      Integer defaultVariant,
      // 로어(플레이버) 줄 — 위키 + 게임 FlavourText 매칭(tools/poe2-extract/wiki-uniques2.mjs, 10-01)
      List<String> flavour,
      List<String> flavourKo,
      // 리그 출처(해당 리그 기제를 돌려야 얻는다) — 데이터엔 있었는데 레코드에 없어 화면에 못 보였다(10-01, 443개 중 173개)
      String league,
      String image,
      // 주얼 반경(PoB "Radius: Small") — 트리 화면 꽂은 주얼의 연결 없이 찍기(From Nothing) 반경 · 엔진 아이템 원문(10-03 C74)
      String radius,
      // 기본 암시 · 옵션 줄의 강조 용어 정의(KeywordPopups, 인게임 Alt — 10-04 C112, 젬 Gem.keywords 와 같은 모양)
      List<Keyword> keywords,
      // 중복 사용 제한(주얼 "Limited to: 1", PoB 메타 줄 — 인게임 "중복 사용 제한: 1", 10-08 C197). 없으면 null
      String limit,
      // 더는 얻을 수 없는 고유(uniques.json legacy — PoB 'Source: No longer obtainable', 10-30 R12). 아니면
      // null
      Boolean legacy,
      // 베이스의 요구 능력치 — 목록 카드가 PoE1 처럼 힘 · 민첩 · 지능을 보인다. 목록 응답에만 채운다(아니면 null)
      Integer reqStr,
      Integer reqDex,
      Integer reqInt) {

    /** 제한 없는 옛 모양(시험 · 다시 짓는 곳용, 10-08 C197). */
    public Unique(
        String name,
        String nameKo,
        String slug,
        String baseType,
        String baseTypeKo,
        String itemClass,
        String itemClassKo,
        String category,
        Integer requiredLevel,
        List<String> implicits,
        List<String> implicitsKo,
        List<String> explicits,
        List<String> explicitsKo,
        List<UniqueVariant> variants,
        Integer defaultVariant,
        List<String> flavour,
        List<String> flavourKo,
        String league,
        String image,
        String radius,
        List<Keyword> keywords) {
      this(
          name,
          nameKo,
          slug,
          baseType,
          baseTypeKo,
          itemClass,
          itemClassKo,
          category,
          requiredLevel,
          implicits,
          implicitsKo,
          explicits,
          explicitsKo,
          variants,
          defaultVariant,
          flavour,
          flavourKo,
          league,
          image,
          radius,
          keywords,
          null,
          null,
          null,
          null,
          null);
    }

    /**
     * 목록용 — 베이스의 요구 능력치를 채우고, withKeywords 가 아니면 키워드 정의(고유 · 변형)를 뺀 사본. 툴팁은 상세 응답으로 그린다(10-04
     * C117).
     */
    public Unique forList(BaseItem base, boolean withKeywords) {
      List<UniqueVariant> vs =
          variants == null || withKeywords
              ? variants
              : variants.stream()
                  .map(v ->
                      new UniqueVariant(
                          v.index(),
                          v.name(),
                          v.nameKo(),
                          v.implicits(),
                          v.implicitsKo(),
                          v.explicits(),
                          v.explicitsKo(),
                          null))
                  .toList();
      return new Unique(
          name,
          nameKo,
          slug,
          baseType,
          baseTypeKo,
          itemClass,
          itemClassKo,
          category,
          requiredLevel,
          implicits,
          implicitsKo,
          explicits,
          explicitsKo,
          vs,
          defaultVariant,
          flavour,
          flavourKo,
          league,
          image,
          radius,
          withKeywords ? keywords : null,
          limit,
          legacy,
          base == null ? null : base.reqStr(),
          base == null ? null : base.reqDex(),
          base == null ? null : base.reqInt());
    }
  }

  public record UniqueData(String patch, List<Unique> items) {}

  // ─────────────────────────── 빌드(PoB2 코드) ───────────────────────────

  /** 빌드 요약 — PoB(PoE2) 코드 한 벌. 이름은 데이터와 맞춰 한국어를 붙이고, 못 맞추면 영문 그대로. */
  public record BuildSummary(
      String className,
      String classNameKo,
      String ascendancy,
      String ascendancyKo,
      Integer level,
      String treeVersion,
      List<BuildStat> stats,
      List<BuildSkill> skills,
      List<BuildItem> items,
      BuildTree tree,
      String treeLink,
      // 거래소 주소 경로의 리그(/trade2/search/poe2/<리그>) — 아이템 거래소 링크용(10-08). 사전에 없으면 null(게이트가 Standard)
      String tradeLeague) {}

  public record BuildStat(String key, Double value) {}

  // ── 업그레이드 가이드(PoB-PoE2 비교 계산기) — 증감은 모두 % (life 만 절대값) ──
  public record GuideBase(
      Double dps,
      Double ehp,
      Double life,
      Double es,
      Double maxHit,
      String skill,
      String skillKo) {}

  /** 칸을 비우면 — dps/ehp/maxHit 은 떨어지는 폭(음수). */
  public record GuideSlot(
      String slot,
      String item,
      String itemKo,
      String base,
      String rarity,
      Double dps,
      Double ehp,
      Double maxHit) {}

  /** 보조젬을 끄면 떨어지는 폭을 기여(양수)로 — applied=false 면 인게임에서 이 스킬에 적용되지 않는 보조. */
  public record GuideSupport(
      String name,
      String nameKo,
      String slug,
      Boolean applied,
      Double dps,
      Double ehp,
      // 계보(lineage) 젬 — 드물게 얻는다. 교체 추천에서 "쉽게 할 수 있는 교체"로 읽히지 않게 화면이 표시한다(2026-10-01)
      Boolean lineage) {}

  /** 특화·핵심 패시브를 빼면 떨어지는 폭을 기여(양수)로. */
  public record GuideNode(
      Integer id,
      String name,
      String nameKo,
      String type,
      String ascendancy,
      Double dps,
      Double ehp,
      // 빼면 풀리는 점수(10-14 P4 재분배 — guide2 freeable, 그 노드의 칸 기준). 전직 · 다리 노드면 null
      Integer free,
      // 무기 세트 전용 노드면 그 세트(1·2, 켜진 세트만 실린다 — 10-14 C316), 본 트리면 null
      Integer set) {}

  /** 고유 아이템으로 바꾸면 오르는 폭. */
  public record GuideSwap(
      String slot,
      String item,
      String itemKo,
      String slug,
      String image,
      String base,
      Double dps,
      Double ehp,
      Double maxHit,
      Double life,
      // 거래소 검색 쿼리(고유 이름, 10-08 C172)
      String tradeQuery) {}

  /** 옵션 목표 한 줄 — 그 칸 아이템에 이 계열의 최고 등급(최대 롤)을 더하면. */
  public record GuideMod(
      String modType,
      String gen,
      String tierName,
      String tierNameKo,
      List<String> lines,
      List<String> linesKo,
      Double dps,
      Double ehp) {}

  /** 칸별 옵션 목표 — 희귀·마법·일반 장비에 붙일 수 있는 옵션 중 DPS·EHP 를 가장 올리는 것. */
  public record GuideModTarget(
      String slot,
      String item,
      String itemKo,
      Integer tried,
      List<GuideMod> dps,
      List<GuideMod> ehp) {}

  /** 다음에 찍을 특화·핵심 — points = 가는 길 포함 필요 점수, dps/ehp = 길 전체를 찍었을 때 증감(%). */
  public record GuideNextNode(
      Integer id,
      String name,
      String nameKo,
      String type,
      Integer points,
      Double dps,
      Double ehp,
      String treeLink,
      // 켜진 무기 세트 노드에서 출발하는 길이면 그 세트(그 세트 점수로 찍는다, 10-14 C316), 본 트리면 null
      Integer set) {}

  public record BuildGuide(
      Boolean available,
      String error,
      Long elapsedMs,
      GuideBase base,
      Integer unappliedSupports,
      Boolean mainSkillCostWarning,
      List<GuideSlot> slots,
      List<GuideSupport> supports,
      List<GuideNode> nodes,
      List<GuideSwap> swapsDps,
      List<GuideSwap> swapsEhp,
      Integer tried,
      String gemWeakest,
      String gemWeakestKo,
      List<GuideSupport> gemSwaps,
      Integer gemTried,
      List<GuideModTarget> modTargets,
      List<GuideNextNode> nextDps,
      List<GuideNextNode> nextEhp,
      Integer nextTried,
      // 무기 세트를 나눠 쓰는 빌드면 이 가이드를 계산한 세트(1·2)와 주 세트(DPS 큰 쪽, 세트를 지정해 부르면 null), 아니면 둘 다 null(10-01)
      Integer weaponSet,
      Integer mainSet,
      // 레어 목표 — 칸마다 같은 베이스의 좋은 레어(2등급 중간 롤 접두3·접미3)로 바꾸면(10-02 사용자 요청)
      List<GuideRareTarget> rareTargets,
      // 안 찍은 본 트리 특화 · 핵심까지 가는 길 점수(≤ 8, 10-14 C323 — 다듬기 공통 패시브 재분배용). 없으면 null
      Map<Integer, Integer> nodeDist) {

    /** nodeDist 없는 생성(옛 호출 · 시험). */
    public BuildGuide(
        Boolean available,
        String error,
        Long elapsedMs,
        GuideBase base,
        Integer unappliedSupports,
        Boolean mainSkillCostWarning,
        List<GuideSlot> slots,
        List<GuideSupport> supports,
        List<GuideNode> nodes,
        List<GuideSwap> swapsDps,
        List<GuideSwap> swapsEhp,
        Integer tried,
        String gemWeakest,
        String gemWeakestKo,
        List<GuideSupport> gemSwaps,
        Integer gemTried,
        List<GuideModTarget> modTargets,
        List<GuideNextNode> nextDps,
        List<GuideNextNode> nextEhp,
        Integer nextTried,
        Integer weaponSet,
        Integer mainSet,
        List<GuideRareTarget> rareTargets) {
      this(
          available,
          error,
          elapsedMs,
          base,
          unappliedSupports,
          mainSkillCostWarning,
          slots,
          supports,
          nodes,
          swapsDps,
          swapsEhp,
          tried,
          gemWeakest,
          gemWeakestKo,
          gemSwaps,
          gemTried,
          modTargets,
          nextDps,
          nextEhp,
          nextTried,
          weaponSet,
          mainSet,
          rareTargets,
          null);
    }
  }

  /** 레어 목표만(10-02) — 가이드 뒤에 따로 불러온다(본 가이드가 4~6초 느려지지 않게). */
  public record GuideRares(
      Boolean available,
      String error,
      Long elapsedMs,
      Integer weaponSet,
      List<GuideRareTarget> rareTargets) {}

  /** 레어 목표 한 칸 — item/rarity = 지금 낀 것, dps/ehp = 그 축에 맞춰 고른 레어(없으면 null). */
  public record GuideRareTarget(
      String slot,
      String item,
      String itemKo,
      String rarity,
      String base,
      String baseKo,
      Integer tried,
      GuideRare dps,
      GuideRare ehp) {}

  /**
   * 고른 레어 — 옵션 줄(영문 PoB 모양 · 한국어 화면용)과 지금 아이템 대비 증감(%).
   *
   * <p>itemText = PoB 아이템 텍스트(영어, 엔진이 잰 것과 같은 모양 — 희귀도 · 이름 · 베이스 · 암시 · 옵션). PoB "Create custom" 에
   * 그대로 붙여 넣는다(10-02).
   */
  public record GuideRare(
      Double dps,
      Double ehp,
      List<String> lines,
      List<String> linesKo,
      String itemText,
      // 거래소 검색 쿼리(분류 + 옵션 85% 이상, 10-08 C172). 없으면 null
      String tradeQuery) {}

  /**
   * 엔진 재계산 한 줄 — PoB 가 저장해 둔 값(saved) · PoB-PoE2 엔진으로 다시 계산한 값(computed). set1·set2 = 무기 세트를 나눠 쓰는
   * 빌드일 때 세트별 재계산(아니면 null). computed 는 저장 당시 켜진 세트 값(저장값과 비교용).
   */
  public record BuildRecalcRow(
      String key, Double saved, Double computed, Double set1, Double set2) {}

  /**
   * 엔진 재계산 — available=false 면 이 서버에 엔진이 없다(pob2-src 미설치), error 는 계산 실패 사유. 경고 둘은 PoB 가 사이드바에만 띄우고
   * 수치엔 반영하지 않는 "인게임에선 안 되는" 상태: 적용되지 않는 보조젬 수, 주 스킬 비용 부족.
   */
  public record BuildRecalc(
      Boolean available,
      String error,
      Long elapsedMs,
      List<BuildRecalcRow> rows,
      Integer unappliedSupports,
      Boolean mainSkillCostWarning,
      Integer costWarnings,
      // 무기 세트를 나눠 쓰는 빌드면 저장 당시 켜진 세트·주 세트(DPS 가 큰 쪽), 아니면 null(10-01)
      Integer savedSet,
      Integer mainSet,
      // 빌드에 찍혔지만 엔진이 모르는 노드 — 그 효과는 위 수치에 없다(10-29 R4). 없으면 빈 목록
      List<BuildNode> engineMissingNodes,
      // 위 두 경고가 가리키는 이름(화면 언어로 고르게 영문 · 한글). 옛 API 응답이면 null
      List<net.luversof.api.poe.service.Named> unappliedSupportNames,
      List<net.luversof.api.poe.service.Named> costWarningSkills) {}

  public record BuildSkill(String slot, Boolean enabled, Boolean main, List<BuildGem> gems) {}

  public record BuildGem(
      String name,
      String nameKo,
      String slug,
      Integer level,
      Integer quality,
      Boolean support,
      Boolean enabled,
      String color,
      String image) {}

  public record BuildItem(
      String slot,
      String rarity,
      String name,
      String nameKo,
      String baseType,
      String baseTypeKo,
      String uniqueSlug,
      String baseSlug,
      String image,
      List<String> mods,
      List<String> modsKo,
      // mods 앞 N줄이 암시(PoB "Implicits: N") — 툴팁이 인게임처럼 구분선으로 가른다(10-04 C132)
      Integer implicitCount,
      // 옵션 줄의 강조 용어 정의(Alt 설명) — 고유도(10-04 C140)
      List<Keyword> keywords,
      // 고유 로어(플레이버) — 인게임 고유 툴팁 맨 아래(고유만, 10-04 C140)
      List<String> flavour,
      List<String> flavourKo,
      // 베이스(속성 칸 · 요구 사항 — PoE1 빌드 툴팁 짝, 10-04 C147). 키워드는 뺀 사본
      BaseItem base,
      // 품질 %(PoB "Quality: N") — 인게임 속성 칸 첫 줄. 0 이면 없음(10-04 C148)
      Integer quality,
      // 거래소 검색 쿼리(q JSON) — 고유는 이름, 레어 · 마법은 베이스 + 옵션(PoeTradeQueries, 10-08). 만들 수 없으면 null
      String tradeQuery,
      // 인게임 요구 레벨(10-08 C179, PoE1 짝) — PoB 원문 "LevelReq: N", 없으면 고유 요구 레벨, 그것도 없으면 null(화면은 베이스 요구
      // 레벨)
      Integer levelReq,
      // 실제 방어 수치(10-08 C184, PoE1 짝 — PoB 원문 최종값). 없으면 null
      net.luversof.api.poe.service.PoeBuild.Defences defences,
      // mods 와 1:1 줄 종류(10-23 Q117 — PoB {rune}{enchant}{fractured}{crafted}{desecrated}{mutated}
      // 태그, 예전엔 벗겨 모든 줄이
      // 파랑 · 룬/인챈트가 암시 칸에 섞였다). 태그 없으면 빈 문자열
      List<String> modKinds,
      // 아이템 레벨(PoB "Item Level: N", Q117 — 게임 ItemLevelPopup '아이템 레벨 {0}'). 없으면 null
      Integer itemLevel) {}

  public record BuildNode(Integer id, String name, String nameKo) {}

  public record BuildTree(
      Integer allocated,
      Integer ascendancyPoints,
      List<BuildNode> keystones,
      List<BuildNode> notables,
      List<BuildNode> ascendancyNodes,
      // 안 켠 퀘스트 보상(영구 보너스 — 포인트를 안 쓴다). 캠페인을 마칠 레벨 전이거나 옛 트리면 빈 목록
      List<QuestReward> missingRewards) {}

  /** 퀘스트 보상 노드 하나 — 효과 줄이 먼저다(이름만으로는 무엇인지 모른다). */
  public record QuestReward(
      Integer id, String name, String nameKo, List<String> stats, List<String> statsKo) {}

  // ─────────────────────────── 요약 ───────────────────────────

  public record Meta(
      String patch,
      int gems,
      int baseItems,
      int modPools,
      int augments,
      int uniques,
      boolean tree,
      String loadedAt,
      // 거래소 주소 경로의 리그(10-08 C172 — 가이드 조각이 거래소 링크에 쓴다). 사전에 없으면 null
      String tradeLeague) {}
}
