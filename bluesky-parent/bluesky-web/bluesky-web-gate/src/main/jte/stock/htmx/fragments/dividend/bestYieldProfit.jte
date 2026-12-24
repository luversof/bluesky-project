@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import net.luversof.web.gate.stock.util.DividendHoldingProfitUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 배당 수익률 1위 카드의 손익 한 줄. 배당만 보면 좋아 보여도 평가 손실이 더 클 수 있어 바로 아래 적는다.
	 전체 기간은 순위표와 같은 총손익, 기간을 고르면 평가 손익이다 - 산 뒤의 평가 손익에 그 기간 배당만 더한 값은 어느 기간의 손익도 아니다. --%>
@param DividendHoldingProfitUtil.HoldingProfit profit = null
@param boolean wholePeriod = true

!{
	BigDecimal amount = profit == null ? null : wholePeriod ? profit.combinedProfit() : profit.evaluationProfit();
	BigDecimal rate = profit == null ? null : wholePeriod ? profit.combinedProfitPct() : profit.evaluationProfitPct();
	String label = MessageUtil.getMessage(wholePeriod ? "stock.dividend.yield.column.combined.profit" : "stock.dividend.yield.column.evaluation.profit");
}
@if(amount != null)
	<div class="text-xs text-base-content/60 mt-1" data-best-combined-profit>${label} <span class="font-semibold ${amount.signum() == 0 ? "text-base-content/70" : amount.signum() > 0 ? "text-profit" : "text-loss"}"><span class="amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(amount))}</span>@if(rate != null) (${StockFormatUtil.signedPct(rate.doubleValue(), 2)})@endif</span></div>
@endif
