package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Cell;
import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Flow;
import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Row;

/** 연도별 계좌 · 종목 손익 조각: 보여 줄 흐름이 없을 때와 줄이 하나일 때. */
class YearlyProfitFlowRenderTest {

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

  /** 글자가 하나도 없는 응답은 selectionStorage.ts 가 교체를 취소해, 빈 자리표시와 그리로 가는 이동 단추가 남는다. */
  @Test
  void 한_해뿐이면_숨은_요소로_자리를_비운다() {
    String html = render(flow(1, 2));
    assertThat(html).contains("<div hidden>-</div>").doesNotContain("data-page-section");
  }

  @Test
  void 줄이_하나면_합계_줄을_되풀이하지_않는다() {
    assertThat(render(flow(2, 1))).contains("data-flow-table").doesNotContain("data-flow-total");
    assertThat(render(flow(2, 2))).contains("data-flow-total");
  }

  /** 화면에 닿을 때까지 미루면 내려가지 않고 인쇄하거나 찾을 때 뼈대만 남고, 이동 막대와 뒤로 가기가 빈 높이로 자리를 잡는다. */
  @Test
  void 주식_조각은_화면에_닿기를_기다리지_않는다() throws IOException {
    try (Stream<Path> files = Files.walk(Path.of("src/main/jte/stock"))) {
      List<Path> waiting = new ArrayList<>();
      for (Path file : files.filter(path -> path.toString().endsWith(".jte")).toList()) {
        if (Files.readString(file).contains("hx-trigger=\"intersect")) {
          waiting.add(file);
        }
      }
      assertThat(waiting).isEmpty();
    }
  }

  private static Flow flow(int years, int rows) {
    Cell cell = new Cell(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO);
    return new Flow(
        IntStream.range(2020, 2020 + years).boxed().toList(),
        IntStream.range(0, rows)
            .mapToObj(i ->
                new Row(
                    UUID.randomUUID(),
                    "종목" + i,
                    IntStream.range(0, years).mapToObj(y -> cell).toList()))
            .toList());
  }

  private static String render(Flow stockFlow) {
    Map<String, Object> model = new HashMap<>();
    model.put("accountFlow", new Flow(stockFlow.years(), List.of()));
    model.put("stockFlow", stockFlow);
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html)
        .render("stock/htmx/fragments/yearlyProfitFlow.jte", model, output);
    return output.toString();
  }
}
