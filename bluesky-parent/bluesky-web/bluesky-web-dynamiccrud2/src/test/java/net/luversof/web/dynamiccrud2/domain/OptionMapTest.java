package net.luversof.web.dynamiccrud2.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** 사람이 정하는 설정은 options(jsonb) 키로 둔다(DMT2 0485bea UDP-6627) */
class OptionMapTest {

  @Test
  void menuKeepsPageSizeAndDropsFalseFlags() {
    var menu = new Menu();
    assertThat(menu.getOptions()).containsExactly(Map.entry("pageSize", 15));
    menu.setEnableExcel(true);
    menu.setListHidden("a\n b \n");
    assertThat(menu.isEnableExcel()).isTrue();
    assertThat(menu.listHiddenLabels()).containsExactly("a", "b");
    menu.setEnableExcel(false);
    menu.setListHidden(" ");
    assertThat(menu.getOptions()).containsOnlyKeys("pageSize");
  }

  @Test
  void dbFieldReadsJsonValues() {
    var field = new DbField();
    // jsonb 를 읽으면 숫자 · 참거짓이 Integer · Boolean 로 온다
    field.setOptions(
        new java.util.LinkedHashMap<>(
            Map.of("inputType", "NUMBER", "maxLength", 10, "sortable", true, "updatable", false)));
    assertThat(field.getInputType()).isEqualTo(InputType.NUMBER);
    assertThat(field.getMaxLength()).isEqualTo(10);
    assertThat(field.isSortable()).isTrue();
    assertThat(field.isUpdatable()).isFalse();
    assertThat(field.isRequired()).isFalse();
    field.setUpdatable(null);
    field.setSortable(false);
    assertThat(field.getOptions()).containsOnlyKeys("inputType", "maxLength");
  }
}
