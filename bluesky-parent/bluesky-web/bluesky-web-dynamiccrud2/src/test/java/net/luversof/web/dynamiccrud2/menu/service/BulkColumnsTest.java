package net.luversof.web.dynamiccrud2.menu.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** 엑셀로 입력: 칸 이름은 양식 제목 · 목록 제목(별칭) · 파라미터 이름 모두 받고, 어디에도 없는 이름은 막는다(12-02) */
class BulkColumnsTest {

  // tag_key: 라벨 "태그 키", 조회 별칭 AS '태그' / memo: 라벨 없음
  private final MenuPageService.BulkForm form =
      new MenuPageService.BulkForm(
          null,
          null,
          List.of("tag_key", "memo"),
          List.of("태그 키", "memo"),
          List.of(List.of("태그 키", "태그", "tag_key"), List.of("memo")),
          Set.of("idx", "번호", "tag_key", "태그", "memo", "등록일"));

  @Test
  void templateListAndParamNamesAllFillTheSameParam() {
    assertThat(form.inputs(Map.of("태그 키", " a ", "memo", "m")))
        .containsEntry("tag_key", "a")
        .containsEntry("memo", "m");
    assertThat(form.inputs(Map.of("태그", "b")))
        .as("목록 엑셀 제목(별칭)")
        .containsEntry("tag_key", "b")
        .containsEntry("memo", null);
    assertThat(form.inputs(Map.of("tag_key", "c"))).containsEntry("tag_key", "c");
    assertThat(form.inputs(Map.of("태그 키", "x", "태그", "y")))
        .as("양식 제목이 먼저")
        .containsEntry("tag_key", "x");
  }

  @Test
  void unknownColumnsAreReportedButListOnlyColumnsPass() {
    assertThat(form.unknownColumns(List.of("번호", "태그", "memo", "등록일"))).as("목록 엑셀 그대로").isEmpty();
    assertThat(form.unknownColumns(List.of("태그 키", "메모"))).containsExactly("메모");
  }
}
