package net.luversof.web.gate.stock.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesSummary;

class StockMarketReturnUtilTest {

  private static final NavigableMap<LocalDate, Double> INDEX =
      new TreeMap<>(
          Map.of(
              LocalDate.of(2026, 1, 30), 1.0,
              LocalDate.of(2026, 2, 2), 1.1,
              LocalDate.of(2026, 2, 27), 1.2,
              LocalDate.of(2026, 3, 31), 1.5));

  private static TradeProfitTimeSeriesSummary mine(String opening, String twr) throws Exception {
    return new ObjectMapper()
        .readValue(
            "{\"openingValue\":" + opening + ",\"timeWeightedReturnPct\":" + twr + "}",
            TradeProfitTimeSeriesSummary.class);
  }

  private static Double february(TradeProfitTimeSeriesSummary mine) {
    return StockMarketReturnUtil.returnPct(
        INDEX, LocalDate.of(2026, 2, 2), LocalDate.of(2026, 2, 28), mine);
  }

  @Test
  void 첫날_전_거래일부터_마지막_날까지_센다() throws Exception {
    assertThat(february(mine("100", "3.0"))).isCloseTo(20.0, within(1e-9));
  }

  @Test
  void 첫날에_가진_것이_없거나_지수가_덮지_못하면_견주지_않는다() throws Exception {
    assertThat(february(mine("0", "3.0"))).as("산 날부터의 수익률").isNull();
    assertThat(february(mine("100", "null"))).isNull();
    assertThat(february(null)).isNull();
    assertThat(
            StockMarketReturnUtil.returnPct(
                INDEX, LocalDate.of(2026, 1, 30), LocalDate.of(2026, 2, 28), mine("100", "3.0")))
        .as("첫날 전 시세가 없다")
        .isNull();
  }

  @Test
  void 한_줄이라도_견줄_수_없으면_합계를_내지_않는다() {
    assertThat(StockMarketReturnUtil.chain(List.of(20.0, 25.0))).isCloseTo(50.0, within(1e-9));
    assertThat(StockMarketReturnUtil.chain(Arrays.asList(20.0, null))).isNull();
    assertThat(StockMarketReturnUtil.chain(List.of())).isNull();
  }
}
