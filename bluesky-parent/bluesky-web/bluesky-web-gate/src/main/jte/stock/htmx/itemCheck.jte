@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient
@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil

<%-- 종목 상세의 한 줄 점검: 내 주식 점검과 같은 셈을 이 종목에만. 가지지 않은 종목도 본다(2026-12-25). 견줄 자료가 없는 종목은 아무것도 그리지 않는다. --%>
@param boolean loadError = false
@param EtfCheckSupport.EtfCheck check = null

@if(loadError)
	@template._components.alert(message = MessageUtil.getMessage("stock.etf.check.loadError"), tone = "warning", cssClass = "mb-3")
@elseif(check != null)
	<div class="mb-3 rounded-box border border-base-300/60 bg-base-100/80 px-4 py-3" data-item-check>
		<div class="mb-2 text-sm font-semibold text-base-content/70">${MessageUtil.getMessage("stock.item.detail.compare.title")} <span class="max-sm:block text-xs font-normal text-base-content/60" data-item-check-basis>${MessageUtil.getMessage("stock.etf.check.dashboard.caption")}</span></div>
		@template.stock.fragments.etfCheckVerdict(check = check)
		<dl class="mt-2 flex flex-wrap gap-x-5 gap-y-1 text-xs">
			!{var labels = new String[] {"stock.etf.check.year", "stock.etf.check.quarter"};}
			!{var periods = new IndexComparisonClient.PeriodReturn[] {check.year(), check.quarter()};}
			@for(int i = 0; i < periods.length; i++)
				@if(periods[i] != null)
					<div class="flex flex-wrap gap-x-1.5">
						<dt class="text-base-content/60">${MessageUtil.getMessage(labels[i])}</dt>
						<dd><span class="font-semibold ${StockFormatUtil.rateTone(periods[i].returnPct(), 1)}">${StockFormatUtil.signedPct(periods[i].returnPct().doubleValue(), 1)}</span>@if(periods[i].indexReturnPct() != null) <span class="text-base-content/60">(${StockViewSupport.msg("stock.etf.check.gap", StockFormatUtil.signedPct(periods[i].returnPct().subtract(periods[i].indexReturnPct()).doubleValue(), 1))})</span>@endif</dd>
					</div>
				@endif
			@endfor
			@if(check.sinceBuy() != null)
				<div class="flex flex-wrap gap-x-1.5">
					<dt class="text-base-content/60">${MessageUtil.getMessage("stock.etf.check.sinceBuy")}</dt>
					<dd><span class="font-semibold amount-value ${StockFormatUtil.amountTone(check.sinceBuy())}">${StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(check.sinceBuy()))}</span> <span class="text-base-content/60">(${StockIndexComparisonLabelUtil.ofPaid(check.sinceBuy(), check.item().money().paid())})</span></dd>
				</div>
			@endif
			@if(check.rank() > 0)
				<div class="flex flex-wrap gap-x-1.5">
					<dt class="text-base-content/60">${MessageUtil.getMessage("stock.etf.check.rank")}</dt>
					<dd>${StockViewSupport.msg("stock.etf.check.rank.value", check.peerCount(), check.rank())}@if(check.best() != null) <span class="text-base-content/60">(@template.stock.fragments.etfCheckBest(check = check))</span>@endif@if(check.quarterRank() > 0) <span class="text-base-content/60" data-quarter-rank>· ${StockViewSupport.msg("stock.etf.check.rank.quarter", check.quarterPeerCount(), check.quarterRank())}</span>@endif</dd>
				</div>
			@endif
		</dl>
		<a href="/stock/index-comparison/check${check.held() ? "" : "#etfLeaders"}" class="mt-2 inline-block link link-hover text-xs tap-target-24 print:hidden">${MessageUtil.getMessage(check.held() ? "stock.item.detail.compare.more" : "stock.item.detail.compare.leaders")}</a>
	</div>
@endif
