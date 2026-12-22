package net.luversof.web.gate.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpMethod;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 브라우저로 연 페이지의 실패만 화면으로 바꾸고, 나머지 오류 규격은 건드리지 않는다. */
class GatePageErrorResolverTest {

  private final MockHttpServletResponse response = new MockHttpServletResponse();

  private ModelAndView resolve(String uri, String accept, boolean htmx, Exception ex) {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
    request.addHeader("Accept", accept);
    if (htmx) {
      request.addHeader("HX-Request", "true");
    }
    return new GatePageErrorResolver(new MockEnvironment())
        .resolveException(request, response, null, ex);
  }

  private static Exception notFound() {
    return new NoResourceFoundException(HttpMethod.GET, "/poe/nope", "static");
  }

  @Test
  void 없는_주소는_404_화면이다() {
    ModelAndView view = resolve("/poe/nope", "text/html", false, notFound());
    assertThat(response.getStatus()).isEqualTo(404);
    assertThat(view.getViewName()).isEqualTo("pageError");
    assertThat(view.getModel()).containsEntry("titleKey", "stock.error.notfound.title");
  }

  @Test
  void 주소의_값을_읽지_못하면_400_화면이다() {
    ModelAndView view =
        resolve(
            "/bookkeeping/not-a-uuid",
            "text/html",
            false,
            new TypeMismatchException("not-a-uuid", java.util.UUID.class));
    assertThat(response.getStatus()).isEqualTo(400);
    assertThat(view.getModel()).containsEntry("titleKey", "stock.error.badrequest.title");
  }

  @Test
  void 백엔드_장애는_500_화면이고_다시_시도할_주소를_준다() {
    ModelAndView view =
        resolve("/bookkeeping", "text/html", false, new IllegalStateException("backend down"));
    assertThat(response.getStatus()).isEqualTo(500);
    assertThat(view.getModel())
        .containsEntry("titleKey", "stock.error.fragment.title")
        .containsEntry("retryUrl", "/bookkeeping");
  }

  @Test
  void 조각_API_주식_인가_오류는_손대지_않는다() {
    assertThat(resolve("/poe/nope", "text/html", true, notFound())).isNull();
    assertThat(resolve("/poe/nope", "application/json", false, notFound())).isNull();
    assertThat(resolve("/board/api/nope", "text/html", false, notFound())).isNull();
    assertThat(resolve("/stock/nope", "text/html", false, notFound())).isNull();
    assertThat(resolve("/bookkeeping", "text/html", false, new AccessDeniedException("x")))
        .isNull();
  }
}
