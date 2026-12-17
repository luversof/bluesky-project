package net.luversof.web.gate.view;

/**
 * 모든 화면 · 레이아웃이 받던 네 인자(로그인 여부 · 사용자 이름 · 로그인 주소 · 프로파일 배지)를 한 묶음으로 넘긴다.
 *
 * <p>화면마다 {@code @param} 네 줄과 레이아웃에 넘기는 네 줄을 똑같이 적고 있었다(화면 72 곳, 2026-12-17). 이제 {@code @param
 * PageContext ctx = PageContext.ANONYMOUS} 한 줄과 {@code ctx = ctx} 한 줄이다. 값은 {@code
 * GlobalModelAttributeAdvice} 가 모델 속성 {@code ctx} 로 넣는다.
 */
public record PageContext(
    boolean isAuthenticated, String username, String loginUrl, String profile) {

  public static final String DEFAULT_LOGIN_URL = "https://user.web.bluesky.local/login/redirect";

  /** 모델 속성이 없을 때(단위 테스트로 템플릿만 그릴 때 등)의 기본값 - 예전 {@code @param} 기본값과 같다. */
  public static final PageContext ANONYMOUS =
      new PageContext(false, "", DEFAULT_LOGIN_URL, "local");

  public static PageContext of(boolean isAuthenticated, String username, String profile) {
    return new PageContext(
        isAuthenticated, username == null ? "" : username, DEFAULT_LOGIN_URL, profile);
  }
}
