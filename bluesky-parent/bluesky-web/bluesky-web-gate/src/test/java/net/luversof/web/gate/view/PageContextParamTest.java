package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 화면 · 레이아웃은 로그인 여부 · 사용자 이름 · 로그인 주소 · 프로파일을 {@link PageContext} 하나({@code ctx})로 받는다(2026-12-17).
 *
 * <p>예전에는 화면 72 곳이 네 인자를 {@code @param} 네 줄 + 레이아웃에 넘기는 네 줄로 똑같이 적었다. 새 화면이 옛 모양을 베끼지 않게 막는다. 네 값을
 * 낱개로 받는 것은 {@code _components}(상단 바 등)와 htmx 조각의 로그인 여부뿐이다.
 */
class PageContextParamTest {

  private static final Path JTE = Path.of("src/main/jte");

  @Test
  void 화면은_네_인자_대신_ctx_를_받는다() throws IOException {
    List<String> offenders = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        String rel = JTE.relativize(p).toString().replace('\\', '/');
        if (rel.startsWith("_components/")) {
          continue;
        }
        String src = Files.readString(p, StandardCharsets.UTF_8);
        // loginUrl 은 보지 않는다 - stock/htmx/error 의 loginUrl 은 조각 안 로그인 링크(돌아올 주소 포함)라 뜻이 다르다.
        if (src.contains("@param String profile") || src.contains("@param String username")) {
          offenders.add(rel);
        }
      }
    }
    assertThat(offenders).as("@param PageContext ctx 한 줄과 ctx = ctx 로").isEmpty();
  }

  @Test
  void 값이_없으면_예전_param_기본값과_같다() {
    PageContext ctx = PageContext.of(true, null, "localdev");

    assertThat(ctx.username()).as("이름이 없으면 예전 기본값처럼 빈 글자").isEmpty();
    assertThat(ctx.loginUrl()).isEqualTo(PageContext.DEFAULT_LOGIN_URL);
    assertThat(PageContext.ANONYMOUS)
        .isEqualTo(new PageContext(false, "", PageContext.DEFAULT_LOGIN_URL, "local"));
  }
}
