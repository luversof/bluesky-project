package net.luversof.web.gate.util;

import net.luversof.web.gate.stock.support.StockViewSupport;

/**
 * 공용 화면 부품(bluesky-web-ui jte/_components) 복사본이 쓰는 문구 함수. 원본의 {@code
 * net.luversof.web.dynamiccrud2.config.Msg.t} 를 SharedUiCopyTest 가 이것으로 바꿔 복사한다. 문구는 gate
 * 메시지(uiMessage).
 */
public final class Msg {

  private Msg() {}

  public static String t(String code, Object... args) {
    return StockViewSupport.msg(code, args);
  }
}
