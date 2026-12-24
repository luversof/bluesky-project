package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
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
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn;
import net.luversof.web.gate.stock.service.EtfCheckSupport.EtfCheck;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Standing;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Verdict;

/** 종목 상세의 한 줄 점검은 12개월 · 3개월 수익률과 시장과의 차이를 점검 표와 같은 식으로 적는다. */
class ItemCheckRenderTest {

  @BeforeAll
  static void messages() {
    ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
    source.setBasename("classpath:uiMessage");
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source));
  }

  @AfterAll
  static void clear() {
    MessageUtil.setMessageSourceAccessor(null);
  }

  private static String render(Map<String, Object> model) {
    return render("stock/htmx/itemCheck.jte", model);
  }

  private static String render(String template, Map<String, Object> model) {
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html).render(template, model, output);
    return output.toString();
  }

  @Test
  void 수익률과_견준_결과를_적고_모르는_기간은_뺀다() {
    EtfCheck check =
        new EtfCheck(
            null,
            new PeriodReturn(12, new BigDecimal("10"), new BigDecimal("30"), null, null, null),
            null,
            0,
            0,
            null,
            null,
            Standing.BEHIND,
            Standing.UNKNOWN,
            List.of(),
            Verdict.BEHIND);

    assertThat(render(Map.of("check", check)))
        .contains("data-check-market=\"BEHIND\"")
        .contains(MessageUtil.getMessage("stock.etf.check.dashboard.caption"))
        .contains("+10.0%")
        .contains(MessageUtil.getMessage("stock.etf.check.year"))
        .doesNotContain(MessageUtil.getMessage("stock.etf.check.quarter"))
        .doesNotContain(MessageUtil.getMessage("stock.etf.check.sinceBuy"))
        .contains("href=\"/stock/index-comparison/check\"");
  }

  @Test
  void 불러오지_못하면_그렇다고_적는다() {
    assertThat(render(Map.of("loadError", true)))
        .contains(MessageUtil.getMessage("stock.etf.check.loadError"));
  }

  @Test
  void 대시보드는_가진_것이_없으면_그리지_않고_못_불러오면_그렇다고_적는다() {
    assertThat(render("stock/htmx/holdingsCheck.jte", Map.of("checks", List.of()))).isBlank();
    assertThat(render("stock/htmx/holdingsCheck.jte", Map.of("loadError", true)))
        .contains(MessageUtil.getMessage("stock.etf.check.loadError"));
  }
}
