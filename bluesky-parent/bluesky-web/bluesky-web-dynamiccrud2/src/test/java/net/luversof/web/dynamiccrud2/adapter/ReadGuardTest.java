package net.luversof.web.dynamiccrud2.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

/** 사용 화면 목록 조회 지킴이: 같은 사람 · 메뉴를 다시 부르면 앞 문장 취소, 연결마다 동시 조회 상한 */
class ReadGuardTest {

  private static Statement statement(AtomicBoolean cancelled) {
    return (Statement)
        Proxy.newProxyInstance(
            Statement.class.getClassLoader(),
            new Class<?>[] {Statement.class},
            (proxy, method, args) -> {
              if (method.getName().equals("cancel")) {
                cancelled.set(true);
              }
              return null;
            });
  }

  @Test
  void newerReadOfSameMenuCancelsTheRunningStatement() throws Exception {
    var cancelled = new AtomicBoolean();
    var first = ReadGuard.enter("u|m1", "conn-a", 5, 100);
    ReadGuard.attach(statement(cancelled));
    try (var pool = Executors.newSingleThreadExecutor()) {
      var second = pool.submit(() -> ReadGuard.enter("u|m1", "conn-a", 5, 100)).get();
      assertThat(cancelled).isTrue();
      assertThat(first.cancelled()).isTrue();
      // 취소된 조회는 다음 문장(건수 뒤 페이지)을 실행하지 않는다
      assertThatThrownBy(() -> ReadGuard.attach(statement(new AtomicBoolean())))
          .isInstanceOf(SQLException.class);
      first.close();
      pool.submit(second::close).get();
      assertThat(second.cancelled()).isFalse();
    }
  }

  @Test
  void busyWhenTheConnectionIsFull() throws Exception {
    try (var pool = Executors.newSingleThreadExecutor()) {
      var held = ReadGuard.enter("u1|m", "conn-b", 1, 100);
      assertThatThrownBy(() -> pool.submit(() -> ReadGuard.enter("u2|m", "conn-b", 1, 50)).get())
          .hasCauseInstanceOf(ReadGuard.BusyException.class);
      held.close();
      pool.submit(() -> ReadGuard.enter("u2|m", "conn-b", 1, 50).close()).get();
    }
  }
}
