package net.luversof.web.dynamiccrud2.repository;

import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** 구현은 {@link MenuQueriesImpl} */
public interface MenuQueries {

  /**
   * options 칸만 지금 값을 다시 읽어 고쳐 쓴다(메뉴 통째 저장 없이 - 사용 화면이 남기는 기록이 관리 화면 저장과 겹치지 않게). 없는 메뉴면 아무것도 안 한다.
   *
   * @param change 지금 options(없으면 null) → 쓸 options(null 이면 칸을 NULL 로)
   * @return 쓴 options(없는 메뉴면 null)
   */
  Map<String, Object> updateOptions(UUID id, UnaryOperator<Map<String, Object>> change);
}
