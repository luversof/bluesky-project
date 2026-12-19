package net.luversof.web.gate.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.format.support.DefaultFormattingConversionService;

import net.luversof.web.gate.config.GateWebMvcConfig;

class MoneyInputUtilTest {

  @Test
  void 세_자리마다_쉼표를_찍는다() {
    assertThat(MoneyInputUtil.format(new BigDecimal("1234567.00"))).isEqualTo("1,234,567");
    assertThat(MoneyInputUtil.format(new BigDecimal("1E+6"))).isEqualTo("1,000,000");
    assertThat(MoneyInputUtil.format("1234.5678")).isEqualTo("1,234.5678");
    assertThat(MoneyInputUtil.format("-1234")).isEqualTo("-1,234");
    assertThat(MoneyInputUtil.format("999")).isEqualTo("999");
  }

  @Test
  void 비었거나_숫자가_아닌_값은_그대로_둔다() {
    assertThat(MoneyInputUtil.format(null)).isEmpty();
    assertThat(MoneyInputUtil.format("")).isEmpty();
    assertThat(MoneyInputUtil.format("abc")).isEqualTo("abc");
    assertThat(MoneyInputUtil.format("1,234")).isEqualTo("1,234");
  }

  @Test
  void 요청의_금액과_수량은_쉼표가_있어도_읽는다() {
    var conversion = new DefaultFormattingConversionService();
    new GateWebMvcConfig().addFormatters(conversion);
    assertThat(conversion.convert("1,234,567.5", BigDecimal.class))
        .isEqualByComparingTo("1234567.5");
    assertThat(conversion.convert("1234", BigDecimal.class)).isEqualByComparingTo("1234");
    assertThat(conversion.convert("", BigDecimal.class)).isNull();
    assertThat(conversion.convert("1,234", Integer.class)).isEqualTo(1234);
    assertThat(conversion.convert("", Integer.class)).isNull();
    assertThatThrownBy(() -> conversion.convert("abc", BigDecimal.class))
        .hasRootCauseInstanceOf(NumberFormatException.class);
  }
}
