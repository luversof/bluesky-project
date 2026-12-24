package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.StaticMessageSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.httpexchange.StockAnalysisClient.RateRow;

/** 적중률 표의 우위 색: 0 은 손실이 아니고, 표본이 적은 줄은 색 없이 옅은 글자로만 보인다. */
class RateTableToneRenderTest {

  @BeforeAll
  static void primeMessages() {
    StaticMessageSource source = new StaticMessageSource();
    source.setUseCodeAsDefaultMessage(true);
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source));
  }

  @AfterAll
  static void clearMessages() {
    MessageUtil.setMessageSourceAccessor(null);
  }

  private static String render(int graded, String edge) {
    BigDecimal pct = new BigDecimal("50.0");
    RateRow row = new RateRow("g", 1, graded, pct, pct, pct, pct, new BigDecimal(edge), 0);
    Function<BigDecimal, String> rate = String::valueOf;
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html)
        .render(
            "stock/htmx/fragments/components/rateTable.jte",
            Map.of("rows", List.of(row), "label", "l", "rate", rate),
            output);
    return output.toString();
  }

  @Test
  void zeroEdgeHasNoLossTone() {
    assertThat(render(50, "0.0")).doesNotContain("text-loss").doesNotContain("text-profit");
    assertThat(render(50, "-1.0")).contains("text-loss");
    assertThat(render(50, "1.0")).contains("text-profit");
  }

  @Test
  void fewSamplesAreMutedWithoutTone() {
    assertThat(render(2, "33.4"))
        .contains("<tr class=\"text-base-content/60\">")
        .doesNotContain("text-profit");
  }

  @Test
  void manyFewSampleRowsAreFoldedBelowTheTable() {
    BigDecimal pct = new BigDecimal("50.0");
    java.util.function.BiFunction<String, Integer, RateRow> row =
        (group, graded) -> new RateRow(group, 1, graded, pct, pct, pct, pct, pct, 0);
    Function<BigDecimal, String> rate = String::valueOf;
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html)
        .render(
            "stock/htmx/fragments/components/rateTable.jte",
            Map.of(
                "rows",
                List.of(
                    row.apply("a", 1), row.apply("big", 60), row.apply("b", 2), row.apply("c", 3)),
                "label",
                "l",
                "rate",
                rate),
            output);
    String[] parts = output.toString().split("data-rate-few");
    assertThat(parts).hasSize(2);
    assertThat(parts[0]).contains(">big<").doesNotContain(">a<");
    assertThat(parts[1]).contains(">a<", ">b<", ">c<").doesNotContain(">big<");
  }
}
