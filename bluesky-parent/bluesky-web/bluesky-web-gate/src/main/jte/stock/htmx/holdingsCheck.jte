@import io.github.luversof.boot.context.support.MessageUtil
@import java.util.List
@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockEtfCheckLabelUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 대시보드의 내 주식 점검 요약(2026-12-24): 가진 주식이 다른 주식과 견줘 괜찮은지 첫 화면에서 답한다. 가진 것이 없으면 그리지 않는다. --%>
@param boolean loadError = false
@param List<EtfCheckSupport.EtfCheck> checks = List.of()

@if(loadError)
	@template._components.alert(message = MessageUtil.getMessage("stock.etf.check.loadError"), tone = "warning", cssClass = "")
@elseif(!checks.isEmpty())
	!{var slipping = checks.stream().filter(check -> check.reasons().contains(EtfCheckSupport.Reason.SLIPPING)).toList();}
	!{var behind = checks.stream().filter(check -> check.verdict() == EtfCheckSupport.Verdict.BEHIND).toList();}
	<section data-holdings-check>
		<div class="mb-2 flex flex-wrap items-baseline gap-x-2">
			<h2 class="section-title">${MessageUtil.getMessage("stock.etf.check.title")}</h2>
			<%-- 휴대폰에서는 기준 문구를 제목 아래 줄로 내린다 - 한 줄에 두면 제목이 두 줄로 접혔다. --%>
			<span class="max-sm:order-last max-sm:basis-full text-xs text-base-content/60">${MessageUtil.getMessage("stock.etf.check.dashboard.caption")}</span>
			<a href="/stock/index-comparison/check" class="link link-hover ml-auto text-xs shrink-0 tap-target-24">${MessageUtil.getMessage("stock.etf.check.dashboard.more")} <span aria-hidden="true">→</span></a>
		</div>
		@template.stock.fragments.etfCheckCounts(checks = checks)
		@if(!behind.isEmpty())
			<div class="mt-2 text-xs" data-holdings-behind>
				<div class="text-base-content/60">${MessageUtil.getMessage("stock.etf.check.dashboard.behind")}</div>
				<ul class="mt-1 space-y-1">
					@for(var check : behind)
						<li class="flex flex-wrap items-baseline gap-x-2">
							@template.stock.fragments.stockItemLink(stockItemId = check.item().stockItemId(), name = check.item().name(), cssClass = "tap-target-24")
							@if(check.year() != null)<span class="tabular-nums ${StockFormatUtil.rateTone(check.year().returnPct(), 1)}">${StockFormatUtil.signedPct(check.year().returnPct().doubleValue(), 1)}</span> <span class="text-base-content/60">${StockEtfCheckLabelUtil.gap(check.year())}</span>@endif
							@if(check.best() != null)<span class="text-base-content/60">${MessageUtil.getMessage("stock.etf.check.dashboard.sameKind")} @template.stock.fragments.etfCheckBest(check = check)</span>@endif
							@if(check.reasons().contains(EtfCheckSupport.Reason.RECOVERING))<span class="text-base-content/60" data-holdings-recovering>${StockEtfCheckLabelUtil.reason(EtfCheckSupport.Reason.RECOVERING)}</span>@endif
						</li>
					@endfor
				</ul>
			</div>
		@endif
		@if(!slipping.isEmpty())
			<div class="mt-2 text-xs" data-holdings-slipping>
				<div class="text-base-content/60">${MessageUtil.getMessage("stock.etf.check.dashboard.slipping")}</div>
				<ul class="mt-1 space-y-1">
					@for(var check : slipping)
						<li class="flex flex-wrap items-baseline gap-x-2">
							@template.stock.fragments.stockItemLink(stockItemId = check.item().stockItemId(), name = check.item().name(), cssClass = "tap-target-24")
							<span class="tabular-nums ${StockFormatUtil.rateTone(check.quarter().returnPct(), 1)}">${StockFormatUtil.signedPct(check.quarter().returnPct().doubleValue(), 1)}</span>
							<span class="text-base-content/60">${StockEtfCheckLabelUtil.gap(check.quarter())}</span>
							@if(check.quarterRank() > 0)<span class="text-base-content/60">${StockViewSupport.msg("stock.etf.check.rank.quarter", check.quarterPeerCount(), check.quarterRank())}</span>@endif
						</li>
					@endfor
				</ul>
			</div>
		@endif
	</section>
@endif
