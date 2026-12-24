@import io.github.luversof.boot.context.support.MessageUtil
@import java.text.MessageFormat


!{
	String inputsTitle = MessageUtil.getMessage("stock.simulator.compound.section.inputs.title");
	String inputsDescription = MessageUtil.getMessage("stock.simulator.compound.section.inputs.desc");
	String quickAddSmallLabel = MessageUtil.getMessage("stock.simulator.compound.quickadd.small");
	String quickAddLargeLabel = MessageUtil.getMessage("stock.simulator.compound.quickadd.large");
	// 증감 버튼은 필드마다 같은 글자(+100만·+1,000만·0)를 쓴다 - 실측 2026-09-12(접근성 트리): 여섯 버튼이
	// 세 이름을 두 번씩 나눠 가져 어느 칸을 건드리는지 알 수 없었다. 눈으로는 바로 위 칸을 보면 알지만 이름만 듣는 쪽은 모른다.
	String quickAddAriaPattern = MessageUtil.getMessage("stock.simulator.compound.quickadd.add.aria");
	String quickResetAriaPattern = MessageUtil.getMessage("stock.simulator.compound.quickadd.reset.aria");
	String initialLabel = MessageUtil.getMessage("stock.simulator.compound.field.initial");
	String contributionLabel = MessageUtil.getMessage("stock.simulator.compound.field.contribution");
	String frequencyLabel = MessageUtil.getMessage("stock.simulator.compound.field.frequency");
	String frequencyYearlyLabel = MessageUtil.getMessage("stock.simulator.compound.frequency.yearly");
	String frequencyMonthlyLabel = MessageUtil.getMessage("stock.simulator.compound.frequency.monthly");
	String monthlyNote = MessageUtil.getMessage("stock.simulator.compound.monthly.note");
	String effectiveRateTemplate = MessageUtil.getMessage("stock.simulator.compound.effective.rate");
	String timingLabel = MessageUtil.getMessage("stock.simulator.compound.field.timing");
	String timingBeginLabel = MessageUtil.getMessage("stock.simulator.compound.timing.begin");
	String timingEndLabel = MessageUtil.getMessage("stock.simulator.compound.timing.end");
	String rateLabel = MessageUtil.getMessage("stock.simulator.compound.field.rate");
	String yearsLabel = MessageUtil.getMessage("stock.simulator.compound.field.years");
	String summaryFinalLabel = MessageUtil.getMessage("stock.simulator.compound.summary.final");
	String summaryPrincipalLabel = MessageUtil.getMessage("stock.simulator.compound.summary.principal");
	String summaryProfitLabel = MessageUtil.getMessage("stock.simulator.compound.summary.profit");
	String summaryReturnLabel = MessageUtil.getMessage("stock.simulator.compound.summary.return");
	String chartTitle = MessageUtil.getMessage("stock.simulator.compound.chart.title");
	String chartDescription = MessageUtil.getMessage("stock.simulator.compound.chart.desc");
	String seriesPrincipalLabel = MessageUtil.getMessage("stock.simulator.compound.series.principal");
	String seriesProfitLabel = MessageUtil.getMessage("stock.simulator.compound.series.profit");
	String yearlyTitle = MessageUtil.getMessage("stock.simulator.compound.section.yearly.title");
	String yearlyDescription = MessageUtil.getMessage("stock.simulator.compound.section.yearly.desc");
	String yearHeader = MessageUtil.getMessage("stock.simulator.table.header.year");
	String contributionHeader = MessageUtil.getMessage("stock.simulator.compound.table.contribution");
	String principalHeader = MessageUtil.getMessage("stock.simulator.compound.table.principal");
	String interestHeader = MessageUtil.getMessage("stock.simulator.compound.table.interest");
	String balanceHeader = MessageUtil.getMessage("stock.simulator.compound.table.balance");
	String ratioHeader = MessageUtil.getMessage("stock.simulator.compound.table.ratio");
	// 연말 자산이 0 이하인 해는 원금/수익 비율이 성립하지 않는다. 그때 대시만 남기면
	// 낭독기에는 하이픈 하나로만 간다 - 까닭을 함께 내려 준다.
	String ratioNoneLabel = MessageUtil.getMessage("stock.simulator.compound.table.ratio.none");
}

<div id="stockCompoundSimulator" class="grid gap-6 grid-cols-[minmax(0,1fr)] xl:grid-cols-[24rem_minmax(0,1fr)]" data-series-principal="${seriesPrincipalLabel}" data-series-profit="${seriesProfitLabel}" data-ratio-none="${ratioNoneLabel}" data-year-title="${MessageUtil.getMessage("stock.simulator.chart.year.title")}" data-years-short="${MessageUtil.getMessage("stock.simulator.years.short")}">
	<%-- 결과 옆에서 입력 카드가 화면을 따라온다. 연도별 상세까지 내려가서도 값을 바꿔 볼 수 있고, 카드가 표 끝까지 늘어나 비지 않는다(2026-12-23) --%>
	@template._components.card(bodyClass = "gap-4", cssClass = "xl:sticky xl:self-start xl:top-[calc(var(--site-header-height,4.4375rem)+1rem)]", body = @`
			<div class="flex flex-col gap-2">
				<div class="space-y-2">
					<h2 class="card-title">${inputsTitle}</h2>
					<p class="text-sm leading-6 text-base-content/60">${inputsDescription}</p>
				</div>
				<%-- 저장 안내는 위 머리 상자에만 둔다(2026-10-01, 같은 문장이 한 화면에 두 번이었다). --%>
			</div>
			<%-- 우측 결과 영역과 높이 균형을 맞추기 위해 md 이상에서 2열 배치 --%>
			<form id="stockCompoundForm" class="grid gap-4 min-[480px]:grid-cols-2">
				<label class="form-control">
					<div class="label"><span class="label-text font-medium">${initialLabel}</span></div>
					@template._components.ui.moneyInput(name = "initial", value = "0", id = "stockCompoundInitial", label = initialLabel, min = "0")
					<%-- 0 개수를 세지 않도록 만원 단위 증감 버튼 제공 (클릭 시 즉시 재계산) --%>
					<div class="mt-1 flex flex-wrap gap-1">
						<button type="button" class="btn btn-xs btn-outline" aria-label="${MessageFormat.format(quickAddAriaPattern, initialLabel, quickAddSmallLabel)}" data-amount-add-target="stockCompoundInitial" data-amount-add="1000000">${quickAddSmallLabel}</button>
						<button type="button" class="btn btn-xs btn-outline" aria-label="${MessageFormat.format(quickAddAriaPattern, initialLabel, quickAddLargeLabel)}" data-amount-add-target="stockCompoundInitial" data-amount-add="10000000">${quickAddLargeLabel}</button>
						<button type="button" class="btn btn-xs btn-outline" aria-label="${MessageFormat.format(quickResetAriaPattern, initialLabel)}" data-amount-add-target="stockCompoundInitial" data-amount-add="0">0</button>
					</div>
				</label>
				<label class="form-control">
					<div class="label"><span class="label-text font-medium">${contributionLabel}</span></div>
					@template._components.ui.moneyInput(name = "contribution", value = "20000000", id = "stockCompoundContribution", label = contributionLabel, min = "0")
					<div class="mt-1 flex flex-wrap gap-1">
						<button type="button" class="btn btn-xs btn-outline" aria-label="${MessageFormat.format(quickAddAriaPattern, contributionLabel, quickAddSmallLabel)}" data-amount-add-target="stockCompoundContribution" data-amount-add="1000000">${quickAddSmallLabel}</button>
						<button type="button" class="btn btn-xs btn-outline" aria-label="${MessageFormat.format(quickAddAriaPattern, contributionLabel, quickAddLargeLabel)}" data-amount-add-target="stockCompoundContribution" data-amount-add="10000000">${quickAddLargeLabel}</button>
						<button type="button" class="btn btn-xs btn-outline" aria-label="${MessageFormat.format(quickResetAriaPattern, contributionLabel)}" data-amount-add-target="stockCompoundContribution" data-amount-add="0">0</button>
					</div>
				</label>
				<label class="form-control">
					<div class="label"><span class="label-text font-medium">${frequencyLabel}</span></div>
					<select id="stockCompoundFrequency" name="frequency" class="select select-bordered w-full select-sm">
						<option value="yearly" selected>${frequencyYearlyLabel}</option>
						<option value="monthly">${frequencyMonthlyLabel}</option>
					</select>
				</label>
				<%-- 연/12 로 나눈다는 사실만으로는 그 결과를 알 수 없다. 입력 연 12%는 월복리로 실효 연 12.68%가 되고,
				     20년이면 최종 자산이 실효 12% 가정보다 8.6% 커진다(실측 2026-09-11). 그 수치를 함께 적는다. --%>
				<p id="stockCompoundMonthlyNote" class="hidden text-xs leading-5 text-base-content/60 min-[480px]:col-span-2">${monthlyNote}
					<span data-compound-effective data-template="${effectiveRateTemplate}"></span></p>
				<label class="form-control">
					<div class="label"><span class="label-text font-medium">${timingLabel}</span></div>
					<select id="stockCompoundTiming" name="timing" class="select select-bordered w-full select-sm">
						<option value="begin" selected>${timingBeginLabel}</option>
						<option value="end">${timingEndLabel}</option>
					</select>
				</label>
				<label class="form-control">
					<div class="label"><span class="label-text font-medium">${rateLabel}</span></div>
					<input id="stockCompoundRatePct" name="ratePct" type="number" min="-100" max="200" step="0.1" value="8" class="input input-bordered w-full input-sm" />
				</label>
				<label class="form-control">
					<div class="label"><span class="label-text font-medium">${yearsLabel}</span></div>
					<input id="stockCompoundYears" name="years" type="number" min="1" max="100" step="1" value="3" class="input input-bordered w-full input-sm" />
				</label>
			</form>
	`)

	<%-- 결과 카드 열 수는 화면 폭이 아니라 결과 자리 폭으로 정한다(2026-09-30). 1280px 에서는 입력 폼 옆이라 자리가 616px 인데
	     xl:grid-cols-4 가 네 칸으로 나눠 카드 안이 92px - "70,122,/240" 처럼 금액이 갈렸다(실측). 네 칸은 자리가 896px(@4xl) 넘을 때만:
	     1440px(776px) 에서도 네 칸이면 132px 로 11 글자까지라 30 년 복리의 "1,234,567,890" 은 또 갈린다. --%>
	<div class="space-y-6 @container">
		<div class="grid gap-4 @lg:grid-cols-2 @4xl:grid-cols-4">
			@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
					<div class="text-xs font-semibold text-base-content/60">${summaryFinalLabel}</div>
					<div id="stockCompoundFinalValue" class="text-xl font-semibold tabular-nums amount-value">-</div>
			`)
			@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
					<div class="text-xs font-semibold text-base-content/60">${summaryPrincipalLabel}</div>
					<div id="stockCompoundTotalPrincipal" class="text-xl font-semibold tabular-nums amount-value">-</div>
			`)
			@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
					<div class="text-xs font-semibold text-base-content/60">${summaryProfitLabel}</div>
					<div id="stockCompoundTotalProfit" class="text-xl font-semibold tabular-nums amount-value text-profit">-</div>
			`)
			@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
					<div class="text-xs font-semibold text-base-content/60">${summaryReturnLabel}</div>
					<div id="stockCompoundTotalReturn" class="text-xl font-semibold tabular-nums text-profit">-</div>
			`)
		</div>

		@template._components.card(bodyClass = "gap-4", cssClass = "", body = @`
				<div class="space-y-2">
					<h2 class="card-title">${chartTitle}</h2>
					<p class="text-sm leading-6 text-base-content/60">${chartDescription}</p>
				</div>
				<div id="stockCompoundRatio" class="space-y-1">
					<div class="flex h-3 w-full overflow-hidden rounded-full bg-base-200">
						<div id="stockCompoundRatioPrincipalBar" class="h-3" style="background: var(--color-compound-principal)"></div>
						<div id="stockCompoundRatioProfitBar" class="h-3" style="background: var(--color-compound-profit)"></div>
					</div>
					<div class="flex flex-wrap justify-between gap-x-3 text-xs text-base-content/60">
						<span><span class="mr-1 inline-block h-2 w-2 rounded-full" style="background: var(--color-compound-principal)"></span>${seriesPrincipalLabel} <span id="stockCompoundRatioPrincipalPct" class="tabular-nums font-semibold"></span></span>
						<span><span class="mr-1 inline-block h-2 w-2 rounded-full" style="background: var(--color-compound-profit)"></span>${seriesProfitLabel} <span id="stockCompoundRatioProfitPct" class="tabular-nums font-semibold"></span></span>
					</div>
				</div>
				<div class="chart-box h-80 w-full">
					<canvas id="stockCompoundGrowthChart" role="img" aria-label="${chartTitle}" class="amount-chart"></canvas>
				</div>
		`)

		@template._components.card(bodyClass = "gap-4", cssClass = "", body = @`
				<div class="space-y-2">
					<h2 class="card-title">${yearlyTitle}</h2>
					<p class="text-sm leading-6 text-base-content/60">${yearlyDescription}</p>
				</div>
				<div class="overflow-x-auto">
					<table class="table data-table" aria-label="${yearlyTitle}">
						<thead>
							<tr>
								<th scope="col" data-keep-words>${yearHeader}</th>
								<%-- 결과(연말 자산)를 연도 바로 옆에 둔다 - 다섯째 열이면 휴대폰에서 화면 밖이었다. 칸 순서는 compoundSimulator.ts renderTable 과 같다. --%>
								<th scope="col" class="text-right">${balanceHeader}</th>
								<th scope="col" class="text-right">${principalHeader}</th>
								@template._components.ui.numberHeader(label = interestHeader, tip = MessageUtil.getMessage("stock.simulator.compound.table.interest.tip"))
								<th scope="col" class="text-right">${contributionHeader}</th>
								@template._components.ui.numberHeader(label = ratioHeader, tip = MessageUtil.getMessage("stock.simulator.compound.table.ratio.tip"))
							</tr>
						</thead>
						<tbody id="stockCompoundYearlyTableBody"></tbody>
					</table>
				</div>
		`)
	</div>
</div>
