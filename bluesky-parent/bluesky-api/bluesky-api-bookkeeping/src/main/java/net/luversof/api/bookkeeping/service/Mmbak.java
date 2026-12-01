package net.luversof.api.bookkeeping.service;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
   * 체크카드 그룹. 카드 묶음(CREDIT_CARD)에 따로 둔다 - 쓴 금액이 마이너스로 쌓이는 자리라 은행 합계를 끌어내리지 않는다. 연결 계좌로 합치면 계좌가 앱 잔액과
   * 달라졌다(2026-12-01 사용자 선택). 결제일은 없다(카드 대금 계산에 끼지 않는다).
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
          AssetKind.CREDIT_CARD,
          "카드",
          AssetKind.CREDIT_CARD,
          "투자",
          AssetKind.INVESTMENT,
          "대출",
          AssetKind.LOAN,
          "마이너스 통장",
          AssetKind.LOAN);

  record SourceAsset(
      String externalId,
      AssetKind kind,
      String name,
      Integer paymentDay,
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

  record Data(
      List<SourceAsset> assets, List<SourceCategory> categories, List<SourceEntry> entries) {}

  private Mmbak() {}

  /** 파일을 읽기 전용으로 연다. SQLite 가 아니거나 테이블 · 칼럼이 없으면 MMBAK_FILE_INVALID. */
  static Data read(Path file) {
    var config = new SQLiteConfig();
    config.setReadOnly(true);
    try (var connection =
        DriverManager.getConnection(
            "jdbc:sqlite:" + file.toAbsolutePath(), config.toProperties())) {
      return read(connection);
    } catch (SQLException e) {
      throw BookkeepingErrorCode.MMBAK_FILE_INVALID.exception();
    }
  }

  private static Data read(Connection connection) throws SQLException {
    var groupKinds = new HashMap<String, AssetKind>();
    var checkCardGroups = new java.util.HashSet<String>();
    query(
        connection,
        "SELECT ZUID, ZASSETGROUPNAME FROM ZASSETGROUP",
        rs -> {
          groupKinds.put(rs.getString(1), kind(rs.getString(2)));
          if (rs.getString(2) != null && CHECK_CARD_GROUP.equals(rs.getString(2).strip())) {
            checkCardGroups.add(rs.getString(1));
          }
        });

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
        SELECT ZUID, ZGROUPUID, ZNICNAME, ZCARD_DAYPAY, ZISDEL FROM ZASSET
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
                  kind == AssetKind.CREDIT_CARD && !checkCardGroups.contains(rs.getString(2))
                      ? day(rs.getString(4))
                      : null,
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
    return new Data(assets, categories, entries);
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
