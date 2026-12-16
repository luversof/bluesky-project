package net.luversof.api.stock.service.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.luversof.api.stock.domain.StockMarketDaily;
import net.luversof.api.stock.service.analysis.MarketContextService.Def;
import net.luversof.api.stock.service.analysis.MarketContextService.Kind;
import net.luversof.api.stock.service.analysis.MarketContextService.MarketLine;

class MarketContextServiceTest {

  private static final Def SPX = new Def("SPX", "S&P 500", Kind.OVERSEAS, "N", "SPX");
  private static final Def KOSPI = new Def("KOSPI", "KOSPI", Kind.DOMESTIC, "U", "0001");

  private static Map<String, Object> overseas(String date, String close) {
    return Map.of("stck_bsop_date", date, "ovrs_nmix_prpr", close);
  }

  @Test
  void 마지막_날과_1_5_거래일_변화율() {
    // KIS 는 최근 날짜가 먼저 온다 - 순서와 무관하게 날짜순으로 계산한다. 휴장 자리(0)는 거래일로 세지 않는다.
    List<Map<String, Object>> rows =
        List.of(
            overseas("20261109", "110"),
            overseas("20261106", "100"),
            overseas("20261105", "0"),
            overseas("20261104", "98"),
            overseas("20261103", "97"),
            overseas("20261102", "96"),
            overseas("20261030", "100"));
    MarketLine line = MarketContextService.lineOf(SPX, rows);
    assertThat(line.lastDate()).isEqualTo(LocalDate.of(2026, 11, 9));
    assertThat(line.close()).isEqualByComparingTo("110");
    assertThat(line.change1dPct()).isEqualByComparingTo("10");
    // 5 거래일 전 = 10-30(100) - 11-05 의 0 은 빠진다.
    assertThat(line.change5dPct()).isEqualByComparingTo("10");
  }

  @Test
  void 국내_지수는_업종_지수_필드를_읽고_행이_적으면_5일은_비운다() {
    List<Map<String, Object>> rows =
        List.of(
            Map.of("stck_bsop_date", "20261110", "bstp_nmix_prpr", "2600.50"),
            Map.of("stck_bsop_date", "20261109", "bstp_nmix_prpr", "2626.77"));
    MarketLine line = MarketContextService.lineOf(KOSPI, rows);
    assertThat(line.change1dPct()).isEqualByComparingTo(new BigDecimal("-1.0001"));
    assertThat(line.change5dPct()).isNull();
  }

  @Test
  void 종가가_하루뿐이면_싣지_않는다() {
    assertThat(MarketContextService.lineOf(SPX, List.of(overseas("20261109", "110")))).isNull();
  }

  private static StockMarketDaily md(String code, String date, String close) {
    StockMarketDaily m = new StockMarketDaily();
    m.setCode(code);
    m.setTradeDate(LocalDate.parse(date));
    m.setClosePrice(new BigDecimal(close));
    return m;
  }

  @Test
  void 야간선물은_마지막_주간_종가_날의_야간_종가로_변화율을_낸다() {
    List<StockMarketDaily> days =
        List.of(
            md("K200F_DAY", "2026-11-03", "400"),
            md("K200F_DAY", "2026-11-04", "410"),
            md("K200F_DAY", "2026-11-05", "420"),
            md("K200F_DAY", "2026-11-06", "430"),
            md("K200F_DAY", "2026-11-09", "440"),
            md("K200F_DAY", "2026-11-10", "500"));
    List<StockMarketDaily> nights =
        List.of(md("K200F_NIGHT", "2026-11-09", "1"), md("K200F_NIGHT", "2026-11-10", "505"));
    MarketLine line = MarketContextService.nightFuturesLineOf(days, nights);
    assertThat(line.key()).isEqualTo("K200NF");
    assertThat(line.lastDate()).isEqualTo(LocalDate.of(2026, 11, 10));
    assertThat(line.change1dPct()).isEqualByComparingTo("1.0000");
    // 5 거래일 전(11-03) 주간 종가 400 대비.
    assertThat(line.change5dPct()).isEqualByComparingTo("26.2500");
    // 마지막 주간 종가 날의 야간 종가가 아직 없으면(그날 저녁 거래 중) 싣지 않는다.
    assertThat(MarketContextService.nightFuturesLineOf(days, nights.subList(0, 1))).isNull();
  }

  @Test
  void 미국_장_마감_전에_받은_새벽_입력은_캐시에_두지_않는다() {
    LocalDate base = LocalDate.of(2026, 1, 5);
    // 05:05 KST - 기준일 미국 장이 아직 열려 있다
    var beforeClose = java.time.Instant.parse("2026-01-05T20:05:00Z");
    // 08:30 KST
    var afterClose = java.time.Instant.parse("2026-01-05T23:30:00Z");

    assertThat(MarketContextService.settled(base, AnalysisSlot.NIGHT, beforeClose)).isFalse();
    assertThat(MarketContextService.settled(base, AnalysisSlot.NIGHT, afterClose)).isTrue();
    // 저녁 시점은 전날 미국 장까지만 봐 바로 확정이다
    assertThat(
            MarketContextService.settled(
                base, AnalysisSlot.EVENING, java.time.Instant.parse("2026-01-05T11:00:00Z")))
        .isTrue();
  }

  @Test
  void 스냅샷은_같은_기준일_시점으로_마지막에_돌려준_입력이다() {
    MarketContextService service = new MarketContextService();
    org.springframework.test.util.ReflectionTestUtils.setField(
        service,
        "stockMarketDailyRepository",
        org.mockito.Mockito.mock(
            net.luversof.api.stock.repository.StockMarketDailyRepository.class));
    LocalDate base = LocalDate.of(2026, 1, 5);

    MarketContextService.MarketContext served = service.fetch(null, base, AnalysisSlot.NIGHT);

    assertThat(service.lastFetched(base, AnalysisSlot.NIGHT)).isSameAs(served);
    // 야간선물 행이 없으면 빠졌다고 남는다(입력과 같게).
    assertThat(served.unavailable()).contains("K200NF");
    assertThat(service.lastFetched(base, AnalysisSlot.EVENING)).isNull();
    assertThat(service.lastFetched(base.plusDays(1), AnalysisSlot.NIGHT)).isNull();
  }
}
