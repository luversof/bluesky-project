package net.luversof.web.dynamiccrud2.admin.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.luversof.web.dynamiccrud2.adapter.TableMeta;
import net.luversof.web.dynamiccrud2.adapter.TableMeta.IndexInfo;
import net.luversof.web.dynamiccrud2.adapter.TableRef;
import net.luversof.web.dynamiccrud2.domain.SearchOperator;

/** 검색 방식마다 인덱스를 쓰는지 - 실행 쿼리 모양(LOWER LIKE · = · 범위)과 인덱스 첫 컬럼 규칙 */
class SearchIndexUseTest {

  private static final TableMeta META =
      new TableMeta(
          new TableRef(null, "public", "t"),
          List.of(),
          List.of("id"),
          List.of(),
          Set.of("id", "a"),
          List.of(
              new IndexInfo("t_pkey", List.of("id"), true, true, false, false),
              new IndexInfo("idx_a_b", List.of("a", "b"), false, false, false, false),
              new IndexInfo("idx_lower_c", List.of("lower(c)"), false, false, false, true)));

  @Test
  void equalsAndRangeUseIndexOnlyOnLeadingColumn() {
    assertThat(SearchService.indexUse(META, "id", SearchOperator.EQUALS).ok()).isTrue();
    assertThat(SearchService.indexUse(META, "a", SearchOperator.RANGE).text()).contains("idx_a_b");
    // 복합 인덱스의 두 번째 컬럼은 단독으로 못 쓴다
    var second = SearchService.indexUse(META, "b", SearchOperator.EQUALS);
    assertThat(second.ok()).isFalse();
    assertThat(second.text()).contains("첫 컬럼이 아니라");
    // 식 인덱스는 컬럼 검색에 쓰지 않는다
    assertThat(SearchService.indexUse(META, "c", SearchOperator.EQUALS).ok()).isFalse();
  }

  @Test
  void likeOperatorsNeverUseIndexAndMissingMetaIsNotOk() {
    assertThat(SearchService.indexUse(META, "id", SearchOperator.CONTAINS).ok()).isFalse();
    assertThat(SearchService.indexUse(META, "a", SearchOperator.STARTS_WITH).ok()).isFalse();
    assertThat(SearchService.indexUse(null, "a", SearchOperator.EQUALS).ok()).isFalse();
  }

  private static SearchService.Candidate candidate(
      String label, boolean searchOn, SearchOperator op, boolean keywordOn) {
    return new SearchService.Candidate(
        label,
        label,
        net.luversof.web.dynamiccrud2.domain.InputType.TEXT,
        List.of(op),
        searchOn,
        op,
        true,
        keywordOn,
        java.util.Map.of(
            op, SearchService.indexUse(label.equals("unknown") ? null : META, label, op)),
        false,
        null,
        null,
        false);
  }

  /** 메뉴 관리 위 경고: 고른 검색칸 중 인덱스를 못 쓰는 것만(모르는 것 · 안 고른 것 제외), 통합 검색은 넣은 것 */
  @Test
  void slowFieldsWarnOnlyKnownSlowSearches() {
    var setup =
        new SearchService.SearchSetup(
            true,
            List.of(
                candidate("id", true, SearchOperator.EQUALS, false),
                candidate("a", true, SearchOperator.CONTAINS, false),
                candidate("b", false, SearchOperator.CONTAINS, false),
                candidate("unknown", true, SearchOperator.EQUALS, false)),
            List.of(
                candidate("a", false, SearchOperator.CONTAINS, true),
                candidate("b", false, SearchOperator.CONTAINS, false)),
            List.of());
    assertThat(setup.slowFields()).extracting(SearchService.Candidate::label).containsExactly("a");
    assertThat(setup.keywordFields())
        .extracting(SearchService.Candidate::label)
        .containsExactly("a");
  }
}
