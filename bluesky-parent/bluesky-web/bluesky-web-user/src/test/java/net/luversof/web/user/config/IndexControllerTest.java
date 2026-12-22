package net.luversof.web.user.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;

import net.luversof.client.user.domain.LoginUser;

class IndexControllerTest {

  private final IndexController controller = new IndexController();

  @Test
  void 로그인하지_않았으면_로그인_화면으로_보낸다() {
    assertThat(controller.index(new SecurityContextImpl())).isEqualTo("redirect:/login");
    assertThat(
            controller.index(
                new SecurityContextImpl(new TestingAuthenticationToken("anonymousUser", null))))
        .isEqualTo("redirect:/login");
  }

  @Test
  void 로그인했으면_첫_화면을_보여_준다() {
    var user = new LoginUser("id", "name", "github", null, null, List.of());
    assertThat(
            controller.index(new SecurityContextImpl(new TestingAuthenticationToken(user, null))))
        .isEqualTo("forward:/index.html");
  }
}
