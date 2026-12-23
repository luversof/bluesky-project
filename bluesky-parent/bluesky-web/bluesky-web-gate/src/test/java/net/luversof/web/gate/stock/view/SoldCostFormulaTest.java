package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.luversof.web.gate.stock.domain.TradeProfit;
import tools.jackson.databind.json.JsonMapper;

/**
 * 매도 원가의 식은 {@link TradeProfit#soldCost} 하나다.
 *
 * <p>매도 원가 = 매도금액 &minus; 증권거래세 &minus; 매도 수수료 &minus; 기록된 실현손익. 기록된 실현손익이 이미 뺀 것을 빠뜨리면 원가가 그만큼 부풀고
 * 수익률이 낮게 나온다.
 *
 * <p>화면마다 식을 따로 적던 때에는 매매 화면만 세금을 빠뜨려 두 계좌의 매도 원가가 거래세만큼 부풀었다(실측 2026-08-22). 2026-12-23 에 기록의 정의가
 * 매도 수수료까지 뺀 값으로 바뀐 것을 확인하고 식을 한곳에 모았다.
 */
class SoldCostFormulaTest {

  @Test
  void 매도금액에서_세금과_수수료와_실현손익을_뺀다() {
    TradeProfit row =
        JsonMapper.shared()
            .readValue(
                """
                {"totalSellQuantity":0,"holdingQuantity":0,"totalSellAmount":500,"totalSellTax":5,"totalSellFee":2,"realizedProfit":70}
                """,
                TradeProfit.class);

    assertThat(row.soldCost()).isEqualByComparingTo("423");
  }

  @Test
  void 없는_값은_0으로_본다() {
    assertThat(TradeProfit.soldCost(new BigDecimal("500"), null, null, null))
        .isEqualByComparingTo("500");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "src/main/java/net/luversof/web/gate/stock/controller/StockTradeHtmxController.java",
        "src/main/java/net/luversof/web/gate/stock/controller/StockDividendHtmxController.java",
        "src/main/java/net/luversof/web/gate/stock/controller/StockDetailViewController.java",
        "src/main/jte/stock/htmx/fragments/trade/tradeRealizedSections.jte"
      })
  void 화면은_식을_따로_적지_않는다(String path) throws IOException {
    String source = Files.readString(Path.of(path), StandardCharsets.UTF_8);

    assertThat(source).containsPattern("TradeProfit(::|\\.)soldCost|\\.soldCost\\(\\)");
    assertThat(source)
        .as("거래세를 직접 빼는 원가 식이 다시 생겼다")
        .doesNotContainPattern("subtract\\([^;]*[tT]ax[^;]*\\)\\s*\\.subtract\\([^;]*ealized");
  }
}
