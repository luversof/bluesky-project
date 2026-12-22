package net.luversof.web.user.config;

import org.springframework.security.core.annotation.CurrentSecurityContext;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import net.luversof.client.user.domain.LoginUser;

/** 첫 화면. 로그인하지 않은 사람에게 "로그인했습니다" 를 보여 주지 않는다(로그아웃 뒤에도 그 화면이 나왔다, 2026-12-22). */
@Controller
public class IndexController {

  @GetMapping("/")
  public String index(@CurrentSecurityContext SecurityContext context) {
    var authentication = context.getAuthentication();
    boolean loggedIn = authentication != null && authentication.getPrincipal() instanceof LoginUser;
    return loggedIn ? "forward:/index.html" : "redirect:/login";
  }
}
