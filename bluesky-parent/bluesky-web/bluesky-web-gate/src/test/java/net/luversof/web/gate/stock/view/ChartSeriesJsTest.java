package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import net.luversof.web.gate.stock.dto.response.StockPriceHistoryPoint;
import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesPoint;
import net.luversof.web.gate.stock.util.ChartSeriesJs;

/**
 * 상세 화면 차트 시리즈는 점마다 push 하는 줄이 아니라 배열 리터럴 한 줄로 나간다.
 *
 * <p>실측 2026-09-10(qa/item-requests.cjs): 종목 상세 조각 239 KB 중 대부분이 주가 이력 N일을 {@code @for} 로 점마다 들여쓴
 * {@code series.labels.push(...)} 세 줄(약 120 바이트/점)로 찍은 몫이었다(api-stock 원본 71.8 KB).
 */
class ChartSeriesJsTest {

  @Test
  void 주가_시리즈는_배열_리터럴이고_값은_예전_출력과_같다() {
    List<StockPriceHistoryPoint> pts =
        List.of(
            new StockPriceHistoryPoint(LocalDate.of(2026, 9, 8), new BigDecimal("269500.4")),
            new StockPriceHistoryPoint(LocalDate.of(2026, 9, 9), null),
            new StockPriceHistoryPoint(null, new BigDecimal("270000")));
    String js = ChartSeriesJs.priceSeries(pts, new BigDecimal("60000.79"));
    assertThat(js)
        .isEqualTo(
            "{labels:[\"2026-09-08\",\"2026-09-09\",\"\"],value:[269500,0,270000],cost:new Array(3).fill(60001),buyCount:[],dailyRealized:[]}");
    // 2026-09-12 까지 이 자리는 cost:new Array(0).fill(0) 이었다. 평균단가가 없으면 0 으로 채우지
    // 않고 계열을 비우도록 바꿨기 때문이다(ChartSeriesJsPriceTest 참고) - 이 테스트가 고정하려는
    // 것은 "점마다 push 가 아니라 배열 리터럴" 이라는 형태이고, 그 형태는 그대로다.
    assertThat(ChartSeriesJs.priceSeries(null, null))
        .isEqualTo("{labels:[],value:[],cost:[],buyCount:[],dailyRealized:[]}");
  }

  @Test
  void 보유_추이_시리즈는_다섯_배열을_같은_길이로_낸다() {
    DateTimeFormatter f =
        DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.of("Asia/Seoul"));
    TradeProfitTimeSeriesPoint p1 =
        new TradeProfitTimeSeriesPoint(
            Instant.parse("2026-09-09T15:00:00Z"),
            null,
            new BigDecimal("1500.5"),
            2,
            1,
            10,
            new BigDecimal("1234567.6"),
            new BigDecimal("1000000"),
            null,
            null);
    TradeProfitTimeSeriesPoint p2 =
        new TradeProfitTimeSeriesPoint(null, null, null, 0, 0, 0, null, null, null, null);
    String js = ChartSeriesJs.holdingsSeries(List.of(p1, p2), f);
    assertThat(js)
        .isEqualTo(
            "{labels:[\"2026-09-10\",\"\"],value:[1234568,0],cost:[1000000,0],buyCount:[1,0],dailyRealized:[1501,0]}");
    assertThat(p1.holding()).isTrue();
    assertThat(p2.holding()).isFalse();
  }

  /** 보유가 없던 기간에도 점은 날마다 온다. 목록이 비었는지만 보면 안내 대신 0 원짜리 평평한 선을 그린다. */
  @Test
  void 보유가_없던_기간은_추이_대신_안내를_보인다() throws IOException {
    for (String name : List.of("accountDetailContent", "stockItemDetailContent")) {
      assertThat(Files.readString(Path.of("src/main/jte/stock/htmx/" + name + ".jte")))
          .as(name)
          .contains("timeSeries.stream().anyMatch(TradeProfitTimeSeriesPoint::holding)");
    }
  }

  @Test
  void 라벨은_스크립트를_깨지_못한다() {
    assertThat(ChartSeriesJs.jsString("a\"b\\c</script>\n"))
        .isEqualTo("\"a\\\"b\\\\c\\u003C/script>\\n\"");
  }

  /**
   * 매매 · 배당 목록의 종목/계좌 이름표와 활동 목록의 계열 이름은 $unsafe 로 스크립트에 들어간다. 2026-10-22 까지 세 템플릿이 제각각 이스케이프(ej)를
   * 들고 있었고 {@code <} 를 막지 않아, 이름에 {@code </script>} 가 들어가면 스크립트가 끊겼다 - 계좌 이름은 사용자가 적는다.
   */
  @Test
  void 이름표_배열도_스크립트를_깨지_못한다() throws IOException {
    assertThat(ChartSeriesJs.stringArray(List.of("삼성전자", "x</script><b>", "a\"b")))
        .isEqualTo("[\"삼성전자\",\"x\\u003C/script>\\u003Cb>\",\"a\\\"b\"]");
    assertThat(ChartSeriesJs.stringArray(java.util.Arrays.asList("가", null)))
        .isEqualTo("[\"가\",\"\"]");
    assertThat(ChartSeriesJs.stringArray(List.of())).isEqualTo("[]");
    for (String rel :
        List.of(
            "src/main/jte/stock/htmx/tradeList.jte",
            "src/main/jte/stock/htmx/fragments/tabsDividendHistory.jte",
            "src/main/jte/stock/htmx/fragments/activityList.jte")) {
      String source = Files.readString(Path.of(rel), StandardCharsets.UTF_8);
      assertThat(source).as(rel).contains("ChartSeriesJs.stringArray(");
      assertThat(source)
          .as(rel + " 가 스크립트용 이스케이프를 따로 들고 있다(< 를 놓친다)")
          .doesNotContain("Function<String, String> ej =");
    }
  }

  @Test
  void 점당_출력은_30바이트_아래다() {
    List<StockPriceHistoryPoint> pts = new ArrayList<>();
    for (int i = 0; i < 1599; i++)
      pts.add(
          new StockPriceHistoryPoint(
              LocalDate.of(2020, 1, 1).plusDays(i), new BigDecimal(70000 + i)));
    String js = ChartSeriesJs.priceSeries(pts, new BigDecimal("60001"));
    assertThat(js.length() / 1599).as("점당 바이트(예전 템플릿은 약 120)").isLessThan(30);
  }

  @Test
  void 상세_템플릿에_점마다_push_하는_루프가_남아_있지_않다() throws IOException {
    Pattern perPoint = Pattern.compile("series\\.[a-zA-Z]+\\.push\\(");
    List<String> offenders = new ArrayList<>();
    int compact = 0;
    try (Stream<Path> walk = Files.walk(Path.of("src/main/jte/stock"))) {
      for (Path p : walk.filter(x -> x.toString().endsWith(".jte")).toList()) {
        String html = Files.readString(p, StandardCharsets.UTF_8);
        Matcher m = perPoint.matcher(html);
        while (m.find()) offenders.add(p.getFileName() + ": " + m.group());
        Matcher c = Pattern.compile("var series = \\$unsafe\\{ChartSeriesJs\\.").matcher(html);
        while (c.find()) compact++;
      }
    }
    assertThat(compact).as("배열 리터럴 시리즈를 찾지 못했다").isGreaterThanOrEqualTo(3);
    assertThat(offenders).as("점마다 들여쓴 push 는 조각 크기를 6배로 키운다").isEmpty();
  }
}
