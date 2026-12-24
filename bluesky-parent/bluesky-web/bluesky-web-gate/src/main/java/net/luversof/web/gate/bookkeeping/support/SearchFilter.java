package net.luversof.web.gate.bookkeeping.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.web.util.UriComponentsBuilder;

import net.luversof.web.gate.bookkeeping.constant.AssetKind;
import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance;
import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category;

/**
 * 검색 · 필터 칸 한 벌(GLOSSARY.md "검색" · "필터"). 내역과 통계가 같은 조각(entrySearch.jte)으로 그린다.
 *
 * @param action 폼이 보낼 주소
 * @param keep 검색어 · 필터 말고 지켜 둘 파라미터(이름 · 값 순서, 값이 비면 뺀다) - 내역은 달 · 보기, 통계는 탭 · 해 · 통화
 * @param searchable 검색칸을 보이나(자산 현황은 자산 필터만)
 * @param categorizable 분류 필터를 보이나
 */
public record SearchFilter(
    UUID bookId,
    String action,
    String[] keep,
    String q,
    List<UUID> categoryIds,
    List<UUID> assetIds,
    boolean searchable,
    boolean categorizable,
    List<AssetBalance> assets,
    Map<UUID, AssetBalance> assetsById,
    List<Category> categories,
    Map<UUID, Category> categoriesById) {

  public boolean searching() {
    return q != null && !q.isEmpty();
  }

  /** 분류 · 자산 필터가 걸렸나. */
  public boolean filtered() {
    return !categoryIds.isEmpty() || !assetIds.isEmpty();
  }

  /** 검색어 · 필터를 지켜 둘 파라미터(이름 · 값 순서). */
  public static String[] pairs(String q, List<UUID> categoryIds, List<UUID> assetIds) {
    var pairs = new ArrayList<String>();
    if (q != null && !q.isEmpty()) {
      pairs.add("q");
      pairs.add(q);
    }
    categoryIds.forEach(c -> {
      pairs.add("categoryId");
      pairs.add(c.toString());
    });
    assetIds.forEach(a -> {
      pairs.add("assetId");
      pairs.add(a.toString());
    });
    return pairs.toArray(String[]::new);
  }

  /** 조건 하나(name = q · categoryId · assetId)를 뺀 주소. */
  public String without(String name, UUID id) {
    return url(
        pairs(
            "q".equals(name) ? null : q,
            "categoryId".equals(name)
                ? categoryIds.stream().filter(c -> !c.equals(id)).toList()
                : categoryIds,
            "assetId".equals(name)
                ? assetIds.stream().filter(a -> !a.equals(id)).toList()
                : assetIds));
  }

  /** 자산 조건 칩 하나: 이름과 그 조건을 뺀 주소. */
  public record Chip(String label, String href) {}

  /** 자산 칩. 같은 종류가 넷 이상이면 "은행 (11)" 하나로 묶는다 - 자산 현황의 종류 칸에서 오면 칩만 다섯 줄이었다(375px). */
  public List<Chip> assetChips() {
    var byKind = new LinkedHashMap<AssetKind, List<UUID>>();
    assetIds.forEach(id -> {
      var asset = assetsById.get(id); // 모르는 자산이면 null 종류로 모은다(묶지 않는다)
      byKind
          .computeIfAbsent(asset == null ? null : asset.asset().kind(), k -> new ArrayList<>())
          .add(id);
    });
    var chips = new ArrayList<Chip>();
    byKind.forEach((kind, ids) -> {
      if (kind == null || ids.size() < 4) {
        ids.forEach(id ->
            chips.add(new Chip(BookkeepingView.assetName(assetsById, id), without("assetId", id))));
      } else {
        chips.add(
            new Chip(
                BookkeepingView.msg("bookkeeping.assetKind." + kind.name())
                    + " ("
                    + ids.size()
                    + ")",
                url(
                    pairs(
                        q,
                        categoryIds,
                        assetIds.stream().filter(id -> !ids.contains(id)).toList()))));
      }
    });
    return chips;
  }

  /** 조건을 모두 푼 주소. */
  public String cleared() {
    return url(new String[0]);
  }

  private String url(String[] conditions) {
    var builder = UriComponentsBuilder.fromPath(action);
    for (var list : List.of(keep, conditions)) {
      for (int i = 0; i + 1 < list.length; i += 2) {
        if (list[i + 1] != null && !list[i + 1].isEmpty()) {
          builder.queryParam(list[i], list[i + 1]);
        }
      }
    }
    return builder.encode().toUriString();
  }
}
