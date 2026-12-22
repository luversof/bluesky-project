package net.luversof.web.dynamiccrud2.config;

import java.io.IOException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 주소창 · 링크로 연 화면의 주소 값이 틀리면(id 형식, 빠진 kind, 글자로 된 page) 오류 화면을 보인다. 기본 처리(problemdetails)는 Accept 가
 * text/html 이어도 JSON 원문을 내보냈다. 조각(htmx) · JSON 요청은 기본 처리에 맡긴다.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class PageBadRequestResolver implements HandlerExceptionResolver {

  @Override
  public ModelAndView resolveException(
      HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
    boolean badValue =
        ex instanceof MethodArgumentTypeMismatchException
            || ex instanceof ServletRequestBindingException
            || ex instanceof BindException;
    String accept = request.getHeader("Accept");
    if (!badValue
        || !"GET".equals(request.getMethod())
        || request.getHeader("HX-Request") != null
        || accept == null
        || !accept.contains("text/html")) {
      return null;
    }
    try {
      response.sendError(HttpStatus.BAD_REQUEST.value());
      return new ModelAndView();
    } catch (IOException e) {
      return null;
    }
  }
}
