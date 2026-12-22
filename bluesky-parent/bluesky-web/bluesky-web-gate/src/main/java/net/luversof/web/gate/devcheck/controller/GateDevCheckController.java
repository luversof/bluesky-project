package net.luversof.web.gate.devcheck.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import io.github.luversof.boot.devcheck.annotation.DevCheckController;
import io.github.luversof.boot.devcheck.annotation.DevCheckDescription;
import net.luversof.client.user.util.UserUtil;

@DevCheckController
@RequestMapping(value = "/gate", produces = MediaType.APPLICATION_JSON_VALUE)
public class GateDevCheckController {

  private Environment environment;

  @Autowired
  public void setEnvironment(Environment environment) {
    this.environment = environment;
  }

  @DevCheckDescription("현재 인증 정보 조회")
  @GetMapping("/authentication")
  public Authentication testSecurityHasRole() {
    SecurityContext context = SecurityContextHolder.getContext();
    return context.getAuthentication();
  }

  @DevCheckDescription("로그인 상태 조회")
  @GetMapping("/loginInfo")
  public Map<String, Object> loginInfo() {
    return Map.of(
        "authenticated", SecurityContextHolder.getContext().getAuthentication().isAuthenticated(),
        "userId", UserUtil.getUserId() != null ? UserUtil.getUserId().toString() : "",
        "username", UserUtil.getUsername() != null ? UserUtil.getUsername() : "");
  }

  @DevCheckDescription("property 값 조회")
  @GetMapping("/property")
  public String property(String key) {
    return environment.getProperty(key);
  }

  private ServerProperties serverProperties;

  // 웹 서버 없이 뜨는 테스트 컨텍스트에는 이 빈이 없다(BasicTest 가 컨텍스트 단계에서 죽었다)
  @Autowired(required = false)
  public void setServerProperties(ServerProperties serverProperties) {
    this.serverProperties = serverProperties;
  }

  @DevCheckDescription("ServerProperties 조회")
  @GetMapping("/serverProperties")
  public ServerProperties getServerProperties() {
    return serverProperties;
  }
}
