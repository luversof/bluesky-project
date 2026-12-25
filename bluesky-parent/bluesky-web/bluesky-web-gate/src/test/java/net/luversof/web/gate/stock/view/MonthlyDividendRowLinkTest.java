package net.luversof.web.gate.stock.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.output.StringOutput;

/**
 * 표의 종목명은 어느 화면에서나 종목 상세로 이어진다.
 *
 * <p>실측 2026-09-11(9 화면의 표를 전수): 종목 열이 있는 표 <b>17 개 · 476 행</b>이 모두 {@code /stock/item} 링크를 달고 있었는데
 * <b>월배당 시뮬레이터 표(8 행)만</b> 링크가 하나도 없었다 &mdash; 같은 종목을 눌러 들어가는 길이 이 화면에만 없다.
 *
 * <p>2026-12-24 부터 공용 조각 {@code stockItemLink} 하나가 그린다.
 *
 * <p>2026-09-14 부터 주소는 {@code StockDetailLinkUtil.item(...)} 이 만든다(목록의 기간을 들고 가려고).
 */
class MonthlyDividendRowLinkTest {

  private static final Path STOCK = Path.of("src/main/jte/stock");

  private static String link(Object stockItemId) {
    StringOutput output = new StringOutput();
    Map<String, Object> model = new HashMap<>();
    model.put("stockItemId", stockItemId);
    model.put("name", "예시 종목");
    TemplateEngine.createPrecompiled(ContentType.Html)
        .render("stock/fragments/stockItemLink.jte", model, output);
    return output.toString().strip();
  }

  @Test
  void 종목명이_상세로_이어진다() {
    UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");
    assertThat(link(id))
        .contains("href=\"/stock/item?stockItemId=" + id + "\"")
        .contains(">예시 종목</a>");
  }

  /** id 가 없는 행에 빈 주소를 걸면 눌렀을 때 "종목을 찾을 수 없습니다" 로 떨어진다. */
  @Test
  void 종목ID가_없으면_글자로만_둔다() {
    assertThat(link(null)).isEqualTo("예시 종목");
  }

  @Test
  void 월배당_표와_추천_카드와_점검_표가_같은_조각을_쓴다() throws IOException {
    for (var expected :
        Map.of("fragments/monthlyDividendSimulator.jte", 1, "monthlyEtf.jte", 3, "etfCheck.jte", 2)
            .entrySet()) {
      String page = Files.readString(STOCK.resolve(expected.getKey()), StandardCharsets.UTF_8);
      assertThat(page.split("fragments\\.stockItemLink\\(", -1))
          .as(expected.getKey())
          .hasSize(expected.getValue() + 1);
    }
  }
}
