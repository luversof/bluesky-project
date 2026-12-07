package net.luversof.web.gate.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 대시보드 · 상세 화면 밀도 규칙(docs/design/gate-density.md, GLOSSARY.md).
 *
 * <p>큰 숫자 카드 격자는 대시보드(주식 대시보드 · 가계부 개요)에만 둔다. 상세 화면의 숫자 카드는 요약 줄(ui/statStrip) 안에 넣어 PC 폭에서 한 줄로
 * 펴지게 하고, 그래프는 chart-box 틀에 넣어 높이 상한을 받게 한다. 표 안 추이선은 공용 ui/sparkline 하나로 그린다.
 */
class DensityConsistencyTest {

  private static final Path JTE = Path.of("src/main/jte");

  private static final List<String> SCREENS = List.of("stock", "bookkeeping");

  /** 대시보드와 대시보드만 쓰는 조각. */
  private static final Set<String> DASHBOARD =
      Set.of(
          "stock/dashboard.jte",
          "stock/htmx/dashboardContent.jte",
          "stock/htmx/fragments/summary.jte");

  private record Source(String path, String[] lines) {

    String text() {
      return String.join("\n", lines);
    }
  }

  private static List<Source> sources() throws IOException {
    List<Source> out = new ArrayList<>();
    for (String screen : SCREENS) {
      try (Stream<Path> walk = Files.walk(JTE.resolve(screen))) {
        for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
          String text =
              Files.readString(p, StandardCharsets.UTF_8).replaceAll("(?s)<%--.*?--%>", "");
          out.add(
              new Source(JTE.relativize(p).toString().replace('\\', '/'), text.split("\n", -1)));
        }
      }
    }
    return out;
  }

  @Test
  void 대시보드만_dashboard_밀도를_고른다() throws IOException {
    var choosers =
        sources().stream().filter(s -> s.text().contains("dashboard = true")).map(Source::path);
    assertThat(choosers).containsExactlyInAnyOrder("stock/dashboard.jte");
  }

  @Test
  void 상세_화면의_숫자_카드는_요약_줄_안에_둔다() throws IOException {
    List<String> offenders = new ArrayList<>();
    for (var s : sources()) {
      if (DASHBOARD.contains(s.path())) {
        continue;
      }
      if (s.text().contains("ui.statCard(") && !s.text().contains("ui.statStrip(")) {
        offenders.add(s.path() + ": statCard 를 @template._components.ui.statStrip 안에");
      }
      for (int i = 0; i < s.lines().length; i++) {
        if (s.lines()[i].contains("stat-card-grid")) {
          offenders.add(s.path() + ":" + (i + 1) + ": 숫자 카드 격자를 직접 짰다 - ui/statStrip 으로");
        }
      }
    }
    assertThat(offenders).isEmpty();
  }

  /** 가계부 요약 줄은 휴대폰에서도 한 줄 모양 - 카드 2열이면 첫 화면 절반을 차지했다(2026-12-08). */
  @Test
  void 가계부_요약_줄은_좁은_화면에서도_한_줄이다() throws IOException {
    List<String> offenders = new ArrayList<>();
    for (var s : sources()) {
      for (int i = 0; i < s.lines().length; i++) {
        String line = s.lines()[i];
        if (s.path().startsWith("bookkeeping/")
            && line.contains("ui.statStrip(")
            && !line.contains("inline = true")) {
          offenders.add(s.path() + ":" + (i + 1));
        }
      }
    }
    assertThat(offenders).as("statStrip(inline = true, ...)").isEmpty();
  }

  @Test
  void 그래프는_chart_box_틀에_넣는다() throws IOException {
    List<String> offenders = new ArrayList<>();
    for (var s : sources()) {
      var lines = s.lines();
      for (int i = 0; i < lines.length; i++) {
        if (!lines[i].contains("<canvas")) {
          continue;
        }
        // 공용 그래프 틀(ui/chartBesideTable · chartCard)에 chart 로 넘긴 canvas 는 그 컴포넌트가 chart-box 로 감싼다
        boolean boxed = lines[i].contains("chart = @`<canvas");
        for (int j = Math.max(0, i - 3); j <= i; j++) {
          boxed |= lines[j].contains("chart-box");
        }
        if (!boxed) {
          offenders.add(s.path() + ":" + (i + 1));
        }
      }
    }
    assertThat(offenders).as("canvas 를 감싼 틀에 class chart-box(상세 화면 높이 상한)").isEmpty();
  }

  @Test
  void 표_안_추이선은_공용_sparkline_으로_그린다() throws IOException {
    var raw =
        sources().stream().filter(s -> s.text().contains("<polyline")).map(Source::path).toList();
    assertThat(raw).as("@template._components.ui.sparkline 으로").isEmpty();
  }
}
