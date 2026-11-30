package net.luversof.api.bookkeeping.service;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 시험용 편한가계부 백업(.mmbak) 파일. 쓰는 테이블 · 칼럼만 만들고 값은 지어낸다(실제 백업을 저장소에 넣지 않는다).
 *
 * <p>쓰는 쪽이 {@link #sql(String...)} 로 행을 넣는다. 시각은 {@link #coreData(LocalDateTime)} 로 바꾼다.
 */
final class MmbakFixture {

  static final String SCHEMA =
      """
      CREATE TABLE ZASSETGROUP (Z_PK INTEGER PRIMARY KEY, ZUID VARCHAR, ZASSETGROUPNAME VARCHAR, ZORDER INTEGER);
      CREATE TABLE ZASSET (Z_PK INTEGER PRIMARY KEY, ZUID VARCHAR, ZGROUPUID VARCHAR, ZNICNAME VARCHAR,
        ZCARD_DAYPAY VARCHAR, ZISDEL INTEGER, ZORDER INTEGER, ZCARDASSETUID VARCHAR);
      CREATE TABLE ZCATEGORY (Z_PK INTEGER PRIMARY KEY, ZUID VARCHAR, ZDOTYPE INTEGER, ZNAME VARCHAR,
        ZISDEL INTEGER, ZORDER INTEGER);
      CREATE TABLE ZINOUTCOME (Z_PK INTEGER PRIMARY KEY, ZUID VARCHAR, ZDO_TYPE VARCHAR, ZDATE TIMESTAMP,
        ZAMOUNT FLOAT, ZASSETUID VARCHAR, ZTOASSETUID VARCHAR, ZCATEGORYUID VARCHAR, ZCONTENT VARCHAR,
        ZMEMO VARCHAR, ZISDEL INTEGER, ZTXUIDTRANS VARCHAR);
      INSERT INTO ZASSETGROUP (ZUID, ZASSETGROUPNAME, ZORDER) VALUES
        ('g-cash', '현금', 0), ('g-bank', '은행', 1), ('g-card', '카드', 2), ('g-loan', '마이너스 통장', 3),
        ('g-mine', '내가 만든 그룹', 4), ('g-check', '체크카드', 5);
      """;

  private final Path file;

  private MmbakFixture(Path file) {
    this.file = file;
  }

  /** 테이블과 기본 그룹(현금 · 은행 · 카드 · 마이너스 통장 · 이름 모를 그룹 · 체크카드)만 있는 파일. */
  static MmbakFixture create(Path file) {
    var fixture = new MmbakFixture(file);
    fixture.sql(SCHEMA.split(";"));
    return fixture;
  }

  /** SQLite 이지만 편한가계부 테이블이 없는 파일. */
  static Path otherDatabase(Path file) {
    return new MmbakFixture(file).sql("CREATE TABLE other (id INTEGER)").file();
  }

  Path file() {
    return file;
  }

  MmbakFixture sql(String... statements) {
    try (var connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        var statement = connection.createStatement()) {
      for (var sql : statements) {
        if (!sql.isBlank()) {
          statement.execute(sql);
        }
      }
    } catch (SQLException e) {
      throw new IllegalStateException(e);
    }
    return this;
  }

  /** 2001-01-01T00:00Z 기준 초. 서울 시각을 넘긴다. */
  static double coreData(LocalDateTime seoul) {
    return Duration.between(Mmbak.EPOCH, seoul.atZone(Mmbak.ZONE).toInstant()).toMillis() / 1000.0;
  }
}
