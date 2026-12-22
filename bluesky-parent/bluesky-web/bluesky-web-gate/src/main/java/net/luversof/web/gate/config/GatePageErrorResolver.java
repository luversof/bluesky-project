package net.luversof.web.gate.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponse;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

import io.github.luversof.boot.exception.BlueskyException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.luversof.client.user.util.UserUtil;
import net.luversof.web.gate.advice.GlobalModelAttributeAdvice;
import net.luversof.web.gate.stock.config.StockHtmxErrorResolver;
import net.luversof.web.gate.view.PageContext;

/**
 * 브라우저로 연 페이지가 실패하면 JSON 대신 화면을 돌려준다. 상태 코드는 그대로다.
 *
 * <p>기본 처리는 Accept 가 text/html 이어도 application/problem+json 을 내보내, 주소를 잘못 친 사용자에게 JSON 원문이 보였다(실측
 * 2026-12-22: /poe · /poe2 · /bookkeeping · /board 와 그 밖의 없는 주소 전부). 주식은 {@link
 * StockHtmxErrorResolver} 가 따로 맡는다.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class GatePageErrorResolver implements HandlerExceptionResolver {

  private static final Logger log = LoggerFactory.getLogger(GatePageErrorResolver.class);

  private final Environment environment;

  public GatePageErrorResolver(Environment environment) {
    this.environment = environment;
  }

  @Override
  public ModelAndView resolveException(
      HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
    if (!isPageRequest(request)
        || response.isCommitted()
        // 로그인 안내 · 403 은 Spring Security 가 한다
        || ex instanceof AccessDeniedException
        || ex instanceof AuthenticationException) {
      return null;
    }
    int status = statusOf(ex);
    response.setStatus(status);
    ModelAndView view = new ModelAndView("pageError");
    String key;
    if (status >= 500) {
      // 여기서 끝내면 공통 처리기의 로그가 남지 않는다
      log.warn("page failed: {} {}", request.getRequestURI(), ex.toString(), ex);
      key = "stock.error.fragment";
      String query = request.getQueryString();
      view.addObject("retryUrl", request.getRequestURI() + (query == null ? "" : "?" + query));
    } else {
      key = status == 404 ? "stock.error.notfound" : "stock.error.badrequest";
    }
    view.addObject("titleKey", key + ".title");
    view.addObject("descKey", key + ".desc");
    // 예외 경로에서는 전역 어드바이스가 돌지 않아 직접 채운다
    view.addObject(
        "ctx",
        PageContext.of(
            UserUtil.getUserId() != null,
            UserUtil.getUsername(),
            GlobalModelAttributeAdvice.profileOf(environment)));
    return view;
  }

  /** 주소창 · 링크로 연 화면인가. 조각(htmx) · API 는 JSON 오류 규격을 그대로 둔다. */
  private static boolean isPageRequest(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String accept = request.getHeader("Accept");
    return uri != null
        && !uri.startsWith("/stock")
        && !uri.contains("/api/")
        && "GET".equals(request.getMethod())
        && request.getHeader("HX-Request") == null
        && accept != null
        && accept.contains("text/html");
  }

  private static int statusOf(Exception ex) {
    if (ex instanceof ErrorResponse errorResponse) {
      return errorResponse.getStatusCode().value();
    }
    if (ex instanceof BlueskyException blueskyException && blueskyException.getStatus() >= 400) {
      return blueskyException.getStatus();
    }
    return StockHtmxErrorResolver.isClientError(ex) ? 400 : 500;
  }
}
