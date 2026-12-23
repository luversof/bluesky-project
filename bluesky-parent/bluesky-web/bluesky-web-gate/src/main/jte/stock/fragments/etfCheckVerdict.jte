@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.util.StockEtfCheckLabelUtil
<%-- 점검 판정 배지와 까닭. 내 ETF 점검 표와 이번 매수 카드가 같이 쓴다. --%>
@param EtfCheckSupport.EtfCheck check
<div data-check-verdict="${check.verdict().name()}">
	<span class="badge badge-sm badge-outline ${check.verdict() == EtfCheckSupport.Verdict.CHECK ? "badge-warning" : (check.verdict() == EtfCheckSupport.Verdict.WATCH ? "badge-info" : (check.verdict() == EtfCheckSupport.Verdict.GOOD ? "badge-success" : "badge-neutral"))}">${StockEtfCheckLabelUtil.verdict(check.verdict())}</span>
	@for(var reason : check.reasons())
		<div class="mt-1 text-xs text-base-content/70" data-check-reason="${reason.name()}">${StockEtfCheckLabelUtil.reason(reason)}</div>
	@endfor
</div>
