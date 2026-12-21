package net.luversof.web.gate.stock.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import io.github.luversof.boot.context.support.MessageUtil;

class StockIndexComparisonLabelUtilTest {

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

  @Test
  void 일_년이_넘는_기간은_해로_적는다() {
    assertThat(StockIndexComparisonLabelUtil.period(12)).startsWith("12");
    assertThat(StockIndexComparisonLabelUtil.period(60)).startsWith("5");
    assertThat(StockIndexComparisonLabelUtil.period(120)).startsWith("10");
  }

  @Test
  void 갈래마다_이름이_있고_모르는_코드는_그대로_둔다() {
    for (String kind : new String[] {"COVERED_CALL", "REIT", "OTHER"}) {
      assertThat(StockIndexComparisonLabelUtil.kind(kind)).isNotBlank().doesNotContain("stock.");
    }
    assertThat(StockIndexComparisonLabelUtil.kind("BOND")).isEqualTo("BOND");
    assertThat(StockIndexComparisonLabelUtil.kind(null)).isEqualTo("-");
  }
}
