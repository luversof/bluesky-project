package net.luversof.web.gate.stock;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** 배당 포함 | 제외 단추는 화면을 새로 열지 않고 본문만 바꿔 끼운다. 전에는 새로 열고 #구역으로 다시 내려가 화면이 튀었다(사용자 지적 2026-12-23). */
class IndexComparisonDividendSwitchTest {

  private static final Path STOCK = Path.of("src/main/jte/stock");

  @Test
  void 단추는_본문만_바꿔_끼우고_제자리에_남는다() throws IOException {
    assertThat(Files.readString(STOCK.resolve("fragments/dividendSwitch.jte")))
        .contains("hx-boost=\"true\"")
        .contains("hx-select=\"#indexComparison\"")
        .contains("show:none")
        .contains("data-swap-anchor-key=\"dividends-${key}\"");
  }

  @Test
  void 미보유_줄이_있는_표에는_켜는_스위치가_있다() throws IOException {
    String page = Files.readString(STOCK.resolve("indexComparison.jte"));
    assertThat(page.split("data-other-row=", -1))
        .as("스위치가 없는 카드의 미보유 줄은 볼 길이 없다")
        .hasSizeGreaterThan(1)
        .hasSameSizeAs(page.split("otherRowsSwitch\\(", -1));
  }

  @Test
  void 차트_스크립트는_바꿔_끼우는_상자_밖에_있다() throws IOException {
    String page = Files.readString(STOCK.resolve("indexComparison.jte"));
    int box = page.indexOf("<div id=\"indexComparison\"");
    int scripts = page.indexOf("@template.bookkeeping.fragments.charts()");
    assertThat(box).isPositive();
    String inside = page.substring(box, scripts);
    assertThat(inside.split("<div\\b", -1)).hasSameSizeAs(inside.split("</div>", -1));
  }
}
