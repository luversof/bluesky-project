package net.luversof.web.gate.stock.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import io.github.luversof.boot.context.support.MessageUtil;

class StockTagLabelUtilTest {

  @BeforeAll
  static void messages() {
    ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
    source.setBasename("classpath:uiMessage");
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source, Locale.KOREAN));
  }

  @AfterAll
  static void clear() {
    MessageUtil.setMessageSourceAccessor(null);
  }

  @Test
  void 앱이_쓰는_표식만_우리말로_바꾸고_나머지_태그는_그대로_둔다() {
    assertThat(StockTagLabelUtil.join(List.of("ETF", "analysis", "월배당")))
        .isEqualTo("ETF, 시황 분석, 월배당");
  }
}
