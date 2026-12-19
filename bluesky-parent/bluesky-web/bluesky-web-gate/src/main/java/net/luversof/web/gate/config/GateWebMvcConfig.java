package net.luversof.web.gate.config;

import java.math.BigDecimal;
import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.CookieLocaleResolver;
import org.springframework.web.servlet.i18n.LocaleChangeInterceptor;

import net.luversof.web.gate.interceptor.PaginationInterceptor;
import net.luversof.web.gate.util.MoneyInputUtil;

@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
public class GateWebMvcConfig implements WebMvcConfigurer {

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry
        .addMapping("/**")
        .allowedOriginPatterns("http://*.bluesky.local:[*]", "https://*.bluesky.local:[*]")
        .allowedHeaders(CorsConfiguration.ALL)
        .allowedMethods(CorsConfiguration.ALL)
        .allowCredentials(true);
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(new LocaleChangeInterceptor());
    registry.addWebRequestInterceptor(new PaginationInterceptor());
  }

  /** 금액 · 수량 입력 칸(moneyInput)은 쉼표째 보낸다. */
  @Override
  public void addFormatters(FormatterRegistry registry) {
    registry.addConverter(
        String.class, BigDecimal.class, text -> MoneyInputUtil.parse(text, BigDecimal.class));
    registry.addConverter(
        String.class, Integer.class, text -> MoneyInputUtil.parse(text, Integer.class));
  }

  @Bean
  LocaleResolver localeResolver() {
    var localeResolver = new CookieLocaleResolver();
    localeResolver.setDefaultLocale(Locale.KOREA);
    return localeResolver;
  }
}
