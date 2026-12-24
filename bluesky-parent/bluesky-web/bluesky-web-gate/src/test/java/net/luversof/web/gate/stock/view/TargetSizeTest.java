package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 인터랙티브 목표는 24×24 CSS px 이상이거나 이웃과 24px 이상 떨어져 있다(WCAG 2.5.8).
 *
 * <p>실측 2026-09-10(qa/target-size-spacing.cjs, 375/1280px, 인라인·간격 예외 + 히트테스트): 실제 실패는 월배당 시뮬레이터 표
 * 머리의 세로로 쌓인 정렬 링크 4개(16px, 간격 4px → 중심 거리 20px)였다. 자산 현황·배당 수익률 표의 정렬/토글 버튼 41개({@code btn-xs
 * h-auto min-h-0}, 18px)는 간격 예외로 2.5.8 은 통과했지만 어떤 지침의 최소 크기(24px)에도 못 미쳐 함께 {@code min-h-6} 으로
 * 올렸다(첫 측정에서 이들이 겹친다고 본 것은 접힌 선택 패널의 버튼·고정 독을 이웃으로 잘못 센 오탐이었다).
 */
class TargetSizeTest {

  private static final Path JTE = Path.of("src/main/jte/stock");

  @Test
  void btn_xs_버튼은_최소_높이를_0으로_낮추지_않는다() throws IOException {
    // 조각 인자로 넘기는 클래스(sortButtonHeader 의 buttonClass = "…", 2026-10-22)도 같은 규칙을 지킨다.
    Pattern small =
        Pattern.compile("[cC]lass\\s*=\\s*\"[^\"]*\\bbtn-xs\\b[^\"]*\\bmin-h-0\\b[^\"]*\"");
    List<String> offenders = new ArrayList<>();
    int raised = 0;
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        // 배당 수익 분석 카드는 부모를 펼쳐 두 번 세고 조각 파일은 건너뛴다(YieldAnalyticsSource, 2026-10-22).
        String html = YieldAnalyticsSource.readForScan(p);
        Matcher m = small.matcher(html);
        while (m.find())
          offenders.add(
              p.getFileName() + ": " + m.group().substring(0, Math.min(70, m.group().length())));
        Matcher r = Pattern.compile("btn-xs h-auto min-h-6").matcher(html);
        while (r.find()) raised++;
      }
    }
    assertThat(raised).as("24px 로 올린 정렬/토글 버튼을 찾지 못했다").isGreaterThanOrEqualTo(41);
    assertThat(offenders).as("18px 버튼은 이웃 목표와 24px 안에 겹친다").isEmpty();
  }

  @Test
  void 월배당_시뮬레이터_표_머리의_쌓인_정렬_링크는_세로_여백을_가진다() throws IOException {
    String html =
        Files.readString(
            JTE.resolve("fragments/monthlyDividendSimulator.jte"), StandardCharsets.UTF_8);
    Matcher m =
        Pattern.compile("<a [^>]*class=\"link link-hover block[^\"]*text-xs[^\"]*leading-4[^\"]*\"")
            .matcher(html);
    int links = 0;
    List<String> flat = new ArrayList<>();
    while (m.find()) {
      links++;
      if (!m.group().contains("py-1"))
        flat.add(m.group().substring(0, Math.min(90, m.group().length())));
    }
    assertThat(links).as("쌓인 정렬 링크를 찾지 못했다").isGreaterThanOrEqualTo(4);
    assertThat(flat).as("16px 링크가 4px 간격으로 쌓이면 중심 거리 20px 다").isEmpty();
  }

  /**
   * 묶은 줄 배지(포커스 · 탭으로 설명을 여는 자리)는 24px 높이를 가진다.
   *
   * <p>실측 2026-09-24(target-size-sweep.js, 1280px): 대시보드 최근 활동에서 배지가 31x17 이라 옆 링크와 24px 원이 겹쳐 간격
   * 예외도 못 받았다. 감싸는 칸만 min-h-6 으로 올린다. tap-target-24(::after 확장)는 daisyUI 툴팁의 ::after 와 겹쳐 쓰지 않는다.
   */
  @Test
  void 묶은_줄_배지는_누르는_높이_24px() throws IOException {
    String html =
        Files.readString(
            JTE.resolve("htmx/fragments/components/mergedRecordBadge.jte"), StandardCharsets.UTF_8);
    Matcher m =
        // 공용 툴팁(tooltip.jte)의 감싼 칸 class - role="note" tabindex="0" 은 그 조각이 붙인다(2026-11-10).
        Pattern.compile(
                Pattern.quote("@template._components.ui.tooltip(text = mergedNote, cssClass = \"")
                    + "([^\"]*)\"")
            .matcher(html);
    assertThat(m.find()).as("묶은 줄 배지의 설명 칸을 찾지 못했다").isTrue();
    assertThat(m.group(1).split(" "))
        .as("24px 높이")
        .contains("min-h-6", "inline-flex", "items-center");
    assertThat(m.group(1)).as("::after 확장은 툴팁 화살표와 겹친다").doesNotContain("tap-target-24");
  }

  /**
   * tap-target-24 는 투명한 ::after 로 누르는 자리를 넓힌다. 링크를 감싼 칸에 붙이면 그 막이 링크를 덮어 눌러도 열리지 않는다(2026-12-24
   * 대시보드 점검 요약에서 실제로 그랬다).
   */
  @Test
  void 누르는_자리를_넓히는_클래스는_링크나_단추_자신에만_붙인다() throws IOException {
    Pattern wrapper = Pattern.compile("<(?:span|div|p|li|dd|td|th)\\b[^>]*\\btap-target-24\\b");
    List<String> wrapped = new ArrayList<>();
    try (Stream<Path> files = Files.walk(Path.of("src/main/jte"))) {
      for (Path file : files.filter(path -> path.toString().endsWith(".jte")).toList()) {
        if (wrapper.matcher(Files.readString(file, StandardCharsets.UTF_8)).find()) {
          wrapped.add(file.toString());
        }
      }
    }
    assertThat(wrapped).isEmpty();
  }
}
