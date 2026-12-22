package net.luversof.web.user.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.ui.DefaultLoginPageGeneratingFilter;
import org.springframework.security.web.context.SecurityContextRepository;

/** 앞단 서버 중 로그인을 하는 곳은 여기뿐이다. 결과는 client-user 의 공유 세션(LoginUser)으로 다른 앞단 서버가 읽는다. */
@Configuration
@EnableWebSecurity
public class WebUserSecurityConfig {

  private static final Logger log = LoggerFactory.getLogger(WebUserSecurityConfig.class);

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      OAuth2LoginSuccessHandler successHandler,
      CustomOAuth2UserService customOAuth2UserService,
      SecurityContextRepository loginUserSecurityContextRepository)
      throws Exception {
    SecurityFilterChain chain =
        http.csrf(CsrfConfigurer::disable)
            .securityContext(
                context -> context.securityContextRepository(loginUserSecurityContextRepository))
            .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
            .oauth2Login(oauth2 ->
                oauth2
                    .successHandler(successHandler)
                    // 기본 처리는 401 JSON 을 그대로 보여 준다. 로그인 화면으로 돌려보내 다시 고르게 한다.
                    .failureHandler((request, response, exception) -> {
                      log.warn("OAuth2 login failed", exception);
                      response.sendRedirect("/login?error");
                    })
                    .userInfoEndpoint(userInfo -> userInfo.userService(customOAuth2UserService)))
            .logout(logout ->
                logout
                    .logoutUrl("/logout")
                    .logoutSuccessUrl("/login?logout")
                    .invalidateHttpSession(true)
                    .clearAuthentication(true))
            .build();
    // 두 주소를 직접 정하면 기본 로그인 화면이 그 주소를 몰라 404 가 된다.
    // failureUrl() 은 예외를 공유 세션에 넣으므로 쓰지 않는다.
    var loginPage = http.getSharedObject(DefaultLoginPageGeneratingFilter.class);
    loginPage.setFailureUrl("/login?error");
    loginPage.setLogoutSuccessUrl("/login?logout");
    return chain;
  }
}
