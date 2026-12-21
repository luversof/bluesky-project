package net.luversof.api.bookkeeping.service;

import static net.luversof.api.bookkeeping.service.MmbakFixture.coreData;
import static net.luversof.api.bookkeeping.service.RulesTest.assertError;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.luversof.api.bookkeeping.constant.AssetKind;
import net.luversof.api.bookkeeping.constant.BookkeepingErrorCode;
import net.luversof.api.bookkeeping.constant.CategoryKind;
import net.luversof.api.bookkeeping.constant.EntryType;

/** .mmbak → bluesky 모양 변환. 값은 모두 지어낸 것. */
class MmbakTest {

  @TempDir Path dir;

  @Test
  void mapsAssetsByGroupAndOpeningBalanceFromCorrections() {
    var file =
        MmbakFixture.create(dir.resolve("a.mmbak"))
            .sql(
                """
                INSERT INTO ZASSET (ZUID, ZGROUPUID, ZNICNAME, ZCARD_DAYPAY, ZISDEL, ZORDER) VALUES
                  ('a-bank', 'g-bank', '시험 은행', '1', 0, 2),
                  ('a-cash', 'g-cash', '지갑', NULL, 0, 1),
                  ('a-card', 'g-card', '시험 카드', '15', 3, 3),
                  ('a-minus', 'g-loan', '시험 마통', NULL, 0, 4),
                  ('a-etc', 'g-mine', '기타 자산', NULL, 0, 5),
                  ('a-gone', 'g-bank', '지운 자산', NULL, 1, 6)
                """,
                "INSERT INTO ZINOUTCOME (ZUID, ZDO_TYPE, ZDATE, ZAMOUNT, ZASSETUID, ZISDEL) VALUES"
                    + " ('c1', '7', 0, 1000, 'a-bank', 0), ('c2', '7', 0, 500, 'a-bank', 0),"
                    + " ('c3', '8', 0, 300, 'a-minus', 0), ('c4', '7', 0, 999, 'a-cash', 1)")
            .file();

    var assets = Mmbak.read(file).assets();

    assertThat(assets)
        .extracting(Mmbak.SourceAsset::externalId)
        .containsExactly("a-cash", "a-bank", "a-card", "a-minus", "a-etc");
    assertThat(assets).extracting(Mmbak.SourceAsset::displayOrder).containsExactly(0, 1, 2, 3, 4);
    assertThat(assets)
        .extracting(Mmbak.SourceAsset::kind)
        .containsExactly(
            AssetKind.CASH, AssetKind.BANK, AssetKind.CREDIT_CARD, AssetKind.LOAN, AssetKind.ETC);
    var bank = assets.get(1);
    assertThat(bank.openingBalance()).isEqualByComparingTo("1500");
    assertThat(bank.paymentDay()).as("카드가 아니면 결제일 없음").isNull();
    assertThat(bank.hidden()).isFalse();
    var card = assets.get(2);
    assertThat(card.paymentDay()).isEqualTo(15);
    assertThat(card.hidden()).as("ZISDEL 3 은 닫힌 자산").isTrue();
    assertThat(assets.get(3).openingBalance()).isEqualByComparingTo("-300");
    assertThat(assets.get(0).openingBalance()).as("지운 잔액수정은 무시").isEqualByComparingTo("0");
  }

  @Test
  void checkCardIsDebitCardLinkedToItsAccount() {
    var file =
        MmbakFixture.create(dir.resolve("check.mmbak"))
            .sql(
                """
                INSERT INTO ZASSET (ZUID, ZGROUPUID, ZNICNAME, ZCARD_DAYPAY, ZISDEL, ZORDER, ZCARDASSETUID) VALUES
                  ('a-bank', 'g-bank', '시험 은행', NULL, 0, 1, NULL),
                  ('a-check', 'g-check', '시험 체크', '1', 0, 2, 'a-bank')
                """,
                "INSERT INTO ZINOUTCOME (ZUID, ZDO_TYPE, ZDATE, ZAMOUNT, ZASSETUID, ZISDEL)"
                    + " VALUES ('e1', '1', 0, 100, 'a-check', 0),"
                    + " ('e2', '0', 0, 50, 'a-bank', NULL)," // 옛 앱이 쓴 행: ZISDEL 이 비어도 살아 있다
                    + " ('e3', '0', 0, 70, 'a-bank', 1)") // 지운 행
            .file();

    var data = Mmbak.read(file);

    var check = data.assets().get(1);
    assertThat(check.kind()).as("신용카드가 아니라 체크카드").isEqualTo(AssetKind.DEBIT_CARD);
    assertThat(check.paymentDay()).as("체크카드는 결제일이 없다").isNull();
    assertThat(check.linkedExternalId()).as("연결 계좌").isEqualTo("a-bank");
    assertThat(data.assets().get(0).linkedExternalId()).as("체크카드가 아니면 없다").isNull();
    assertThat(data.entries())
        .extracting(Mmbak.SourceEntry::externalId)
        .containsExactlyInAnyOrder("e1", "e2");
  }

  @Test
  void mapsCategoriesAndSkipsDeleted() {
    var file =
        MmbakFixture.create(dir.resolve("c.mmbak"))
            .sql(
                """
                INSERT INTO ZCATEGORY (ZUID, ZDOTYPE, ZNAME, ZISDEL, ZORDER) VALUES
                  ('k-food', 1, '밥', 0, 2), ('k-etc-out', 1, '기타', 0, 1),
                  ('k-pay', 0, '급여', 0, 1), ('k-etc-in', 0, '기타', 0, 2), ('k-gone', 1, '지움', 1, 3)
                """)
            .file();

    var categories = Mmbak.read(file).categories();

    assertThat(categories)
        .extracting(Mmbak.SourceCategory::externalId)
        .containsExactly("k-pay", "k-etc-in", "k-etc-out", "k-food");
    assertThat(categories)
        .extracting(Mmbak.SourceCategory::kind)
        .containsExactly(
            CategoryKind.INCOME, CategoryKind.INCOME, CategoryKind.EXPENSE, CategoryKind.EXPENSE);
  }

  @Test
  void mapsEntriesTransfersAndSeoulTime() {
    var at = LocalDateTime.of(2025, 3, 1, 0, 30, 15); // 서울 자정 직후 = UTC 전날
    var file =
        MmbakFixture.create(dir.resolve("e.mmbak"))
            .sql(
                "INSERT INTO ZINOUTCOME (ZUID, ZDO_TYPE, ZDATE, ZAMOUNT, ZASSETUID, ZTOASSETUID,"
                    + " ZCATEGORYUID, ZCONTENT, ZMEMO, ZISDEL, ZTXUIDTRANS) VALUES"
                    + " ('e1', '1', "
                    + coreData(at)
                    + ", 12000, 'a1', NULL, 'k1', ' 점심 ', '', 0, NULL),"
                    + " ('e2', '0', "
                    + coreData(at.plusDays(1))
                    + ", 3000000, 'a1', NULL, 'k2', '월급', '메모', 0, NULL),"
                    + " ('e3', '3', "
                    + coreData(at.plusDays(2))
                    + ", 50000, 'a1', 'a2', NULL, NULL, NULL, 0, 'pair'),"
                    + " ('e4', '4', "
                    + coreData(at.plusDays(2))
                    + ", 50000, 'a2', 'a1', NULL, NULL, NULL, 0, 'pair'),"
                    + " ('e5', '1', 0, 1, 'a1', NULL, 'k1', NULL, NULL, 1, NULL)")
            .file();

    var entries = Mmbak.read(file).entries();

    assertThat(entries).extracting(Mmbak.SourceEntry::externalId).containsExactly("e1", "e2", "e3");
    var lunch = entries.get(0);
    assertThat(lunch.type()).isEqualTo(EntryType.EXPENSE);
    assertThat(lunch.entryDate()).isEqualTo(LocalDate.of(2025, 3, 1));
    assertThat(lunch.entryTime()).isEqualTo(LocalTime.of(0, 30, 15));
    assertThat(lunch.amount()).isEqualByComparingTo(new BigDecimal("12000"));
    assertThat(lunch.categoryId()).isEqualTo("k1");
    assertThat(lunch.toAssetId()).isNull();
    assertThat(lunch.content()).isEqualTo("점심");
    assertThat(lunch.memo()).isNull();
    assertThat(entries.get(1).type()).isEqualTo(EntryType.INCOME);
    var transfer = entries.get(2);
    assertThat(transfer.type()).isEqualTo(EntryType.TRANSFER);
    assertThat(transfer.assetId()).isEqualTo("a1");
    assertThat(transfer.toAssetId()).isEqualTo("a2");
    assertThat(transfer.categoryId()).isNull();
  }

  @Test
  void unknownEntryTypeIsRowError() {
    var file =
        MmbakFixture.create(dir.resolve("x.mmbak"))
            .sql(
                "INSERT INTO ZINOUTCOME (ZUID, ZDO_TYPE, ZDATE, ZAMOUNT, ZASSETUID, ZISDEL)"
                    + " VALUES ('bad', '9', 0, 1, 'a1', 0)")
            .file();
    assertError(() -> Mmbak.read(file), BookkeepingErrorCode.MMBAK_ROW_INVALID);
  }

  @Test
  void notSqliteOrMissingTablesIsFileError() throws Exception {
    var text = Files.writeString(dir.resolve("t.mmbak"), "not a database");
    assertError(() -> Mmbak.read(text), BookkeepingErrorCode.MMBAK_FILE_INVALID);

    var other = MmbakFixture.otherDatabase(dir.resolve("other.mmbak"));
    assertError(() -> Mmbak.read(other), BookkeepingErrorCode.MMBAK_FILE_INVALID);
  }

  @Test
  void viewInPlaceOfTableAndSlowReadAreRejected() {
    var endless =
        MmbakFixture.create(dir.resolve("view.mmbak"))
            .sql(
                "DROP TABLE ZASSETGROUP",
                "CREATE VIEW ZAssetGroup AS WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1"
                    + " FROM n) SELECT i AS ZUID, '현금' AS ZASSETGROUPNAME FROM n")
            .file();
    assertError(() -> Mmbak.read(endless), BookkeepingErrorCode.MMBAK_FILE_INVALID);

    var many =
        MmbakFixture.create(dir.resolve("many.mmbak"))
            .sql(
                "INSERT INTO ZASSETGROUP (ZUID, ZASSETGROUPNAME) WITH RECURSIVE n(i) AS (SELECT 1"
                    + " UNION ALL SELECT i + 1 FROM n WHERE i < 5000) SELECT i, '현금' FROM n")
            .file();
    assertThat(Mmbak.read(many).assets()).isEmpty();
    assertError(
        () -> Mmbak.read(many, java.time.Duration.ZERO), BookkeepingErrorCode.MMBAK_FILE_INVALID);
  }

  @Test
  void monthStartDayFromSettings() {
    var etc =
        "CREATE TABLE ZETC (Z_PK INTEGER PRIMARY KEY, ZDATAYTYPEKEY VARCHAR, ZDATA VARCHAR,"
            + " ZISDEL INTEGER)";
    assertThat(Mmbak.read(MmbakFixture.create(dir.resolve("none.mmbak")).file()).monthStartDay())
        .as("ZETC 가 없는 옛 파일")
        .isNull();
    var set =
        MmbakFixture.create(dir.resolve("set.mmbak"))
            .sql(
                etc,
                "INSERT INTO ZETC (ZDATAYTYPEKEY, ZDATA, ZISDEL) VALUES ('theme_style', 'BLUE', 0),"
                    + " ('start_day', '25', 0)")
            .file();
    assertThat(Mmbak.read(set).monthStartDay()).isEqualTo(25);
    var outOfRange =
        MmbakFixture.create(dir.resolve("big.mmbak"))
            .sql(
                etc,
                "INSERT INTO ZETC (ZDATAYTYPEKEY, ZDATA, ZISDEL) VALUES ('start_day', '30', 0)")
            .file();
    assertThat(Mmbak.read(outOfRange).monthStartDay()).as("가계부 기준일은 1~28").isNull();
  }

  @Test
  void groupNameMapping() {
    assertThat(Mmbak.kind(" 저축 ")).isEqualTo(AssetKind.BANK);
    assertThat(Mmbak.kind("체크카드")).isEqualTo(AssetKind.DEBIT_CARD);
    assertThat(Mmbak.kind("투자")).isEqualTo(AssetKind.INVESTMENT);
    assertThat(Mmbak.kind("부동산")).isEqualTo(AssetKind.REAL_ESTATE);
    assertThat(Mmbak.kind("대출")).isEqualTo(AssetKind.LOAN);
    assertThat(Mmbak.kind("보험")).isEqualTo(AssetKind.ETC);
    assertThat(Mmbak.kind(null)).isEqualTo(AssetKind.ETC);
  }
}
