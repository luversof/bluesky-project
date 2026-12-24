@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.util.StockEtfCheckLabelUtil
<%-- 시장 · 같은 종류와 견준 결과와 따로 알릴 것. 내 주식 점검 표와 이번 매수 카드가 같이 쓴다. --%>
@param EtfCheckSupport.EtfCheck check
<div data-check-verdict="${check.verdict().name()}">
	<div class="flex flex-wrap gap-1">
		<span class="badge badge-sm badge-outline whitespace-nowrap ${StockEtfCheckLabelUtil.badge(check.market())}" data-check-market="${check.market().name()}">${StockEtfCheckLabelUtil.market(check.market())}</span>
		<span class="badge badge-sm badge-outline whitespace-nowrap ${StockEtfCheckLabelUtil.badge(check.peers())}" data-check-peers="${check.peers().name()}">${StockEtfCheckLabelUtil.peers(check.peers())}</span>
	</div>
	@for(var reason : check.reasons())
		<div class="mt-1 text-xs text-base-content/70" data-check-reason="${reason.name()}">${StockEtfCheckLabelUtil.reason(reason)}</div>
	@endfor
</div>
