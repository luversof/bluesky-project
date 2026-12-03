package net.luversof.web.gate.view;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 게이트 CSS 원본. 토큰(bluesky-web-ui/tokens.css)과 공통 컴포넌트(bluesky-web-ui/components/*.css)는 공통 파일에 있고
 * main.css 가 맨 앞에서 가져온다.
 */
public final class GateCss {

  public static final Path UI = Path.of("../bluesky-web-ui");

  public static final Path TOKENS = UI.resolve("tokens.css");

  public static final Path COMPONENTS = UI.resolve("components.css");

  public static final Path MAIN = Path.of("src/main/frontend/main.css");

  private static final Pattern IMPORT = Pattern.compile("@import \"\\./([^\"]+)\";");

  private GateCss() {}

  /**
   * 토큰 + 공통 컴포넌트 + main.css 를 @import 순서대로 이은 글자. 팔레트 순서는 라이트 · 다크(공통) 다음 인쇄 · PoE(게이트), 컴포넌트는 게이트
   * 전용 규칙보다 앞이다.
   */
  public static String source() throws IOException {
    StringBuilder sb = new StringBuilder(read(TOKENS)).append('\n');
    Matcher m = IMPORT.matcher(read(COMPONENTS));
    while (m.find()) {
      sb.append(read(UI.resolve(m.group(1)))).append('\n');
    }
    return sb.append(read(MAIN)).toString();
  }

  private static String read(Path path) throws IOException {
    return Files.readString(path, StandardCharsets.UTF_8);
  }
}
