package net.luversof.web.dynamiccrud2.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.bind.MissingServletRequestParameterException;

class PageBadRequestResolverTest {

  private final PageBadRequestResolver resolver = new PageBadRequestResolver();
  private final Exception missing = new MissingServletRequestParameterException("kind", "String");

  private MockHttpServletRequest request(String accept) {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/menu/x/query/new");
    request.addHeader("Accept", accept);
    return request;
  }

  @Test
  void 화면으로_연_주소의_값이_틀리면_오류_화면으로_보낸다() {
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertThat(resolver.resolveException(request("text/html,*/*"), response, null, missing))
        .isNotNull();
    assertThat(response.getStatus()).isEqualTo(400);
    assertThat(response.isCommitted()).isTrue();
  }

  @Test
  void JSON_조각_요청과_다른_예외는_기본_처리에_맡긴다() {
    MockHttpServletResponse response = new MockHttpServletResponse();
    MockHttpServletRequest htmx = request("text/html");
    htmx.addHeader("HX-Request", "true");
    assertThat(resolver.resolveException(htmx, response, null, missing)).isNull();
    assertThat(resolver.resolveException(request("application/json"), response, null, missing))
        .isNull();
    assertThat(
            resolver.resolveException(
                request("text/html"), response, null, new IllegalStateException("x")))
        .isNull();
    assertThat(response.isCommitted()).isFalse();
  }
}
