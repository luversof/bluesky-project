package net.luversof.web.dynamiccrud2.menu.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * 사용 화면 목록 조회가 시간 제한(bluesky.dynamiccrud2.list-timeout-seconds)에 걸려 멈춘 기록 - 메뉴 설정 상단 경고(DMT2
 * 5e30841). 저장 때 시험 실행은 빨랐어도 데이터가 쌓여 나중에 느려진 쿼리를 잡는다. {@link #RECENT} 넘게 없다가 다시 나면 횟수를 새로 센다.
 * shortcut: 이 서버(파드) 메모리에만 둔다(DB 테이블을 늘리지 않기로 - DMT2 5e30841) - 재기동 · 배포하면 사라지고 파드마다 따로 센다. 놓치는 게
 * 잦으면 설정 DB 에 기록하는 쪽으로 바꾼다
 */
@Component
public class MenuReadTimeouts {

  /** 이 기간 안에 난 것만 경고하고, 이보다 오래 쉬었으면 횟수를 새로 센다 */
  public static final Duration RECENT = Duration.ofDays(7);

  /** 최근 시간 초과: first 부터 last 까지 count 번 */
  public record Recent(Instant first, Instant last, int count) {}

  /** 메뉴마다 한 줄이라 메뉴 수를 넘지 않는다 */
  private final Map<UUID, Recent> byMenu = new ConcurrentHashMap<>();

  public void record(UUID menuId) {
    var now = Instant.now();
    byMenu.merge(
        menuId,
        new Recent(now, now, 1),
        (old, fresh) ->
            old.last().isBefore(now.minus(RECENT))
                ? fresh
                : new Recent(old.first(), now, old.count() + 1));
  }

  /** 최근({@link #RECENT}) 시간 초과(없으면 null) */
  public Recent recent(UUID menuId) {
    var recent = byMenu.get(menuId);
    return recent == null || recent.last().isBefore(Instant.now().minus(RECENT)) ? null : recent;
  }

  /** 조회 쿼리를 고쳐 저장하면 지난 기록은 지운다(고친 쿼리로 다시 나면 새로 센다) */
  public void clear(UUID menuId) {
    byMenu.remove(menuId);
  }
}
