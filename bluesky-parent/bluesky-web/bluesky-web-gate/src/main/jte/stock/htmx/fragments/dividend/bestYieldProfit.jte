@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.DividendHoldingProfitUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 배당 수익률 1위 카드의 총손익 한 줄. 배당만 보면 좋아 보여도 평가 손실이 더 클 수 있어, 순위표와 같은 총손익을 바로 아래 적는다. --%>
@param DividendHoldingProfitUtil.HoldingProfit profit = null

@if(profit != null)
	<div class="text-xs text-base-content/60 mt-1" data-best-combined-profit>${MessageUtil.getMessage("stock.dividend.yield.column.combined.profit")} <span class="font-semibold ${profit.combinedProfit().signum() == 0 ? "text-base-content/70" : profit.combinedProfit().signum() > 0 ? "text-profit" : "text-loss"}"><span class="amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(profit.combinedProfit()))}</span>@if(profit.combinedProfitPct() != null) (${StockFormatUtil.signedPct(profit.combinedProfitPct().doubleValue(), 2)})@endif</span></div>
@endif
