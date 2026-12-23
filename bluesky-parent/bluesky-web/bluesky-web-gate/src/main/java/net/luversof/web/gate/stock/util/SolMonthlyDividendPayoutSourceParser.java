package net.luversof.web.gate.stock.util;

import static net.luversof.web.gate.stock.support.StockViewSupport.msg;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.json.JsonMapper;

/**
 * SOL ETF(신한자산운용) 출처의 분배금 지급 이력(사용자 요청 2026-09-21).
 *
 * <p>상세 화면은 "분배금 현황" 을 팝업으로 띄우는데, 그 팝업이 부르는 것이 {@code /api/etf/pds/dividend/{fundCd}} 다. 응답의 {@code
 * items} 가 팝업 표와 같은 순서로 온다 &mdash; 실측 2026-09-21(한 ETF, 11 건):
 *
 * <pre>
 *   표    지급기준일   실제지급일   분배금액(원)  주당과세표준액(원)  과표기준가    배당과표기준가
 *   값    2026.09.15  2026.09.16  60           17                N.82    N.95
 *   JSON  WORK_DT     DIVIDEND_DT DIVIDEND_PRI WEEK_PRI          TAX_PRI      BFAS_STAS_STPR
 * </pre>
 *
 * <p><b>주당과세표준액은 {@code WEEK_PRI} 다</b> &mdash; 이름만 보면 주간 값 같지만 팝업 표의 네 번째 칸과 값이 같다. {@code
 * TAX_PRI}(과표기준가, N.82)를 쓰면 분배금보다 커져 "과세표준이 분배금을 넘을 수 없다" 는 검사에 걸린다.
 *
 * <p>주소의 마지막 조각({@code 211097})은 <b>펀드 코드</b>라 종목코드(0105E0)와 다르다 &mdash; RISE 와 같은 구조다.
 */
@Component
public class SolMonthlyDividendPayoutSourceParser {

  private final JsonMapper objectMapper;

  public SolMonthlyDividendPayoutSourceParser(JsonMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  /** 이 출처를 우리가 맡는가. */
  public static boolean supportsHost(String host) {
    // 사이트가 soletf.com 으로 옮겨 가는 중이라 둘 다 같은 화면을 준다(2026-12-24).
    return PayoutSourceText.hostIs(host, "soletf.co.kr")
        || PayoutSourceText.hostIs(host, "soletf.com");
  }

  /** 상세 주소에서 펀드 코드를 뽑는다(경로 마지막 조각). {@code /ko/fund/etf/211097} */
  public static String fundCodeFrom(String path) {
    return PayoutSourceText.lastCodeSegment(path);
  }

  public SolDividendResponse parseResponse(String json) {
    try {
      return objectMapper.readValue(json, SolDividendResponse.class);
    } catch (Exception ex) {
      throw new IllegalArgumentException(
          msg("stock.monthly.reference.error.source.response.unparseable", "SOL"), ex);
    }
  }

  public String toBulkInput(List<SolDividendRow> rows) {
    return PayoutSourceText.bulkInput(
        rows,
        "SOL",
        row ->
            !StringUtils.hasText(row.recordDate())
                    || !StringUtils.hasText(row.payDate())
                    || row.dividendAmount() == null
                ? null
                : new PayoutSourceText.BulkRow(
                    PayoutSourceText.isoDate(row.recordDate()),
                    PayoutSourceText.isoDate(row.payDate()),
                    PayoutSourceText.plain(row.dividendAmount()),
                    row.taxableBase() != null ? PayoutSourceText.plain(row.taxableBase()) : "-"));
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record SolDividendResponse(
      @JsonProperty("fundName") String fundName, List<SolDividendRow> items) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record SolDividendRow(
      @JsonProperty("WORK_DT") String recordDate,
      @JsonProperty("DIVIDEND_DT") String payDate,
      @JsonProperty("DIVIDEND_PRI") BigDecimal dividendAmount,
      @JsonProperty("WEEK_PRI") BigDecimal taxableBase) {}
}
