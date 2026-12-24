@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.util.CspNonceHolder
@import java.util.List
@import java.time.LocalDate
@import java.math.BigDecimal
@import java.text.DecimalFormat
@import net.luversof.web.gate.stock.controller.StockDividendHtmxController.DividendChange
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import java.text.MessageFormat
@import java.util.function.LongFunction
@import net.luversof.web.gate.stock.util.StockAmountUtil
@import net.luversof.web.gate.stock.support.StockViewSupport

@param DecimalFormat decimalFormat
@param BigDecimal safeAllNet
@param BigDecimal safeAllGross
@param BigDecimal safeAllTaxable
@param BigDecimal safeAllTax
@param BigDecimal allDeduction
@param BigDecimal allOtherDeduction
@param BigDecimal safePrevNet
@param boolean hasComparison
@param boolean diffPositive
@param String diffPct
@param boolean diffZero = false
@param BigDecimal diffAmount
@param String totalItemsCountText
@param LocalDate prevStartDate
@param LocalDate prevEndDate
@param LocalDate prevToDateEndDate = null
@param BigDecimal prevToDateNetAmount = null
@param int currentPeriodElapsedDays = 0
@param int currentPeriodTotalDays = 0
@param List<DividendChange> dividendChangeContributors
@param String taxLabel
@param String taxableAmountLabel
@param BigDecimal midMonthNetAmount = BigDecimal.ZERO
@param BigDecimal monthEndNetAmount = BigDecimal.ZERO
@param BigDecimal otherWindowNetAmount = BigDecimal.ZERO
@param long midMonthCount = 0L
@param long monthEndCount = 0L
@param long otherWindowCount = 0L

!{
	String periodDividendLabel = MessageUtil.getMessage("stock.dividend.summary.period.total");
	String midMonthLabel = MessageUtil.getMessage("stock.dividend.summary.window.mid");
	String monthEndLabel = MessageUtil.getMessage("stock.dividend.summary.window.end");
	String otherWindowLabel = MessageUtil.getMessage("stock.dividend.summary.window.other");
	String windowBasisLabel = MessageUtil.getMessage("stock.dividend.summary.window.basis");
	String countPattern = MessageUtil.getMessage("common.count");
	LongFunction<String> windowCount = c -> MessageFormat.format(countPattern, c);
	// 월중/월말 태그가 붙은 배당이 하나라도 있으면 구분 표시(둘 다 없으면 의미 없음)
	boolean hasWindowSplit = midMonthCount > 0 || monthEndCount > 0;
	String netLabel = MessageUtil.getMessage("common.label.net");
	String grossLabel = MessageUtil.getMessage("common.label.gross");
	String dividendCountLabel = MessageUtil.getMessage("stock.activity.label.dividend");
	String previousComparisonLabel = MessageUtil.getMessage("stock.dividend.summary.previous.comparison");
	String previousPeriodLabel = MessageUtil.getMessage("stock.dividend.summary.previous.period");
	String monthlyAverageLabel = MessageUtil.getMessage("stock.dividend.summary.monthly.average");
	String changeTitleLabel = MessageUtil.getMessage("stock.dividend.change.title");
	String changeNewLabel = MessageUtil.getMessage("stock.dividend.change.new");
	String changeStoppedLabel = MessageUtil.getMessage("stock.dividend.change.stopped");
	String selectionSummaryLabel = MessageUtil.getMessage("stock.dividend.change.selection.summary");
	String selectionCountTemplate = MessageUtil.getMessage("stock.analytics.selection.count");
	String selectionClearLabel = MessageUtil.getMessage("stock.analytics.selection.clear");
	String selectionPrevLabel = MessageUtil.getMessage("stock.dividend.change.selection.previous");
	String selectionCurrentLabel = MessageUtil.getMessage("stock.dividend.change.selection.current");
	String selectionDeltaLabel = MessageUtil.getMessage("stock.dividend.change.selection.delta");
	String deductionLabel = MessageUtil.getMessage("stock.dividend.deduction");
	String deductionOtherLabel = MessageUtil.getMessage("stock.dividend.deduction.other");
	String calcNoteLabel = MessageUtil.getMessage("stock.dividend.calc.note");
	String taxableNoteLabel = MessageUtil.getMessage("stock.dividend.taxable.note");
	boolean hasChanges = hasComparison && dividendChangeContributors != null && !dividendChangeContributors.isEmpty();
}

	<%-- 전기 대비 카드가 없으면 짧은 월평균 카드에 담는다 - 첫 카드에 두면 옆 카드의 아래 절반이 비었다(2026-12-24). --%>
	!{gg.jte.Content windowSplit = @`
				<%-- 월중/월말 배당 구분(세후): 종목 태그(월중배당/월말배당) 기준. 태그 없는 종목은 기타. --%>
				@if(hasWindowSplit)
				<div class="mt-2 pt-2 border-t border-base-200 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
					<%-- 무엇으로 가르는지 밝힌다. 2026-09-12 까지 이 세 항목에는 title 도 aria-label 도 없었고
						 화면 어디에도 근거가 없었다(실측: 본문 전체에 "태그" 라는 말이 필터 드롭다운 말고는 없다).
						 "기타 N원 3건" 만 보고는 그것이 월중도 월말도 아닌 무엇인지 알 수 없다. --%>
					<span data-window-basis>@template._components.ui.infoTip(desc = windowBasisLabel)</span>
					<span class="inline-flex items-baseline gap-1">
						<span class="inline-block w-1.5 h-1.5 rounded-full bg-info"></span>
						<span class="text-base-content/60">${midMonthLabel}</span>
						<span class="font-semibold text-base-content/80 amount-value">₩${decimalFormat.format(midMonthNetAmount)}</span>
						<span class="text-base-content/60 whitespace-nowrap">${windowCount.apply(midMonthCount)}</span>
					</span>
					<span class="inline-flex items-baseline gap-1">
						<span class="inline-block w-1.5 h-1.5 rounded-full bg-secondary"></span>
						<span class="text-base-content/60">${monthEndLabel}</span>
						<span class="font-semibold text-base-content/80 amount-value">₩${decimalFormat.format(monthEndNetAmount)}</span>
						<span class="text-base-content/60 whitespace-nowrap">${windowCount.apply(monthEndCount)}</span>
					</span>
					@if(otherWindowCount > 0)
					<span class="inline-flex items-baseline gap-1">
						<span class="inline-block w-1.5 h-1.5 rounded-full bg-base-content/25"></span>
						<span class="text-base-content/60">${otherWindowLabel}</span>
						<span class="font-semibold text-base-content/80 amount-value">₩${decimalFormat.format(otherWindowNetAmount)}</span>
						<span class="text-base-content/60 whitespace-nowrap">${windowCount.apply(otherWindowCount)}</span>
					</span>
					@endif
				</div>
				@endif
	`;}

	<%-- 넓은 화면은 요약 카드 옆에 변동 요인 표 - 따로 한 줄씩이면 카드 둘은 반이 비고 표는 이름과 금액이 900px 벌어졌다(2026-12-23). --%>
	<div class="${hasChanges ? "2xl:grid 2xl:grid-cols-2 2xl:gap-x-4" : ""}">
	<%-- Row 1: Summary Cards — 전기 대비가 불가능하면 카드를 빼고 2열로 렌더한다 --%>
	<%-- 비교가 있으면 긴 첫 카드 옆에 짧은 두 카드를 쌓는다. 세 칸으로 늘어놓으면 짧은 두 카드의 아래가 159px 씩 비었다(1280px, 2026-12-23) --%>
	<div class="grid grid-cols-1 sm:grid-cols-2 gap-3 mb-4">

		<%-- Card 1: 기간 합계 (세전/세후/과세) --%>
		@template._components.card(bodyClass = "p-4", cssClass = (hasComparison ? "sm:row-span-2 " : "") + (hasChanges ? "2xl:col-span-2 2xl:row-span-1" : ""), body = @`
				<%-- 세후 배당금 / 과세 금액: 서로 다른 개념이라 동등 비중의 별도 지표로 나란히 표시 --%>
				<div class="flex flex-wrap items-start gap-x-6 gap-y-2 mb-2">
					<div class="min-w-0">
						<div class="text-xs text-base-content/60 mb-1">${periodDividendLabel}</div>
						<div class="flex items-baseline gap-1">
							<span class="text-xl font-semibold text-dividend amount-value">₩${decimalFormat.format(safeAllNet)}</span>
							<span class="text-xs text-base-content/60">${netLabel}</span>
						</div>
					</div>
					<div class="min-w-0">
						<div class="text-xs text-base-content/60 mb-1">${taxableAmountLabel}</div>
						<div class="text-xl font-semibold text-base-content/70 amount-value">₩${decimalFormat.format(safeAllTaxable)}</div>
						<div class="text-2xs leading-4 text-base-content/60">${taxableNoteLabel}</div>
					</div>
				</div>
				<div class="flex flex-wrap items-center gap-x-3 gap-y-0.5 text-xs text-base-content/60">
					<span>${grossLabel} <span class="font-medium text-base-content/70 amount-value">₩${decimalFormat.format(safeAllGross)}</span></span>
					<span>${deductionLabel} <span class="font-medium text-base-content/70 amount-value">${StockFormatUtil.displayWon(allDeduction) > 0 ? "-" : ""}₩${decimalFormat.format(allDeduction)}</span></span>
					<%-- 라벨을 붙인다. 이 수는 배당 기록 건수인데 같은 줄 왼쪽이 차감 금액이라, 라벨이 없으면
						 차감 건수로 읽힌다 - 실측 2026-09-12(올해): 이 자리가 116건이고 바로 아래 줄은
						 월중 56건 · 월말 57건 · 기타 3건 으로 모두 라벨이 있다(합이 116). 한 카드 안에서 윗줄만 비어 있었다.
						 활동 화면은 같은 수량에 이미 이 라벨을 쓴다. --%>
					<span class="ml-auto">${dividendCountLabel} ${totalItemsCountText}</span>
				</div>
				<%-- 차감 분해(항상 표시): 세전 − (세금 + 수수료·기타) = 세후. 과세 금액은 차감 항목이 아님(별도 표시). --%>
				<div class="mt-1 text-2xs leading-4 text-base-content/60 tooltip" data-tip="${calcNoteLabel}">
					${deductionLabel} = ${taxLabel} <span class="amount-value">₩${decimalFormat.format(safeAllTax)}</span>
					+ ${deductionOtherLabel} <span class="amount-value">₩${decimalFormat.format(allOtherDeduction)}</span>@template._components.ui.srExact(text = calcNoteLabel, visible = decimalFormat.format(allOtherDeduction))
				</div>
				@if(hasComparison)${windowSplit}@endif
		`)

		<%-- Card 2: 전기 대비 --%>
		@if(hasComparison)
		@template._components.card(bodyClass = "p-4", cssClass = "", body = @`
				<div class="text-xs text-base-content/60 mb-1">${previousComparisonLabel}
					@if(prevStartDate != null && prevEndDate != null)
					<span class="text-base-content/60">(<span class="whitespace-nowrap date-whole">${prevStartDate.toString()}</span> ~ <span class="whitespace-nowrap date-whole">${prevEndDate.toString()}</span>)</span>
					@endif
				</div>
				<div class="flex items-baseline gap-2 mb-1">
					<%-- 변화가 0 이면 오르내림 화살표도 손익 색도 붙이지 않는다. 전기가 0 이라 비율이 없으면 금액을 크게 적는다. --%>
					@if(!diffPct.isEmpty())<span class="text-xl font-semibold ${diffZero ? "text-base-content/60" : (diffPositive ? "text-profit" : "text-loss")}">@if(!diffZero)<span aria-hidden="true">${diffPositive ? "▲" : "▼"}</span> @endif${diffPct}%</span>@endif
					<span class="${diffPct.isEmpty() ? "text-xl font-semibold" : "text-xs"} amount-value ${diffZero ? "text-base-content/60" : (diffPositive ? "text-profit" : "text-loss")}">${diffZero ? "" : (diffPositive ? "+" : "-")}₩${decimalFormat.format(diffAmount.abs())}</span>
				</div>
				<div class="text-xs text-base-content/60">${previousPeriodLabel} <span class="amount-value">₩${decimalFormat.format(safePrevNet)}</span></div>
				<%-- 전기는 완전한 전월 · 전년 그대로 두고, 그중 오늘과 같은 날까지의 값과 그 대비 증감도 함께(사용자 결정 2026-10-29). --%>
				@if(prevToDateNetAmount != null && prevToDateEndDate != null)
				!{BigDecimal prevToDatePct = StockAmountUtil.percentOrNull(safeAllNet.subtract(prevToDateNetAmount), prevToDateNetAmount, 1);}
				<div class="text-xs text-base-content/60" data-dividend-previous-to-date>${MessageUtil.getMessage("stock.compare.previous.to.date")} (~ <span class="whitespace-nowrap date-whole">${prevToDateEndDate.toString()}</span>) <span class="amount-value">₩${decimalFormat.format(prevToDateNetAmount)}</span>@if(prevToDatePct != null) <span class="${prevToDatePct.signum() == 0 ? "" : (prevToDatePct.signum() > 0 ? "text-profit" : "text-loss")}">(${StockFormatUtil.signedPct(prevToDatePct.doubleValue(), 1)})</span>@endif</div>
				@endif
				<%-- 이번 달/올해는 아직 끝나지 않았는데 전기는 완전한 전월/전년이라, 증감률이 실제 추세와
					 반대로 읽힌다. 비교가 불공평하다는 사실만 밝힌다(수치는 그대로 둔다). --%>
				@if(currentPeriodElapsedDays > 0 && currentPeriodTotalDays > currentPeriodElapsedDays)
				<div class="text-xs text-base-content/60 mt-1">${MessageUtil.getMessage("stock.dividend.compare.period.in.progress").replace("{0}", String.valueOf(currentPeriodElapsedDays)).replace("{1}", String.valueOf(currentPeriodTotalDays))}</div>
				@endif
		`)
		@endif

		<%-- Card 3: 월평균 --%>
		@template._components.card(bodyClass = "p-4", cssClass = "", body = @`
				<div class="text-xs text-base-content/60 mb-1">${monthlyAverageLabel}</div>
				<div class="text-xl font-semibold"><span id="avgAmountDisplay" class="amount-value">-</span></div>
				<div class="text-xs text-base-content/60 mt-1" id="avgAmountDesc"></div>
				@if(!hasComparison)${windowSplit}@endif
		`)

	</div>

	<%-- 변동 요인: 전기 대비 종목별 배당 증감(왜 차이가 났는지) --%>
	@if(hasChanges)
	@template._components.card(cssClass = "mb-4 min-w-0", id = "dividendChangeCard", bodyClass = "p-4", body = @`
			<div class="flex items-baseline justify-between gap-2 mb-2">
				<h2 data-page-section="${MessageUtil.getMessage("stock.dividend.change.nav")}">${changeTitleLabel}</h2>
				@if(prevStartDate != null && prevEndDate != null)
				<span class="text-xs text-base-content/60">${previousPeriodLabel} <span class="whitespace-nowrap date-whole">${prevStartDate.toString()}</span> ~ <span class="whitespace-nowrap date-whole">${prevEndDate.toString()}</span></span>
				@endif
			</div>
			<%-- 선택 합산 패널: 수익률 랭킹(data-dividend-yield-selection-summary)과 동일한 UX --%>
			<div class="selection-reveal"><div>
			<div class="rounded-box border border-info/15 bg-info/5 px-4 py-3 mb-3"
				 data-dividend-change-summary
				 data-count-template="${selectionCountTemplate}"
				 aria-live="polite">
				<div class="flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
					<div class="flex flex-wrap items-center gap-2">
						<h3 class="text-sm font-semibold">${selectionSummaryLabel}</h3>
						<span class="badge badge-info badge-outline badge-sm" data-dividend-change-selection-count></span>
					</div>
					<button type="button" class="btn btn-xs self-start btn-outline" data-dividend-change-selection-clear>${selectionClearLabel}</button>
				</div>
				<div class="mt-3 grid gap-3 sm:grid-cols-3">
					<div class="rounded-box bg-base-100/80 px-3 py-2">
						<div class="text-xs text-base-content/60">${selectionPrevLabel}</div>
						<div class="mt-1 tabular-nums font-semibold amount-value" data-dividend-change-selection-prev>0</div>
					</div>
					<div class="rounded-box bg-base-100/80 px-3 py-2">
						<div class="text-xs text-base-content/60">${selectionCurrentLabel}</div>
						<div class="mt-1 tabular-nums font-semibold amount-value" data-dividend-change-selection-current>0</div>
					</div>
					<div class="rounded-box bg-base-100/80 px-3 py-2">
						<div class="text-xs text-base-content/60">${selectionDeltaLabel}</div>
						<div class="mt-1 tabular-nums font-semibold amount-value" data-dividend-change-selection-delta data-selection-key>0</div>
					</div>
				</div>
			</div>
			</div></div>
			<%-- 선택 가능한 행은 다른 표(수익률·자산 현황)와 같은 규칙: <tr tabindex="0" aria-selected>. <li role="button"> 은 안의 종목 링크를
			     스크린리더가 못 닿게 하고(axe nested-interactive 8건) listitem 에 button 역할도 허용되지 않는다(aria-allowed-role 8건, 실측 2026-09-09). --%>
			<%-- 좁은 폭 · 큰 글꼴에서는 표가 제 상자 안에서 가로로 스크롤한다. 상자가 없으면 표가 문서를 민다 - 실측 2026-09-17(글꼴 200%):
			     320px 에서 문서 219px, 640px 에서 표 321px, 1024px 에서 표 385px 넘쳤다(이번달 · 1년 보기, 전체 기간엔 이 표가 없다).
			     종목 이름 칸의 max-w-0 truncate 는 표 자동 폭에서는 듣지 않는다(칸의 max-width 는 무시된다) - 이름은 줄지 않고 한 줄로 남는다. --%>
			<div class="overflow-x-auto" data-dividend-change-table-scroll>
			<table class="table data-table w-full" aria-label="${changeTitleLabel}">
				<tbody>
				@for(int ci = 0; ci < Math.min(dividendChangeContributors.size(), 8); ci++)
					!{
						DividendChange ch = dividendChangeContributors.get(ci);
						boolean up = ch.delta().signum() > 0;
						boolean isNew = ch.previousNet().signum() == 0 && ch.currentNet().signum() != 0;
						boolean stopped = ch.currentNet().signum() == 0 && ch.previousNet().signum() != 0;
					}
					<tr class="cursor-pointer hover:bg-base-200 transition-colors duration-300 hover:duration-75"
						data-dividend-change-row
						tabindex="0"
						aria-selected="false"
						data-row-select="${MessageUtil.getMessage("stock.table.row.select")}"
						data-prev="${ch.previousNet().toPlainString()}"
						data-current="${ch.currentNet().toPlainString()}"
						data-delta="${ch.delta().toPlainString()}">
						<th scope="row" class="w-full max-w-0"><span class="flex items-center gap-x-1 max-sm:flex-wrap"><span class="min-w-0 tooltip" data-tip="${ch.stockName()}"><span class="block truncate max-sm:whitespace-normal">@if(ch.stockItemId() != null)<a href="${StockDetailLinkUtil.item(ch.stockItemId().toString())}" class="link link-hover">${ch.stockName()}</a>@else${ch.stockName()}@endif</span></span>
							@if(isNew)
							<span class="badge shrink-0 badge-sm badge-outline">${changeNewLabel}</span>
							@elseif(stopped)
							<span class="badge shrink-0 badge-sm badge-outline">${changeStoppedLabel}</span>
							@endif
						</span></th>
						<td class="hidden sm:table-cell text-right text-xs text-base-content/60 amount-value whitespace-nowrap">₩${decimalFormat.format(ch.previousNet())} → ₩${decimalFormat.format(ch.currentNet())}</td>
						<td class="w-28 text-right font-semibold amount-value whitespace-nowrap ${StockFormatUtil.amountTone(ch.delta())}">${ch.delta().signum() == 0 ? "" : (up ? "+" : "-")}₩${decimalFormat.format(ch.delta().abs())}</td>
					</tr>
				@endfor
				</tbody>
			</table>
			</div>
			@if(dividendChangeContributors.size() > 8)
			<div class="text-xs text-base-content/60 mt-2">${StockViewSupport.msg("stock.asset.growth.contribution.others", String.valueOf(dividendChangeContributors.size() - 8))}</div>
			@endif
			<script nonce="${CspNonceHolder.getNonce()}">
			(function() {
				<%-- 변동 요인 행 선택 합산 — 수익률 랭킹의 선택 방식(행 클릭 토글 + 상단 요약 + 선택 해제)과 동일. --%>
				<%-- 행 결합 · 금액 넣기는 stockLayout 이 먼저 싣는 /js/stock/rowSelection.js(실현손익 표와 같은 것 - 2026-10-22 에 모았다). --%>
				var RS = window.StockRowSelection;
				var card = document.getElementById('dividendChangeCard');
				if (!RS || !card || card.dataset.selectionInitialized === 'true') return;
				card.dataset.selectionInitialized = 'true';
				var summary = card.querySelector('[data-dividend-change-summary]');
				function update() {
					if (!summary) return;
					var selected = card.querySelectorAll('[data-dividend-change-row][aria-selected="true"]');
					var reveal = summary.closest('.selection-reveal');
					if (reveal) reveal.classList.toggle('is-open', selected.length > 0);
					if (selected.length === 0) return;
					var prev = 0, current = 0, delta = 0;
					for (var i = 0; i < selected.length; i++) {
						prev += Number(selected[i].dataset.prev || '0');
						current += Number(selected[i].dataset.current || '0');
						delta += Number(selected[i].dataset.delta || '0');
					}
					var countEl = summary.querySelector('[data-dividend-change-selection-count]');
					if (countEl) countEl.textContent = (summary.dataset.countTemplate || '{0}').replace('{0}', selected.length);
					RS.putAmount(summary, '[data-dividend-change-selection-prev]', prev, false);
					RS.putAmount(summary, '[data-dividend-change-selection-current]', current, false);
					RS.putAmount(summary, '[data-dividend-change-selection-delta]', delta, true);
				}
				RS.bind(card, '[data-dividend-change-row]', '[data-dividend-change-selection-clear]', update);
			})();
			</script>
	`)
	@endif
	</div>
