package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.controller.StockTradeHtmxController.Activity;

/**
 * 활동 화면의 템플릿 계산을 고정한다.
 *
 * <p>이 템플릿은 계산 블록이 14개로 주식 화면 중 가장 많은데 렌더 테스트가 하나도 없었다 &mdash; 달력 격자, 월별 집계, 차트 배열 문자열이 전부 템플릿 안에서
 * 만들어진다.
 *
 * <p>특히 월별 막대 차트는 <b>활동이 있는 달만</b> 그린다. 실측(전체 기간 조회): 2009-10~2026-08 의 203 개월 중 132 개월(65%)이 축에서
 * 빠지고, 2010-03 막대 바로 옆에 2014-11 막대가 붙는다(실제 공백 55 개월). 막대를 203 개로 채우면 읽을 수 없으므로 압축은 두되, 생략된 달 수를 화면에
 * 밝히는 것으로 처리했다. 그 안내가 실제로 나오는지 여기서 지킨다.
 *
 * <p>검사는 정규식을 쓰지 않고 문자열 위치로 찾는다 &mdash; 이 파일을 셸 heredoc 으로 쓰면 역슬래시가 한 겹 줄어 컴파일이 깨진 적이 있다.
 */
class ActivityListRenderTest {

  private static final String TEMPLATE = "stock/htmx/fragments/activityList.jte";
  private static final UUID ACCOUNT_ID = UUID.fromString("01a0289d-8900-74b1-8d01-1e857fa3b2c6");
  private static final UUID STOCK_ITEM_ID = UUID.fromString("019d271d-ca42-7ad6-bd37-29cc9f7a0eef");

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

  /** KST 기준 그 날짜의 정오. 자정을 쓰면 존 변환에서 날이 넘어가 무엇을 재는지 흐려진다. */
  private static Instant kstNoon(String localDate) {
    return Instant.parse(localDate + "T03:00:00Z");
  }

  private static Activity trade(String localDate, String tradeType, String amount) {
    return trade(localDate, tradeType, amount, null);
  }

  /** 실현손익은 매도에만 붙는다(매수는 null). 원장이 그렇게 준다. */
  private static Activity trade(
      String localDate, String tradeType, String amount, String realizedProfit) {
    return new Activity(
        "TRADE",
        STOCK_ITEM_ID,
        "RISE 200위클리커버드콜",
        tradeType,
        10,
        null,
        new BigDecimal(amount),
        kstNoon(localDate),
        List.of(ACCOUNT_ID),
        realizedProfit == null ? null : new BigDecimal(realizedProfit));
  }

  private static Activity dividend(String localDate, String amount) {
    return new Activity(
        "DIVIDEND",
        STOCK_ITEM_ID,
        "RISE 200위클리커버드콜",
        null,
        null,
        "배당",
        new BigDecimal(amount),
        kstNoon(localDate),
        List.of(ACCOUNT_ID),
        null);
  }

  private String render(List<Activity> activities) {
    Map<String, Object> params = new HashMap<>();
    params.put("activities", activities);
    params.put("activityView", "all");
    params.put("startDate", Instant.parse("2009-10-01T00:00:00Z"));
    params.put("endDate", Instant.parse("2026-09-01T00:00:00Z"));
    params.put("timeZone", "Asia/Seoul");
    params.put("rangeMode", "all");
    params.put("dataFirstDate", "2009-10-01");
    params.put("accountList", List.of());
    params.put("stockItemList", List.of());
    params.put("accountNames", Map.of(ACCOUNT_ID, "한빛투자증권 ISA"));
    // long 파라미터는 Map 렌더에서 기본값이 Integer 로 들어가 ClassCastException 이 난다. 명시적으로 넘긴다.
    params.put("buyCount", 0L);
    params.put("sellCount", 0L);
    params.put("dividendCount", 0L);
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html).render(TEMPLATE, params, output);
    return output.toString();
  }

  /** 안내가 없으면 -1. */
  private long skippedMonths(String html) {
    String marker = "data-chart-skipped-months=\"";
    int at = html.indexOf(marker);
    if (at < 0) {
      return -1L;
    }
    int from = at + marker.length();
    return Long.parseLong(html.substring(from, html.indexOf('"', from)));
  }

  /** 차트에 실제로 들어간 월 라벨. */
  private List<String> chartLabels(String html) {
    String marker = "var activityChartLabels=[";
    int at = html.indexOf(marker);
    assertThat(at).as("차트 라벨 배열을 찾지 못했다").isGreaterThan(-1);
    int from = at + marker.length();
    String body = html.substring(from, html.indexOf(']', from));
    List<String> labels = new ArrayList<>();
    for (String piece : body.split(",")) {
      String trimmed = piece.trim();
      if (trimmed.length() >= 2) {
        labels.add(trimmed.substring(1, trimmed.length() - 1));
      }
    }
    return labels;
  }

  /** 휴대폰에서는 구분 · 상세 열을 감추므로 수량과 계좌가 종목명 아래 접은 줄에 있어야 한다. */
  @Test
  void 휴대폰용_접은_줄에_수량과_계좌가_있다() {
    String html = render(List.of(trade("2026-08-03", "BUY", "1000000")));
    int from = html.indexOf("data-activity-detail-folded>");
    assertThat(from).as("접은 줄이 없다").isGreaterThan(-1);
    assertThat(html.substring(from, html.indexOf("</div>", from)))
        .contains(">10</span>")
        .contains(" · 한빛투자증권 ISA");
  }

  /**
   * 활동이 있는 칸은 클릭으로 그날 상세를 펼친다 - 키보드로도 닿아야 한다(수익률 표의 행과 같은 규칙: role="button" tabindex="0"). 실측
   * 2026-09-09: 전체 기간 181칸이 tabindex 없이 div 라 Tab 으로 갈 수 없었다. 활동 없는 칸은 눌러도 아무 일이 없으니 버튼이 아니다.
   */
  @Test
  void 활동_있는_칸만_키보드로_닿는_버튼이다() {
    String html = render(List.of(trade("2026-08-19", "BUY", "100000")));

    java.util.regex.Matcher active =
        java.util.regex.Pattern.compile("<div class=\"cal-day [^\"]*cal-day-act[^\"]*\"[^>]*>")
            .matcher(html);
    assertThat(active.find()).as("활동 있는 칸이 있다").isTrue();
    assertThat(active.group())
        .contains("role=\"button\"")
        .contains("tabindex=\"0\"")
        .contains("aria-expanded=\"false\"")
        .contains("data-cal-date=\"2026-08-19\"");

    java.util.regex.Matcher inactive =
        java.util.regex.Pattern.compile("<div class=\"cal-day (?![^\"]*cal-day-act)[^\"]*\"[^>]*>")
            .matcher(html);
    assertThat(inactive.find()).isTrue();
    assertThat(inactive.group())
        .doesNotContain("role=")
        .doesNotContain("tabindex=")
        .doesNotContain("aria-expanded");
  }

  /** 달력 한 칸의 표식 개수. */
  private long gridCells(String html) {
    // 날짜 칸은 .cal-day 컴포넌트 클래스로 시작한다(2026-09-09 유틸리티 묶음에서 바꿈 - 칸 2,625개의 클래스 문자열이 조각의 1/4 이었다).
    String marker = "class=\"cal-day ";
    long count = 0;
    for (int at = html.indexOf(marker); at >= 0; at = html.indexOf(marker, at + 1)) {
      count++;
    }
    return count;
  }

  @Test
  void 연속된_달만_있으면_생략_안내가_없다() {
    String html =
        render(List.of(trade("2026-07-15", "BUY", "100000"), trade("2026-08-19", "BUY", "200000")));

    assertThat(chartLabels(html)).containsExactly("2026.07", "2026.08");
    assertThat(skippedMonths(html)).as("빈 달이 없으면 안내를 내지 않는다").isEqualTo(-1L);
  }

  /** 빈 달도 칸을 둔다(2026-10-27 - 예전엔 활동 있는 달만 그려 2010-03 막대 옆에 2014-11 이 붙고, 생략한 달 수를 문구로만 밝혔다). */
  @Test
  void 빈_달도_칸을_두어_시간축이_맞다() {
    String html =
        render(
            List.of(trade("2010-03-10", "BUY", "500000"), trade("2014-11-20", "SELL", "700000")));

    List<String> labels = chartLabels(html);
    assertThat(labels).hasSize(57).startsWith("2010.03", "2010.04").endsWith("2014.11");
    assertThat(skippedMonths(html)).as("생략이 없으니 안내도 없다").isEqualTo(-1L);
  }

  /** 60 개월을 넘으면 해 단위로 묶는다 - 매매 화면 월별 막대와 같은 규칙. 빈 해도 칸이 남는다. */
  @Test
  void 육십_개월을_넘으면_해_단위로_묶는다() {
    String html =
        render(
            List.of(
                trade("2009-10-06", "BUY", "500000"),
                trade("2009-11-06", "BUY", "300000"),
                trade("2014-11-20", "SELL", "700000")));

    assertThat(chartLabels(html)).containsExactly("2009", "2010", "2011", "2012", "2013", "2014");
  }

  /** 달력 격자는 (앞 여백 + 그 달 일수) 를 7 의 배수로 올림한 칸 수여야 한다. */
  @Test
  void 달력_격자는_그_달을_모두_담는_칸_수를_만든다() {
    // 2026-08-01 은 토요일 -> 앞 여백 6 칸, 31 일 -> 37 -> 올림해서 42 칸(6 주)
    assertThat(gridCells(render(List.of(trade("2026-08-19", "BUY", "100000"))))).isEqualTo(42L);

    // 2026-02-01 은 일요일 -> 앞 여백 0 칸, 28 일 -> 정확히 28 칸(4 주, 올림 없음)
    assertThat(gridCells(render(List.of(trade("2026-02-10", "BUY", "100000")))))
        .as("딱 떨어지는 달에 빈 주가 더 붙으면 안 된다")
        .isEqualTo(28L);

    // 두 달이면 각 달의 격자가 따로 만들어진다.
    assertThat(
            gridCells(
                render(List.of(trade("2026-02-10", "BUY", "1"), trade("2026-08-19", "BUY", "1")))))
        .isEqualTo(28L + 42L);
  }

  /**
   * 월별 집계는 <b>성격이 같은 것끼리</b> 모은다.
   *
   * <p>예전에는 매수 · 매도 · 배당 금액을 한 축에 올렸다. 셋은 크기대가 달라(실측 2026-09-07: 배당 중앙값이 최대 막대의 0.62%) 작은 쪽이 1px 이
   * 됐고, 게다가 현금흐름이라 "매수가 왜 아래인가" 를 알아야만 읽혔다. 이제 배당과 실현손익을 각자 차트로 낸다.
   */
  @Test
  void 월별_집계는_배당과_실현손익을_따로_모은다() {
    String html =
        render(
            List.of(
                trade("2026-08-03", "BUY", "100000"),
                trade("2026-08-04", "BUY", "50000"),
                trade("2026-08-05", "SELL", "70000", "12000"),
                dividend("2026-08-06", "1234")));

    assertThat(html).as("배당은 세후 금액 그대로 모은다").contains("var activityChartDividend=[1234]");
    assertThat(html)
        .as("실현손익은 매도 행의 것만 모은다 - 매수 금액이 섞이면 안 된다")
        .contains("var activityChartRealized=[12000]");
    assertThat(html)
        .as("거래 금액을 그리던 계열은 걷어냈다")
        .doesNotContain("var activityChartBuy=")
        .doesNotContain("var activityChartSell=");
  }

  /** 판 것이 없는 달은 실현손익이 0 이다. 배당만 있는 달이 그렇다(실측: 최근 12개월 중 7개월). */
  @Test
  void 판_것이_없는_달은_실현손익이_0_이다() {
    String html = render(List.of(dividend("2026-08-06", "1234")));

    assertThat(html).contains("var activityChartRealized=[0]");
    assertThat(html).contains("var activityChartDividend=[1234]");
  }

  @Test
  void 활동이_없으면_차트도_생략_안내도_그리지_않는다() {
    String html = render(List.of());

    // 초기화 스크립트 자체는 늘 실려 나오지만 캔버스 부재를 스스로 확인하고 빠진다(activityList.jte:617).
    // 그래서 여기서 볼 것은 캔버스 요소의 유무다.
    assertThat(html).doesNotContain("<canvas id=\"activityMonthlyChart\"");
    assertThat(skippedMonths(html)).isEqualTo(-1L);
  }

  // ---------------------------------------------------------------- 월 카드 헤더 요약 (2026-09-08)

  /**
   * 접힌 달 카드도 그 달에 무슨 일이 있었는지 말한다.
   *
   * <p>실측 2026-09-08: 올해 화면에서 최근 달만 펼쳐지고 나머지 여덟 달은 "15건" 같은 건수뿐이라, 한 화면이 빈 막대로 채워졌다. 매수·매도·배당 합은
   * 차트를 그리느라 이미 계산돼 있었다.
   */
  @Test
  void 월_카드_헤더에_그_달의_매수_매도_배당_실현손익을_적는다() {
    String html =
        render(
            List.of(
                trade("2026-03-03", "BUY", "1000"),
                trade("2026-03-10", "SELL", "2000", "300"),
                dividend("2026-03-20", "500")));

    String summary = monthSummary(html, "2026.03");
    assertThat(summary).as("매수 합").contains("1,000");
    assertThat(summary).as("매도 합").contains("2,000");
    assertThat(summary).as("배당 합").contains("500");
    assertThat(summary).as("실현손익은 부호를 붙인다").contains("+").contains("300");
  }

  /** 없던 일은 적지 않는다. "매도 ₩0" 이 줄줄이 붙으면 있는 것과 없는 것이 구분되지 않는다. */
  @Test
  void 월_카드_헤더는_0_인_항목을_적지_않는다() {
    String html = render(List.of(trade("2026-03-03", "BUY", "1000")));

    String summary = monthSummary(html, "2026.03");
    assertThat(summary).contains("1,000");
    assertThat(summary).as("매도·배당·실현손익이 없으면 그 항목 자체가 없다").doesNotContain("₩0");
    assertThat(summary.split("amount-value").length - 1).as("적힌 항목 수").isEqualTo(1);
  }

  /** 캘린더 달 카드는 최신 달부터 - 펼쳐 둔 이번 달이 맨 위(2026-10-28, 예전엔 73 개 카드 맨 아래). */
  @Test
  void 캘린더는_최신_달부터() {
    String html =
        render(List.of(trade("2025-01-10", "BUY", "1000"), trade("2026-03-03", "BUY", "1000")));

    assertThat(html.indexOf(">2026.03<")).isGreaterThan(0).isLessThan(html.indexOf(">2025.01<"));
  }

  /** 달 카드 헤더 안의 요약 마크업. */
  private static String monthSummary(String html, String monthTitle) {
    int at = html.indexOf(">" + monthTitle + "<");
    assertThat(at).as(monthTitle + " 카드를 찾지 못했다").isGreaterThan(0);
    int start = html.indexOf("data-activity-month-summary", at);
    int end = html.indexOf("</summary>", start);
    assertThat(start).isGreaterThan(at);
    return html.substring(start, end);
  }
}
