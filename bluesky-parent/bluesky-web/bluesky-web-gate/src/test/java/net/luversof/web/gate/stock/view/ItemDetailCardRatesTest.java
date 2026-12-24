package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;
import io.github.luversof.boot.context.support.MessageUtil;
import net.luversof.web.gate.stock.constant.TradeType;
import net.luversof.web.gate.stock.domain.StockItem;
import net.luversof.web.gate.stock.dto.response.DividendResponse;
import net.luversof.web.gate.stock.dto.response.StockCashFlowResponse;
import net.luversof.web.gate.stock.dto.response.TradeResponse;
import net.luversof.web.gate.stock.util.StockHoldingReturnUtil;

/**
 * 종목 상세 카드는 손익마다 <b>그 돈의 원금 대비</b> 비율을 적고, 보유 전체 연평균을 카드로 보여 준다.
 *
 * <p>사용자 요청 2026-09-17: "평가 손익, 실현 손익, 기간 배당이 있는데 수익률 퍼센트가 평가 손익에만 보인다", "보유 기간 대비 평균 연 수익률 표시도".
 * 고른 방식: 카드마다 그 원금 대비(평가 = 보유 원가 · 실현 = 판 주식 원가 · 배당 = 보유 원가) + 카드 줄에 연평균 카드. 세 기준이 달라 비율 옆에 기준을
 * 글자로 적는다. 합산 상자의 세 몫('넣어 둔 돈' 대비, 더하면 합산)과는 다른 숫자라 이름이 섞이면 안 된다.
 *
 * <p>실측 2026-09-17 한 ETF(전체): 평가 -N / 보유 원가 N = N% · 실현 N / 판 주식 원가 N = +2.4% · 배당 N / 보유 원가 =
 * 9.3%.
 */
class ItemDetailCardRatesTest {

  private static final String CONTENT = "stock/htmx/stockItemDetailContent.jte";

  private static final LocalDate TODAY = LocalDate.parse("2026-09-17");

  @BeforeAll
  static void primeMessages() {
    ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
    source.setBasename("classpath:uiMessage");
    source.setDefaultEncoding("UTF-8");
    source.setUseCodeAsDefaultMessage(true);
    MessageUtil.setMessageSourceAccessor(new MessageSourceAccessor(source));
    LocaleContextHolder.setLocale(Locale.KOREA);
  }

  @AfterAll
  static void clearMessages() {
    MessageUtil.setMessageSourceAccessor(null);
    LocaleContextHolder.resetLocaleContext();
  }

  private static String message(String key) {
    return MessageUtil.getMessage(key);
  }

  private static Map<String, Object> model(
      int quantity, String evaluationAmount, String evaluationProfit, String realizedCostBasis) {
    Map<String, Object> model = new HashMap<>();
    LocalDate firstBuy = LocalDate.parse("2025-10-20");
    model.put(
        "stockItem", new StockItem(UUID.randomUUID(), "329200", "TIGER REIT", "KRX", List.of()));
    model.put("holdingQuantity", quantity);
    model.put("evaluationAmount", new BigDecimal(evaluationAmount));
    model.put("evaluationProfit", new BigDecimal(evaluationProfit));
    model.put("realizedProfit", new BigDecimal("900000"));
    model.put("realizedCostBasis", new BigDecimal(realizedCostBasis));
    model.put("totalDividend", new BigDecimal("5600000"));
    model.put(
        "holdingReturn",
        StockHoldingReturnUtil.of(
            firstBuy,
            TODAY,
            List.of(new StockCashFlowResponse(firstBuy, new BigDecimal("-60300000"))),
            new BigDecimal(evaluationAmount),
            new BigDecimal(evaluationProfit),
            new BigDecimal("5600000")));
    model.put("holdingFirstBuyDate", firstBuy);
    return model;
  }

  private static Map<String, Object> held() {
    return model(13000, "56000000", "-4300000", "37500000");
  }

  /** 여러 계좌에 든 종목은 같은 날 배당이 계좌마다 한 줄이다 - 이름이 없으면 줄을 구분할 수 없다(2026-12-25). */
  @Test
  void 여러_계좌에_든_종목은_매매와_배당에_계좌를_적는다() {
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    Instant day = Instant.parse("2026-09-01T03:00:00Z");
    Map<String, Object> model = held();
    model.put("dividends", List.of(dividend(first, day), dividend(second, day)));
    model.put("trades", List.of(trade(first, day), trade(second, day)));

    assertThat(render(model)).doesNotContain("계좌 가").doesNotContain("계좌 나");
    model.put("accountNameById", Map.of(first, "계좌 가", second, "계좌 나"));
    // 배당 열 하나, 매매는 넓은 화면의 열과 좁은 화면의 날짜 아래 둘.
    assertThat(render(model).split("계좌 가", -1)).hasSize(3 + 1);
    assertThat(render(model).split("계좌 나", -1)).hasSize(3 + 1);
  }

  private static DividendResponse dividend(UUID accountId, Instant day) {
    BigDecimal amount = new BigDecimal("1000");
    return new DividendResponse(
        UUID.randomUUID(),
        accountId,
        UUID.randomUUID(),
        "TIGER REIT",
        "CASH",
        10,
        BigDecimal.TEN,
        null,
        amount,
        null,
        null,
        null,
        amount,
        day,
        day);
  }

  private static TradeResponse trade(UUID accountId, Instant day) {
    return new TradeResponse(
        UUID.randomUUID(),
        accountId,
        UUID.randomUUID(),
        "TIGER REIT",
        TradeType.BUY,
        10,
        BigDecimal.TEN,
        null,
        null,
        new BigDecimal("100"),
        null,
        day);
  }

  private static String render(Map<String, Object> model) {
    StringOutput output = new StringOutput();
    TemplateEngine.createPrecompiled(ContentType.Html).render(CONTENT, model, output);
    return output.toString();
  }

  /** 라벨이 든 카드 한 장(라벨부터 그 카드 보조줄 끝까지). */
  private static String card(String html, String label) {
    int at = html.indexOf("stat-card-label\">" + label);
    assertThat(at).as(label + " 카드를 못 찾았다").isGreaterThan(0);
    int sub = html.indexOf("stat-card-sub", at);
    int next = html.indexOf("stat-card-label", at + 1);
    return html.substring(
        at,
        sub > 0 && (next < 0 || sub < next)
            ? html.indexOf("</div>", sub)
            : (next < 0 ? html.length() : next));
  }

  @Test
  void 세_카드가_각자의_원금_대비_비율과_기준을_적는다() {
    String html = render(held());

    assertThat(card(html, message("stock.profit.unrealized")))
        .contains("-7.1% · " + message("stock.item.detail.rate.basis.holding"));
    assertThat(card(html, message("stock.profit.realized")))
        .as("900,000 / 37,500,000 = 2.40% - 넣어 둔 돈 대비가 아니다")
        .contains("+2.4% · " + message("stock.item.detail.rate.basis.sold"))
        .contains("text-profit");
    assertThat(card(html, message("stock.item.detail.period.dividend")))
        .as("5,600,000 / 60,300,000 = 9.29% - 배당은 음수가 없어 부호를 안 붙인다")
        .contains(">9.3% · " + message("stock.item.detail.rate.basis.holding"));
  }

  @Test
  void 판_적이_없으면_실현_비율_대신_사유를_적고_0_을_이득색으로_칠하지_않는다() {
    Map<String, Object> model = held();
    model.put("realizedProfit", BigDecimal.ZERO);
    model.put("realizedCostBasis", BigDecimal.ZERO);
    String realized = card(render(model), message("stock.profit.realized"));

    assertThat(realized)
        .contains(message("stock.item.detail.rate.none.sold"))
        .doesNotContain("%")
        .doesNotContain("text-profit");
  }

  @Test
  void 보유하지_않으면_배당_비율_대신_사유를_적는다() {
    String html = render(model(0, "0", "0", "37500000"));

    assertThat(card(html, message("stock.item.detail.period.dividend")))
        .contains(message("stock.item.detail.rate.none.holding"))
        .doesNotContain("%");
    assertThat(html).as("보유가 없으면 보유 기간 · 연평균 카드도 없다").doesNotContain("data-holding-return");
  }

  @Test
  void 연평균은_보유_전체_기준_카드로_보이고_상쇄율은_평가_손익_카드에_붙는다() {
    String html = render(held());
    int cardAt = html.indexOf("data-holding-return");
    assertThat(cardAt).as("연평균 카드가 없다").isGreaterThan(0);
    String card =
        html.substring(
            html.lastIndexOf("<div", cardAt),
            html.indexOf("</div>", html.indexOf("stat-card-sub", cardAt)));

    StockHoldingReturnUtil.Row row = (StockHoldingReturnUtil.Row) held().get("holdingReturn");
    assertThat(card)
        .contains("class=\"contents\"")
        .contains(message("stock.asset.status.cell.annualized.name"))
        .as("기간 선택과 무관하다는 것을 낭독기에도 알린다")
        .contains(
            "<span class=\"sr-only\"> " + message("stock.item.detail.holding.basis") + "</span>")
        .contains(
            ">"
                + net.luversof.web.gate.stock.util.StockFormatUtil.signedPct(
                    row.annualizedPct().doubleValue(), 1)
                + "</div>")
        .contains(
            java.text.MessageFormat.format(
                message("stock.asset.status.cell.annualized.short"), "332"));
    assertThat(cardAt)
        .as("카드 줄(기간 배당 카드 뒤)에 있다")
        .isGreaterThan(
            html.indexOf("stat-card-label\">" + message("stock.item.detail.period.dividend")));

    assertThat(row.coveragePct()).as("시험 값은 배당이 평가손실보다 크다").isGreaterThanOrEqualTo(100);
    String offset = message("stock.asset.status.cell.coverage.all");
    int box = html.indexOf("data-combined-breakdown");
    int cards = html.indexOf("stat-card-label");
    assertThat(html.substring(box, cards))
        .as("합산 상자에서 보유 기간 줄은 빠졌다")
        .doesNotContain("data-holding-period")
        .as("보유 전체 기준인 상쇄율이 기간 손익 상자에 없다")
        .doesNotContain(offset);
    assertThat(html.substring(cards)).contains(" · " + offset);
  }

  private static String flatten(String path) throws java.io.IOException {
    return java.nio.file.Files.readString(
            java.nio.file.Path.of(path), java.nio.charset.StandardCharsets.UTF_8)
        .replaceAll("\\s+", " ");
  }

  /** 분모는 실현손익과 같은 기간 행(profits)의 매도에서 만든다 - 전체 기간 스냅샷에서 만들면 기간을 좁혔을 때 분자와 분모가 다른 매도를 말한다. */
  @Test
  void 컨트롤러가_같은_기간_매도에서_분모를_만든다() throws java.io.IOException {
    assertThat(
            flatten(
                "src/main/java/net/luversof/web/gate/stock/controller/StockDetailViewController.java"))
        .contains(
            "BigDecimal realizedProfit = sumTradeProfit(profits, TradeProfit::realizedProfit);")
        .contains("BigDecimal realizedCostBasis = sumTradeProfit(profits, TradeProfit::soldCost);")
        .contains("model.addAttribute(\"realizedCostBasis\", realizedCostBasis);");
    assertThat(flatten("src/main/jte/stock/htmx/stockItemDetailContent.jte"))
        .contains("@param BigDecimal realizedCostBasis");
  }
}
