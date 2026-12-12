package net.luversof.web.gate.interceptor;

import java.util.HashMap;

import org.springframework.data.domain.Page;
import org.springframework.ui.ModelMap;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.WebRequestInterceptor;

import net.luversof.web.common.menu.domain.Pagination;

/**
 * model에 Page 객체가 있는 경우 Pagination를 추가해주는 interceptor. Pagination 은 web-common 것을 쓴다(gate 안에 두던
 * 복사본은 2026-12-12 에 지웠다 - 주식 화면 htmxPagination 과 같은 쪽 계산).
 */
public class PaginationInterceptor implements WebRequestInterceptor {

  @Override
  public void preHandle(WebRequest request) throws Exception {}

  @Override
  public void postHandle(WebRequest request, ModelMap model) throws Exception {
    if (model == null) {
      return;
    }

    var paginationMap = new HashMap<String, Pagination>();
    for (var entrySet : model.entrySet()) {
      // page model이 있는 경우 해당 객체에 대응되는 pagination 객체를 model key + "Navigation" 이름으로 반환
      if (entrySet.getValue() instanceof Page page) {
        paginationMap.put(entrySet.getKey() + "Pagination", new Pagination(page));
      }
    }
    model.putAll(paginationMap);
  }

  @Override
  public void afterCompletion(WebRequest request, Exception ex) throws Exception {}
}
