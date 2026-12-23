package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * 보유 비중은 한 종목을 <b>두 줄</b>로 그린다 &mdash; 윗줄 종목명 · 비중, 아랫줄 막대 · 금액.
 *
 * <p>한 줄에 다 두었을 때는 나머지가 고정폭이라 막대만 줄었다. 실측 2026-09-15(320px) 4px, 2026-12-23(1280px) 8px 이라 비중을 보여주지
 * 못했고 종목명도 다섯 개가 잘렸다.
 */
class AllocationBarNarrowFoldTest {

  private static final String FRAGMENT = "src/main/jte/stock/htmx/fragments/allocationBars.jte";

  private String read() throws IOException {
    return Files.readString(Path.of(FRAGMENT), StandardCharsets.UTF_8)
        .replaceAll("[ \t\r\n]+", " ");
  }

  /** 오른쪽 칸 폭이 줄마다 다르면 막대의 전체 길이도 달라 서로 견줄 수 없다. 종목 줄과 기타 줄이 같은 틀을 쓴다. */
  @Test
  void 줄마다_막대의_전체_길이가_같다() throws IOException {
    assertThat(read().split(java.util.regex.Pattern.quote("grid grid-cols-[minmax(0,1fr)_5.5rem]")))
        .as("종목 줄과 기타 줄")
        .hasSize(3);
  }

  @Test
  void 종목명을_자르지_않는다() throws IOException {
    assertThat(read()).as("종목명은 자르지 않고 줄을 바꾼다").doesNotContain("truncate");
  }
}
