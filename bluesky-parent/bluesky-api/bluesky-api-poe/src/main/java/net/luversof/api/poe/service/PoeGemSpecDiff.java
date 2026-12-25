package net.luversof.api.poe.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 젬 스펙 시즌 비교(2026-12-10 사용자 요청: "비교하는 시즌 대비 젬의 스펙이 달라진 점") — tools/poe-extract/gem-specs.mjs 가 남긴
 * 시즌별 스펙(20레벨 · 품질 20, 랭킹 템플릿과 같은 기준) 두 벌을 젬마다 견준다.
 */
public final class PoeGemSpecDiff {

  private PoeGemSpecDiff() {}

  /** 스탯 문장 한 줄(영 · 한). */
  public record Line(String en, String ko) {

    /** 옛 시즌 보관본에는 게임 원문 표기("[Sacrifice|Sacrifices]")가 남아 있다 — 화면 글자로 고쳐야 같은 문장이 바뀐 것으로 안 보인다. */
    public Line {
      en = plain(en);
      ko = plain(ko);
    }

    private static String plain(String text) {
      return text == null ? null : text.replaceAll("\\[(?:[^\\]|]*\\|)?([^\\]|]*)\\]", "$1");
    }
  }

  /** 젬 하나의 스펙 — 이름 수치(치명 · 효율 · 배율 · 비용 …), 기본 피해 지수(증감만 의미), 스탯 문장, 품질 문장. */
  public record Spec(
      Map<String, Double> fields, Double damage, List<Line> lines, List<Line> quality) {}

  /** 시즌 스펙 파일(gem-specs.json · ranking-seasons/<시즌>.specs.json). */
  public record SpecFile(String patch, Map<String, Spec> specs) {}

  /**
   * 바뀐 점 하나. kind: field(key = 수치 이름, before/after = 값) · damage(after = 증감 %, 부호 포함) · line ·
   * quality(before 가 null 이면 새 문장, after 가 null 이면 빠진 문장). 한국어 문장은 beforeKo/afterKo, 수치는 영 · 한 같다.
   */
  public record Change(
      String kind, String key, String before, String after, String beforeKo, String afterKo) {}

  /** 두 시즌 모두 스펙이 있는 젬 중 바뀐 것만 — 한쪽에만 있는 젬은 뺀다(새 젬은 순위 칸의 NEW 가 이미 말한다). */
  public static Map<String, List<Change>> compare(SpecFile from, SpecFile to) {
    Map<String, List<Change>> out = new LinkedHashMap<>();
    if (from == null || to == null || from.specs() == null || to.specs() == null) {
      return out;
    }
    to.specs()
        .forEach((slug, after) -> {
          Spec before = from.specs().get(slug);
          if (before != null) {
            List<Change> changes = diff(before, after);
            if (!changes.isEmpty()) {
              out.put(slug, changes);
            }
          }
        });
    return out;
  }

  static List<Change> diff(Spec before, Spec after) {
    List<Change> out = new ArrayList<>();
    Map<String, Double> bf = before.fields() == null ? Map.of() : before.fields();
    Map<String, Double> af = after.fields() == null ? Map.of() : after.fields();
    Set<String> keys = new LinkedHashSet<>(af.keySet());
    keys.addAll(bf.keySet());
    for (String key : keys) {
      Double b = bf.get(key);
      Double a = af.get(key);
      if (!sameNumber(b, a)) {
        out.add(new Change("field", key, num(b), num(a), num(b), num(a)));
      }
    }
    if (before.damage() != null && after.damage() != null && before.damage() > 0) {
      double pct = (after.damage() / before.damage() - 1) * 100;
      if (Math.abs(pct) >= 0.5) {
        String text = String.format("%+.1f", pct);
        out.add(new Change("damage", null, null, text, null, text));
      }
    }
    lines("line", before.lines(), after.lines(), out);
    lines("quality", before.quality(), after.quality(), out);
    return out;
  }

  /** 같은 문장은 넘기고, 숫자만 다른 문장은 짝지어(전 → 후) 보이고, 나머지는 빠짐 · 새로 듦. */
  private static void lines(String kind, List<Line> before, List<Line> after, List<Change> out) {
    List<Line> removed = new ArrayList<>(before == null ? List.of() : before);
    List<Line> added = new ArrayList<>();
    for (Line line : after == null ? List.<Line>of() : after) {
      int idx = indexOfSame(removed, line);
      if (idx >= 0) {
        removed.remove(idx);
      } else {
        added.add(line);
      }
    }
    for (Line a : added) {
      Line pair = null;
      for (Line r : removed) {
        if (template(r.en()).equals(template(a.en()))) {
          pair = r;
          break;
        }
      }
      if (pair != null) {
        removed.remove(pair);
        out.add(new Change(kind, null, pair.en(), a.en(), pair.ko(), a.ko()));
      } else {
        out.add(new Change(kind, null, null, a.en(), null, a.ko()));
      }
    }
    for (Line r : removed) {
      out.add(new Change(kind, null, r.en(), null, r.ko(), null));
    }
  }

  /** 영문이 같거나, 영문 표현만 다듬어지고 한국어(수치 포함)는 그대로인 문장. */
  private static int indexOfSame(List<Line> lines, Line line) {
    for (int i = 0; i < lines.size(); i++) {
      Line other = lines.get(i);
      if (Objects.equals(other.en(), line.en())
          || (line.ko() != null && !line.ko().equals(line.en()) && line.ko().equals(other.ko()))) {
        return i;
      }
    }
    return -1;
  }

  private static String template(String text) {
    return text == null ? "" : text.replaceAll("[-+]?\\d+(\\.\\d+)?", "#");
  }

  private static boolean sameNumber(Double a, Double b) {
    return a == null ? b == null : b != null && Math.abs(a - b) < 1e-9;
  }

  private static String num(Double v) {
    if (v == null) {
      return null;
    }
    return v == Math.rint(v)
        ? String.valueOf(v.longValue())
        : String.valueOf(Math.round(v * 1000) / 1000.0);
  }
}
