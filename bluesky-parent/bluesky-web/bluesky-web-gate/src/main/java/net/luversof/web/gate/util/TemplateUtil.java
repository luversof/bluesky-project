package net.luversof.web.gate.util;

import java.util.List;

import io.github.luversof.boot.devcheck.annotation.DevCheckDescription;
import io.github.luversof.boot.devcheck.annotation.DevCheckUtil;
import net.luversof.web.common.util.WebCommonUtil;

@DevCheckUtil
public final class TemplateUtil {

  private TemplateUtil() {}

  /**
   * Returns the menu list for the given key. The method intentionally avoids a compile time
   * dependency on the `Menu` type. If the WebCommonUtil or the Menu type is not available at
   * runtime (e.g., missing class), the method returns an empty list instead of throwing
   * `UnresolvedCompilationErrors` or `NoClassDefFoundError`.
   */
  @DevCheckDescription(
      "Returns the menu list for the given key. If the WebCommonUtil or the Menu type is not available at runtime, returns an empty list.")
  public static List<?> getMenuList(String key) {
    try {
      return WebCommonUtil.getMenuList(key);
    } catch (NoClassDefFoundError | Exception e) {
      return List.of();
    }
  }

  /**
   * 표의 열 제목이 휴대폰에서 가질 최소 폭 class(main.css {@code .th-phone-*}). 짧으면 빈 문자열.
   *
   * <p>값이 짧은 열은 40px 대까지 좁아져 제목이 다섯 줄이 되고, 붙어 다니는 제목 줄이 화면을 덮는다.
   *
   * @param widenMiddle 11~16자 제목도 넓힐지. 열이 아주 많은 표에만 쓴다 - 열이 적은 표는 넓히면 한눈에 보이는 값 열이 줄어든다.
   */
  public static String headerWidthClass(String label, boolean widenMiddle) {
    int length = label == null ? 0 : label.length();
    if (length > 32) {
      return "th-phone-3";
    }
    if (length > 16) {
      return "th-phone-2";
    }
    return widenMiddle && length > 10 ? "th-phone-1" : "";
  }

  /** 쿼리 파라미터용 URL 인코딩(템플릿에서 종목명을 링크에 안전하게 넣기 위함). */
  public static String urlEncode(String value) {
    if (value == null) {
      return "";
    }
    return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
  }
}
