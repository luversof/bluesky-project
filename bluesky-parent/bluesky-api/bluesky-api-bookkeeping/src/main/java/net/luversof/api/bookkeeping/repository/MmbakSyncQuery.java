package net.luversof.api.bookkeeping.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 편한가계부 동기화 이력. */
@Repository
public class MmbakSyncQuery {

  /** 반영한 동기화 한 번. 개수는 내역만 센다. sourceLastDate 는 백업의 마지막 내역(없으면 null). */
  public record MmbakSync(
      Instant createdDate, LocalDate sourceLastDate, int created, int updated, int deleted) {}

  private final JdbcClient jdbcClient;

  public MmbakSyncQuery(@Qualifier("bookkeepingJdbcClient") JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  public void insert(UUID bookId, LocalDate sourceLastDate, int created, int updated, int deleted) {
    jdbcClient
        .sql(
            """
            INSERT INTO "MmbakSync" ("book_id", "sourceLastDate", "created", "updated", "deleted")
            VALUES (:bookId, CAST(:sourceLastDate AS DATE), :created, :updated, :deleted)
            """)
        .param("bookId", bookId)
        .param("sourceLastDate", sourceLastDate)
        .param("created", created)
        .param("updated", updated)
        .param("deleted", deleted)
        .update();
  }

  /** 최근 것부터. */
  public List<MmbakSync> latest(UUID bookId, int limit) {
    return jdbcClient
        .sql(
            """
            SELECT "createdDate", "sourceLastDate", "created", "updated", "deleted"
              FROM "MmbakSync"
             WHERE "book_id" = :bookId
             ORDER BY "id" DESC
             LIMIT :limit
            """)
        .param("bookId", bookId)
        .param("limit", limit)
        .query((rs, rowNum) ->
            new MmbakSync(
                rs.getObject("createdDate", OffsetDateTime.class).toInstant(),
                rs.getObject("sourceLastDate", LocalDate.class),
                rs.getInt("created"),
                rs.getInt("updated"),
                rs.getInt("deleted")))
        .list();
  }
}
