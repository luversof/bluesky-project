package net.luversof.api.bookkeeping.service;

import static net.luversof.api.bookkeeping.service.MmbakFixture.coreData;
import static net.luversof.api.bookkeeping.service.RulesTest.assertError;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import net.luversof.api.bookkeeping.constant.AssetKind;
import net.luversof.api.bookkeeping.constant.BookkeepingErrorCode;
import net.luversof.api.bookkeeping.constant.EntryType;
import net.luversof.api.bookkeeping.domain.Book;
import net.luversof.api.bookkeeping.service.BookService.BookCommand;
import net.luversof.api.bookkeeping.service.EntryService.EntrySearch;
import net.luversof.api.bookkeeping.service.MmbakImportService.Counts;

/** 편한가계부 동기화를 실제 PostgreSQL 에서 끝까지 돌린다. 실행 조건 · 주의는 {@link BookkeepingDbTest} 와 같다. 값은 모두 지어낸 것. */
@EnabledIfSystemProperty(named = "bookkeeping.db.url", matches = ".+")
@SpringJUnitConfig(BookkeepingDbTest.Config.class)
class MmbakImportDbTest {

  static final LocalDateTime DAY = LocalDateTime.of(2025, 1, 10, 12, 0);
  static final EntrySearch ALL =
      new EntrySearch(LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1), null, null, null);

  @Autowired MmbakImportService mmbakImportService;
  @Autowired BookService bookService;
  @Autowired AssetService assetService;
  @Autowired CategoryService categoryService;
  @Autowired EntryService entryService;
  @Autowired MemberService memberService;

  @TempDir Path dir;

  @BeforeAll
  static void schema(@Autowired DataSource bookkeepingDataSource) throws Exception {
    try (var connection = bookkeepingDataSource.getConnection()) {
      var base = "src/main/java/net/luversof/api/bookkeeping/";
      ScriptUtils.executeSqlScript(
          connection,
          new FileSystemResource(Path.of(base + "schema-create-postgresql-bookkeeping.sql")));
      // 이미 있던 시험 DB 에 externalId 가 없을 수 있다(create 는 IF NOT EXISTS)
      for (var sql :
          new String[] {
            "ALTER TABLE \"Asset\" ADD COLUMN IF NOT EXISTS \"externalId\" VARCHAR(64)",
            "ALTER TABLE \"Category\" ADD COLUMN IF NOT EXISTS \"externalId\" VARCHAR(64)",
            "ALTER TABLE \"Entry\" ADD COLUMN IF NOT EXISTS \"externalId\" VARCHAR(64)"
          }) {
        connection.createStatement().execute(sql);
      }
    }
  }

  /** 자산 둘(현금은 기존 "현금" 에 연결), 분류 둘(급여는 기본 분류에 연결), 내역 셋(지출 · 수입 · 이체). */
  MmbakFixture source(String name) {
    return MmbakFixture.create(dir.resolve(name))
        .sql(
            """
            INSERT INTO ZASSET (ZUID, ZGROUPUID, ZNICNAME, ZCARD_DAYPAY, ZISDEL, ZORDER) VALUES
              ('a-cash', 'g-cash', '현금', NULL, 0, 1), ('a-bank', 'g-bank', '시험 은행', NULL, 0, 2)
            """,
            """
            INSERT INTO ZCATEGORY (ZUID, ZDOTYPE, ZNAME, ZISDEL, ZORDER) VALUES
              ('k-pay', 0, '급여', 0, 1), ('k-snack', 1, '시험 간식', 0, 1)
            """,
            "INSERT INTO ZINOUTCOME (ZUID, ZDO_TYPE, ZDATE, ZAMOUNT, ZASSETUID, ZTOASSETUID,"
                + " ZCATEGORYUID, ZCONTENT, ZISDEL) VALUES"
                + " ('c1', '7', 0, 10000, 'a-bank', NULL, NULL, NULL, 0),"
                + (" ('e1', '1', " + coreData(DAY) + ", 1500, 'a-cash', NULL, 'k-snack', '과자', 0),")
                + (" ('e2', '0', " + coreData(DAY) + ", 50000, 'a-bank', NULL, 'k-pay', NULL, 0),")
                + (" ('e3', '3', " + coreData(DAY) + ", 2000, 'a-bank', 'a-cash', NULL, NULL, 0),")
                + (" ('e3in', '4', "
                    + coreData(DAY)
                    + ", 2000, 'a-cash', 'a-bank', NULL, NULL, 0)"));
  }

  @Test
  void firstImportLinksCreatesAndSecondIsNoOp() {
    var owner = UUID.randomUUID();
    var book = newBook(owner);
    var mine = // 직접 넣은 내역은 동기화가 건드리지 않는다
        entryService.create(
            book.id(),
            owner,
            BookkeepingDbTest.expense(
                LocalDate.of(2025, 2, 1),
                "700",
                cashId(book, owner),
                categoryService.list(book.id(), owner).stream()
                    .filter(c -> c.kind().name().equals("EXPENSE"))
                    .findFirst()
                    .orElseThrow()
                    .id(),
                "직접"));
    var file = source("1.mmbak").file();

    var first = mmbakImportService.importFile(book.id(), owner, file, false);
    assertThat(first.assets()).isEqualTo(new Counts(1, 1, 0, 0, 0, 0));
    assertThat(first.categories()).isEqualTo(new Counts(1, 1, 0, 0, 0, 0));
    assertThat(first.entries()).isEqualTo(new Counts(3, 0, 0, 0, 0, 0));

    var assets = assetService.list(book.id(), owner);
    assertThat(assets).hasSize(2);
    var bank =
        assets.stream()
            .map(AssetService.AssetBalance::asset)
            .filter(a -> a.kind() == AssetKind.BANK)
            .findFirst()
            .orElseThrow();
    assertThat(bank.openingBalance()).isEqualByComparingTo("10000");
    var entries = entryService.search(book.id(), owner, ALL);
    assertThat(entries).hasSize(4);
    var transfer =
        entries.stream().filter(e -> e.type() == EntryType.TRANSFER).findFirst().orElseThrow();
    assertThat(transfer.assetId()).isEqualTo(bank.id());
    assertThat(transfer.toAssetId()).isEqualTo(cashId(book, owner));
    assertThat(transfer.toAmount()).isEqualByComparingTo("2000");
    assertThat(transfer.entryTime()).isEqualTo(DAY.toLocalTime());

    var again = mmbakImportService.importFile(book.id(), owner, file, false);
    assertThat(again.assets()).isEqualTo(new Counts(0, 0, 0, 0, 0, 2));
    assertThat(again.categories()).isEqualTo(new Counts(0, 0, 0, 0, 0, 2));
    assertThat(again.entries()).isEqualTo(new Counts(0, 0, 0, 0, 0, 3));
    assertThat(first.changes()).hasSize(3).allMatch(c -> c.before() == null);
    assertThat(again.changes()).isEmpty();
    assertThat(first.sourceLastDate()).isEqualTo(DAY.toLocalDate());
    // 반영마다 이력 한 줄, 최근 것부터
    assertThat(mmbakImportService.history(book.id(), owner))
        .extracting(
            h -> h.created() + " " + h.updated() + " " + h.deleted() + " " + h.sourceLastDate())
        .containsExactly("0 0 0 " + DAY.toLocalDate(), "3 0 0 " + DAY.toLocalDate());
    assertThat(entryService.search(book.id(), owner, ALL))
        .hasSize(4)
        .anySatisfy(e ->
            assertThat(MmbakImportService.sameEntry(e, mine) && e.id().equals(mine.id())).isTrue());
    bookService.delete(book.id(), owner);
  }

  @Test
  void changedSourceUpdatesDeletesAndHides() {
    var owner = UUID.randomUUID();
    var book = newBook(owner);
    var fixture = source("2.mmbak");
    mmbakImportService.importFile(book.id(), owner, fixture.file(), false);
    var before = entryService.search(book.id(), owner, ALL);

    fixture.sql(
        "UPDATE ZINOUTCOME SET ZAMOUNT = 1800 WHERE ZUID = 'e1'",
        "UPDATE ZINOUTCOME SET ZISDEL = 1 WHERE ZUID IN ('e2')",
        "UPDATE ZCATEGORY SET ZISDEL = 1 WHERE ZUID = 'k-pay'",
        "UPDATE ZASSET SET ZNICNAME = '바뀐 은행' WHERE ZUID = 'a-bank'");
    var result = mmbakImportService.importFile(book.id(), owner, fixture.file(), false);

    assertThat(result.entries()).isEqualTo(new Counts(0, 0, 1, 0, 1, 1));
    assertThat(result.changes()).hasSize(2);
    var deleted = result.changes().get(0);
    assertThat(deleted.after()).isNull();
    assertThat(deleted.before().category()).isEqualTo("급여");
    assertThat(deleted.before().asset()).isEqualTo("바뀐 은행");
    var updated = result.changes().get(1);
    assertThat(updated.before().amount()).isEqualByComparingTo("1500");
    assertThat(updated.after().amount()).isEqualByComparingTo("1800");
    assertThat(updated.after().content()).isEqualTo("과자");
    assertThat(result.categories().hidden()).isEqualTo(1);
    assertThat(result.assets().updated()).isEqualTo(1);
    var after = entryService.search(book.id(), owner, ALL);
    assertThat(after).hasSize(2);
    var snack = after.stream().filter(e -> "과자".equals(e.content())).findFirst().orElseThrow();
    assertThat(snack.amount()).isEqualByComparingTo(new BigDecimal("1800"));
    assertThat(snack.id()).as("바뀐 내역은 id 를 유지한다").isIn(before.stream().map(e -> e.id()).toList());
    assertThat(categoryService.list(book.id(), owner))
        .filteredOn(c -> c.name().equals("급여"))
        .singleElement()
        .satisfies(c -> assertThat(c.hidden()).isTrue());
    bookService.delete(book.id(), owner);
  }

  /** 화면에서 숨긴 분류는 원본 내역이 쓰지 않으면 숨긴 채 두고, 쓰면 다시 보인다. */
  @Test
  void hiddenCategoryStaysHiddenUntilTheSourceUsesIt() {
    var owner = UUID.randomUUID();
    var book = newBook(owner);
    var fixture = source("hidden.mmbak");
    fixture.sql(
        "INSERT INTO ZCATEGORY (ZUID, ZDOTYPE, ZNAME, ZISDEL, ZORDER) VALUES"
            + " ('k-unused', 1, '안 쓰는 분류', 0, 2)");
    assertThat(mmbakImportService.status(book.id(), owner).synced()).isFalse();
    mmbakImportService.importFile(book.id(), owner, fixture.file(), false);
    assertThat(mmbakImportService.status(book.id(), owner).synced()).isTrue();
    for (var c : categoryService.list(book.id(), owner)) {
      if (List.of("안 쓰는 분류", "시험 간식").contains(c.name())) {
        categoryService.update(
            book.id(),
            owner,
            c.id(),
            new CategoryService.CategoryCommand(null, null, c.name(), true, null));
      }
    }

    mmbakImportService.importFile(book.id(), owner, fixture.file(), false);

    assertThat(categoryService.list(book.id(), owner))
        .filteredOn(c -> c.hidden())
        .extracting(c -> c.name())
        .containsExactly("안 쓰는 분류");
    bookService.delete(book.id(), owner);
  }

  @Test
  void checkCardLinksToItsAccountEvenWhenTheAccountComesLater() {
    var owner = UUID.randomUUID();
    var book = newBook(owner);
    // 원본 순서상 체크카드가 연결 계좌보다 앞이다 - 끝에서 다시 잇는다
    var file =
        MmbakFixture.create(dir.resolve("check.mmbak"))
            .sql(
                """
                INSERT INTO ZASSET (ZUID, ZGROUPUID, ZNICNAME, ZCARD_DAYPAY, ZISDEL, ZORDER, ZCARDASSETUID) VALUES
                  ('a-check', 'g-check', '시험 체크', '1', 0, 1, 'a-bank'),
                  ('a-bank', 'g-bank', '시험 은행', NULL, 0, 2, NULL)
                """)
            .file();

    mmbakImportService.importFile(book.id(), owner, file, false);
    var assets =
        assetService.list(book.id(), owner).stream().map(AssetService.AssetBalance::asset).toList();
    var bank = assets.stream().filter(a -> a.kind() == AssetKind.BANK).findFirst().orElseThrow();
    var check =
        assets.stream().filter(a -> a.kind() == AssetKind.DEBIT_CARD).findFirst().orElseThrow();
    assertThat(check.linkedAssetId()).isEqualTo(bank.id());
    assertThat(check.paymentDay()).isNull();

    var again = mmbakImportService.importFile(book.id(), owner, file, false);
    assertThat(again.assets().updated()).as("두 번째는 그대로").isZero();
    bookService.delete(book.id(), owner);
  }

  @Test
  void dryRunChangesNothingAndRowErrorRollsBackEverything() {
    var owner = UUID.randomUUID();
    var book = newBook(owner);
    var fixture = source("3.mmbak");

    var dry = mmbakImportService.importFile(book.id(), owner, fixture.file(), true);
    assertThat(dry.dryRun()).isTrue();
    assertThat(dry.entries().created()).isEqualTo(3);
    assertThat(entryService.search(book.id(), owner, ALL)).isEmpty();
    assertThat(assetService.list(book.id(), owner)).hasSize(1);

    fixture.sql(
        "INSERT INTO ZINOUTCOME (ZUID, ZDO_TYPE, ZDATE, ZAMOUNT, ZASSETUID, ZCATEGORYUID, ZISDEL)"
            + " VALUES ('bad', '1', 0, 1, 'a-missing', 'k-snack', 0)");
    assertError(
        () -> mmbakImportService.importFile(book.id(), owner, fixture.file(), false),
        BookkeepingErrorCode.MMBAK_ROW_INVALID);
    assertThat(mmbakImportService.history(book.id(), owner)).as("미리보기 · 실패는 이력에 없다").isEmpty();
    assertThat(entryService.search(book.id(), owner, ALL)).isEmpty();
    assertThat(assetService.list(book.id(), owner)).as("자산 생성도 롤백").hasSize(1);
    bookService.delete(book.id(), owner);
  }

  @Test
  void sameNameInAnotherCurrencyIsNotLinked() {
    var owner = UUID.randomUUID();
    var book = newBook(owner);
    var dollars =
        assetService.create(
            book.id(), owner, BookkeepingDbTest.command(AssetKind.BANK, "시험 은행", "USD", "10"));

    mmbakImportService.importFile(book.id(), owner, source("5.mmbak").file(), false);

    var banks =
        assetService.list(book.id(), owner).stream()
            .filter(a -> a.asset().kind() == AssetKind.BANK)
            .toList();
    assertThat(banks).hasSize(2);
    assertThat(banks)
        .filteredOn(a -> a.asset().id().equals(dollars.id()))
        .singleElement()
        .satisfies(a -> assertThat(a.balance()).isEqualByComparingTo("10"));
    bookService.delete(book.id(), owner);
  }

  @Test
  void onlyOwnerCanImport() {
    var owner = UUID.randomUUID();
    var book = newBook(owner);
    var member = UUID.randomUUID();
    memberService.accept(memberService.createInvite(book.id(), owner).token(), member);
    var file = source("4.mmbak").file();
    BookkeepingDbTest.assertForbidden(
        () -> mmbakImportService.importFile(book.id(), member, file, false),
        BookkeepingErrorCode.NOT_BOOK_OWNER);
    bookService.delete(book.id(), owner);
  }

  Book newBook(UUID owner) {
    return bookService.create(owner, new BookCommand("test", "KRW", 1));
  }

  UUID cashId(Book book, UUID owner) {
    return assetService.list(book.id(), owner).stream()
        .map(AssetService.AssetBalance::asset)
        .filter(a -> a.kind() == AssetKind.CASH)
        .findFirst()
        .orElseThrow()
        .id();
  }
}
