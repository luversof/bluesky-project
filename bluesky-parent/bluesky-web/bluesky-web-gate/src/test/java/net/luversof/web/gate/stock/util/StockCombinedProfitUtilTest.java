package net.luversof.web.gate.stock.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.domain.TradeProfit;

/**
 * 자산 현황의 종목별 <b>실현손익 · 누적배당 · 합산손익</b>.
 *
 * <p>세 값은 종목 상세에만 있었다. 그래서 "이 종목으로 지금까지 얼마 벌었나" 를 보려면 종목을 하나씩 열어야 했고, 종목끼리 견주는 것은 아예 되지 않았다.
 */
class StockCombinedProfitUtilTest {

  private static final UUID A = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
  private static final UUID B = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

  private static BigDecimal bd(String value) {
    return new BigDecimal(value);
  }

  private static TradeProfit stock(UUID id, String evaluationProfit, String realizedProfit) {
    return TradeProfit.ofStockStatus(
        id,
        "테스트종목",
        bd("1000"),
        10,
        bd("1100"),
        bd("11000"),
        evaluationProfit == null ? null : bd(evaluationProfit),
        realizedProfit == null ? null : bd(realizedProfit),
        bd("10000"));
  }

  /**
   * 합산 = 현재 평가손익 + 누적 실현손익 + 누적 배당.
   *
   * <p>종목 상세의 합산 손익은 <i>기간</i> 평가 변동을 쓰지만, 이 화면은 기간이 없는 '지금 보유' 스냅샷이라 전 기간이 대상이고 전 기간의 평가 변동은 곧 현재
   * 평가손익이다(기초가 0). 그래서 두 화면이 어긋나지 않는다.
   */
  @Test
  void 합산은_평가손익과_실현손익과_배당을_더한_값이다() {
    var byStock =
        StockCombinedProfitUtil.byStockItem(
            List.of(stock(A, "-12000000", "900000")), Map.of(A, bd("5400000")), Map.of());

    var row = byStock.get(A);
    assertThat(row.realizedProfit()).isEqualByComparingTo(bd("900000"));
    assertThat(row.dividendTotal()).isEqualByComparingTo(bd("5400000"));
    assertThat(row.combinedProfit())
        .as("-12,000,000 + 900,000 + 5,400,000 = -5,700,000 (지어낸 값)")
        .isEqualByComparingTo(bd("-5700000"));
  }

  /** 배당이 없는 종목은 0 으로 읽는다. 배당 맵에는 배당을 받은 종목만 들어 있다(실측: 보유 43 종목 중 18). */
  @Test
  void 배당이_없는_종목은_0_으로_읽는다() {
    var byStock =
        StockCombinedProfitUtil.byStockItem(List.of(stock(A, "100", "50")), Map.of(), Map.of());

    assertThat(byStock.get(A).dividendTotal()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(byStock.get(A).combinedProfit()).isEqualByComparingTo(bd("150"));
  }

  /** 값이 null 로 와도 죽지 않는다. 원격이 평가를 못 낸 종목이 그렇게 온다. */
  @Test
  void null_값을_0_으로_읽는다() {
    var byStock =
        StockCombinedProfitUtil.byStockItem(
            List.of(stock(A, null, null)), Map.of(A, bd("700")), Map.of());

    assertThat(byStock.get(A).combinedProfit()).isEqualByComparingTo(bd("700"));
  }

  /** 종목 id 가 없는 줄은 건너뛴다. 키로 쓸 수 없어 화면이 찾지 못한다. */
  @Test
  void 종목_id_가_없으면_건너뛴다() {
    var byStock =
        StockCombinedProfitUtil.byStockItem(
            java.util.Arrays.asList(stock(null, "100", "0"), null, stock(A, "200", "0")),
            Map.of(),
            Map.of());

    assertThat(byStock).hasSize(1).containsKey(A);
  }

  private static TradeProfit accountStock(
      UUID accountId, int quantity, String evaluationProfit, String realized, String buyCost) {
    return new TradeProfit(
        A,
        null,
        accountId,
        null,
        null,
        null,
        0,
        null,
        null,
        bd(realized),
        quantity,
        null,
        null,
        evaluationProfit == null ? null : bd(evaluationProfit),
        null,
        null,
        null,
        null,
        bd(buyCost),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }

  /** 계좌별 총손익은 이미 다 판 종목(수량 0)의 실현 손익과 분모까지 센다 - 계좌 상세 '전체' 와 같아야 한다. */
  @Test
  void 계좌별로는_다_판_종목까지_더한다() {
    var byAccount =
        StockCombinedProfitUtil.byAccount(
            List.of(
                accountStock(A, 10, "-300", "0", "1000"),
                accountStock(A, 0, null, "100", "500"),
                accountStock(B, 5, "40", "0", "200")),
            Map.of(A, bd("50")));

    var row = byAccount.get(A);
    assertThat(row.combinedProfit()).as("-300 + 100 + 50").isEqualByComparingTo(bd("-150"));
    assertThat(row.evaluationProfit()).isEqualByComparingTo(bd("-300"));
    assertThat(row.combinedProfitPct()).as("-150 / 1,500").isEqualByComparingTo(bd("-10"));
    assertThat(byAccount.get(B).combinedProfit()).as("배당이 없는 계좌").isEqualByComparingTo(bd("40"));
  }

  /** 거래 행 없이 배당만 있는 계좌를 빼면 계좌 합이 대시보드 총손익보다 작다. */
  @Test
  void 계좌별로는_배당만_있는_계좌도_센다() {
    var byAccount =
        StockCombinedProfitUtil.byAccount(
            List.of(accountStock(A, 10, "-300", "0", "1000")), Map.of(B, bd("70")));

    assertThat(byAccount.get(B).combinedProfit()).isEqualByComparingTo(bd("70"));
    assertThat(StockCombinedProfitUtil.total(byAccount).combinedProfit())
        .isEqualByComparingTo(bd("-230"));
  }

  /** 합계는 세 값을 각각 더한 것이다. */
  @Test
  void 합계는_세_값을_각각_더한다() {
    var byStock =
        StockCombinedProfitUtil.byStockItem(
            List.of(stock(A, "100", "50"), stock(B, "-30", "20")),
            Map.of(A, bd("10"), B, bd("5")),
            Map.of());

    var total = StockCombinedProfitUtil.total(byStock);
    assertThat(total.realizedProfit()).isEqualByComparingTo(bd("70"));
    assertThat(total.dividendTotal()).isEqualByComparingTo(bd("15"));
    assertThat(total.combinedProfit())
        .as("(100+50+10) + (-30+20+5) = 155")
        .isEqualByComparingTo(bd("155"));
  }

  /** 실현손익은 부호를 살려 더한다. 절댓값을 더하면 손실 난 종목이 이익처럼 얹힌다. */
  @Test
  void 합계의_실현손익은_부호를_살린다() {
    var byStock =
        StockCombinedProfitUtil.byStockItem(
            List.of(stock(A, "0", "500"), stock(B, "0", "-300")), Map.of(), Map.of());

    assertThat(StockCombinedProfitUtil.total(byStock).realizedProfit())
        .isEqualByComparingTo(bd("200"));
  }

  /** 판 적이 있는 종목은 지금 보유 원가가 아니라 지금까지 산 총액으로 나눈다. */
  @Test
  void 누적_수익률은_지금까지_산_총액으로_나눈다() {
    var byStock =
        StockCombinedProfitUtil.byStockItem(
            List.of(stock(A, "100", "50"), stock(B, "-30", null)),
            Map.of(A, bd("50")),
            Map.of(A, bd("1000"), B, bd("600")));

    assertThat(byStock.get(A).combinedProfitPct()).isEqualByComparingTo("20");
    assertThat(byStock.get(A).evaluationProfit()).isEqualByComparingTo("100");
    assertThat(StockCombinedProfitUtil.total(byStock).combinedProfitPct())
        .isEqualByComparingTo("10.625");
  }

  @Test
  void 산_총액을_모르면_수익률도_없다() {
    var byStock =
        StockCombinedProfitUtil.byStockItem(List.of(stock(A, "100", "50")), Map.of(), Map.of());

    assertThat(byStock.get(A).combinedProfitPct()).isNull();
  }

  /** 빈 목록과 null 은 0 으로 답한다. */
  @Test
  void 자료가_없으면_0_이다() {
    assertThat(StockCombinedProfitUtil.byStockItem(null, Map.of(), Map.of())).isEmpty();
    assertThat(StockCombinedProfitUtil.byStockItem(List.of(), null, Map.of())).isEmpty();
    var total = StockCombinedProfitUtil.total(Map.of());
    assertThat(total.combinedProfit()).isEqualByComparingTo(BigDecimal.ZERO);
  }
}
