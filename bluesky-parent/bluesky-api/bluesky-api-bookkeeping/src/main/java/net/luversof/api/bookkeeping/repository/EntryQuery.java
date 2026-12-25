package net.luversof.api.bookkeeping.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import net.luversof.api.bookkeeping.constant.CategoryKind;
import net.luversof.api.bookkeeping.constant.EntryType;
import net.luversof.api.bookkeeping.domain.CategoryTotal;
import net.luversof.api.bookkeeping.domain.DailyTotal;
import net.luversof.api.bookkeeping.domain.Entry;

/** 내역 조회 쿼리: 잔액 증감 · 사용 여부 · 검색 · 일별 / 분류별 합. 모두 book_id 로 한정한다. */
@Repository
public class EntryQuery {

  static final String COLUMNS =
      """
      "id", "book_id", "type", "entryDate", "entryTime", "amount", "toAmount", "asset_id", "toAsset_id",
      "category_id", "content", "memo", "installmentMonths", "createdBy", "createdDate"
      """;

  private final JdbcClient jdbcClient;

  public EntryQuery(@Qualifier("bookkeepingJdbcClient") JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  /** 자산별 내역 증감 합. 수입 +amount, 지출 · 이체 나감 -amount, 이체 들어옴 +toAmount. 내역 없는 자산은 빠진다. */
  public Map<UUID, BigDecimal> balanceDeltas(UUID bookId) {
    var result = new HashMap<UUID, BigDecimal>();
    jdbcClient
        .sql(
            """
            SELECT "assetId", SUM("delta") AS "delta" FROM (
              SELECT "asset_id" AS "assetId",
                     CASE WHEN "type" = 'INCOME' THEN "amount" ELSE -"amount" END AS "delta"
                FROM "Entry" WHERE "book_id" = :bookId
              UNION ALL
              SELECT "toAsset_id", "toAmount" FROM "Entry" WHERE "book_id" = :bookId AND "type" = 'TRANSFER'
            ) t GROUP BY "assetId"
            """)
        .param("bookId", bookId)
        .query(rs -> {
          result.put(rs.getObject("assetId", UUID.class), rs.getBigDecimal("delta"));
        });
    return result;
  }

  /** 하루 · 자산별 내역 증감(balanceDeltas 와 같은 규칙). 자산 추이가 가계부 월로 쌓는다. */
  public record AssetDayDelta(LocalDate date, UUID assetId, BigDecimal delta) {}

  public List<AssetDayDelta> dailyBalanceDeltas(UUID bookId, LocalDate to) {
    return jdbcClient
        .sql(
            """
            SELECT "date", "assetId", SUM("delta") AS "delta" FROM (
              SELECT "entryDate" AS "date", "asset_id" AS "assetId",
                     CASE WHEN "type" = 'INCOME' THEN "amount" ELSE -"amount" END AS "delta"
                FROM "Entry" WHERE "book_id" = :bookId AND "entryDate" <= :to
              UNION ALL
              SELECT "entryDate", "toAsset_id", "toAmount" FROM "Entry"
               WHERE "book_id" = :bookId AND "type" = 'TRANSFER' AND "entryDate" <= :to
            ) t GROUP BY "date", "assetId"
            """)
        .param("bookId", bookId)
        .param("to", to)
        .query((rs, rowNum) ->
            new AssetDayDelta(
                rs.getObject("date", LocalDate.class),
                rs.getObject("assetId", UUID.class),
                rs.getBigDecimal("delta")))
        .list();
  }

  public boolean existsByAssetId(UUID assetId) {
    return jdbcClient
        .sql(
            """
            SELECT EXISTS (SELECT 1 FROM "Entry" WHERE "asset_id" = :id OR "toAsset_id" = :id)
            """)
        .param("id", assetId)
        .query(Boolean.class)
        .single();
  }

  public boolean existsByCategoryIdIn(Collection<UUID> categoryIds) {
    return jdbcClient
        .sql("SELECT EXISTS (SELECT 1 FROM \"Entry\" WHERE \"category_id\" IN (:ids))")
        .param("ids", categoryIds)
        .query(Boolean.class)
        .single();
  }

  /** 분류마다 내역 건수(내역이 없는 분류는 없다). 소분류의 내역은 대분류에 더하지 않는다. */
  public Map<UUID, Long> countByCategory(UUID bookId) {
    var counts = new HashMap<UUID, Long>();
    jdbcClient
        .sql(
            "SELECT \"category_id\", COUNT(*) FROM \"Entry\""
                + " WHERE \"book_id\" = :bookId AND \"category_id\" IS NOT NULL"
                + " GROUP BY \"category_id\"")
        .param("bookId", bookId)
        .query(rs -> {
          counts.put(rs.getObject(1, UUID.class), rs.getLong(2));
        });
    return counts;
  }

  /** 이 분류를 쓰는 내역 · 반복 · 즐겨찾기를 모두 다른 분류로 옮긴다(분류 합치기). */
  public void moveCategory(UUID from, UUID to) {
    for (var table : List.of("Entry", "BookRecurring", "BookFavorite")) {
      jdbcClient
          .sql("UPDATE \"" + table + "\" SET \"category_id\" = :to WHERE \"category_id\" = :from")
          .param("to", to)
          .param("from", from)
          .update();
    }
  }

  /**
   * 내역 검색. 최근 날짜 · 시간 먼저.
   *
   * @param from 시작일(포함), null 이면 처음부터
   * @param to 종료일(포함), null 이면 끝까지
   * @param q 내용 · 메모 부분 일치(대소문자 무시) 또는 금액 일치({@link #amountOf}), null 이면 조건 없음
   * @param categoryIds 이 분류들 중 하나(대분류를 고르면 서비스가 소분류까지 넣는다), null 이면 조건 없음
   * @param assetIds 이 자산들 중 하나에서 나가거나 들어온 것, null 이면 조건 없음
   * @param limit 최대 행 수
   */
  public List<Entry> search(
      UUID bookId,
      LocalDate from,
      LocalDate to,
      String q,
      Collection<UUID> categoryIds,
      Collection<UUID> assetIds,
      int limit) {
    var sql =
        new StringBuilder("SELECT ")
            .append(COLUMNS)
            .append(" FROM \"Entry\" WHERE \"book_id\" = :bookId");
    var params = new HashMap<String, Object>();
    params.put("bookId", bookId);
    if (from != null) {
      sql.append(" AND \"entryDate\" >= :from");
      params.put("from", from);
    }
    if (to != null) {
      sql.append(" AND \"entryDate\" <= :to");
      params.put("to", to);
    }
    appendQ(sql, params, q, "");
    if (categoryIds != null) {
      sql.append(" AND \"category_id\" IN (:categoryIds)");
      params.put("categoryIds", categoryIds);
    }
    if (assetIds != null) {
      sql.append(" AND (\"asset_id\" IN (:assetIds) OR \"toAsset_id\" IN (:assetIds))");
      params.put("assetIds", assetIds);
    }
    sql.append(
        " ORDER BY \"entryDate\" DESC, \"entryTime\" DESC NULLS LAST, \"createdDate\" DESC LIMIT :limit");
    params.put("limit", limit);
    return jdbcClient.sql(sql.toString()).params(params).query(EntryQuery::mapEntry).list();
  }

  /** 검색 자동완성: q 가 들어간 내용 · 메모를 많이 쓴 순(같으면 가나다). */
  public List<String> suggest(UUID bookId, String q, int limit) {
    return jdbcClient
        .sql(
            """
            SELECT t FROM (
              SELECT "content" AS t FROM "Entry" WHERE "book_id" = :bookId AND "content" ILIKE :q ESCAPE '\\'
              UNION ALL
              SELECT "memo" AS t FROM "Entry" WHERE "book_id" = :bookId AND "memo" ILIKE :q ESCAPE '\\'
            ) s GROUP BY t ORDER BY COUNT(*) DESC, t LIMIT :limit
            """)
        .param("bookId", bookId)
        .param("q", "%" + escapeLike(q.strip()) + "%")
        .param("limit", limit)
        .query(String.class)
        .list();
  }

  /** until 까지의 내역 중 가장 늦은 날짜. 내역이 없으면 null. */
  public LocalDate lastDate(UUID bookId, LocalDate until) {
    var rows =
        jdbcClient
            .sql(
                "SELECT MAX(\"entryDate\") FROM \"Entry\""
                    + " WHERE \"book_id\" = :bookId AND \"entryDate\" <= :until")
            .param("bookId", bookId)
            .param("until", until)
            .query(LocalDate.class)
            .list();
    return rows.isEmpty() ? null : rows.get(0);
  }

  /** 가장 이른 내역 날짜. 내역이 없으면 null. */
  public LocalDate firstDate(UUID bookId) {
    var rows =
        jdbcClient
            .sql("SELECT MIN(\"entryDate\") FROM \"Entry\" WHERE \"book_id\" = :bookId")
            .param("bookId", bookId)
            .query(LocalDate.class)
            .list();
    return rows.isEmpty() ? null : rows.get(0);
  }

  /**
   * 통계에서 빼는 분류(자신 또는 대분류가 statsExcluded)의 내역을 거르는 조건. 수입 · 지출 합계 쿼리에만 붙인다 - 잔액 쿼리에는 붙이지 않는다(그 돈은
   * 순자산에 그대로 있고, 통계의 "그 밖의 변화" 로 보인다). e 는 Entry 별칭.
   */
  static final String COUNTED_IN_STATS =
      """
         AND NOT EXISTS (SELECT 1 FROM "Category" xc LEFT JOIN "Category" xp ON xp."id" = xc."parent_id"
                          WHERE xc."id" = e."category_id"
                            AND (xc."statsExcluded" OR COALESCE(xp."statsExcluded", FALSE)))
      """;

  /** 하루 · 통화별 수입 · 지출 합. 통화는 내역 자산의 통화. 내역 없는 날은 빠진다. */
  public List<DailyTotal> dailyTotals(UUID bookId, LocalDate from, LocalDate to) {
    return jdbcClient
        .sql(
            """
            SELECT e."entryDate" AS "date", a."currency" AS "currency",
                   SUM(CASE WHEN e."type" = 'INCOME' THEN e."amount" ELSE 0 END) AS "income",
                   SUM(CASE WHEN e."type" = 'EXPENSE' THEN e."amount" ELSE 0 END) AS "expense"
              FROM "Entry" e JOIN "Asset" a ON a."id" = e."asset_id"
             WHERE e."book_id" = :bookId AND e."type" <> 'TRANSFER'
               AND e."entryDate" BETWEEN :from AND :to
            """
                + COUNTED_IN_STATS
                + """
                 GROUP BY e."entryDate", a."currency"
                 ORDER BY e."entryDate", a."currency"
                """)
        .param("bookId", bookId)
        .param("from", from)
        .param("to", to)
        .query((rs, rowNum) ->
            new DailyTotal(
                rs.getObject("date", LocalDate.class),
                rs.getString("currency"),
                rs.getBigDecimal("income"),
                rs.getBigDecimal("expense")))
        .list();
  }

  /** 분류 · 통화별 합(수입 · 지출). 큰 금액 먼저. */
  public List<CategoryTotal> categoryTotals(UUID bookId, LocalDate from, LocalDate to) {
    return jdbcClient
        .sql(
            """
            SELECT e."category_id" AS "categoryId", c."kind" AS "kind", a."currency" AS "currency",
                   SUM(e."amount") AS "amount"
              FROM "Entry" e
              JOIN "Asset" a ON a."id" = e."asset_id"
              JOIN "Category" c ON c."id" = e."category_id"
             WHERE e."book_id" = :bookId AND e."type" <> 'TRANSFER'
               AND e."entryDate" BETWEEN :from AND :to
            """
                + COUNTED_IN_STATS
                + """
                 GROUP BY e."category_id", c."kind", a."currency"
                 ORDER BY "amount" DESC
                """)
        .param("bookId", bookId)
        .param("from", from)
        .param("to", to)
        .query((rs, rowNum) ->
            new CategoryTotal(
                rs.getObject("categoryId", UUID.class),
                CategoryKind.valueOf(rs.getString("kind")),
                rs.getString("currency"),
                rs.getBigDecimal("amount")))
        .list();
  }

  /** 하루 · 분류 · 통화별 합. 통계가 가계부 월(월 시작일)로 다시 묶는다. */
  public record CategoryDayTotal(
      LocalDate date, UUID categoryId, CategoryKind kind, String currency, BigDecimal amount) {}

  /**
   * @param assetIds 이 자산들의 내역만, null 이면 조건 없음
   * @param q 내용 · 메모 부분 일치(대소문자 무시) 또는 금액 일치({@link #amountOf}), 비면 조건 없음
   */
  public List<CategoryDayTotal> categoryDailyTotals(
      UUID bookId, LocalDate from, LocalDate to, Collection<UUID> assetIds, String q) {
    var where = new StringBuilder();
    var params = new HashMap<String, Object>();
    params.put("bookId", bookId);
    params.put("from", from);
    params.put("to", to);
    if (assetIds != null) {
      where.append(" AND e.\"asset_id\" IN (:assetIds)");
      params.put("assetIds", assetIds);
    }
    appendQ(where, params, q, "e.");
    return jdbcClient
        .sql(
            """
            SELECT e."entryDate" AS "date", e."category_id" AS "categoryId", c."kind" AS "kind",
                   a."currency" AS "currency", SUM(e."amount") AS "amount"
              FROM "Entry" e
              JOIN "Asset" a ON a."id" = e."asset_id"
              JOIN "Category" c ON c."id" = e."category_id"
             WHERE e."book_id" = :bookId AND e."type" <> 'TRANSFER'
               AND e."entryDate" BETWEEN :from AND :to\
            """
                + COUNTED_IN_STATS
                + where
                + """

                 GROUP BY e."entryDate", e."category_id", c."kind", a."currency"
                """)
        .params(params)
        .query((rs, rowNum) ->
            new CategoryDayTotal(
                rs.getObject("date", LocalDate.class),
                rs.getObject("categoryId", UUID.class),
                CategoryKind.valueOf(rs.getString("kind")),
                rs.getString("currency"),
                rs.getBigDecimal("amount")))
        .list();
  }

  /** 신용카드 자산의 지출(결제 예정액 계산용), 기간 양 끝 포함. */
  public List<CardExpense> cardExpenses(UUID bookId, LocalDate from, LocalDate to) {
    return jdbcClient
        .sql(
            """
            SELECT e."asset_id", e."entryDate", e."amount", e."installmentMonths"
              FROM "Entry" e JOIN "Asset" a ON a."id" = e."asset_id"
             WHERE e."book_id" = ? AND e."type" = 'EXPENSE' AND a."kind" = 'CREDIT_CARD'
               AND e."entryDate" BETWEEN ? AND ?
            """)
        .params(bookId, from, to)
        .query((rs, rowNum) ->
            new CardExpense(
                rs.getObject("asset_id", UUID.class),
                rs.getObject("entryDate", LocalDate.class),
                rs.getBigDecimal("amount"),
                (Integer) rs.getObject("installmentMonths", Integer.class)))
        .list();
  }

  /** 하루 · 내용 · 분류 · 통화별 지출 합과 건수. 내용이 없으면 content 는 null. */
  public record ContentDayTotal(
      LocalDate date,
      String content,
      UUID categoryId,
      String currency,
      BigDecimal amount,
      int count) {}

  /** 조건은 {@link #categoryDailyTotals} 와 같고 지출만 센다. */
  public List<ContentDayTotal> contentDailyTotals(
      UUID bookId, LocalDate from, LocalDate to, Collection<UUID> assetIds, String q) {
    var where = new StringBuilder();
    var params = new HashMap<String, Object>();
    params.put("bookId", bookId);
    params.put("from", from);
    params.put("to", to);
    if (assetIds != null) {
      where.append(" AND e.\"asset_id\" IN (:assetIds)");
      params.put("assetIds", assetIds);
    }
    appendQ(where, params, q, "e.");
    return jdbcClient
        .sql(
            """
            SELECT e."entryDate" AS "date", NULLIF(BTRIM(e."content"), '') AS "text",
                   e."category_id" AS "categoryId", a."currency" AS "currency",
                   SUM(e."amount") AS "amount", COUNT(*) AS "count"
              FROM "Entry" e
              JOIN "Asset" a ON a."id" = e."asset_id"
             WHERE e."book_id" = :bookId AND e."type" = 'EXPENSE'
               AND e."entryDate" BETWEEN :from AND :to\
            """
                + COUNTED_IN_STATS
                + where
                + """

                 GROUP BY 1, 2, 3, 4
                """)
        .params(params)
        .query((rs, rowNum) ->
            new ContentDayTotal(
                rs.getObject("date", LocalDate.class),
                rs.getString("text"),
                rs.getObject("categoryId", UUID.class),
                rs.getString("currency"),
                rs.getBigDecimal("amount"),
                rs.getInt("count")))
        .list();
  }

  /** 지출 한 건. 내용이 없으면 content 는 null. */
  public record LargeExpense(
      LocalDate date, String content, UUID categoryId, String currency, BigDecimal amount) {}

  /**
   * 가계부 달 · 통화마다 금액이 큰 지출 limit 건. 조건은 {@link #contentDailyTotals} 와 같다.
   *
   * @param startDay 월 시작일. 날짜를 (시작일 - 1)일 당기면 가계부 달이 달력의 달이 된다
   * @param categoryIds 이 분류들만, 없으면 null
   */
  public List<LargeExpense> largestExpenses(
      UUID bookId,
      LocalDate from,
      LocalDate to,
      int startDay,
      Collection<UUID> assetIds,
      Collection<UUID> categoryIds,
      String q,
      int limit) {
    var where = new StringBuilder();
    var params = new HashMap<String, Object>();
    params.put("bookId", bookId);
    params.put("from", from);
    params.put("to", to);
    params.put("shift", startDay - 1);
    params.put("limit", limit);
    if (assetIds != null) {
      where.append(" AND e.\"asset_id\" IN (:assetIds)");
      params.put("assetIds", assetIds);
    }
    if (categoryIds != null && !categoryIds.isEmpty()) {
      where.append(" AND e.\"category_id\" IN (:categoryIds)");
      params.put("categoryIds", categoryIds);
    }
    appendQ(where, params, q, "e.");
    return jdbcClient
        .sql(
            """
            SELECT * FROM (
              SELECT e."entryDate" AS "date", NULLIF(BTRIM(e."content"), '') AS "text",
                     e."category_id" AS "categoryId", a."currency" AS "currency",
                     e."amount" AS "amount",
                     ROW_NUMBER() OVER (
                       PARTITION BY DATE_TRUNC('month', e."entryDate" - CAST(:shift AS integer)),
                                    a."currency"
                       ORDER BY e."amount" DESC, e."entryDate" DESC, e."id") AS "rank"
                FROM "Entry" e
                JOIN "Asset" a ON a."id" = e."asset_id"
               WHERE e."book_id" = :bookId AND e."type" = 'EXPENSE'
                 AND e."entryDate" BETWEEN :from AND :to\
            """
                + COUNTED_IN_STATS
                + where
                + """

                ) ranked
                 WHERE "rank" <= :limit
                 ORDER BY "amount" DESC, "date" DESC
                """)
        .params(params)
        .query((rs, rowNum) ->
            new LargeExpense(
                rs.getObject("date", LocalDate.class),
                rs.getString("text"),
                rs.getObject("categoryId", UUID.class),
                rs.getString("currency"),
                rs.getBigDecimal("amount")))
        .list();
  }

  /** 카드 지출 한 건. installmentMonths 가 null 이면 일시불. */
  public record CardExpense(
      UUID assetId, LocalDate entryDate, BigDecimal amount, Integer installmentMonths) {}

  /**
   * 검색어 조건: 내용 · 메모 부분 일치, 검색어가 금액이면 금액이 같은 내역도. "김밥" 처럼 따옴표로 감싸면 내용이 똑같은 것만. prefix 는 Entry
   * 별칭("e." 또는 "").
   */
  private static void appendQ(
      StringBuilder sql, Map<String, Object> params, String q, String prefix) {
    if (q == null || q.isBlank()) {
      return;
    }
    var exact = q.strip();
    if (exact.length() > 2 && exact.startsWith("\"") && exact.endsWith("\"")) {
      sql.append(" AND BTRIM(").append(prefix).append("\"content\") = :q");
      params.put("q", exact.substring(1, exact.length() - 1).strip());
      return;
    }
    sql.append(" AND (")
        .append(prefix)
        .append("\"content\" ILIKE :q ESCAPE '\\' OR ")
        .append(prefix)
        .append("\"memo\" ILIKE :q ESCAPE '\\'");
    params.put("q", "%" + escapeLike(q.strip()) + "%");
    var amount = amountOf(q);
    if (amount != null) {
      sql.append(" OR ")
          .append(prefix)
          .append("\"amount\" = :qAmount OR ")
          .append(prefix)
          .append("\"toAmount\" = :qAmount");
      params.put("qAmount", amount);
    }
    sql.append(")");
  }

  /** "12000" · "12,000" · "12,000원" · "3.5" 이면 그 금액, 아니면 null. */
  static BigDecimal amountOf(String q) {
    var s = q.strip();
    return s.matches("[0-9][0-9,]{0,18}(\\.[0-9]{1,4})?원?")
        ? new BigDecimal(s.replaceAll("[,원]", ""))
        : null;
  }

  static String escapeLike(String s) {
    return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  static Entry mapEntry(ResultSet rs, int rowNum) throws SQLException {
    return new Entry(
        rs.getObject("id", UUID.class),
        rs.getObject("book_id", UUID.class),
        EntryType.valueOf(rs.getString("type")),
        rs.getObject("entryDate", LocalDate.class),
        rs.getObject("entryTime", LocalTime.class),
        rs.getBigDecimal("amount"),
        rs.getBigDecimal("toAmount"),
        rs.getObject("asset_id", UUID.class),
        rs.getObject("toAsset_id", UUID.class),
        rs.getObject("category_id", UUID.class),
        rs.getString("content"),
        rs.getString("memo"),
        (Integer) rs.getObject("installmentMonths", Integer.class),
        rs.getObject("createdBy", UUID.class),
        rs.getTimestamp("createdDate").toInstant());
  }
}
