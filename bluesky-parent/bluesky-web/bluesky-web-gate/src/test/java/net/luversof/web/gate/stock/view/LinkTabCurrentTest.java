package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * 주소를 바꾸는 링크형 탭은 지금 어디인지 표식을 갖는다.
 *
 * <p>실측 2026-09-12: 활동 화면의 보기 전환은 {@code role=tablist/tab + aria-selected + aria-controls +
 * tabpanel} 까지 갖췄는데, <b>시뮬레이터(3 탭)와 관리(2 탭)</b>는 {@code role} 도 {@code aria-selected} 도 {@code
 * aria-current} 도 없어 지금 어느 탭인지 시각 스타일({@code tab-active})로만 알렸다.
 *
 * <p>이 둘은 주소를 바꾸는 링크라 tab 역할을 붙이면 키보드 규약(좌우 화살표 이동)까지 맞춰야 한다. 링크형 탭의 표준 표식인 {@code
 * aria-current="page"} 를 쓴다 &mdash; 값이 없으면 JTE 가 속성을 통째로 뺀다.
 */
class LinkTabCurrentTest {

  private int count(String text, String token) {
    int found = 0;
    int at = text.indexOf(token);
    while (at >= 0) {
      found++;
      at = text.indexOf(token, at + token.length());
    }
    return found;
  }

  @Test
  void 시뮬레이터_네_탭이_현재를_알린다() throws IOException {
    String template =
        Files.readString(Path.of("src/main/jte/stock/simulator.jte"), StandardCharsets.UTF_8);

    assertThat(count(template, "@template._components.ui.pageTab(")).as("탭 넷").isEqualTo(4);
    for (String flag :
        new String[] {"sustainabilityTab", "retirementTab", "monthlyDividendTab", "compoundTab"}) {
      assertThat(template).as(flag + " 탭").contains("current = " + flag + ")");
    }
  }

  @Test
  void 관리_두_탭이_현재를_알린다() throws IOException {
    String template =
        Files.readString(Path.of("src/main/jte/stock/admin.jte"), StandardCharsets.UTF_8);

    assertThat(count(template, "@template._components.ui.pageTab(")).as("탭 셋").isEqualTo(3);
    for (String tab : new String[] {"data-management", "monthly-reference", "high-dividend"}) {
      assertThat(template)
          .contains("current = " + (char) 34 + tab + (char) 34 + ".equals(adminTab)");
    }
  }

  @Test
  void 공용_탭이_현재를_알리고_주식_화면은_탭을_손으로_쓰지_않는다() throws IOException {
    assertThat(
            Files.readString(
                Path.of("src/main/jte/_components/ui/pageTab.jte"), StandardCharsets.UTF_8))
        .contains("aria-current=\"${current ? \"page\" : null}\"");
    try (var files = Files.walk(Path.of("src/main/jte/stock"))) {
      assertThat(files.filter(Files::isRegularFile).filter(LinkTabCurrentTest::handWritten))
          .as("화면을 옮기는 큰 탭은 _components/ui/pageTab.jte 를 쓴다")
          .isEmpty();
    }
  }

  private static boolean handWritten(Path path) {
    try {
      return Files.readString(path, StandardCharsets.UTF_8).contains("tab tab-lg flex-1");
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
