package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 그래프 | 표 배치는 공통 컴포넌트로만 그린다.
 *
 * <p>2026-12-05 사용자: 통계의 "그래프 | 표 나란히" 를 통계 · 자산 현황 두 화면에 같은 마크업으로 따로 적었다. 배치는 {@code
 * _components/ui/chartBesideTable.jte}(표 높이를 채우는 그래프 chart-box-fill) 와 {@code doughnutTable.jte}(도넛
 * | 스크롤 표, 표 줄이 범례 data-bk-legend) 에만 두고 화면은 그 컴포넌트를 부른다.
 */
class ChartLayoutConsistencyTest {

  private static final Path JTE = Path.of("src/main/jte");

  /** 컴포넌트 밖에서 쓰면 안 되는 것: 표 옆 그래프 틀, 표를 범례로 쓰는 도넛. */
  private static final Pattern RAW =
      Pattern.compile("\\bchart-box-fill\\b|data-bk-legend=|data-bk-chart=\"doughnut\"");

  @Test
  void 그래프_표_배치는_공통_컴포넌트에만_있다() throws IOException {
    List<String> offenders = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        String rel = JTE.relativize(p).toString().replace('\\', '/');
        // barShell 은 매매 · 배당이 함께 쓰는 "도넛 | 막대" 의 막대 쪽이다
        if (rel.startsWith("_components/ui/")
            || rel.equals("stock/htmx/fragments/components/barShell.jte")) {
          continue;
        }
        String[] lines = Files.readString(p, StandardCharsets.UTF_8).split("\n");
        for (int i = 0; i < lines.length; i++) {
          // 주석(<%-- --%>) 안의 낱말은 마크업이 아니다.
          String code = lines[i].replaceAll("<%--.*?--%>", "");
          if (RAW.matcher(code).find()) {
            offenders.add(rel + ":" + (i + 1));
          }
        }
      }
    }
    assertThat(offenders)
        .as("그래프 | 표는 @template._components.ui.chartBesideTable / doughnutTable 으로")
        .isEmpty();
  }

  /** 차트 스크립트는 필요할 때 받는다. 기다리지 않고 부른 조각은 스크립트보다 먼저 오면 그래프가 통째로 빈다(뒤로 가기에서 실측). */
  @Test
  void 주식_조각은_차트_스크립트를_기다려_그린다() throws IOException {
    Path fragments = JTE.resolve("stock/htmx");
    try (Stream<Path> walk = Files.walk(fragments)) {
      List<Path> eager = new ArrayList<>();
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        String code = Files.readString(p).replaceAll("(?s)<%--.*?--%>", "");
        if (code.contains("StockCharts.") && !code.contains("ensureStockCharts(")) {
          eager.add(fragments.relativize(p));
        }
      }
      assertThat(eager).isEmpty();
    }
  }
}
