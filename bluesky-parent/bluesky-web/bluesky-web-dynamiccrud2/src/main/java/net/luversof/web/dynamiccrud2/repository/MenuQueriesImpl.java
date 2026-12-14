package net.luversof.web.dynamiccrud2.repository;

import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * MenuRepository 조각: options(JSONB 칸)만 읽고 쓴다(DMT2 a48c57b). 행을 잠가 읽으므로 읽고 쓰는 사이에 다른 options 쓰기가 끼지
 * 않는다(먼저 읽어 둔 메뉴를 통째 저장하는 관리 화면은 이 기록을 덮을 수 있다). 잠금이 쓰기까지 이어지게 저장소와 같은 트랜잭션 매니저 안에서 돈다
 */
class MenuQueriesImpl implements MenuQueries {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final NamedParameterJdbcOperations jdbc;

  MenuQueriesImpl(NamedParameterJdbcOperations jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional(transactionManager = "dynamiccrud2TransactionManager")
  public Map<String, Object> updateOptions(UUID id, UnaryOperator<Map<String, Object>> change) {
    var params = new MapSqlParameterSource("id", id);
    var rows =
        jdbc.queryForList(
            "SELECT \"options\"::text FROM \"Menu\" WHERE \"id\" = :id FOR UPDATE",
            params,
            String.class);
    if (rows.isEmpty()) {
      return null;
    }
    var current =
        rows.get(0) == null
            ? null
            : JSON.readValue(rows.get(0), new TypeReference<Map<String, Object>>() {});
    var changed = change.apply(current);
    params.addValue(
        "options",
        changed == null ? null : JSON.writeValueAsString(changed),
        java.sql.Types.VARCHAR);
    jdbc.update(
        "UPDATE \"Menu\" SET \"options\" = CAST(:options AS JSONB) WHERE \"id\" = :id", params);
    return changed;
  }
}
