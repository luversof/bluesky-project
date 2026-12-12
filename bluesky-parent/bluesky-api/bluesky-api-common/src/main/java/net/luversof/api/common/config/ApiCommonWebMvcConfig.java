package net.luversof.api.common.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Page 응답을 VIA_DTO({@code {"content":[...],"page":{...}}})로 내보낸다 - gate 의 PageResponse 가 이 형식을 읽는다.
 *
 * <p>각 api 앱은 자기 패키지만 스캔하므로 AutoConfiguration.imports 로 등록한다. 예전엔 @Configuration 이라 어느 앱에도 실리지 않아
 * PageImpl 이 그대로 나갔고, gate 게시판이 쪽 정보를 잃어 첫 20개만 보였다(2026-12-12).
 */
@AutoConfiguration
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
public class ApiCommonWebMvcConfig implements WebMvcConfigurer {

  @Override
  public void addViewControllers(ViewControllerRegistry registry) {
    registry.addRedirectViewController("/", "/swagger-ui.html");
  }
}
