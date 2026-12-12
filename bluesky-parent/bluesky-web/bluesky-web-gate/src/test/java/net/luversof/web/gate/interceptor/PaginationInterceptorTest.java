package net.luversof.web.gate.interceptor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.ui.ModelMap;

class PaginationInterceptorTest {

  @Test
  void 페이징_정보_없는_Page_도_목록을_그린다() throws Exception {
    var model = new ModelMap("page", new PageImpl<>(List.of("a", "b")));
    new PaginationInterceptor().postHandle(null, model);
    assertThat(model).containsKey("pagePagination");
  }

  @Test
  void 현재_쪽은_Page_번호다() throws Exception {
    var model = new ModelMap("page", new PageImpl<>(List.of("a"), PageRequest.of(2, 1), 5));
    new PaginationInterceptor().postHandle(null, model);
    assertThat(
            ((net.luversof.web.common.menu.domain.Pagination) model.get("pagePagination"))
                .getCurrentPage())
        .isEqualTo(2);
  }
}
