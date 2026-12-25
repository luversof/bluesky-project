package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import com.fasterxml.jackson.databind.ObjectMapper;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.dto.response.TradeProfitPeriodSummary;
import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesSummary;

/** 기간별 성과 표가 같은 기간의 코스피200과 견주는지. */
class MarketGapRenderTest {

  private static final Map<LocalDate, Double> INDEX =
      Map.of(
          LocalDate.of(2025, 12, 30), 1.0,
          LocalDate.of(2026, 1, 30), 1.1,
          LocalDate.of(2026, 2, 27), 1.21);

  @BeforeAll
  static void primeMessages() {
    ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
    source.setBasename("classpath:uiMessage");
    source.setDefaultEncoding("UTF-8");
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source));
  }

  @AfterAll
  static void clearMessages() {
    MessageUtil.setMessageSourceAccessor(null);
  }

  private static TradeProfitPeriodSummary month(int month, int lastDay, String opening)
      throws Exception {
    return new TradeProfitPeriodSummary(
        "MONTH",
        "2026-0" + month,
        LocalDate.of(2026, month, 1),
        LocalDate.of(2026, month, lastDay),
        true,
        new ObjectMapper()
            .readValue(
                "{\"openingValue\":" + opening + ",\"timeWeightedReturnPct\":15.0}",
                TradeProfitTimeSeriesSummary.class));
  }

  private static String render(String januaryOpening, Map<LocalDate, Double> index)
      throws Exception {
    Map<String, Object> model = new HashMap<>();
    model.put("periodBreakdown", List.of(month(2, 28, "100"), month(1, 31, januaryOpening)));
    model.put("marketIndex", new TreeMap<>(index));
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html)
        .render("stock/htmx/fragments/periodBreakdownTable.jte", model, output);
    return output.toString();
  }

  @Test
  void 줄마다_그리고_전체_기간도_시장과_견준다() throws Exception {
    String html = render("100", INDEX);

    assertThat(html.split("data-market-gap>", -1)).as("두 달과 전체 기간").hasSize(4);
    assertThat(html).contains("+5.0%p", "+11.2%p").contains("data-market-gap-basis");
  }

  @Test
  void 가진_것_없이_시작한_달이_있으면_그_달과_전체_기간은_견주지_않는다() throws Exception {
    assertThat(render("0", INDEX).split("data-market-gap>", -1)).hasSize(2);
    assertThat(render("100", Map.of())).doesNotContain("data-market-gap");
  }
}
