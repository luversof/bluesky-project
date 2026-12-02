package net.luversof.web.dynamiccrud2.adapter;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * 사용 화면 목록 조회 지킴이. 인덱스를 못 쓰는 검색을 되풀이해 부르면 브라우저가 버린 요청의 느린 쿼리가 서버에서 계속 돌며 쌓여 그 연결을 다 쓰고, 화면이 아예 안
 * 떴다(사용자 결정 12-02).
 *
 * <ul>
 *   <li>같은 사람이 같은 메뉴를 다시 조회하면(key 같음) 앞 조회의 문장을 DB 에서 취소한다
 *   <li>연결마다 동시에 도는 목록 조회 수에 상한 - 넘으면 기다리지 않고 {@link BusyException}
 * </ul>
 *
 * 문장은 JdbcDatabaseAdapter 가 만들 때 {@link #attach} 로 지금 스레드의 자리에 건다(Mongo 는 취소 없이 시간 제한만).
 */
public final class ReadGuard implements AutoCloseable {

  /** 연결의 동시 조회 상한에 걸림 */
  public static final class BusyException extends RuntimeException {
    BusyException() {
      super(null, null, false, false);
    }
  }

  private static final Map<String, ReadGuard> RUNNING = new ConcurrentHashMap<>();
  // shortcut: 상한은 pod 마다 따로 센다(replica 수만큼 더 돈다) - 연결을 여러 pod 가 함께 다 쓰면 DB 쪽 제한을 볼 것
  private static final Map<String, Semaphore> PERMITS = new ConcurrentHashMap<>();
  private static final ThreadLocal<ReadGuard> CURRENT = new ThreadLocal<>();

  private final String key;
  private final Semaphore permits;
  private volatile boolean cancelled;
  private volatile Statement statement;

  private ReadGuard(String key, Semaphore permits) {
    this.key = key;
    this.permits = permits;
  }

  /**
   * 목록 조회 시작. 같은 key 의 앞 조회는 취소하고, 연결 자리를 waitMillis 안에 못 얻으면 BusyException.
   *
   * @param key 사람 + 메뉴
   * @param connection 연결 이름(상한을 세는 단위)
   * @param concurrency 연결마다 동시 조회 상한(처음 쓸 때 정해진다)
   * @param waitMillis 자리를 기다리는 시간(앞 조회를 취소하고 그 자리가 비는 동안)
   */
  public static ReadGuard enter(String key, String connection, int concurrency, long waitMillis) {
    var guard =
        new ReadGuard(key, PERMITS.computeIfAbsent(connection, c -> new Semaphore(concurrency)));
    var previous = RUNNING.put(key, guard);
    if (previous != null) {
      previous.cancel();
    }
    boolean acquired;
    try {
      acquired = guard.permits.tryAcquire(waitMillis, TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      acquired = false;
    }
    if (!acquired) {
      RUNNING.remove(key, guard);
      throw new BusyException();
    }
    CURRENT.set(guard);
    return guard;
  }

  /** 지금 스레드가 지킴이 안이면 문장을 건다. 이미 취소된 조회면 실행 전에 멈춘다 */
  public static void attach(Statement statement) throws SQLException {
    var guard = CURRENT.get();
    if (guard == null) {
      return;
    }
    if (guard.cancelled) {
      throw new SQLException("read cancelled by a newer read of the same menu");
    }
    guard.statement = statement;
  }

  /** 뒤 조회가 이 조회를 취소했다(화면 응답은 이미 버려졌다) */
  public boolean cancelled() {
    return cancelled;
  }

  void cancel() {
    cancelled = true;
    var running = statement;
    if (running != null) {
      try {
        running.cancel();
      } catch (SQLException e) {
        // 이미 끝났거나 닫힌 문장 - 취소할 것이 없다
      }
    }
  }

  @Override
  public void close() {
    CURRENT.remove();
    RUNNING.remove(key, this);
    permits.release();
  }
}
