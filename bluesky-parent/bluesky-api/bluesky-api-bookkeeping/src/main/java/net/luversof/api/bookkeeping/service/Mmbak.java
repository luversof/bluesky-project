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

  /** 체크카드 그룹. 연결 계좌(ZCARDASSETUID)가 있으면 그 계좌의 내역으로 옮긴다. */
  static final String CHECK_CARD_GROUP = "체크카드";

  /** 편한가계부 기본 자산 그룹 이름 → 종류. 없는 이름은 ETC. */
  private static final Map<String, AssetKind> GROUP_KIND =
      Map.of(
          "현금", AssetKind.CASH,
          "은행", AssetKind.BANK,
          "저축", AssetKind.BANK,
          "체크카드", AssetKind.BANK,
          "카드", AssetKind.CREDIT_CARD,
          "투자", AssetKind.INVESTMENT,
          "대출", AssetKind.LOAN,
          "마이너스 통장", AssetKind.LOAN);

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

  /** ZASSET 한 줄(읽은 그대로). */
  private record RawAsset(
      String uid, String groupUid, String name, String payDay, int isDel, String cardAssetUid) {}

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

    var rawAssets = new ArrayList<RawAsset>();
    query(
        connection,
        """
        SELECT ZUID, ZGROUPUID, ZNICNAME, ZCARD_DAYPAY, ZISDEL, ZCARDASSETUID FROM ZASSET
         WHERE ZISDEL IN (%d, %d) ORDER BY ZORDER, ZUID
        """
            .formatted(VISIBLE, CLOSED),
        rs ->
            rawAssets.add(
                new RawAsset(
                    rs.getString(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getInt(5),
                    rs.getString(6))));
    var linked = checkCardLinks(rawAssets, checkCardGroups);

    // 잔액수정(7 +, 8 -)은 내역이 아니라 자산의 시작 잔액이다
    var opening = new HashMap<String, BigDecimal>();
    var entries = new ArrayList<SourceEntry>();
    query(
        connection,
        """
        SELECT ZUID, ZDO_TYPE, ZDATE, ZAMOUNT, ZASSETUID, ZTOASSETUID, ZCATEGORYUID, ZCONTENT, ZMEMO
          FROM ZINOUTCOME WHERE ZISDEL = 0 ORDER BY ZDATE, ZUID
        """,
        rs -> {
          var uid = rs.getString(1);
          var doType = rs.getString(2);
          var amount = BigDecimal.valueOf(rs.getDouble(4)); // REAL 칼럼
          var assetId = linked.getOrDefault(rs.getString(5), rs.getString(5));
          var toAssetId = linked.getOrDefault(rs.getString(6), rs.getString(6));
          switch (doType == null ? "" : doType) {
            case "0", "1", "3" -> {
              var type =
                  switch (doType) {
                    case "0" -> EntryType.INCOME;
                    case "1" -> EntryType.EXPENSE;
                    default -> EntryType.TRANSFER;
                  };
              if (type == EntryType.TRANSFER && assetId != null && assetId.equals(toAssetId)) {
                // 계좌 ↔ 그 계좌의 체크카드 이체는 옮기고 나면 자기 자신으로의 이체라 뜻이 없다
                return;
              }
              var at = EPOCH.plusMillis(Math.round(rs.getDouble(3) * 1000)).atZone(ZONE);
              entries.add(
                  new SourceEntry(
                      uid,
                      type,
                      at.toLocalDate(),
                      at.toLocalTime().truncatedTo(ChronoUnit.SECONDS),
                      amount,
                      assetId,
                      type == EntryType.TRANSFER ? toAssetId : null,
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
    for (var a : rawAssets) {
      if (linked.containsKey(a.uid())) {
        continue; // 내역은 연결 계좌로 옮겼다. 전에 들여온 이 자산은 동기화가 숨긴다
      }
      var kind = groupKinds.getOrDefault(a.groupUid(), AssetKind.ETC);
      assets.add(
          new SourceAsset(
              a.uid(),
              kind,
              a.name(),
              kind == AssetKind.CREDIT_CARD ? day(a.payDay()) : null,
              assets.size(),
              a.isDel() == CLOSED,
              opening.getOrDefault(a.uid(), BigDecimal.ZERO)));
    }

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

  /**
   * 체크카드 → 연결 계좌. bluesky 에는 체크카드 종류가 없다(지출은 은행 자산에 기록) - 따로 두면 체크카드는 지출만큼 마이너스, 계좌는 그만큼 많아 은행 합계가
   * 틀렸다(2026-12-01). 연결 계좌가 없거나 들여오지 않는 자산이거나 또 체크카드면 옮기지 않는다.
   */
  static Map<String, String> checkCardLinks(
      List<RawAsset> assets, java.util.Set<String> checkCardGroups) {
    var byUid = new HashMap<String, RawAsset>();
    assets.forEach(a -> byUid.put(a.uid(), a));
    var result = new HashMap<String, String>();
    for (var a : assets) {
      if (!checkCardGroups.contains(a.groupUid())) {
        continue;
      }
      var target = a.cardAssetUid() == null ? null : byUid.get(a.cardAssetUid().strip());
      if (target != null && !checkCardGroups.contains(target.groupUid())) {
        result.put(a.uid(), target.uid());
      }
    }
    return result;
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
