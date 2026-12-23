package net.luversof.web.gate.stock.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.constant.TradeType;
import net.luversof.web.gate.stock.dto.response.DividendResponse;
import net.luversof.web.gate.stock.dto.response.HoldingsSnapshotItem;
import net.luversof.web.gate.stock.dto.response.TradeResponse;
import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Entry;
import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Flow;
import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Row;

/** 연도별 계좌 · 종목 손익: 해마다 평가 변동 + 실현 손익 + 배당. */
class YearlyProfitFlowUtilTest {

  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private static final UUID ACCOUNT_A = UUID.randomUUID();
  private static final UUID ACCOUNT_B = UUID.randomUUID();
  private static final UUID SOLD = UUID.randomUUID();
  private static final UUID HELD = UUID.randomUUID();

  private static HoldingsSnapshotItem held(UUID stock, long unrealized) {
    return new HoldingsSnapshotItem(
        stock, "", "", BigDecimal.ONE, null, null, null, null, BigDecimal.valueOf(unrealized));
  }

  private static TradeResponse trade(
      UUID account, UUID stock, TradeType type, long profit, String day) {
    return new TradeResponse(
        null,
        account,
        stock,
        null,
        type,
        1,
        null,
        null,
        null,
        null,
        BigDecimal.valueOf(profit),
        Instant.parse(day + "T00:00:00Z"));
  }

  private static DividendResponse dividend(UUID account, UUID stock, long net, String day) {
    return new DividendResponse(
        null,
        account,
        stock,
        null,
        null,
        1,
        null,
        null,
        null,
        null,
        null,
        null,
        BigDecimal.valueOf(net),
        null,
        Instant.parse(day + "T00:00:00Z"));
  }

  /** 2020 A 가 SOLD 를 사서 +100, 2022 에 +130 으로 다 판다. 2021 은 그대로. B 는 HELD 로 2022 에 -50, 배당 7. */
  private static List<Entry> entries() {
    LocalDate today = LocalDate.of(2022, 12, 23);
    return YearlyProfitFlowUtil.entries(
        YearlyProfitFlowUtil.yearEnds(2020, today),
        Map.of(
            ACCOUNT_A,
            Map.of("2020-12-31", List.of(held(SOLD, 100)), "2021-12-31", List.of(held(SOLD, 100))),
            ACCOUNT_B,
            Map.of("2022-12-23", List.of(held(HELD, -50)))),
        List.of(
            trade(ACCOUNT_A, SOLD, TradeType.BUY, 0, "2020-03-02"),
            trade(ACCOUNT_A, SOLD, TradeType.SELL, 130, "2022-01-03")),
        List.of(dividend(ACCOUNT_B, HELD, 7, "2022-05-02")),
        SEOUL);
  }

  private static List<Long> totals(Row row) {
    return row.cells().stream().map(cell -> cell.total().longValue()).toList();
  }

  @Test
  void 해마다_평가_변동과_실현과_배당을_더한다() {
    Flow flow =
        YearlyProfitFlowUtil.flow(
            entries(), Entry::stockItemId, Map.of(SOLD, "판 종목", HELD, "든 종목"));

    assertThat(flow.years()).as("아무 일도 없던 2021 은 뺀다").containsExactly(2020, 2022);
    assertThat(flow.rows()).extracting(Row::name).containsExactly("판 종목", "든 종목");
    // 지난해까지 쌓인 평가손익 100 은 판 해에 빠지고 실현 130 이 들어온다 - 그해 몫은 30
    assertThat(totals(flow.rows().get(0))).containsExactly(100L, 30L);
    assertThat(totals(flow.rows().get(1))).containsExactly(0L, -43L);
    assertThat(totals(flow.total())).containsExactly(100L, -13L);
  }

  @Test
  void 계좌로_갈라도_해마다의_합은_같다() {
    Map<UUID, String> accounts = Map.of(ACCOUNT_A, "가", ACCOUNT_B, "나");
    Flow byAccount = YearlyProfitFlowUtil.flow(entries(), Entry::accountId, accounts);
    Flow byStock = YearlyProfitFlowUtil.flow(entries(), Entry::stockItemId, Map.of());

    assertThat(totals(byAccount.total())).isEqualTo(totals(byStock.total()));
    assertThat(byAccount.rows()).extracting(Row::name).containsExactly("가", "나");
  }

  @Test
  void 접어도_합은_같고_크게_오르내린_줄은_남는다() {
    var up =
        new YearlyProfitFlowUtil.Cell(BigDecimal.valueOf(900), BigDecimal.ZERO, BigDecimal.ZERO);
    var down =
        new YearlyProfitFlowUtil.Cell(BigDecimal.valueOf(-900), BigDecimal.ZERO, BigDecimal.ZERO);
    var small = new YearlyProfitFlowUtil.Cell(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO);
    Flow flow =
        new Flow(
            List.of(2020, 2021),
            List.of(
                new Row(UUID.randomUUID(), "작은 1", List.of(small, small)),
                new Row(UUID.randomUUID(), "작은 2", List.of(small, small)),
                new Row(UUID.randomUUID(), "오르내림", List.of(up, down))));

    Flow folded = flow.fold(1, count -> "그 외 " + count);

    assertThat(folded.rows()).extracting(Row::name).containsExactly("오르내림", "그 외 2");
    assertThat(totals(folded.total())).isEqualTo(totals(flow.total()));
    assertThat(flow.fold(2, count -> "").rows()).as("한 줄만 접히면 접지 않는다").hasSize(3);
  }
}
