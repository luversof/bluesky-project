package net.luversof.web.dynamiccrud2.netcopy;

import java.util.List;
import java.util.Map;

/**
 * 망복사로 보내는 데이터(UDP-6626): 메뉴 위치(code 경로)와 기준 테이블, 고른 행을 기준 테이블에서 다시 읽은 테이블 칸 전체(조인 · 계산 칸 제외). 값은
 * 글자(목록과 같은 ValueConverter.toText), Mongo 의 문서 · 배열 · 숫자 · 참거짓은 그대로.
 */
public record DataBundle(
    String project,
    String mainMenu,
    String menu,
    SettingsBundle.TableRefItem table,
    List<String> columns,
    List<Map<String, Object>> rows,
    String mode) {

  /** 같은 행이면 고치고 없으면 넣기(기본) */
  public static final String UPSERT = "upsert";

  /** 같은 행인지 보지 않고 늘 새로 넣기(사용자 결정 11-30 - 로그처럼 쌓이는 테이블 · 짝 맞출 키가 없는 테이블) */
  public static final String INSERT = "insert";

  public boolean insertOnly() {
    return INSERT.equals(mode);
  }

  public String path() {
    return project + "/" + mainMenu + "/" + menu;
  }
}
