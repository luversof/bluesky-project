@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.dto.view.FinancialIncomeThresholdView
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.support.StockViewSupport

<%-- 올해 금융소득 종합과세 기준(2026-10-20 자율 개선) - 과세 계좌의 과세표준이 2,000 만 원에 얼마나 다가갔는지.
     배당 내역의 기간 합계는 고른 기간만 말하고 과세이연 계좌까지 섞여, 한 해 기준을 볼 곳이 없었다.
     기간 · 필터와 무관하다(올해 1 월 1 일 ~ 오늘). 조회가 실패하면 view 가 null 이라 구역째 숨긴다 - 0 으로 보이면 "여유 2,000 만 원" 으로 읽힌다.
     숫자는 계산 흐름대로 지금까지 · 더 받을 예상 · 연말 예상(a · b · a+b). --%>
@param FinancialIncomeThresholdView view = null

@if(view != null)
	!{
		String ytdText = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.ytdTaxable()));
		String restText = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.projectedRest()));
		String projectedText = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.projectedYearEnd()));
		String thresholdText = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.threshold()));
	}
	<section class="surface p-4" data-financial-income>
		<h2 data-page-section="${MessageUtil.getMessage("stock.dividend.financial.income.nav")}">${MessageUtil.getMessage("stock.dividend.financial.income.title")}</h2>
		<p class="mt-1 text-xs text-base-content/60">${StockViewSupport.msg("stock.dividend.financial.income.desc", String.valueOf(view.year()))} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.financial.income.note"))</p>

		<%-- 작년 몫 신고(1 ~ 5월) - 올해 숫자보다 먼저 할 일이라 맨 위에 둔다. --%>
		@if(view.lastYearFilingDue())
			<p class="mt-2 text-xs" data-financial-income-filing-due data-amount-scope><span class="inline-block rounded border border-warning/30 bg-warning/10 px-1.5 py-0.5 text-base-content">${view.lastYearIfNotSeparated() != null ? StockViewSupport.msg("stock.dividend.financial.income.filing.due.separate", String.valueOf(view.year() - 1), String.valueOf(view.year()), StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.lastYearIfNotSeparated()))) : StockViewSupport.msg("stock.dividend.financial.income.filing.due", String.valueOf(view.year() - 1), String.valueOf(view.year()))}</span> <a href="/stock/dividend/tax?taxYear=${view.year() - 1}" class="link link-hover">${MessageUtil.getMessage("stock.dividend.financial.income.must.separate.link")}</a></p>
		@endif

		<dl class="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-3">
			<div class="min-w-0 rounded-field bg-base-200/60 p-3">
				<dt class="text-xs text-base-content/60">${StockViewSupport.msg("stock.dividend.financial.income.ytd", view.asOf().toString())}</dt>
				<dd class="mt-1 tabular-nums text-lg font-semibold amount-value" data-financial-income-ytd>${ytdText}</dd>
				<%-- 이 합은 배당 내역의 과세 금액보다 이만큼 크다 - 밝히지 않으면 두 수가 어긋난 것으로 읽힌다. --%>
				@if(view.otherFinancialIncome() != null && view.otherFinancialIncome().signum() > 0)
					<dd class="mt-1 text-xs text-base-content/60" data-financial-income-other data-amount-scope>${StockViewSupport.msg("stock.dividend.financial.income.other", StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.otherFinancialIncome())))} <a href="/stock/dividend/tax?taxYear=${view.year()}" class="link link-hover tap-target-24">${MessageUtil.getMessage("stock.dividend.financial.income.other.link")}</a></dd>
				@endif
			</div>
			<div class="min-w-0 rounded-field bg-base-200/60 p-3">
				<dt class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.financial.income.rest")}</dt>
				<dd class="mt-1 tabular-nums text-lg font-semibold amount-value" data-financial-income-rest>${restText}</dd>
				<%-- 종목마다 나눠 센다(2026-10-20 검토): 달마다 나오는 종목은 최근 흐름, 분기 · 연 배당은 작년 같은 차례의 금액을 요즘 수량으로. --%>
				<dd class="mt-0.5 text-2xs text-base-content/60 wrap-anywhere" data-financial-income-rest-basis data-amount-scope>${view.monthlyCount() == 0 ? MessageUtil.getMessage("stock.dividend.financial.income.rest.basis.none") : StockViewSupport.msg("stock.dividend.financial.income.rest.basis", view.monthlyCount(), String.valueOf(view.recentWindowDays()), StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.monthlyRest())))}</dd>
				@if(view.periodicCount() > 0)
					<dd class="text-2xs text-base-content/60 wrap-anywhere" data-financial-income-rest-periodic data-amount-scope>${StockViewSupport.msg("stock.dividend.financial.income.rest.periodic", view.periodicCount(), StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.periodicRest())))}</dd>
				@endif
			</div>
			<div class="min-w-0 rounded-field bg-base-200/60 p-3">
				<dt class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.financial.income.projected")}</dt>
				<dd class="mt-1 tabular-nums text-lg font-semibold amount-value" data-financial-income-projected>${projectedText}</dd>
				<dd class="mt-0.5 text-2xs text-base-content/60" data-financial-income-projected-pct>${StockViewSupport.msg("stock.dividend.financial.income.pct.of.threshold", view.projectedPct().toPlainString())}</dd>
				@if(view.projectedToExceed() && view.projectedIfSeparated() != null)
					<dd class="text-2xs text-base-content/60 wrap-anywhere" data-financial-income-if-separated data-amount-scope>${StockViewSupport.msg("stock.dividend.financial.income.if.separated", StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.projectedIfSeparated())))}</dd>
				@endif
			</div>
		</dl>

		<div class="mt-3">
			<div class="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1 text-sm">
				<span><span class="text-base-content/60">${MessageUtil.getMessage("stock.dividend.financial.income.threshold")}</span> <span class="tabular-nums amount-value">${thresholdText}</span> <span class="text-base-content/60">·</span> <span class="tabular-nums font-semibold" data-financial-income-used-pct>${view.usedPct().toPlainString()}%</span></span>
				@if(view.exceeded())
					<span class="inline-block rounded border border-warning/30 bg-warning/10 px-1.5 py-0.5 text-base-content" data-financial-income-over data-amount-scope>${StockViewSupport.msg("stock.dividend.financial.income.over", StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.over())))}</span>
				@else
					<span class="text-base-content/70" data-financial-income-remaining>${MessageUtil.getMessage("stock.dividend.financial.income.remaining")} <span class="tabular-nums amount-value">${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.remaining()))}</span></span>
				@endif
			</div>
			<%-- daisyUI progress 는 빌드된 main.css 에 없다(2026-10-20 확인) - 있는 클래스로 막대를 그린다.
			     연말 예상은 그 뒤에 옅게 잇는다(2026-10-28) - 지금까지 4.6% 막대만 있고 예상 16.6% 는 글자로만 있었다. --%>
			<div class="mt-2 flex h-2 w-full overflow-hidden rounded-full bg-base-200" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${view.usedBarPct()}" aria-label="${MessageUtil.getMessage("stock.dividend.financial.income.title")}" data-financial-income-bar data-bar-tone="${view.exceeded() || view.projectedToExceed() ? "warning" : "primary"}"><div class="h-2 ${view.exceeded() || view.projectedToExceed() ? "bg-warning" : "bg-primary"}" style="width: ${view.usedBarPct()}%"></div>@if(view.projectedBarPct() > view.usedBarPct())<div class="h-2 ${view.exceeded() || view.projectedToExceed() ? "bg-warning/35" : "bg-primary/35"} tooltip" style="width: ${view.projectedBarPct() - view.usedBarPct()}%" data-tip="${MessageUtil.getMessage("stock.dividend.financial.income.projected")}" data-financial-income-projected-bar="${view.projectedBarPct()}"></div>@endif</div>
			@if(view.projectedToExceed())
				<p class="mt-1 text-xs" data-financial-income-projected-exceed><span class="inline-block rounded border border-warning/30 bg-warning/10 px-1.5 py-0.5 text-base-content">${MessageUtil.getMessage("stock.dividend.financial.income.projected.exceed")}</span></p>
			@endif
			<%-- 신청해야만 기준 아래인 해(2026-12-25): 맨 아래 "신청 기준입니다" 한 줄로는 할 일이 있다는 것을 알 수 없었다. --%>
			@if(view.exceededIfNotSeparated())
				<p class="mt-2 text-xs" data-financial-income-must-separate><span class="inline-block rounded border border-warning/30 bg-warning/10 px-1.5 py-0.5 text-base-content" data-amount-scope>${StockViewSupport.msg("stock.dividend.financial.income.must.separate", StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.ytdIfNotSeparated())), String.valueOf(view.year() + 1))}</span> <a href="/stock/dividend/tax?taxYear=${view.year()}" class="link link-hover">${MessageUtil.getMessage("stock.dividend.financial.income.must.separate.link")}</a></p>
			@endif
		</div>

		<ul class="mt-3 space-y-1 text-xs text-base-content/60">
			@if(view.lastYearTaxable() != null && view.lastYearTaxable().signum() > 0)
				<li data-financial-income-last-year>${StockViewSupport.msg("stock.dividend.financial.income.last.year", String.valueOf(view.year() - 1))} <span class="tabular-nums amount-value">${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(view.lastYearTaxable()))}</span></li>
			@endif
			@if(view.unknownTaxableCount() > 0)
				<li data-financial-income-unknown><span class="inline-block rounded border border-warning/30 bg-warning/10 px-1.5 py-0.5 text-base-content">${StockViewSupport.msg("stock.dividend.financial.income.unknown", view.unknownTaxableCount())}</span></li>
			@endif
			@if(view.separationApplied() && !view.exceededIfNotSeparated())
				<li data-financial-income-separation>${MessageUtil.getMessage("stock.dividend.financial.income.separation")}</li>
			@endif
		</ul>
	</section>
@endif
