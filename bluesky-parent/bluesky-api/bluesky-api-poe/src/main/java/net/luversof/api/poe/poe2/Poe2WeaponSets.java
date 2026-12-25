package net.luversof.api.poe.poe2;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PoE2 무기 세트(1·2) — PoB-PoE2 는 저장된 빌드의 "지금 켜진 세트"(ItemSet weaponSet, 0.25 전엔 useSecondWeaponSet)
 * 하나로만 계산한다. 세트별 패시브 (WeaponSet1/2 노드, allocMode 1·2)와 세트별 무기는 그 세트가 켜졌을 때만 적용된다(CalcSetup
 * "Condition:WeaponSet1/2").
 *
 * <p>실빌드 60개 실측(10-01): 33개가 세트마다 패시브를 따로 찍었고(각 ~24점) 42개가 교체 무기를 들었으며, 18개는 세트 2가 켜진 채 저장됐다 — 세트를
 * 바꾸면 DPS 가 1.48M ↔ 213k(패스파인더 얼음 화살), EHP 가 14.2k ↔ 5.6k(스미스 오브 키타바)처럼 달라진다. 그래서 시뮬레이션·다듬기는 두 세트를
 * 각각 잰다(사용자 요청: "무기 슬롯 1, 2에 대해 시뮬레이션이 되어야 해").
 */
final class Poe2WeaponSets {

  private static final Pattern SET_NODES =
      Pattern.compile("<WeaponSet[12]\\b[^>]*\\bnodes=\"([^\"]*)\"");
  private static final Pattern SWAP_SLOT =
      Pattern.compile("<Slot\\b[^>]*\\bname=\"Weapon [12] Swap\"[^>]*>");
  private static final Pattern MAIN_SLOT =
      Pattern.compile("<Slot itemId=\"(\\d+)\" name=\"Weapon ([12])\"/>");
  private static final Pattern ITEM_ID = Pattern.compile("\\bitemId=\"(\\d+)\"");
  private static final Pattern SAVED_SECOND =
      Pattern.compile("<ItemSet\\b[^>]*\\b(?:weaponSet=\"2\"|useSecondWeaponSet=\"true\")");
  private static final Pattern ITEMS_TAG = Pattern.compile("(<(?:Items|ItemSet)\\b)([^>]*?)(/?>)");
  private static final Pattern ACTIVE_SET =
      Pattern.compile("\\s+(?:weaponSet|useSecondWeaponSet)=\"[^\"]*\"");

  private Poe2WeaponSets() {}

  /** 세트를 나눠 쓰는 빌드인가 — 세트별 패시브가 있거나 교체 무기 칸에 아이템이 있으면. */
  static boolean uses(String xml) {
    Matcher m = SET_NODES.matcher(xml);
    while (m.find()) {
      if (!m.group(1).isBlank()) {
        return true;
      }
    }
    Matcher s = SWAP_SLOT.matcher(xml);
    while (s.find()) {
      Matcher id = ITEM_ID.matcher(s.group());
      if (id.find() && !"0".equals(id.group(1))) {
        return true;
      }
    }
    return false;
  }

  /**
   * 세트 1 의 무기를 교체 칸에도 똑같이 든 빌드 — 가정 무기로 트리만 재는 계산용. 교체 칸이 비면 세트 2 로 무기 스킬을 못 써 PoB 가 말없이 세트 1 로 재고,
   * 두 세트가 늘 같은 값으로 나온다.
   */
  static String mirrorWeapons(String xml) {
    return MAIN_SLOT.matcher(xml).replaceAll("$0<Slot itemId=\"$1\" name=\"Weapon $2 Swap\"/>");
  }

  /** 켠 세트로 실제로 쟀는가 — 주 스킬을 그 세트 무기로 못 쓰면 PoB 가 말없이 다른 세트로 잰다. 그 값은 이 세트의 값이 아니다. */
  static boolean measured(java.util.Map<String, Double> values, int set) {
    Double used = values.get("WeaponSet");
    return used == null || used.intValue() == set;
  }

  /** 저장된 빌드에서 켜져 있던 세트(1 또는 2). */
  static int saved(String xml) {
    return SAVED_SECOND.matcher(xml).find() ? 2 : 1;
  }

  /**
   * 세트 1 또는 2를 켠 빌드 — Items 와 모든 ItemSet 에 켜진 세트를 적는다(PoB 는 활성 ItemSet 의 값을 쓴다). PoB 0.25 가 속성을
   * {@code weaponSet="1|2|3"} 으로 바꿔, 있던 값만 고치면 새 형식 빌드에서 아무 일도 안 일어난다 — 두 속성을 늘 새로 적는다.
   */
  static String withSet(String xml, int set) {
    String attrs = " weaponSet=\"" + set + "\" useSecondWeaponSet=\"" + (set == 2) + "\"";
    return ITEMS_TAG
        .matcher(xml)
        .replaceAll(m ->
            Matcher.quoteReplacement(
                m.group(1) + ACTIVE_SET.matcher(m.group(2)).replaceAll("") + attrs + m.group(3)));
  }
}
