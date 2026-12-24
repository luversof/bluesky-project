package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.StockControllerSources;

/**
 * 예상 월배당을 보여주는 화면이 "어느 시점 기준 데이터인지"를 밝히는지 본다.
 *
 * <p>예상 배당은 저장된 기준 데이터(월배당 스냅샷)로 계산된다. 스냅샷은 자동으로 갱신되지 않고 사람이 넣어야 하며 종목마다 시점이 다르다.
 *
 * <p>실측 2026-08-22: 8 종목의 기준일이 2026-07-20 ~ 2026-08-04 로 <b>최대 33 일</b> 뒤처져 있었고, 그만큼 보유 수량이 옛 값이라
 * 예상 월배당이 현재 수량 기준보다 <b>1.66% 낮게</b> 잡혔다. 월배당 시뮬레이터에는 이미 기준일 표기가 있는데 <b>대시보드 카드와 배당 달력에는 없어서</b>,
 * 가장 눈에 띄는 두 화면이 그 숫자를 현재값처럼 보여주고 있었다.
 */
class DividendAsOfDisclosureTest {

  private static final String CARD = "stock/htmx/fragments/upcomingDividends.jte";

  private static final String KEY = "stock.simulator.monthly.summary.as.of.date";

  @BeforeAll
  static void primeMessages() {
    ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
    source.setBasename("classpath:uiMessage");
    source.setDefaultEncoding("UTF-8");
    source.setUseCodeAsDefaultMessage(true);
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source));
  }

  @AfterAll
  static void clearMessages() {
    MessageUtil.setMessageSourceAccessor(null);
  }

  private String renderCard(LocalDate oldest, LocalDate newest) {
    Map<String, Object> params = new HashMap<>();
    params.put("hasSnapshots", false);
    params.put("dividendAsOfOldest", oldest);
    params.put("dividendAsOfNewest", newest);
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html).render(CARD, params, output);
    return output.toString();
  }

  /** 다가올 배당은 두 화면(대시보드 · 배당 내역) 모두 원장의 현재 수량으로 센다(2026-12-24 - 예전에는 저장한 수량으로 세고 어긋남만 안내했다). */
  @Test
  void 다가올_배당은_두_화면_모두_현재_수량으로_센다() throws IOException {
    for (String controller :
        List.of("StockSummaryHtmxController.java", "StockDividendViewController.java")) {
      assertThat(
              Files.readString(
                  Path.of("src/main/java/net/luversof/web/gate/stock/controller", controller),
                  StandardCharsets.UTF_8))
          .as(controller)
          .contains("MonthlyDividendCalculator.atCurrentQuantity(");
    }
  }

  @Test
  void 대시보드_카드가_기준일_구간을_적는다() {
    String html = renderCard(LocalDate.parse("2026-07-20"), LocalDate.parse("2026-08-04"));

    assertThat(html)
        .as("예상 배당이 어느 시점 데이터로 계산됐는지 화면에 없다")
        .contains("2026-07-20")
        .contains("2026-08-04");
    assertThat(html).containsPattern("(Data as of|자료 기준일)");
  }

  /** 종목별 시점이 모두 같으면 한 날짜만 적는다(같은 날짜를 두 번 적으면 지저분하다). */
  @Test
  void 시점이_하나면_한_날짜만_적는다() {
    String html = renderCard(LocalDate.parse("2026-08-04"), LocalDate.parse("2026-08-04"));

    assertThat(html).contains("2026-08-04");
    assertThat(html).doesNotContain("2026-08-04 ~ 2026-08-04");
  }

  /** 근거가 없으면 아무 날짜도 적지 않는다. 없는 기준일을 지어내면 더 나쁘다. */
  @Test
  void 기준일이_없으면_적지_않는다() {
    String html = renderCard(null, null);

    assertThat(html).doesNotContain("Data as of");
    assertThat(html).doesNotContain("2026-");
  }

  @Test
  void 컨트롤러가_전체_행에서_구간을_구한다() throws IOException {
    String source =
        Files.readString(
            Path.of(
                "src/main/java/net/luversof/web/gate/stock/controller/StockSummaryHtmxController.java"),
            StandardCharsets.UTF_8);
    // 화면에 넘기는 목록은 상위 5 개(limit(5))뿐이라 거기서 구하면 구간이 실제보다 좁아진다.
    // 합계를 만든 전체 행(windowRows)에서 구해야 한다.
    int oldestAt = source.indexOf("dividendAsOfOldest");
    int newestAt = source.indexOf("dividendAsOfNewest");
    assertThat(oldestAt).as("구간 시작을 넘기지 않는다").isGreaterThan(0);
    assertThat(newestAt).as("구간 끝을 넘기지 않는다").isGreaterThan(0);
    for (int at : new int[] {oldestAt, newestAt}) {
      String block = source.substring(at, Math.min(source.length(), at + 300));
      assertThat(block).as("합계를 만든 전체 행에서 구해야 한다").contains("windowRows.stream()");
      // windowRows.stream().limit(5) 도 위 검사를 통과한다(실제로 그렇게 통과해 주입을 놓쳤다).
      assertThat(block).as("상위 몇 개만 보면 구간이 실제보다 좁아진다").doesNotContain("limit(");
    }
  }

  /** 달력도 같은 스냅샷을 쓰므로 같은 표기가 있어야 한다. */
  @Test
  void 배당_달력도_기준일을_적는다() throws IOException {
    String source =
        Files.readString(
            Path.of("src/main/jte/stock/fragments/upcomingDividendSchedule.jte"),
            StandardCharsets.UTF_8);
    assertThat(source).contains(KEY).contains("asOfOldest");
    assertThat(source).as("기준일이 없을 때도 그리면 빈 라벨만 남는다").contains("@if(asOfOldest != null)");
  }

  @Test
  void 안내_문구_키가_두_번들에_있다() throws IOException {
    for (String bundle : List.of("uiMessage.properties", "uiMessage_ko.properties")) {
      assertThat(Files.readString(Path.of("src/main/resources", bundle), StandardCharsets.UTF_8))
          .as(bundle + " 에 " + KEY + " 이 없다")
          .contains(KEY);
    }
  }

  /** 시뮬레이터 합계 카드도 같은 규칙을 쓰고 안내 문구를 낸다. */
  @Test
  void 시뮬레이터_합계도_같은_규칙과_문구를_쓴다() throws IOException {
    String controller = StockControllerSources.all();
    assertThat(controller)
        .as("시뮬레이터가 현재 수량 기준 합계를 계산하지 않는다")
        .contains("MonthlyDividendCalculator.currentQuantitySummary(");

    String template =
        Files.readString(
            Path.of("src/main/jte/stock/fragments/monthlyDividendSimulator.jte"),
            StandardCharsets.UTF_8);
    assertThat(template)
        .as("합계 카드에 수량 어긋남 안내가 없다 - 행에만 경고가 뜨고 헤드라인은 조용해진다")
        .contains("stock.summary.upcoming.dividend.stale.quantity");
  }
}
