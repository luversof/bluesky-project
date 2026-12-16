package net.luversof.web.dynamiccrud2.menu.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import net.luversof.web.dynamiccrud2.config.Msg;
import net.luversof.web.dynamiccrud2.domain.Menu;
import net.luversof.web.dynamiccrud2.repository.MenuRepository;

/**
 * 느린 조회 기록 - 메뉴 관리 위 경고 · 사용 화면 안내(DMT2 5e30841 · 7ee4e5c · e505fa6). 메뉴 options 에
 * 둔다(Menu.getReadTimeouts · getSlowRead, DMT2 a48c57b - 테이블 · 칸을 늘리지 않고, 재기동 · 배포 · 파드와 상관없이 남게).
 *
 * <ul>
 *   <li>readTimeouts: 사용 화면 목록 조회가 시간 제한(bluesky.dynamiccrud2.list-timeout-seconds)에 걸려 멈춘 횟수. 저장 때
 *       시험 실행은 빨랐어도 데이터가 쌓여 나중에 느려진 쿼리를 잡는다. {@link #RECENT} 넘게 없다가 다시 나면 새로 센다. 조회 쿼리를 다시 저장하면 지운다
 *   <li>slowRead: 마지막 느린 조회 - 저장된 조회 쿼리의 시험 실행(편집 열기 · 저장)이나 사용 화면 목록 조회가 시간 제한의 절반을 넘었다. 시험 실행이
 *       빠르면 지우고, 사용 화면의 빠른 조회로는 지우지 않는다(조건을 좁혀 빨랐을 뿐일 수 있다)
 * </ul>
 *
 * 사용 화면 · 편집 열기는 options 칸만 고쳐 쓰고(MenuRepository.updateOptions), 조회 쿼리 저장은 메뉴와 함께 저장되게 메뉴 객체에 넣는다.
 */
@Component
public class MenuReadTimeouts {

  private static final Logger LOG = LoggerFactory.getLogger(MenuReadTimeouts.class);

  /** 이 기간 안에 난 시간 초과만 경고하고, 이보다 오래 쉬었으면 횟수를 새로 센다 */
  public static final Duration RECENT = Duration.ofDays(7);

  /** 최근 시간 초과: first 부터 last 까지 count 번 */
  public record Recent(Instant first, Instant last, int count) {}

  /** 느린 조회 한 번: key 는 경고 문구 키(인자 seconds · 시간 제한, seconds 가 null 이면 시간 제한만 - 시간 초과) */
  public record Slow(String key, String seconds) {

    /** 경고 문구 */
    public String text(int limitSeconds) {
      return seconds == null ? Msg.t(key, limitSeconds) : Msg.t(key, seconds, limitSeconds);
    }
  }

  /** 마지막 느린 조회(at 에) */
  public record SlowRead(Instant at, Slow slow) {}

  private final MenuRepository menuRepository;

  public MenuReadTimeouts(MenuRepository menuRepository) {
    this.menuRepository = menuRepository;
  }

  /** 사용 화면 목록 조회가 시간 제한에 걸렸다(menu 객체에도 반영 - 이번 화면에 바로 보이게) */
  public void record(Menu menu) {
    var now = Instant.now();
    apply(
        menu,
        options -> {
          var current = menuOf(options);
          var old = recentOf(current.getReadTimeouts(), now.minus(RECENT));
          var fresh =
              old == null ? new Recent(now, now, 1) : new Recent(old.first(), now, old.count() + 1);
          current.setReadTimeouts(
              Map.of(
                  "first",
                  fresh.first().toString(),
                  "last",
                  fresh.last().toString(),
                  "count",
                  fresh.count()));
          return current.getOptions();
        });
  }

  /** 최근({@link #RECENT}) 시간 초과(없으면 null) */
  public Recent recent(Menu menu) {
    return recentOf(menu.getReadTimeouts(), Instant.now().minus(RECENT));
  }

  /** 조회 쿼리를 고쳐 저장할 때(메뉴와 함께 저장된다): 지난 시간 초과는 지운다(고친 쿼리로 다시 나면 새로 센다) */
  public void clear(Menu menu) {
    menu.setReadTimeouts(null);
  }

  /** 사용 화면 목록 조회가 느렸다(빠른 조회로는 지우지 않는다, menu 객체에도 반영) */
  public void slowRead(Menu menu, Slow slow) {
    apply(
        menu,
        options -> {
          var current = menuOf(options);
          current.setSlowRead(mapOf(slow));
          return current.getOptions();
        });
  }

  /** options 칸만 고쳐 쓰고 쓴 값을 menu 객체에도 넣는다(없는 메뉴면 그대로). 곁다리 기록이라 실패해도 조회 · 편집은 그대로 간다 */
  private void apply(Menu menu, java.util.function.UnaryOperator<Map<String, Object>> change) {
    try {
      var written = menuRepository.updateOptions(menu.getId(), change);
      if (written != null) {
        menu.setOptions(written);
      }
    } catch (RuntimeException e) {
      LOG.error("[SLOW_READ_RECORD_FAILED] menu={}", menu.getId(), e);
    }
  }

  /** 저장된 조회 쿼리를 시험 실행했다(편집 열기): 느렸으면 남기고 괜찮았으면(slow null) 지운다. 지울 것도 없으면 쓰지 않는다 */
  public void trial(Menu menu, Slow slow) {
    if (slow == null && menu.getSlowRead() == null) {
      return;
    }
    slowRead(menu, slow);
  }

  /** 조회 쿼리 저장 때 시험 실행(메뉴 객체에만 - 메뉴와 함께 저장된다) */
  public void trialOnSave(Menu menu, Slow slow) {
    menu.setSlowRead(mapOf(slow));
  }

  /** 마지막 느린 조회(없으면 null) */
  public SlowRead slowRead(Menu menu) {
    var map = menu.getSlowRead();
    if (map == null
        || !(map.get("at") instanceof String at)
        || !(map.get("key") instanceof String key)) {
      return null;
    }
    return new SlowRead(
        Instant.parse(at), new Slow(key, map.get("seconds") instanceof String s ? s : null));
  }

  private static Map<String, Object> mapOf(Slow slow) {
    if (slow == null) {
      return null;
    }
    var map = new LinkedHashMap<String, Object>();
    map.put("at", Instant.now().toString());
    map.put("key", slow.key());
    if (slow.seconds() != null) {
      map.put("seconds", slow.seconds());
    }
    return map;
  }

  /** 지금 options 로 접근자를 쓰려고 만드는 임시 메뉴(저장하지 않는다) */
  private static Menu menuOf(Map<String, Object> options) {
    var menu = new Menu();
    menu.setOptions(options);
    return menu;
  }

  /** since 보다 뒤에 마지막으로 난 기록(아니면 null) */
  private static Recent recentOf(Map<String, Object> map, Instant since) {
    if (map == null
        || !(map.get("first") instanceof String first)
        || !(map.get("last") instanceof String last)
        || !(map.get("count") instanceof Number count)) {
      return null;
    }
    var recent = new Recent(Instant.parse(first), Instant.parse(last), count.intValue());
    return recent.last().isAfter(since) ? recent : null;
  }
}
