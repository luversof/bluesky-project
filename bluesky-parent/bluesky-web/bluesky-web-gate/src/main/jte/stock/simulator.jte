@import net.luversof.web.gate.util.CspNonceHolder
@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
@import java.util.Map
@import net.luversof.web.gate.stock.domain.StockItem
@import net.luversof.web.gate.stock.dto.request.MonthlyDividendSnapshotUpsertRequest
@import net.luversof.web.gate.stock.dto.response.MonthlyDividendSnapshotResponse
@import net.luversof.web.gate.stock.dto.view.MonthlyDividendSimulatorSummaryView
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.time.LocalDate
@import java.util.UUID
@import net.luversof.web.gate.stock.dto.view.RecordDateBuyByView
@import net.luversof.web.gate.stock.service.MonthlyContributionPickSupport
@import net.luversof.web.gate.stock.service.MonthlyDividendGoalCalculator
@import net.luversof.web.gate.stock.service.MonthlyDividendReferenceSupport
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param String simulatorTab = "sustainability"
@param String simulatorTabHrefSustainability = "/stock/simulator?tab=sustainability"
@param String simulatorTabHrefRetirement = "/stock/simulator?tab=retirement"
@param net.luversof.web.gate.stock.service.RetirementPlanSupport.View retirementPlan = null
@param String retirementResult = ""
@param String simulatorTabHrefMonthlyDividend = "/stock/simulator?tab=monthly-dividend"
@param String simulatorTabHrefCompound = "/stock/simulator?tab=compound"
@param List<MonthlyDividendSnapshotResponse> monthlyDividendRows = List.of()
@param List<MonthlyContributionPickSupport.ContributionPick> monthlyContributionPicks = List.of()
@param Map<UUID, Integer> monthlyDividendCurrentQuantities = Map.of()
@param Map<UUID, BigDecimal> monthlyDividendCurrentAverageBuyPrices = Map.of()
@param LocalDate monthlyDividendPriceBasisDate = null

@param String monthlyDividendPriceBasisIntradayTime = null
@param boolean monthlyDividendCurrentHoldingsUnavailable = false
<%-- 스냅샷 이후 원장 수량이 바뀐 종목 수와 현재 수량 기준 합계. 조각이 경고로 띄운다.
     컨트롤러는 늘 모델에 넣고 있었는데 이 화면이 조각에 넘기지 않아, 조각이 기본값 0 을 써서
     경고가 한 번도 렌더되지 않았다(같은 경고가 배당 캘린더에서는 정상 동작했다). --%>
@param long monthlyDividendStaleQuantityCount = 0L
@param BigDecimal monthlyDividendCurrentQuantityTotal = BigDecimal.ZERO
@param Map<UUID, BigDecimal> monthlyDividendReferenceTaxableRatios = Map.of()
@param Map<UUID, MonthlyDividendReferenceSupport.TaxableRatioBasis> monthlyDividendTaxableRatioBasis = Map.of()
@param BigDecimal monthlyDividendReferenceTaxableTotal = null
@param int monthlyDividendReferenceTaxableStaleCount = 0
@param MonthlyDividendSimulatorSummaryView monthlyDividendSummary = null
@param List<StockItem> stockItems = List.of()
@param MonthlyDividendSnapshotUpsertRequest monthlyDividendForm = null
@param String monthlyDividendErrorMessage = ""
@param String monthlyDividendResult = ""
@param Integer monthlyDividendSavedCount = null
@param String monthlyDividendSort = "display-order"
@param String monthlyDividendDirection = "asc"
@param String monthlyDividendKeyword = ""
@param BigDecimal monthlyDividendMinAnnualYield = null
@param boolean monthlyDividendPositiveOnly = false
@param String monthlyDividendPayoutWindowFilter = ""
@param Map<String, Integer> monthlyDividendPayoutWindowCounts = Map.of()
@param String monthlyDividendAccountFilter = ""
@param boolean monthlyDividendSlotFilterUnavailable = false
@param boolean monthlyDividendHasSavedRows = false
@param Map<String, Integer> monthlyDividendProfileDisplayOrders = Map.of()
@param Map<String, String> monthlyDividendPayoutWindowBySymbol = Map.of()
@param List<RecordDateBuyByView> monthlyDividendBuyBy = List.of()
@param MonthlyDividendGoalCalculator.Basis monthlyDividendGoalBasis = null
@param MonthlyDividendGoalCalculator.Goal monthlyDividendGoal = null
@param BigDecimal monthlyDividendGoalMonthly = null
@param BigDecimal monthlyDividendGoalContribution = null
@param List<String> monthlyDividendProfileOrderedSymbols = List.of()
@param boolean monthlyDividendReorderEnabled = false

!{
	boolean monthlyDividendTab = "monthly-dividend".equals(simulatorTab);
	boolean compoundTab = "compound".equals(simulatorTab);
	boolean retirementTab = "retirement".equals(simulatorTab);
	boolean sustainabilityTab = !monthlyDividendTab && !compoundTab && !retirementTab;
	// 탭별 헤더 문구는 탭당 한 블록에서 일괄 할당한다 (탭 추가 시 블록 하나만 추가)
	String pageTitle;
	String description;
	String storageNote;
	String toolTitle;
	String toolDescription;
	if (compoundTab) {
		pageTitle = MessageUtil.getMessage("stock.page.simulator.compound.title");
		description = MessageUtil.getMessage("stock.simulator.compound.description");
		storageNote = MessageUtil.getMessage("stock.simulator.compound.storage.note");
		toolTitle = MessageUtil.getMessage("stock.simulator.compound.tool.title");
		toolDescription = MessageUtil.getMessage("stock.simulator.compound.tool.desc");
	} else if (retirementTab) {
		pageTitle = MessageUtil.getMessage("stock.page.simulator.retirement.title");
		description = MessageUtil.getMessage("stock.simulator.retirement.description");
		storageNote = MessageUtil.getMessage("stock.simulator.retirement.storage.note");
		toolTitle = MessageUtil.getMessage("stock.simulator.retirement.tool.title");
		toolDescription = MessageUtil.getMessage("stock.simulator.retirement.tool.desc");
	} else if (monthlyDividendTab) {
		// 2026-09-12 까지 이 분기가 지속가능성 제목을 그대로 썼다 - 월배당 탭인데 화면 제목과 브라우저 탭이
		// 모두 "지속가능성 시뮬레이터" 였다(적립식 복리 탭은 자기 제목을 갖고 있었다).
		pageTitle = MessageUtil.getMessage("stock.page.simulator.monthly.title");
		description = MessageUtil.getMessage("stock.simulator.monthly.description");
		// 기준 데이터를 관리하는 곳(관리 > 월배당 기준 데이터)의 이름은 메뉴 · 탭 문구에서 받는다 - 예전에는 "배당 메뉴" 로 박혀 있어 관리로 옮긴 뒤 틀린 안내가 됐다(2026-10-01).
		storageNote = StockViewSupport.msg("stock.simulator.monthly.storage.note", MessageUtil.getMessage("layout.menu.stock.admin"), MessageUtil.getMessage("stock.page.dividend.tab.monthly.reference"));
		toolTitle = MessageUtil.getMessage("stock.simulator.monthly.tool.title");
		toolDescription = MessageUtil.getMessage("stock.simulator.monthly.tool.desc");
	} else {
		pageTitle = MessageUtil.getMessage("stock.page.simulator.title");
		description = MessageUtil.getMessage("stock.simulator.description");
		storageNote = MessageUtil.getMessage("stock.simulator.local.storage.note");
		toolTitle = MessageUtil.getMessage("stock.simulator.tool.dividend.title");
		toolDescription = MessageUtil.getMessage("stock.simulator.tool.dividend.desc");
	}
	String sustainabilityTabLabel = MessageUtil.getMessage("stock.simulator.tab.sustainability");
	String retirementTabLabel = MessageUtil.getMessage("stock.simulator.tab.retirement");
	String monthlyDividendTabLabel = MessageUtil.getMessage("stock.simulator.tab.monthly.dividend");
	String compoundTabLabel = MessageUtil.getMessage("stock.simulator.tab.compound");
	String scenariosTitle = MessageUtil.getMessage("stock.simulator.section.scenarios.title");
	String scenariosDescription = MessageUtil.getMessage("stock.simulator.section.scenarios.desc");
	String addScenario = MessageUtil.getMessage("stock.simulator.button.add");
	String duplicateScenario = MessageUtil.getMessage("stock.simulator.button.duplicate");
	String deleteScenario = MessageUtil.getMessage("stock.simulator.button.delete");
	String resetStorage = MessageUtil.getMessage("stock.simulator.button.reset");
	String inputsTitle = MessageUtil.getMessage("stock.simulator.section.inputs.title");
	String inputsDescription = MessageUtil.getMessage("stock.simulator.section.inputs.desc");
	String chartTitle = MessageUtil.getMessage("stock.simulator.section.chart.title");
	String chartDescription = MessageUtil.getMessage("stock.simulator.section.chart.desc");
	String cashFlowTitle = MessageUtil.getMessage("stock.simulator.section.cashflow.title");
	String cashFlowDescription = MessageUtil.getMessage("stock.simulator.section.cashflow.desc");
	String assetTitle = MessageUtil.getMessage("stock.simulator.section.asset.title");
	String assetDescription = MessageUtil.getMessage("stock.simulator.section.asset.desc");
	String compareTitle = MessageUtil.getMessage("stock.simulator.section.compare.title");
	String compareDescription = MessageUtil.getMessage("stock.simulator.section.compare.desc");
	String assumptionsTitle = MessageUtil.getMessage("stock.simulator.section.assumptions.title");
	String yearlyTitle = MessageUtil.getMessage("stock.simulator.section.yearly.title");
	String yearlyDescription = MessageUtil.getMessage("stock.simulator.section.yearly.desc");
	String activeSimulatorTabClass = "tab tab-lg flex-1 font-semibold tab-active !bg-primary !text-primary-content shadow-sm";
	String inactiveSimulatorTabClass = "tab tab-lg flex-1 text-base-content/60 hover:text-base-content";
}

@template._layout.stockLayout(
	pageTitle = pageTitle,
	ctx = ctx,
	contentStock = @`
		<div id="stockSimulatorApp" class="space-y-6">
			@if(sustainabilityTab)
				<script nonce="${CspNonceHolder.getNonce()}">
					window.stockSimulatorI18n = {
						defaultScenarioName: '${MessageUtil.getMessage("stock.simulator.default.scenario.name")}',
						activeScenario: '${MessageUtil.getMessage("stock.simulator.state.active")}',
						localOnly: '${MessageUtil.getMessage("stock.simulator.state.local.only")}',
						fieldPrincipal: '${MessageUtil.getMessage("stock.simulator.field.principal")}',
						fieldCurrentPrice: '${MessageUtil.getMessage("stock.simulator.field.current.price")}',
						fieldAnnualPriceGrowth: '${MessageUtil.getMessage("stock.simulator.field.annual.price.growth")}',
						fieldDividendYield: '${MessageUtil.getMessage("stock.simulator.field.dividend.yield")}',
						fieldAnnualDividendGrowth: '${MessageUtil.getMessage("stock.simulator.field.annual.dividend.growth")}',
						fieldAnnualSpending: '${MessageUtil.getMessage("stock.simulator.field.annual.spending")}',
						fieldAnnualSpendingGrowth: '${MessageUtil.getMessage("stock.simulator.field.annual.spending.growth")}',
						reinvestOn: '${MessageUtil.getMessage("stock.simulator.state.reinvest.on")}',
						reinvestOff: '${MessageUtil.getMessage("stock.simulator.state.reinvest.off")}',
						emptyScenario: '${MessageUtil.getMessage("stock.simulator.empty.no.scenario")}',
						emptyTable: '${MessageUtil.getMessage("stock.simulator.empty.no.table")}',
						emptyMonthlyTable: '${MessageUtil.getMessage("stock.simulator.empty.no.monthly.table")}',
						deleteConfirm: '${MessageUtil.getMessage("stock.simulator.dialog.delete.confirm")}',
						maxScenarios: '${MessageUtil.getMessage("stock.simulator.alert.max.scenarios")}',
						yearlyToggleOpen: '${MessageUtil.getMessage("stock.simulator.toggle.open.monthly")}',
						yearlyToggleClose: '${MessageUtil.getMessage("stock.simulator.toggle.close.monthly")}',
						yearlyToggleOpenNamed: '${MessageUtil.getMessage("stock.simulator.toggle.open.monthly.named")}',
						yearlyToggleCloseNamed: '${MessageUtil.getMessage("stock.simulator.toggle.close.monthly.named")}',
						monthlyDetailsTitle: '${MessageUtil.getMessage("stock.simulator.monthly.details.title")}',
						tableHeaderMonth: '${MessageUtil.getMessage("stock.simulator.table.header.month")}',
						tableHeaderSpendingCoverage: '${MessageUtil.getMessage("stock.simulator.metric.spending.coverage")}',
						tableHeaderYearEndPrice: '${MessageUtil.getMessage("stock.simulator.table.header.year.end.price")}',
						tableHeaderMonthlyDividend: '${MessageUtil.getMessage("stock.simulator.table.header.monthly.dividend")}',
						tableHeaderMonthlySpending: '${MessageUtil.getMessage("stock.simulator.table.header.monthly.spending")}',
						tableHeaderMonthlyGap: '${MessageUtil.getMessage("stock.simulator.table.header.monthly.gap")}',
						tableHeaderSoldShares: '${MessageUtil.getMessage("stock.simulator.metric.sold.shares")}',
						tableHeaderReinvestedShares: '${MessageUtil.getMessage("stock.simulator.table.header.reinvested.shares")}',
						tableHeaderMonthEndPrice: '${MessageUtil.getMessage("stock.simulator.table.header.month.end.price")}',
						tableHeaderMonthEndShares: '${MessageUtil.getMessage("stock.simulator.table.header.month.end.shares")}',
						tableHeaderMonthEndCashReserve: '${MessageUtil.getMessage("stock.simulator.table.header.month.end.cash.reserve")}',
						tableHeaderMonthEndMarketValue: '${MessageUtil.getMessage("stock.simulator.table.header.month.end.market.value")}',
						tableHeaderMonthEndTotalWealth: '${MessageUtil.getMessage("stock.simulator.table.header.month.end.total.wealth")}',
						yearlyDetailGuide: '${MessageUtil.getMessage("stock.simulator.yearly.detail.guide")}',
						compareBestChoice: '${MessageUtil.getMessage("stock.simulator.compare.best.choice")}',
						summarySustainablePeriod: '${MessageUtil.getMessage("stock.simulator.summary.sustainable.period")}',
						summaryFinalWealth: '${MessageUtil.getMessage("stock.simulator.summary.final.wealth")}',
						summaryDepletionYear: '${MessageUtil.getMessage("stock.simulator.summary.depletion.year")}',
						summaryNotDepleted: '${MessageUtil.getMessage("stock.simulator.summary.not.depleted")}',
						summaryDeficitStart: '${MessageUtil.getMessage("stock.simulator.summary.deficit.start")}',
						summaryNoDeficit: '${MessageUtil.getMessage("stock.simulator.summary.no.deficit")}',
						summaryWealthDeclineStart: '${MessageUtil.getMessage("stock.simulator.summary.wealth.decline.start")}',
						summaryNoWealthDecline: '${MessageUtil.getMessage("stock.simulator.summary.no.wealth.decline")}',
						summaryCapitalDrawdownStart: '${MessageUtil.getMessage("stock.simulator.summary.capital.drawdown.start")}',
						summaryNoPrincipalDrawdown: '${MessageUtil.getMessage("stock.simulator.summary.no.capital.drawdown")}',
						summaryYearsLater: '${MessageUtil.getMessage("stock.simulator.summary.years.later")}',
						summaryYearsOrMore: '${MessageUtil.getMessage("stock.simulator.summary.years.or.more")}',
						summaryWithinHorizon: '${MessageUtil.getMessage("stock.simulator.summary.within.horizon")}',
						summaryOverflowYear: '${MessageUtil.getMessage("stock.simulator.summary.overflow.year")}',
						summaryLatestCoverage: '${MessageUtil.getMessage("stock.simulator.summary.latest.coverage")}',
						summaryNoSpending: '${MessageUtil.getMessage("stock.simulator.summary.no.spending")}',
						yearsShort: '${MessageUtil.getMessage("stock.simulator.years.short")}',
						scenarioCopyName: '${MessageUtil.getMessage("stock.simulator.scenario.copy.name")}',
						seriesAnnualDividend: '${MessageUtil.getMessage("stock.simulator.table.header.annual.dividend")}',
						seriesAnnualSpending: '${MessageUtil.getMessage("stock.simulator.table.header.annual.spending")}',
						seriesAnnualGap: '${MessageUtil.getMessage("stock.simulator.metric.annual.gap")}',
						seriesTotalWealth: '${MessageUtil.getMessage("stock.simulator.table.header.total.wealth")}',
						seriesMarketValue: '${MessageUtil.getMessage("stock.simulator.table.header.market.value")}',
						seriesCashReserve: '${MessageUtil.getMessage("stock.simulator.metric.cash.reserve")}',
						chartAxisYear: '${MessageUtil.getMessage("stock.simulator.chart.axis.year")}',
						chartYearTitle: '${MessageUtil.getMessage("stock.simulator.chart.year.title")}',
						timelinePhaseStable: '${MessageUtil.getMessage("stock.simulator.timeline.phase.stable")}',
						timelinePhaseDeficit: '${MessageUtil.getMessage("stock.simulator.timeline.phase.deficit")}',
						timelinePhaseWealthDecline: '${MessageUtil.getMessage("stock.simulator.timeline.phase.wealth.decline")}',
						timelinePhaseDrawdown: '${MessageUtil.getMessage("stock.simulator.timeline.phase.drawdown")}',
						timelinePhaseDepleted: '${MessageUtil.getMessage("stock.simulator.timeline.phase.depleted")}'
					};
				</script>
			@endif

			@template._components.card(cssClass = "", bodyClass = "p-0 block", body = @`
				<div class="flex flex-col gap-6 px-6 py-6 lg:flex-row lg:items-end lg:justify-between">
					<div class="space-y-3">
						<div class="badge badge-primary badge-outline h-auto min-h-6 whitespace-normal py-0.5 text-center badge-sm">${toolTitle}</div>
						<h1 class="text-3xl font-semibold tracking-tight">${pageTitle}</h1>
						<p class="max-w-3xl text-sm leading-6 text-base-content/70">${description}</p>
					</div>
					<div class="max-w-sm rounded-field border border-primary/20 bg-primary/5 px-4 py-4 text-sm leading-6 text-base-content/70">
						<p class="font-semibold text-base-content">${toolDescription}</p>
						<p class="mt-2">${storageNote}</p>
					</div>
				</div>
			`)

			<%-- 이 탭들은 주소를 바꾸는 링크다(역할은 tab 이 아니라 링크). 지금 어느 탭인지 시각 스타일로만
			     알렸다 - 실측 2026-09-12: role/aria-selected/aria-current 가 모두 없어 낭독기에는 링크 셋으로만
			     들렸다. 링크형 탭의 표준 표식인 aria-current="page" 를 단다. --%>
			<%-- id: 월배당 비교표가 구역만 바꿔 끼울 때 탭 링크(지금 조건을 싣는다)도 함께 바꾼다(hx-select-oob, 2026-10-13). --%>
			<div class="tabs tabs-scroll tabs-box w-full bg-base-200/70 p-1" id="simulatorTabs">
				<a href="${simulatorTabHrefSustainability}" aria-current="${sustainabilityTab ? "page" : null}" class="${sustainabilityTab ? activeSimulatorTabClass : inactiveSimulatorTabClass}">${sustainabilityTabLabel}</a>
				<a href="${simulatorTabHrefRetirement}" aria-current="${retirementTab ? "page" : null}" class="${retirementTab ? activeSimulatorTabClass : inactiveSimulatorTabClass}">${retirementTabLabel}</a>
				<a href="${simulatorTabHrefMonthlyDividend}" aria-current="${monthlyDividendTab ? "page" : null}" class="${monthlyDividendTab ? activeSimulatorTabClass : inactiveSimulatorTabClass}">${monthlyDividendTabLabel}</a>
				<a href="${simulatorTabHrefCompound}" aria-current="${compoundTab ? "page" : null}" class="${compoundTab ? activeSimulatorTabClass : inactiveSimulatorTabClass}">${compoundTabLabel}</a>
			</div>

			@if(monthlyDividendTab)
				@template.stock.fragments.monthlyDividendSimulator(
					monthlyDividendRows = monthlyDividendRows,
					monthlyContributionPicks = monthlyContributionPicks,
					monthlyDividendCurrentQuantities = monthlyDividendCurrentQuantities,
					monthlyDividendCurrentAverageBuyPrices = monthlyDividendCurrentAverageBuyPrices,
					monthlyDividendPriceBasisDate = monthlyDividendPriceBasisDate,

					monthlyDividendPriceBasisIntradayTime = monthlyDividendPriceBasisIntradayTime,
					monthlyDividendCurrentHoldingsUnavailable = monthlyDividendCurrentHoldingsUnavailable,
					monthlyDividendStaleQuantityCount = monthlyDividendStaleQuantityCount,
					monthlyDividendCurrentQuantityTotal = monthlyDividendCurrentQuantityTotal,
					monthlyDividendReferenceTaxableRatios = monthlyDividendReferenceTaxableRatios,
					monthlyDividendTaxableRatioBasis = monthlyDividendTaxableRatioBasis,
					monthlyDividendReferenceTaxableTotal = monthlyDividendReferenceTaxableTotal,
					monthlyDividendReferenceTaxableStaleCount = monthlyDividendReferenceTaxableStaleCount,
					monthlyDividendSummary = monthlyDividendSummary,
					stockItems = stockItems,
					monthlyDividendForm = monthlyDividendForm,
					monthlyDividendErrorMessage = monthlyDividendErrorMessage,
					monthlyDividendResult = monthlyDividendResult,
					monthlyDividendSavedCount = monthlyDividendSavedCount,
					monthlyDividendSort = monthlyDividendSort,
					monthlyDividendDirection = monthlyDividendDirection,
					monthlyDividendKeyword = monthlyDividendKeyword,
					monthlyDividendMinAnnualYield = monthlyDividendMinAnnualYield,
					monthlyDividendPositiveOnly = monthlyDividendPositiveOnly,
					monthlyDividendPayoutWindowFilter = monthlyDividendPayoutWindowFilter,
					monthlyDividendPayoutWindowCounts = monthlyDividendPayoutWindowCounts,
					monthlyDividendAccountFilter = monthlyDividendAccountFilter,
					monthlyDividendSlotFilterUnavailable = monthlyDividendSlotFilterUnavailable,
					monthlyDividendHasSavedRows = monthlyDividendHasSavedRows,
					monthlyDividendProfileDisplayOrders = monthlyDividendProfileDisplayOrders,
					monthlyDividendPayoutWindowBySymbol = monthlyDividendPayoutWindowBySymbol,
					monthlyDividendBuyBy = monthlyDividendBuyBy,
					monthlyDividendGoalBasis = monthlyDividendGoalBasis,
					monthlyDividendGoal = monthlyDividendGoal,
					monthlyDividendGoalMonthly = monthlyDividendGoalMonthly,
					monthlyDividendGoalContribution = monthlyDividendGoalContribution,
					monthlyDividendProfileOrderedSymbols = monthlyDividendProfileOrderedSymbols,
					monthlyDividendReorderEnabled = monthlyDividendReorderEnabled
				)
				<script type="module" src="/js/stock/monthlyDividendProfileOrder.js"></script>
				<script type="module" src="/js/stock/submitOverlay.js"></script>
			@elseif(retirementTab)
				@template.stock.fragments.retirementPlan(view = retirementPlan, saveResult = retirementResult)
				<script type="module" src="/js/stock/retirementPlan.js"></script>
			@elseif(compoundTab)
				@template.stock.fragments.compoundSimulator()
				<%-- compoundSimulator.js 는 Chart 를 직접 쓰므로 이 화면에서만 Chart.js 를 먼저 로드한다
					     (레이아웃 전역 선로드 제거 → 차트 없는 화면은 받지 않음) --%>
					<script src="/js/vendor/chart.umd.min.js"></script>
					<%-- stock-charts.js 도 함께 받는다. 이 화면만 그걸 건너뛰고 있어서 차트가 테마를 안 따랐고
					     (실측 2026-09-14: 라이트·다크 모두 글자색 #666 - 다크 배경 rgb(15,22,35) 위에서 거의 안 보였다)
					     애니메이션 길이도 다른 화면(600ms)과 달리 Chart.js 기본값 1000ms 였다. --%>
					<script src="/js/stock-charts.js"></script>
					<script src="/js/stock/compoundSimulator.js"></script>
			@else
			<%-- 모바일 단일 컬럼도 minmax(0,1fr) 로 명시한다. 기본값이면 그리드 자식의
			     min-width:auto 때문에 카드가 콘텐츠 폭 아래로 줄지 못해 컬럼이 부풀고
			     화면이 가로로 밀린다(375px 뷰포트에서 컬럼 573px 관측). --%>
			<div class="grid gap-6 grid-cols-[minmax(0,1fr)] xl:grid-cols-[20rem_minmax(0,1fr)]">
				@template._components.card(bodyClass = "gap-4", cssClass = "", body = @`
						<div class="space-y-2">
							<h2 class="card-title" data-page-section>${scenariosTitle}</h2>
							<p class="text-sm leading-6 text-base-content/60">${scenariosDescription}</p>
						</div>
						<button id="stockSimulatorAddScenario" type="button" class="btn btn-primary btn-sm w-full">${addScenario}</button>
						<div id="stockSimulatorScenarioList" class="flex flex-col gap-3"></div>
						<div class="grid grid-cols-2 gap-2">
							<button id="stockSimulatorDuplicateScenario" type="button" class="btn btn-outline btn-sm">${duplicateScenario}</button>
							<button id="stockSimulatorDeleteScenario" type="button" class="btn btn-outline btn-sm btn-error">${deleteScenario}</button>
							<button id="stockSimulatorResetStorage" type="button" class="btn btn-sm col-span-2 btn-outline">${resetStorage}</button>
						</div>
				`)

				<div class="space-y-6">
					@template._components.card(bodyClass = "gap-5", cssClass = "", body = @`
							<div class="flex flex-col gap-2 lg:flex-row lg:items-center lg:justify-between">
								<div class="min-w-0 space-y-2">
									<h2 class="card-title" data-page-section>${inputsTitle}</h2>
									<p class="text-sm leading-6 text-base-content/60">${inputsDescription}</p>
								</div>
								<%-- 저장 안내(localStorage)는 위 머리 상자에만 둔다(2026-10-01) - 여기 배지로 한 번 더 적혀 같은 문장이 한 화면에 두 번이었고,
								     1440px 에서 두 줄짜리 큰 알약이 되어 설명 옆을 눌렀다. --%>
							</div>

							<form id="stockSimulatorForm" class="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
								<label class="form-control">
									<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.name")}</span></div>
									<input id="stockSimulatorName" name="name" type="text" maxlength="40" class="input input-bordered w-full input-sm" />
								</label>
								<label class="form-control">
									<div class="label flex-wrap justify-between gap-x-3 gap-y-0">
										<span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.principal")}</span>
										<span id="stockSimulatorPrincipalPreview" class="label-text-alt text-right font-medium text-base-content/60 amount-value"></span>
									</div>
									<input id="stockSimulatorPrincipal" name="principal" type="number" min="10000" step="10000" class="input input-bordered w-full input-sm" />
								</label>
								<label class="form-control">
									<div class="label flex-wrap justify-between gap-x-3 gap-y-0">
										<span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.current.price")}</span>
										<span id="stockSimulatorCurrentPricePreview" class="label-text-alt text-right font-medium text-base-content/60 amount-value"></span>
									</div>
									<input id="stockSimulatorCurrentPrice" name="currentPrice" type="number" min="1" step="1" class="input input-bordered w-full input-sm" />
								</label>
								<label class="form-control">
									<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.annual.price.growth")}</span></div>
									<input id="stockSimulatorAnnualPriceGrowthPct" name="annualPriceGrowthPct" type="number" min="-100" max="200" step="0.1" class="input input-bordered w-full input-sm" />
								</label>
								<label class="form-control">
									<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.dividend.yield")}</span></div>
									<input id="stockSimulatorDividendYieldPct" name="dividendYieldPct" type="number" min="0" max="100" step="0.1" class="input input-bordered w-full input-sm" />
								</label>
								<label class="form-control">
									<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.annual.dividend.growth")}</span></div>
									<input id="stockSimulatorAnnualDividendGrowthPct" name="annualDividendGrowthPct" type="number" min="-100" max="200" step="0.1" class="input input-bordered w-full input-sm" />
								</label>
												<label class="form-control">
													<div class="label flex-wrap justify-between gap-x-3 gap-y-0">
														<span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.annual.spending")}</span>
														<span id="stockSimulatorAnnualSpendingPreview" class="label-text-alt text-right font-medium text-base-content/60 amount-value"></span>
													</div>
													<input id="stockSimulatorAnnualSpending" name="annualSpending" type="number" min="0" step="10000" class="input input-bordered w-full input-sm" />
												</label>
												<label class="form-control">
													<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.annual.spending.growth")}</span></div>
													<input id="stockSimulatorAnnualSpendingGrowthPct" name="annualSpendingGrowthPct" type="number" min="-100" max="200" step="0.1" class="input input-bordered w-full input-sm" />
												</label>
								<label class="form-control">
									<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.years")}</span></div>
									<input id="stockSimulatorYears" name="years" type="number" min="1" max="100" step="1" class="input input-bordered w-full input-sm" />
								</label>
								<div class="form-control md:col-span-2 xl:col-span-2">
									<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.simulator.field.reinvest")}</span></div>
									<div class="rounded-field border border-base-300 bg-base-100 px-4 py-4">
										<label class="label cursor-pointer justify-start gap-3 p-0">
											<input id="stockSimulatorReinvestDividends" name="reinvestDividends" type="checkbox" class="checkbox checkbox-primary" />
											<span class="label-text leading-6">${MessageUtil.getMessage("stock.simulator.field.reinvest.help")}</span>
										</label>
									</div>
								</div>
							</form>
					`)

					<div id="stockSimulatorSummaryCards" class="grid gap-4 md:grid-cols-2 xl:grid-cols-5"></div>

					<section class="space-y-4">
						<div class="space-y-2">
							<h2 data-page-section>${chartTitle}</h2>
							<p class="text-sm leading-6 text-base-content/60">${chartDescription}</p>
						</div>
						<%-- 모바일 단일 컬럼도 minmax(0,1fr) 로 못 박는다. 암시적 트랙은 auto 라
						     내용의 min-content 만큼 벌어져(실측 366px) 화면 밖으로 나간다. --%>
						<div class="grid gap-4 grid-cols-[minmax(0,1fr)] xl:grid-cols-2">
							@template._components.card(bodyClass = "gap-4", cssClass = "", body = @`
									<div class="space-y-2">
										<h3 class="card-title">${cashFlowTitle}</h3>
										<p class="text-sm leading-6 text-base-content/60">${cashFlowDescription}</p>
									</div>
									<div class="chart-box h-80 w-full rounded-field bg-base-100 p-2">
										<canvas id="stockSimulatorCashFlowChart" role="img" aria-label="${cashFlowTitle}" class="amount-chart"></canvas>
									</div>
							`)
							@template._components.card(bodyClass = "gap-4", cssClass = "", body = @`
									<div class="space-y-2">
										<h3 class="card-title">${assetTitle}</h3>
										<p class="text-sm leading-6 text-base-content/60">${assetDescription}</p>
									</div>
									<div class="chart-box h-80 w-full rounded-field bg-base-100 p-2">
										<canvas id="stockSimulatorAssetChart" role="img" aria-label="${assetTitle}" class="amount-chart"></canvas>
									</div>
							`)
						</div>
					</section>
				</div>
			</div>

			<div class="grid gap-6 grid-cols-[minmax(0,1fr)] xl:grid-cols-[minmax(0,1fr)_20rem]">
				@template._components.card(bodyClass = "gap-4", cssClass = "", body = @`
						<div class="space-y-2">
							<h2 class="card-title" data-page-section>${compareTitle}</h2>
							<p class="text-sm leading-6 text-base-content/60">${compareDescription}</p>
						</div>
						<div class="flex flex-wrap gap-2 text-xs text-base-content/70">
							<span class="badge max-sm:h-auto max-sm:whitespace-normal border-emerald-500 sim-tint-stable text-base-content badge-sm badge-outline">${MessageUtil.getMessage("stock.simulator.timeline.phase.stable")}</span>
							<span class="badge max-sm:h-auto max-sm:whitespace-normal border-amber-500 sim-tint-deficit text-base-content badge-sm badge-outline">${MessageUtil.getMessage("stock.simulator.timeline.phase.deficit")}</span>
							<span class="badge max-sm:h-auto max-sm:whitespace-normal border-orange-500 sim-tint-drawdown text-base-content badge-sm badge-outline">${MessageUtil.getMessage("stock.simulator.timeline.phase.drawdown")}</span>
							<span class="badge max-sm:h-auto max-sm:whitespace-normal border-yellow-500 sim-tint-decline text-base-content badge-sm badge-outline">${MessageUtil.getMessage("stock.simulator.timeline.phase.wealth.decline")}</span>
							<span class="badge max-sm:h-auto max-sm:whitespace-normal border-red-500 sim-tint-depleted text-base-content badge-sm badge-outline">${MessageUtil.getMessage("stock.simulator.timeline.phase.depleted")}</span>
						</div>
						<div id="stockSimulatorTimelineList" class="space-y-3"></div>
				`)

				@template._components.card(bodyClass = "gap-4", cssClass = "", body = @`
						<h2 class="card-title" data-page-section>${assumptionsTitle}</h2>
						<ul class="list-disc space-y-3 pl-5 text-sm leading-6 text-base-content/70">
							<li>${MessageUtil.getMessage("stock.simulator.assumption.one")}</li>
							<li>${MessageUtil.getMessage("stock.simulator.assumption.two")}</li>
							<li>${MessageUtil.getMessage("stock.simulator.assumption.three")}</li>
							<li>${MessageUtil.getMessage("stock.simulator.assumption.four")}</li>
							<li>${MessageUtil.getMessage("stock.simulator.assumption.five")}</li>
							<li>${MessageUtil.getMessage("stock.simulator.assumption.six")}</li>
						</ul>
				`)
			</div>

			@template._components.card(bodyClass = "gap-4", cssClass = "", body = @`
					<div class="space-y-2">
						<h2 class="card-title" data-page-section>${yearlyTitle}</h2>
						<p class="text-sm leading-6 text-base-content/60">${yearlyDescription}</p>
					</div>
					<div class="overflow-x-auto">
						<table class="table data-table table-pin-rows" data-sustain-yearly-table aria-label="${yearlyTitle}">
							<thead>
								<tr>
									<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.year")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.year.end.price")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.annual.dividend")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.annual.spending")}</th>
										<th scope="col">${MessageUtil.getMessage("stock.simulator.metric.annual.gap")}</th>
										<th scope="col">${MessageUtil.getMessage("stock.simulator.metric.spending.coverage")}</th>
										<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.annual.sold.shares")}</th>
										<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.annual.reinvested.shares")}</th>
										<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.year.end.shares")}</th>
										<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.year.end.cash.reserve")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.year.end.market.value")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.simulator.table.header.year.end.total.wealth")}</th>
								</tr>
							</thead>
							<tbody id="stockSimulatorYearlyTableBody"></tbody>
						</table>
					</div>
			`)

			<%-- stockSimulator.js 는 Chart 를 직접 쓰므로 이 화면에서만 Chart.js 를 먼저 로드한다 --%>
			<script src="/js/vendor/chart.umd.min.js"></script>
			<%-- stock-charts.js 도 함께 받는다. 이 화면만 그걸 건너뛰고 있어서 차트가 테마를 안 따랐고
			     (실측 2026-09-14: 라이트·다크 모두 글자색 #666 - 다크 배경 rgb(15,22,35) 위에서 거의 안 보였다)
			     애니메이션 길이도 다른 화면(600ms)과 달리 Chart.js 기본값 1000ms 였다. --%>
			<script src="/js/stock-charts.js"></script>
			<script src="/js/stock/stockSimulator.js"></script>
			@endif
		</div>
	`
)