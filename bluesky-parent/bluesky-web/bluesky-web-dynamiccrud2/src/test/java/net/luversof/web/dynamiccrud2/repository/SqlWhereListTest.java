package net.luversof.web.dynamiccrud2.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.web.dynamiccrud2.admin.service.SettingLogService;

/** 이력 찾기 여러 개 고르기(12-03): 빈 목록은 안 거르고, 고른 값은 IN 으로(UUID 는 그대로 - PostgreSQL uuid 칸) */
class SqlWhereListTest {

  @Test
  void emptyListAddsNoCondition() {
    var where =
        new SqlWhere()
            .whenAny(List.of(), "`username` IN (:usernames)", "usernames")
            .whenAny(null, "`target` IN (:targets)", "targets");
    assertThat(where.sql()).isEmpty();
  }

  @Test
  void pickedValuesBecomeOneInCondition() {
    var id = UUID.randomUUID();
    var where =
        new SqlWhere()
            .whenAny(List.of("a", "b"), "`username` IN (:usernames)", "usernames")
            .whenAny(List.of(id), "`menuQuery_id` IN (:queryIds)", "queryIds");
    assertThat(where.sql())
        .isEqualTo(" WHERE `username` IN (:usernames) AND `menuQuery_id` IN (:queryIds)");
    assertThat(where.params().getValue("usernames")).isEqualTo(List.of("a", "b"));
    assertThat(where.params().getValue("queryIds")).isEqualTo(List.of(id));
  }

  @Test
  void filterDropsBlankAndRepeatedPicks() {
    var filter =
        new SettingLogService.Filter(
            java.util.Arrays.asList("a", " ", null, "a", " b "), null, null, null);
    assertThat(filter.usernames()).containsExactly("a", "b");
    assertThat(filter.targets()).isEmpty();
  }
}
