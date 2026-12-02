package net.luversof.web.dynamiccrud2.menu.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.UncategorizedSQLException;

/** 목록 시간 제한에 걸린 조회만 "시간 초과" 안내(드라이버마다 예외가 다르다) */
class ReadTimeoutTest {

  private static UncategorizedSQLException wrapped(SQLException e) {
    return new UncategorizedSQLException("read", "select 1", e);
  }

  @Test
  void timeoutByDriver() {
    assertThat(
            MenuPageService.isTimeout(
                wrapped(new SQLTimeoutException("Statement cancelled due to timeout"))))
        .isTrue();
    assertThat(
            MenuPageService.isTimeout(
                wrapped(new SQLException("The query has timed out.", "HY008"))))
        .as("SQL Server")
        .isTrue();
    assertThat(
            MenuPageService.isTimeout(
                wrapped(new SQLException("canceling statement due to statement timeout", "57014"))))
        .as("PostgreSQL")
        .isTrue();
    assertThat(
            MenuPageService.isTimeout(
                wrapped(new SQLException("Invalid column name 'x'.", "S0001"))))
        .isFalse();
    assertThat(
            MenuPageService.isTimeout(wrapped(new SQLException("Connection timed out", "08S01"))))
        .as("연결 끊김은 쿼리 시간 초과가 아니다")
        .isFalse();
  }
}
