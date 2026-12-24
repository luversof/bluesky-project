@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 기간별 성과 표의 손익 칸 아래 내역(sm 아래에서만). 그 폭에서는 평가 변동 · 실현+배당 열을 접는다 - 다섯 열이 다 서면 기간 이름과
     수익률이 한 화면에 같이 안 들어왔다(실측 2026-12-25: 360px 에서 147px 넘침). --%>
@param BigDecimal unrealizedDelta
@param BigDecimal realizedAndDividend

<div class="text-2xs font-normal text-base-content/60 sm:hidden" data-profit-parts>
	<span class="block whitespace-nowrap">${MessageUtil.getMessage("stock.asset.status.cell.breakdown.evaluation")} <span class="amount-value">${StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(unrealizedDelta))}</span></span>
	<span class="block whitespace-nowrap">${MessageUtil.getMessage("stock.item.detail.breakdown.col.realized.dividend")} <span class="amount-value">${StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(realizedAndDividend))}</span></span>
</div>
