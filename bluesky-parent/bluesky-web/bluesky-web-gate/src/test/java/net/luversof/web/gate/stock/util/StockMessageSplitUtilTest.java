package net.luversof.web.gate.stock.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 지표 카드 보조줄의 금액도 금액 숨김에 걸려야 한다.
 *
 * <p>{@code statCard} 의 {@code sub} 는 통째로 글자라 흐려지지 않는다 - 컴포넌트가 그래서 {@code subBefore} + {@code
 * subAmount}({@code amount-value} 로 감싼다) + {@code subAfter} 를 따로 받는다.
 *
 * <p>실측 2026-09-12(금액 숨김 켜고 10 화면, 금액 텍스트 540 개): 계좌 상세 실현손익 카드의 "이 계좌 기준 +N" <b>한 곳만</b> 흐려지지 않았다.
 * 같은 문구를 쓰는 매매 화면의 계좌별 표 3 줄은 정상이었다.
 *
 * <p>자리표시자 위치가 로케일마다 다르다 &mdash; 한국어 "이 계좌 기준 {0}"(뒤), 영어 "{0} (this account only)"(앞).
 */
class StockMessageSplitUtilTest {

  @Test
  void 자리표시자_앞뒤를_가른다() {
    assertThat(StockMessageSplitUtil.beforePlaceholder("이 계좌 기준 {0}")).isEqualTo("이 계좌 기준 ");
    assertThat(StockMessageSplitUtil.afterPlaceholder("이 계좌 기준 {0}")).isEmpty();
    assertThat(StockMessageSplitUtil.beforePlaceholder("{0} (this account only)")).isEmpty();
    assertThat(StockMessageSplitUtil.afterPlaceholder("{0} (this account only)"))
        .isEqualTo(" (this account only)");
  }

  @Test
  void 자리표시자가_없거나_널이면_안전하다() {
    assertThat(StockMessageSplitUtil.beforePlaceholder("자리 없음")).isEqualTo("자리 없음");
    assertThat(StockMessageSplitUtil.afterPlaceholder("자리 없음")).isEmpty();
    assertThat(StockMessageSplitUtil.beforePlaceholder(null)).isEmpty();
    assertThat(StockMessageSplitUtil.afterPlaceholder(null)).isEmpty();
  }
}
