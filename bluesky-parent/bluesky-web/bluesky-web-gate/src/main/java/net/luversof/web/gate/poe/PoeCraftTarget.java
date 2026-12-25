package net.luversof.web.gate.poe;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import net.luversof.web.gate.poe.dto.PoeBaseItem;
import net.luversof.web.gate.poe.dto.PoeModItemClass;

/**
 * 베이스가 PoE1 제작 화면에서 어느 종류 · 변형인가 — 제작 화면의 베이스 검색과 베이스 상세가 함께 쓴다.
 *
 * @param variant 변형이 없는 종류면 null
 */
public record PoeCraftTarget(
    PoeBaseItem base, PoeModItemClass itemClass, PoeModItemClass.Variant variant) {

  /** 제작 대상이 아니면(플라스크 일부, 분광 · 무궁한 주얼 등) null. */
  public static PoeCraftTarget of(PoeBaseItem base, List<PoeModItemClass> classes) {
    PoeModItemClass c =
        classes.stream()
            .filter(x -> x.itemClass().equals(base.itemClass()))
            .findFirst()
            .orElse(null);
    if (c == null) {
      return null;
    }
    if (c.variants() == null || c.variants().isEmpty()) {
      return new PoeCraftTarget(base, c, null);
    }
    String attribute = attributeVariant(base);
    PoeModItemClass.Variant hit =
        c.variants().stream()
            .filter(x -> x.bases() != null && x.bases().contains(base.name()))
            .findFirst()
            .orElseGet(() ->
                c.variants().stream()
                    .filter(x -> x.key().equals(attribute))
                    .findFirst()
                    .orElse(null));
    return hit == null ? null : new PoeCraftTarget(base, c, hit);
  }

  public String variantKey() {
    return variant == null ? "" : variant.key();
  }

  public String url() {
    return "/poe/craft?itemClass="
        + enc(itemClass.itemClass())
        + (variant == null ? "" : "&variant=" + enc(variant.key()))
        + "&base="
        + enc(base.name());
  }

  private static String enc(String s) {
    return URLEncoder.encode(s, StandardCharsets.UTF_8);
  }

  /** 요구 능력치로 본 방어구 변형 태그 — 변형마다 붙는 옵션이 다르다(보호막 = 지능, 방어도 = 힘, 회피 = 민첩). 요구가 없으면 빈 값. */
  public static String attributeVariant(PoeBaseItem b) {
    boolean str = b.reqStr() > 0;
    boolean dex = b.reqDex() > 0;
    boolean in = b.reqInt() > 0;
    if (str && dex && in) {
      return "str_dex_int_armour";
    }
    if (str && dex) {
      return "str_dex_armour";
    }
    if (str && in) {
      return "str_int_armour";
    }
    if (dex && in) {
      return "dex_int_armour";
    }
    if (str) {
      return "str_armour";
    }
    if (dex) {
      return "dex_armour";
    }
    return in ? "int_armour" : "";
  }
}
