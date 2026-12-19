package net.luversof.web.gate.stock.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.dto.request.RetirementPlanForm;
import net.luversof.web.gate.stock.dto.response.HoldingsSnapshotItem;

/** 은퇴 계획 화면. 수치와 종목은 모두 지어낸 값. */
class RetirementPlanViewTest {

  private static final LocalDate TODAY = LocalDate.of(2030, 1, 15);

  private static final UUID STOCK = new UUID(0, 1);

  @BeforeAll
  static void primeMessages() {
    ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
    source.setBasename("classpath:uiMessage");
    source.setDefaultEncoding("UTF-8");
    source.setFallbackToSystemLocale(false);
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source));
  }

  @AfterAll
  static void clearMessages() {
    MessageUtil.setMessageSourceAccessor(null);
  }

  private static RetirementPlanForm plan() {
    RetirementPlanForm plan = new RetirementPlanForm();
    plan.setBirthDate(LocalDate.of(1970, 1, 1));
    plan.setRetireMonth(2);
    plan.setUntilAge(70);
    plan.setAnnualSpending(new BigDecimal("12000000"));
    plan.setPensionStartAge(65);
    plan.setFundingStockItemId(STOCK);
    plan.setStockDropPct(new BigDecimal("30"));
    plan.setEvents(
        List.of(
            event(LocalDate.of(2030, 1, 14), "777"), event(LocalDate.of(2030, 4, 1), "3000000")));
    return plan;
  }

  private static RetirementPlanForm.Event event(LocalDate date, String amount) {
    RetirementPlanForm.Event event = new RetirementPlanForm.Event();
    event.setEventDate(date);
    event.setKind("STOCK_SALE");
    event.setAmount(new BigDecimal(amount));
    return event;
  }

  private static List<HoldingsSnapshotItem> holdings() {
    BigDecimal price = new BigDecimal("10000");
    return List.of(
        new HoldingsSnapshotItem(
            STOCK,
            "예시전자",
            "000000",
            new BigDecimal("1000"),
            price,
            price,
            TODAY,
            new BigDecimal("10000000"),
            BigDecimal.ZERO));
  }

  private static String render(RetirementPlanSupport.View view) {
    Map<String, Object> params = new HashMap<>();
    params.put("view", view);
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html)
        .render("stock/fragments/retirementPlan.jte", params, output);
    return output.toString();
  }

  @Test
  void 저장한_계획은_결과와_매도_일정을_그리고_지난_일정은_세지_않는다() {
    var view = RetirementPlanSupport.view(plan(), holdings(), TODAY);

    assertThat(view.result().salePlan().total()).isEqualTo(3_000_000);
    String html = render(view);
    assertThat(html).contains("data-retirement-year=\"2030\"", "data-sale-from=\"2030-02\"");
    // 저장한 두 줄 + 빈 줄 셋
    assertThat(html).contains("events[4].amount").doesNotContain("events[5].amount");
    assertThat(html).contains("value=\"" + STOCK + "\" selected");
  }

  @Test
  void 목표_나이를_이미_넘겼으면_결과_표_대신_알리고_매도_일정은_그대로_둔다() {
    var plan = plan();
    plan.setUntilAge(60);
    String html = render(RetirementPlanSupport.view(plan, holdings(), TODAY));

    assertThat(html)
        .contains("data-alert=\"retirement-until-passed\"", "data-sale-from=\"2030-02\"")
        .doesNotContain("data-retirement-year", "data-alert=\"retirement-safe\"");
  }

  @Test
  void 처음에는_빈_양식만_그린다() {
    String html = render(RetirementPlanSupport.view(null, holdings(), TODAY));

    assertThat(html).contains("data-retirement-form").doesNotContain("data-retirement-year");
  }

  @Test
  void 계획을_못_읽으면_양식을_그리지_않아_빈_값으로_덮을_수_없다() {
    String html = render(new RetirementPlanSupport.View(null, false, null, null, null));

    assertThat(html)
        .contains("data-alert=\"retirement-load-failed\"")
        .doesNotContain("data-retirement-form");
  }

  @Test
  void 보유_자산을_못_읽어도_고른_종목을_잃지_않는다() {
    String html = render(RetirementPlanSupport.view(plan(), null, TODAY));

    assertThat(html)
        .contains("data-alert=\"retirement-holdings-failed\"", "value=\"" + STOCK + "\" selected")
        .doesNotContain("data-retirement-year");
  }
}
