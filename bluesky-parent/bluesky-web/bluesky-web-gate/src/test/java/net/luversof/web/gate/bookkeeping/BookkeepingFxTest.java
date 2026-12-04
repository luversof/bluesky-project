package net.luversof.web.gate.bookkeeping;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.bookkeeping.httpexchange.FxRateClient.FxRate;
import net.luversof.web.gate.bookkeeping.support.FxView;

/** 기준통화 환산: 기준통화는 그대로, 외화는 환율을 곱해 기준통화 자릿수로 반올림, 환율이 없으면 null. */
class BookkeepingFxTest {

  @Test
  void toBaseRoundsToBaseCurrencyDigitsOrReturnsNullWithoutRate() {
    var rates = Map.of("USD", new BigDecimal("1380.5"));
    assertThat(FxView.toBase(new BigDecimal("12.34"), "USD", "KRW", rates))
        .isEqualByComparingTo("17035");
    assertThat(FxView.toBase(new BigDecimal("5000"), "KRW", "KRW", rates))
        .isEqualByComparingTo("5000");
    assertThat(FxView.toBase(new BigDecimal("1"), "JPY", "KRW", rates)).isNull();
  }

  @Test
  void ratesByMonthGroupsPerMonth() {
    var book = UUID.randomUUID();
    var byMonth =
        FxView.ratesByMonth(
            List.of(
                new FxRate(book, "2026-10", "USD", new BigDecimal("1300")),
                new FxRate(book, "2026-11", "USD", new BigDecimal("1380.5")),
                new FxRate(book, "2026-11", "JPY", new BigDecimal("9.1"))));
    assertThat(byMonth.get(YearMonth.of(2026, 11))).containsOnlyKeys("USD", "JPY");
    assertThat(byMonth.get(YearMonth.of(2026, 10)).get("USD")).isEqualByComparingTo("1300");
  }
}
