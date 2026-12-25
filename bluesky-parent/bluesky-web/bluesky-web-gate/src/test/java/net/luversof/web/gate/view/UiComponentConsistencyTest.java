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
 * 공용 컴포넌트가 있는 UI 는 화면에서 직접 짜지 않는다(사용자 원칙 2026-11-10: "ui 작업 할 때 항상 컴포넌트를 먼저 구성한 후 공통 사용").
 *
 * <p>카드는 공용 {@code _components/card.jte}(bluesky-web-ui 복사본 - 표 카드는 bodyClass = "p-0 gap-0"), 로딩
 * 표시는 {@code spinner.jte}. 2026-11-10 전수 검토에서 카드 7 곳 · 스피너 9 곳이 화면에서 직접 짜여 테두리 · 그림자 · 크기가 화면마다
 * 달랐다. 툴팁은 {@link TooltipConsistencyTest}, 표는 {@link TableConsistencyTest} 가 본다.
 *
 * <p>가계부도 같은 규칙을 따른다(2026-12-01: 상자를 rounded-box border 로 직접 짠 곳이 25 곳이라 주식 화면보다 크고 제각각이었다).
 */
class UiComponentConsistencyTest {

  private static final Path JTE = Path.of("src/main/jte");

  /** 공용 카드를 따르는 화면들. */
  private static final List<String> SCREENS = List.of("stock", "bookkeeping");

  /** class 토큰이 정확히 card 인 요소(card-body · card-title 같은 안쪽 클래스는 대상이 아니다). */
  private static final Pattern RAW_CARD =
      Pattern.compile("class=\"(?:[^\"]*\\s)?card(?:\\s[^\"]*)?\"");

  private static final Pattern RAW_SPINNER = Pattern.compile("\\bloading-spinner\\b");

  /** 상세 조회 틀(접는 영역)을 직접 짠 곳. 공용 ui/filterPanel 만 data-detail-filter 를 낸다. */
  private static final Pattern RAW_FILTER =
      Pattern.compile("\bdata-detail-filter\b|\bstock-filter-grid\b");

  /** 카드 클래스 없이 테두리 · 둥근 모서리로 카드처럼 짠 상자(가계부). 위험 구역 같은 다른 색 테두리는 대상이 아니다. */
  private static final Pattern RAW_BOX =
      Pattern.compile("class=\"[^\"]*\\brounded-box border border-base-200\\b[^\"]*\"");

  private static List<String> offenders(Pattern pattern) throws IOException {
    List<String> out = new ArrayList<>();
    for (String screen : SCREENS) {
      out.addAll(offenders(pattern, JTE.resolve(screen)));
    }
    return out;
  }

  private static List<String> offenders(Pattern pattern, Path dir) throws IOException {
    List<String> out = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(dir)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        String[] lines =
            Files.readString(p, StandardCharsets.UTF_8)
                .replaceAll("(?s)<%--.*?--%>", "")
                .split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
          if (pattern.matcher(lines[i]).find()) {
            out.add(JTE.relativize(p).toString().replace('\\', '/') + ":" + (i + 1));
          }
        }
      }
    }
    return out;
  }

  /**
   * 카드는 gate 모든 화면에서 공용 card 로 그린다(2026-12-12 gate ui/card · ui/tableCard 를 공용 card 로 합쳤다). 공통 CSS
   * 견본(dev/)과 부품 자신(_components/)은 뺀다. PoE 목록의 미리보기 타일(poe-hover)은 카드 자체에 htmx 속성을 달아야 해 .card 클래스를
   * 그대로 쓴다.
   */
  @Test
  void 카드는_공용_card_로_그린다() throws IOException {
    List<String> out = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p :
          walk.filter(x -> x.toString().endsWith(".jte"))
              .filter(x -> !x.startsWith(JTE.resolve("_components")))
              .filter(x -> !x.startsWith(JTE.resolve("dev")) && !x.equals(JTE.resolve("dev.jte")))
              .toList()) {
        String[] lines =
            Files.readString(p, StandardCharsets.UTF_8)
                .replaceAll("(?s)<%--.*?--%>", "")
                .split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
          if (RAW_CARD.matcher(lines[i]).find() && !lines[i].contains("poe-hover")) {
            out.add(JTE.relativize(p).toString().replace('\\', '/') + ":" + (i + 1));
          }
        }
      }
    }
    assertThat(out).as("@template._components.card 로").isEmpty();
  }

  /**
   * 화면 제목(h1)은 공용 pageHeader 로만 그린다. PoE 화면 20곳이 "flex items-baseline gap-3 + h1" 줄을 저마다 짜 PoE2 머리와
   * 간격 · 줄바꿈이 갈렸다(2026-12-12). 예외: 시뮬레이터 소개 상자(제목 줄이 아니라 큰 소개 카드)와 오류 화면의 알림 안 제목.
   */
  @Test
  void 화면_제목은_공용_pageHeader_로_그린다() throws IOException {
    List<String> out = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p :
          walk.filter(x -> x.toString().endsWith(".jte"))
              .filter(x -> !x.startsWith(JTE.resolve("_components")))
              .filter(x -> !x.startsWith(JTE.resolve("dev")) && !x.equals(JTE.resolve("dev.jte")))
              .filter(x -> !x.equals(JTE.resolve("stock/simulator.jte")))
              .filter(x -> !x.equals(JTE.resolve("stock/pageError.jte")))
              .toList()) {
        String[] lines =
            Files.readString(p, StandardCharsets.UTF_8)
                .replaceAll("(?s)<%--.*?--%>", "")
                .split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
          if (lines[i].contains("<h1") && !lines[i].contains("sr-only")) {
            out.add(JTE.relativize(p).toString().replace('\\', '/') + ":" + (i + 1));
          }
        }
      }
    }
    assertThat(out).as("@template._components.pageHeader 로").isEmpty();
  }

  @Test
  void 가계부는_카드처럼_보이는_상자를_직접_짜지_않는다() throws IOException {
    assertThat(offenders(RAW_BOX, JTE.resolve("bookkeeping")))
        .as("@template._components.card 로")
        .isEmpty();
  }

  /**
   * 카드처럼 보이는 상자(rounded-box + bg-base-100 + 그림자 또는 회색 테두리)를 손으로 짠 class. PoE · 게시판 · 주식 화면에 142곳이
   * 저마다 그림자 · 테두리 색을 달리 짜 공용 카드와 모양이 갈렸다(2026-12-13). 속성 없는 상자는 _components/card, 태그 · 속성을 지켜야 하는
   * 상자(form · nav · details · data-* · hx-*)는 공용 표면 클래스 surface(그림자) · surface-inset(선만)을 쓴다. 메뉴 ·
   * 드롭다운 · 떠 있는 막대(sticky · shadow-lg/xl)는 대상이 아니다.
   */
  private static final Pattern CLASS_ATTR = Pattern.compile("class=\"([^\"$]*)\"");

  private static final List<String> FLOATING =
      List.of("menu", "dropdown-content", "sticky", "shadow-xl", "shadow-lg");

  @Test
  void 화면은_카드처럼_보이는_상자를_손으로_짜지_않는다() throws IOException {
    List<String> out = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p :
          walk.filter(x -> x.toString().endsWith(".jte"))
              .filter(x -> !x.startsWith(JTE.resolve("_components")))
              .filter(x -> !x.equals(JTE.resolve("dev.jte")))
              .toList()) {
        String[] lines = Files.readString(p, StandardCharsets.UTF_8).split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
          var m = CLASS_ATTR.matcher(lines[i]);
          while (m.find()) {
            List<String> t = List.of(m.group(1).split("\\s+"));
            boolean surface =
                t.contains("shadow-sm")
                    || t.contains("shadow-md")
                    || (t.contains("border")
                        && (t.contains("border-base-200") || t.contains("border-base-300")));
            if (t.contains("rounded-box")
                && t.contains("bg-base-100")
                && surface
                && t.stream().noneMatch(FLOATING::contains)) {
              out.add(JTE.relativize(p).toString().replace('\\', '/') + ":" + (i + 1));
            }
          }
        }
      }
    }
    assertThat(out)
        .as("@template._components.card 또는 class=\"surface\" · \"surface-inset\" 로")
        .isEmpty();
  }

  /** 지도(PoE1) · 경로석(PoE2) 정규식 화면은 본문 poe/regexPanel 하나를 쓴다(2026-12-13 - 두 벌이 따로 고쳐지고 있었다). */
  @Test
  void 정규식_화면_본문은_공용_regexPanel_하나() throws IOException {
    List<String> out = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        if (Files.readString(p, StandardCharsets.UTF_8).contains("id=\"poeRegexOut\"")) {
          out.add(JTE.relativize(p).toString().replace('\\', '/'));
        }
      }
    }
    assertThat(out).containsExactly("poe/regexPanel.jte");
  }

  /** PoE1 · PoE2 데이터 관리 화면은 본문 poe/adminPanel 하나를 쓴다(2026-12-13). */
  @Test
  void 데이터_관리_화면_본문은_공용_adminPanel_하나() throws IOException {
    List<String> out = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        if (Files.readString(p, StandardCharsets.UTF_8).contains("data-poe-artifacts")) {
          out.add(JTE.relativize(p).toString().replace('\\', '/'));
        }
      }
    }
    assertThat(out).containsExactly("poe/adminPanel.jte");
  }

  /**
   * 젬 DPS 랭킹의 배치 상태 · 순위 표는 PoE1 · PoE2 가 공용 simStatusPanel · simRankingTable 하나씩을 쓴다. PoE2 가 PoE1
   * 을 통째로 베껴 두 벌이 되었고, 순위 행 동작(호버 레이어 · 상세 링크)과 영문명 표시가 갈렸다(2026-12-13).
   */
  @Test
  void 젬_랭킹_상태와_순위_표는_공용_조각_하나() throws IOException {
    List<String> status = new ArrayList<>();
    List<String> table = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        String src = Files.readString(p, StandardCharsets.UTF_8);
        String rel = JTE.relativize(p).toString().replace('\\', '/');
        if (src.contains("poe.sim.run")) {
          status.add(rel);
        }
        if (src.contains("poe.sim.col.rank")) {
          table.add(rel);
        }
      }
    }
    assertThat(status).containsExactly("poe/simStatusPanel.jte");
    assertThat(table).containsExactly("poe/simRankingTable.jte");
  }

  /** 데이터 갱신 상태는 두 게임이 조각 하나를 쓴다. PoE2 사본은 배포로 API 가 잠깐 끊기면 폴링이 멈춰 화면이 굳었다(2026-12-25). */
  @Test
  void 데이터_갱신_상태는_공용_조각_하나() throws IOException {
    List<String> out = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        if (Files.readString(p, StandardCharsets.UTF_8).contains("poe.admin.extract.running")) {
          out.add(JTE.relativize(p).toString().replace('\\', '/'));
        }
      }
    }
    assertThat(out).containsExactly("poe/htmx/extractStatus.jte");
  }

  /**
   * 주식 목록의 상세 조회 폼(기간 · 계좌 · 종목 · 태그)은 공용 listSearchForm 하나, 패시브 · 아틀라스 트리의 버전 머리는 공용
   * poe/treeHeader 하나로 그린다. 자산 성장 화면이 폼을, 아틀라스 화면이 트리 화면을 통째로 베껴 두 벌씩이었다(2026-12-13).
   */
  @Test
  void 상세_조회_폼과_트리_버전_머리는_공용_조각_하나() throws IOException {
    List<String> form = new ArrayList<>();
    List<String> header = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        String src = Files.readString(p, StandardCharsets.UTF_8);
        String rel = JTE.relativize(p).toString().replace('\\', '/');
        if (src.contains("filterPeriodLabel")) {
          form.add(rel);
        }
        if (src.contains("data-poe-ver-select")) {
          header.add(rel);
        }
      }
    }
    assertThat(form).containsExactly("stock/htmx/fragments/components/listSearchForm.jte");
    assertThat(header).containsExactly("poe/treeHeader.jte");
  }

  /**
   * 설명 아이콘(원 안 물음표)은 공용 helpIcon 하나로 그린다. 값 설명(ui/infoTip)만 ⓘ 를 따로 그려 도움말 단추와 모양이 갈렸다(2026-12-13).
   */
  @Test
  void 설명_아이콘은_공용_helpIcon_으로_그린다() throws IOException {
    List<String> out = new ArrayList<>();
    try (Stream<Path> walk = Files.walk(JTE)) {
      for (Path p :
          walk.filter(x -> x.toString().endsWith(".jte"))
              .filter(x -> !x.equals(JTE.resolve("_components/helpIcon.jte")))
              .toList()) {
        if (Files.readString(p, StandardCharsets.UTF_8).contains("M9.1 9a3 3 0 0 1 5.8 1")) {
          out.add(JTE.relativize(p).toString().replace('\\', '/'));
        }
      }
    }
    assertThat(out).as("@template._components.helpIcon 으로").isEmpty();
    assertThat(Files.readString(JTE.resolve("_components/ui/infoTip.jte"), StandardCharsets.UTF_8))
        .contains("@template._components.helpIcon(");
  }

  @Test
  void 상세_조회_틀은_공용_filterPanel_로_그린다() throws IOException {
    assertThat(offenders(RAW_FILTER)).as("@template._components.ui.filterPanel 로").isEmpty();
  }

  @Test
  void 로딩_표시는_공용_spinner_로_그린다() throws IOException {
    assertThat(offenders(RAW_SPINNER)).as("@template._components.ui.spinner 로").isEmpty();
  }
}
