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
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Money;
import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn;
import net.luversof.web.gate.stock.service.EtfCheckSupport.EtfCheck;
import net.luversof.web.gate.stock.service.EtfCheckSupport.Reason;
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
            Verdict.BEHIND,
            0,
            0);

    assertThat(render(Map.of("check", check)))
        .contains("data-check-market=\"BEHIND\"")
        .contains(MessageUtil.getMessage("stock.etf.check.dashboard.caption"))
        .contains("+10.0%")
        .contains(MessageUtil.getMessage("stock.etf.check.year"))
        .doesNotContain(MessageUtil.getMessage("stock.etf.check.quarter"))
        .doesNotContain(MessageUtil.getMessage("stock.etf.check.sinceBuy"))
        .as("가지지 않은 종목은 앞선 종목으로 잇는다")
        .contains("href=\"/stock/index-comparison/check#etfLeaders\"");
  }

  private static Item item(String name) {
    return item(name, null);
  }

  private static Item item(String name, Money money) {
    return new Item(
        null, name, name, "REIT", null, null, null, null, null, null, null, null, null, null, null,
        null, null, null, List.of(), List.of(), List.of(), money);
  }

  @Test
  void 같은_종류의_1위는_내_종목과_겹쳐_보는_차트로_잇는다() {
    EtfCheck check =
        new EtfCheck(
            item("내 A&B"),
            null,
            null,
            2,
            3,
            item("1위"),
            new BigDecimal("12"),
            Standing.UNKNOWN,
            Standing.UNKNOWN,
            List.of(),
            Verdict.UNKNOWN,
            1,
            3);

    assertThat(render(Map.of("check", check)))
        .contains("data-quarter-rank")
        .contains(
            MessageUtil.getMessage("stock.etf.check.rank.quarter")
                .replace("{0}", "3")
                .replace("{1}", "1"));
    assertThat(render("stock/fragments/etfCheckBest.jte", Map.of("check", check)))
        .contains("href=\"/stock/index-comparison?show=%EB%82%B4+A%26B&amp;show=1%EC%9C%84\"")
        .contains(MessageUtil.getMessage("stock.etf.check.best.overlay"));
  }

  @Test
  void 대시보드의_뒤진_종목_옆에_같은_종류_1위를_적는다() {
    EtfCheck behind =
        new EtfCheck(
            item("내것", new Money(List.of(), null, null, null, BigDecimal.TEN, null, null, null)),
            new PeriodReturn(12, new BigDecimal("-4"), new BigDecimal("30"), null, null, null),
            null,
            3,
            3,
            item("일등"),
            new BigDecimal("12"),
            Standing.BEHIND,
            Standing.BEHIND,
            List.of(Reason.RECOVERING),
            Verdict.BEHIND,
            0,
            0);

    assertThat(render("stock/htmx/holdingsCheck.jte", Map.of("checks", List.of(behind))))
        .contains("-4.0%")
        .contains(MessageUtil.getMessage("stock.etf.check.reason.recovering"))
        .contains(MessageUtil.getMessage("stock.etf.check.gap").replace("{0}", "-34.0%"))
        .contains(
            MessageUtil.getMessage("stock.etf.check.best")
                .replace("{0}", "일등")
                .replace("{1}", "+12.0%"));
  }

  @Test
  void 앞섰지만_요즘_뒤진_종목을_대시보드에_3개월_수익률과_적는다() {
    EtfCheck slipping =
        new EtfCheck(
            item("내것", new Money(List.of(), null, null, null, BigDecimal.TEN, null, null, null)),
            new PeriodReturn(12, new BigDecimal("40"), new BigDecimal("30"), null, null, null),
            new PeriodReturn(3, new BigDecimal("-7"), new BigDecimal("5"), null, null, null),
            1,
            3,
            null,
            null,
            Standing.AHEAD,
            Standing.AHEAD,
            List.of(Reason.SLIPPING),
            Verdict.AHEAD,
            3,
            3);

    assertThat(render("stock/htmx/holdingsCheck.jte", Map.of("checks", List.of(slipping))))
        .contains("data-holdings-slipping")
        .contains("-7.0%")
        .as("무엇에 얼마나 뒤졌는지")
        .contains(MessageUtil.getMessage("stock.etf.check.gap").replace("{0}", "-12.0%"))
        .contains(
            MessageUtil.getMessage("stock.etf.check.rank.quarter")
                .replace("{0}", "3")
                .replace("{1}", "3"))
        .doesNotContain("data-holdings-behind");
    assertThat(render("stock/fragments/etfCheckVerdict.jte", Map.of("check", slipping)))
        .contains(MessageUtil.getMessage("stock.etf.check.reason.slipping"));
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
