package net.luversof.api.bookkeeping.repository;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import net.luversof.api.bookkeeping.domain.Entry;

/**
 * 원본 ID("externalId") 칼럼 쿼리. 편한가계부 동기화만 쓴다.
 *
 * <p>칼럼을 도메인 레코드에 두지 않는다 - 레코드에 있으면 다른 수정 경로의 save 가 값을 모른 채 NULL 로 덮는다. 레코드에 없는 칼럼은 Spring Data
 * JDBC 의 UPDATE 가 건드리지 않는다.
 */
@Repository
public class ExternalIdQuery {

  /** externalId 가 있는 테이블. 테이블 이름은 이 값만 SQL 에 넣는다. */
  public enum Table {
    ASSET("\"Asset\""),
    CATEGORY("\"Category\""),
    ENTRY("\"Entry\"");

    private final String sql;

    Table(String sql) {
      this.sql = sql;
    }
  }

  /** 가져온 내역과 그 원본 ID. */
  public record ImportedEntry(String externalId, Entry entry) {}

  private final JdbcClient jdbcClient;
  private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

  public ExternalIdQuery(
      @Qualifier("bookkeepingJdbcClient") JdbcClient jdbcClient,
      @Qualifier("bookkeepingNamedParameterJdbcTemplate")
          NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
    this.jdbcClient = jdbcClient;
    this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
  }

  /** 가계부에서 externalId 가 있는 행의 id → externalId. */
  public Map<UUID, String> externalIds(Table table, UUID bookId) {
    var result = new HashMap<UUID, String>();
    jdbcClient
        .sql(
            "SELECT \"id\", \"externalId\" FROM "
                + table.sql
                + " WHERE \"book_id\" = :bookId AND \"externalId\" IS NOT NULL")
        .param("bookId", bookId)
        .query(rs -> {
          result.put(rs.getObject("id", UUID.class), rs.getString("externalId"));
        });
    return result;
  }

  /** 동기화로 들어온 내역이 하나라도 있나. */
  public boolean hasImportedEntries(UUID bookId) {
    return jdbcClient
        .sql(
            "SELECT EXISTS(SELECT 1 FROM \"Entry\""
                + " WHERE \"book_id\" = :bookId AND \"externalId\" IS NOT NULL)")
        .param("bookId", bookId)
        .query(Boolean.class)
        .single();
  }

  public void setExternalId(Table table, UUID id, String externalId) {
    jdbcClient
        .sql("UPDATE " + table.sql + " SET \"externalId\" = :externalId WHERE \"id\" = :id")
        .param("externalId", externalId)
        .param("id", id)
        .update();
  }

  /** 가계부의 가져온 내역 전부. */
  public List<ImportedEntry> importedEntries(UUID bookId) {
    return jdbcClient
        .sql(
            "SELECT "
                + EntryQuery.COLUMNS
                + ", \"externalId\" FROM \"Entry\" WHERE \"book_id\" = :bookId AND \"externalId\" IS NOT NULL")
        .param("bookId", bookId)
        .query((rs, i) -> new ImportedEntry(rs.getString("externalId"), EntryQuery.mapEntry(rs, i)))
        .list();
  }

  public void insertEntries(List<ImportedEntry> entries) {
    namedParameterJdbcTemplate.batchUpdate(
        "INSERT INTO \"Entry\" ("
            + EntryQuery.COLUMNS
            + ", \"externalId\") VALUES (:id, :bookId, :type, :entryDate, :entryTime, :amount, :toAmount,"
            + " :assetId, :toAssetId, :categoryId, :content, :memo, :installmentMonths, :createdBy,"
            + " :createdDate, :externalId)",
        entries.stream()
            .map(e -> params(e.entry()).addValue("externalId", e.externalId()))
            .toArray(MapSqlParameterSource[]::new));
  }

  /** 기록자 · 기록 시각 · externalId 는 그대로 둔다. */
  public void updateEntries(List<Entry> entries) {
    namedParameterJdbcTemplate.batchUpdate(
        """
        UPDATE "Entry" SET "type" = :type, "entryDate" = :entryDate, "entryTime" = :entryTime,
               "amount" = :amount, "toAmount" = :toAmount, "asset_id" = :assetId, "toAsset_id" = :toAssetId,
               "category_id" = :categoryId, "content" = :content, "memo" = :memo,
               "installmentMonths" = :installmentMonths
         WHERE "id" = :id AND "book_id" = :bookId
        """,
        entries.stream().map(ExternalIdQuery::params).toArray(MapSqlParameterSource[]::new));
  }

  public void deleteEntries(UUID bookId, Collection<UUID> ids) {
    if (ids.isEmpty()) {
      return;
    }
    jdbcClient
        .sql("DELETE FROM \"Entry\" WHERE \"book_id\" = :bookId AND \"id\" IN (:ids)")
        .param("bookId", bookId)
        .param("ids", ids)
        .update();
  }

  private static MapSqlParameterSource params(Entry e) {
    return new MapSqlParameterSource()
        .addValue("id", e.id())
        .addValue("bookId", e.bookId())
        .addValue("type", e.type().name())
        .addValue("entryDate", e.entryDate())
        .addValue("entryTime", e.entryTime())
        .addValue("amount", e.amount())
        .addValue("toAmount", e.toAmount())
        .addValue("assetId", e.assetId())
        .addValue("toAssetId", e.toAssetId())
        .addValue("categoryId", e.categoryId())
        .addValue("content", e.content())
        .addValue("memo", e.memo())
        .addValue("installmentMonths", e.installmentMonths())
        .addValue("createdBy", e.createdBy())
        .addValue("createdDate", Timestamp.from(e.createdDate()));
  }
}
