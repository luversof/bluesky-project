package net.luversof.api.bookkeeping.service;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.sqlite.ProgressHandler;
import org.sqlite.SQLiteConfig;

import net.luversof.api.bookkeeping.constant.AssetKind;
import net.luversof.api.bookkeeping.constant.BookkeepingErrorCode;
import net.luversof.api.bookkeeping.constant.CategoryKind;
import net.luversof.api.bookkeeping.constant.EntryType;

/**
 * 편한가계부 백업(.mmbak, SQLite)을 읽어 bluesky 모양으로 바꾼다. 규칙은 docs/design/bookkeeping-mmbak-sync.md.
 *
 * <p>DB 를 건드리지 않는 순수 변환이다. 참조 검증(자산 · 분류가 있는지)은 동기화가 한다.
 */
final class Mmbak {

  /** Core Data 시각의 기준(2001-01-01T00:00Z). */
  static final Instant EPOCH = Instant.parse("2001-01-01T00:00:00Z");

  static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

  /** 자산 ZISDEL: 0 보이는 자산, 3 닫힌 자산(내역이 참조한다). 그 밖은 버린다. */
  private static final int VISIBLE = 0;

  private static final int CLOSED = 3;

  /**
   * 체크카드 그룹 → DEBIT_CARD(2026-12-03). 사용 내역은 카드 자산에 두고 연결 계좌(ZCARDASSETUID)는 linkedAssetId 로 잇는다.
   * 계좌 잔액은 카드 사용까지 빼서 센다(AssetService.balanceSources) - 앱도 그렇게 센다.
   */
  static final String CHECK_CARD_GROUP = "체크카드";

  /** 편한가계부 기본 자산 그룹 이름 → 종류. 없는 이름은 ETC. */
  private static final Map<String, AssetKind> GROUP_KIND =
      Map.of(
          "현금",
          AssetKind.CASH,
          "은행",
          AssetKind.BANK,
          "저축",
          AssetKind.BANK,
          CHECK_CARD_GROUP,
          AssetKind.DEBIT_CARD,
          "카드",
          AssetKind.CREDIT_CARD,
          "투자",
          AssetKind.INVESTMENT,
          "부동산",
          AssetKind.REAL_ESTATE,
          "대출",
          AssetKind.LOAN,
          "마이너스 통장",
          AssetKind.LOAN);

  record SourceAsset(
      String externalId,
      AssetKind kind,
      String name,
      Integer paymentDay,
      /* 체크카드의 연결 계좌 원본 ID(ZCARDASSETUID). 체크카드가 아니면 null. */
      String linkedExternalId,
      int displayOrder,
      boolean hidden,
      BigDecimal openingBalance) {}

  record SourceCategory(String externalId, CategoryKind kind, String name, int displayOrder) {}

  record SourceEntry(
      String externalId,
      EntryType type,
      LocalDate entryDate,
      LocalTime entryTime,
      BigDecimal amount,
      String assetId,
      String toAssetId,
      String categoryId,
      String content,
      String memo) {}

  /** monthStartDay: 앱 설정의 기준일(1~28), 없거나 범위 밖이면 null. */
  record Data(
      List<SourceAsset> assets,
      List<SourceCategory> categories,
      List<SourceEntry> entries,
      Integer monthStartDay) {}

  /** 올린 파일을 읽는 시간의 상한. */
  private static final Duration READ_LIMIT = Duration.ofSeconds(30);

  private Mmbak() {}

  /** 파일을 읽기 전용으로 연다. SQLite 가 아니거나 테이블 · 칼럼이 없거나 너무 오래 걸리면 MMBAK_FILE_INVALID. */
  static Data read(Path file) {
    return read(file, READ_LIMIT);
  }

  static Data read(Path file, Duration limit) {
    var config = new SQLiteConfig();
    config.setReadOnly(true);
    try (var connection =
        DriverManager.getConnection(
            "jdbc:sqlite:" + file.toAbsolutePath(), config.toProperties())) {
      // Statement.setQueryTimeout 은 이 드라이버에서 잠금 대기 시간일 뿐이라 도는 조회를 끊지 못한다
      long deadline = System.nanoTime() + limit.toNanos();
      ProgressHandler.setHandler(
          connection,
          1000,
          new ProgressHandler() {
            @Override
            protected int progress() {
              return System.nanoTime() - deadline > 0 ? 1 : 0;
            }
          });
      requireNoView(connection);
      return read(connection);
    } catch (SQLException e) {
      throw BookkeepingErrorCode.MMBAK_FILE_INVALID.exception();
    }
  }

  /** 읽는 테이블 이름을 단 뷰는 행을 끝없이 만들 수 있어 읽기 전에 거른다. */
  private static void requireNoView(Connection connection) throws SQLException {
    query(
        connection,
        """
        SELECT 1 FROM sqlite_master WHERE type = 'view'
           AND UPPER(name) IN ('ZASSETGROUP', 'ZINOUTCOME', 'ZASSET', 'ZCATEGORY', 'ZETC')
        """,
        rs -> {
          throw BookkeepingErrorCode.MMBAK_FILE_INVALID.exception();
        });
  }

  private static Data read(Connection connection) throws SQLException {
    var groupKinds = new HashMap<String, AssetKind>();
    query(
        connection,
        "SELECT ZUID, ZASSETGROUPNAME FROM ZASSETGROUP",
        rs -> groupKinds.put(rs.getString(1), kind(rs.getString(2))));

    // ZISDEL 이 빈(NULL) 행도 살아 있는 내역이다 - 옛 앱 버전이 쓴 2019-12 ~ 2022-01 행이 그렇다. 버렸더니 닫힌 계좌가 0 이 되지
    // 않고 입출금 계좌가 마이너스였다(2026-12-01 실측 123 행). 지운 행은 1.
    // 잔액수정(7 +, 8 -)은 내역이 아니라 자산의 시작 잔액이다
    var opening = new HashMap<String, BigDecimal>();
    var entries = new ArrayList<SourceEntry>();
    query(
        connection,
        """
        SELECT ZUID, ZDO_TYPE, ZDATE, ZAMOUNT, ZASSETUID, ZTOASSETUID, ZCATEGORYUID, ZCONTENT, ZMEMO
          FROM ZINOUTCOME WHERE ZISDEL = 0 OR ZISDEL IS NULL ORDER BY ZDATE, ZUID
        """,
        rs -> {
          var uid = rs.getString(1);
          var doType = rs.getString(2);
          var amount = BigDecimal.valueOf(rs.getDouble(4)); // REAL 칼럼
          var assetId = rs.getString(5);
          switch (doType == null ? "" : doType) {
            case "0", "1", "3" -> {
              var type =
                  switch (doType) {
                    case "0" -> EntryType.INCOME;
                    case "1" -> EntryType.EXPENSE;
                    default -> EntryType.TRANSFER;
                  };
              var at = EPOCH.plusMillis(Math.round(rs.getDouble(3) * 1000)).atZone(ZONE);
              entries.add(
                  new SourceEntry(
                      uid,
                      type,
                      at.toLocalDate(),
                      at.toLocalTime().truncatedTo(ChronoUnit.SECONDS),
                      amount,
                      assetId,
                      type == EntryType.TRANSFER ? rs.getString(6) : null,
                      type == EntryType.TRANSFER ? null : rs.getString(7),
                      blankToNull(rs.getString(8)),
                      blankToNull(rs.getString(9))));
            }
            case "4" -> {
              // 이체의 입금 쪽 행. 출금 행(3) 하나로 넣는다
            }
            case "7" -> opening.merge(assetId, amount, BigDecimal::add);
            case "8" -> opening.merge(assetId, amount.negate(), BigDecimal::add);
            default -> throw BookkeepingErrorCode.MMBAK_ROW_INVALID.exception(uid, doType);
          }
        });

    var assets = new ArrayList<SourceAsset>();
    query(
        connection,
        """
        SELECT ZUID, ZGROUPUID, ZNICNAME, ZCARD_DAYPAY, ZISDEL, ZCARDASSETUID FROM ZASSET
         WHERE ZISDEL IN (%d, %d) ORDER BY ZORDER, ZUID
        """
            .formatted(VISIBLE, CLOSED),
        rs -> {
          var uid = rs.getString(1);
          var kind = groupKinds.getOrDefault(rs.getString(2), AssetKind.ETC);
          assets.add(
              new SourceAsset(
                  uid,
                  kind,
                  rs.getString(3),
                  kind == AssetKind.CREDIT_CARD ? day(rs.getString(4)) : null,
                  kind == AssetKind.DEBIT_CARD ? blankToNull(rs.getString(6)) : null,
                  assets.size(),
                  rs.getInt(5) == CLOSED,
                  opening.getOrDefault(uid, BigDecimal.ZERO)));
        });

    var categories = new ArrayList<SourceCategory>();
    query(
        connection,
        "SELECT ZUID, ZDOTYPE, ZNAME FROM ZCATEGORY WHERE ZISDEL = 0 ORDER BY ZDOTYPE, ZORDER, ZUID",
        rs -> {
          var kind =
              switch (rs.getInt(2)) {
                case 0 -> CategoryKind.INCOME;
                case 1 -> CategoryKind.EXPENSE;
                default -> null;
              };
          if (kind != null) {
            categories.add(
                new SourceCategory(rs.getString(1), kind, rs.getString(3), categories.size()));
          }
        });
    return new Data(assets, categories, entries, monthStartDay(connection));
  }

  /**
   * 앱 설정의 기준일. ZETC 의 ZDATAYTYPEKEY = 'start_day' 줄(iOS 2.5.9 백업에서 확인, 2026-12-06). 표가 없는 옛 파일 · 29
   * 이상(가계부는 1~28)은 null - 가져오기가 기준일을 그대로 둔다.
   */
  private static Integer monthStartDay(Connection connection) throws SQLException {
    var found = new Integer[1];
    var hasTable = new boolean[1];
    query(
        connection,
        "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'ZETC'",
        rs -> hasTable[0] = true);
    if (!hasTable[0]) {
      return null;
    }
    query(
        connection,
        "SELECT ZDATA FROM ZETC WHERE ZDATAYTYPEKEY = 'start_day' AND (ZISDEL = 0 OR ZISDEL IS NULL)",
        rs -> {
          var d = day(rs.getString(1));
          found[0] = d != null && d <= 28 ? d : null;
        });
    return found[0];
  }

  static AssetKind kind(String groupName) {
    return groupName == null
        ? AssetKind.ETC
        : GROUP_KIND.getOrDefault(groupName.strip(), AssetKind.ETC);
  }

  /** 카드 결제일. 1~31 이 아니면 null. */
  private static Integer day(String s) {
    try {
      int day = Integer.parseInt(s == null ? "" : s.strip());
      return day >= 1 && day <= 31 ? day : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }

  private interface RowHandler {
    void handle(ResultSet rs) throws SQLException;
  }

  private static void query(Connection connection, String sql, RowHandler handler)
      throws SQLException {
    try (var statement = connection.createStatement();
        var rs = statement.executeQuery(sql)) {
      while (rs.next()) {
        handler.handle(rs);
      }
    }
  }
}
