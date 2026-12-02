package net.luversof.web.dynamiccrud2.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import net.luversof.web.dynamiccrud2.security.AdminAccessInterceptor;

@Configuration
public class Dynamiccrud2WebMvcConfig implements WebMvcConfigurer {

  private final AdminAccessInterceptor adminAccessInterceptor;

  public Dynamiccrud2WebMvcConfig(AdminAccessInterceptor adminAccessInterceptor) {
    this.adminAccessInterceptor = adminAccessInterceptor;
  }

  /**
   * bluesky-web-apidocs 가 브라우저에서 이 앱의 API 문서를 읽게 한다.
   *
   * <p>임의 SQL 을 실행하는 관리 도구라 문서 경로만 연다(다른 경로는 다른 출처에서 응답을 읽지 못한다).
   */
  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry
        .addMapping("/v3/api-docs/**")
        .allowedOriginPatterns("http://*.bluesky.local:[*]", "https://*.bluesky.local:[*]")
        .allowedMethods("GET")
        .allowCredentials(true);
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry
        .addInterceptor(adminAccessInterceptor)
        .addPathPatterns(AdminAccessInterceptor.PATH_PATTERN);
  }
}
