@import net.luversof.web.gate.util.CspNonceHolder
@import java.util.List
@import java.time.ZoneId
@import java.time.format.DateTimeFormatter
@import net.luversof.web.gate.stock.dto.response.TradeProfitTimeSeriesPoint
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.math.BigDecimal
@import java.math.RoundingMode
@import java.time.Instant
@import java.time.LocalDate
@import java.util.UUID
@import java.util.function.Function
@import net.luversof.web.gate.stock.controller.StockAssetGrowthHtmxController
@import net.luversof.web.gate.stock.domain.Account
@import net.luversof.web.gate.stock.domain.StockItem
@import net.luversof.web.gate.stock.dto.response.TradeProfitPeriodSummary
@import net.luversof.web.gate.stock.dto.response.TradeProfitYearlySummary
@import net.luversof.web.gate.stock.dto.response.YearlyCostSummary
@import net.luversof.web.gate.stock.util.StockContributionUtil
@import net.luversof.web.gate.stock.util.StockCoveredRangeUtil
@import net.luversof.web.gate.stock.util.StockPriceBasisUtil
@import net.luversof.web.gate.stock.util.StockZoneUtil

@param Object timeSeries
@param List<TradeProfitPeriodSummary> periodBreakdown = List.of()
@param String periodBreakdownNote = ""
@param List<StockContributionUtil.Contribution> stockContributions = List.of()
@param StockContributionUtil.Contribution stockContributionTotal = null
@param StockContributionUtil.Contribution stockContributionOthers = null
@param int stockContributionOthersCount = 0
@param List<YearlyCostSummary> yearlyCosts = List.of()
@param String rangeMode
@param String dataFirstDate = null
@param Instant startDate = null
@param Instant endDate = null
@param String timeZone = null
@param LocalDate priceBasisDate = null
@param String priceBasisIntradayTime = null
@param List<Account> accountList = null
@param List<StockItem> stockItemList = null
@param List<String> stockTagList = List.of()
@param List<UUID> selectedAccountIds = List.of()
@param List<UUID> selectedStockItemIds = List.of()
@param boolean coreHoldingTagged = false
@param boolean coreHoldingExcluded = false
@param String coreHoldingName = null
@param int coreHoldingCount = 0
@param String coreHoldingWeightPct = null
@param List<String> selectedStockTags = List.of()
@param Double periodReturnRatePct = null
@param boolean returnCalculable = false
@param Double timeWeightedReturnPct = null
@param BigDecimal periodProfit = null
@param BigDecimal principalDelta = null
@param BigDecimal unrealizedStart = null
@param BigDecimal unrealizedEnd = null
@param Double unrealizedEndPct = null
@param BigDecimal recoveredAmount = null
@param BigDecimal netNewProfit = null
@param List<TradeProfitYearlySummary> yearlySummaries = List.of()
@param Double maxDrawdownPct = null
@param LocalDate maxDrawdownPeakDate = null
@param LocalDate maxDrawdownTroughDate = null
@param Double currentDrawdownPct = null
@param BigDecimal openingValue = null
@param BigDecimal closingValue = null
@param Double periodProfitRatePct = null
@param BigDecimal peakValue = null
@param LocalDate peakValueDate = null
@param BigDecimal troughValue = null
@param LocalDate troughValueDate = null
@param Double marketReturnPct = null
@param java.util.NavigableMap<LocalDate, Double> marketIndex = java.util.Collections.emptyNavigableMap()
@param StockAssetGrowthHtmxController.TradeHistoryData tradeHistoryData = null
@param String tradeHistoryFilterQuery = ""
<%-- 보유 스냅숏 요청에 붙일 필터("&accountIdList=…" 꼴, 핵심 제외면 "&excludeCore=true") - 2026-10-29. --%>
@param String snapshotFilterQuery = ""

!{
	boolean isAllMode = "all".equals(rangeMode);
	ZoneId zone = StockZoneUtil.resolve(timeZone);
	DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(zone);

	LocalDate startLocal = startDate != null ? startDate.atZone(zone).toLocalDate() : null;
	LocalDate endLocal = endDate != null ? endDate.atZone(zone).toLocalDate() : null;
	LocalDate endDisplayLocal = endDate != null ? endDate.atZone(zone).toLocalDate().minusDays(1) : null;

	// Normalize model-provided `timeSeries` into `ts` for template use
	// (content block 내부 클래스에서 참조하므로 effectively final 이어야 한다 — 단일 할당)
	@SuppressWarnings("unchecked")
	List<TradeProfitTimeSeriesPoint> ts = timeSeries instanceof List ? (List<TradeProfitTimeSeriesPoint>) timeSeries : null;
	// '전체' 는 날짜를 안 보내므로 기간 배지가 빌 수밖에 없다. 그때는 이 화면이 실제로 그린 자료의
	// 구간을 대신 적는다 - 화면마다 덮는 범위가 다르므로 사용자 전체의 최초 일자를 쓰면 틀린 날짜가 나온다.
	var coveredRange = StockCoveredRangeUtil.covered(ts, TradeProfitTimeSeriesPoint::timestamp, zone);

	LocalDate today = LocalDate.now(zone);
	boolean canNext = !isAllMode && endLocal != null && endLocal.isBefore(today);
	boolean canPrev = !isAllMode && startLocal != null && dataFirstDate != null && !dataFirstDate.isEmpty()
			&& startLocal.isAfter(LocalDate.parse(dataFirstDate));

	String noDataLabel = MessageUtil.getMessage("common.message.no.data");
	String rangeMaxLabel = MessageUtil.getMessage("stock.chart.range.max");
	String rangeMinLabel = MessageUtil.getMessage("stock.chart.range.min");
	String rangeMaxGapLabel = MessageUtil.getMessage("stock.chart.range.max.gap");
	String rangeMinGapLabel = MessageUtil.getMessage("stock.chart.range.min.gap");
	String chartDescriptionLabel = MessageUtil.getMessage("stock.asset.growth.chart.description");
	String clickDateHoldingsLabel = MessageUtil.getMessage("stock.asset.growth.chart.click.date");
	String profitAnalysisLabel = MessageUtil.getMessage("stock.asset.growth.profit.analysis");
	// 직접 입력한 원금(자산 현황 · 대시보드의 "투자원금")이 아니라 산 금액이다 - 같은 이름을 쓰면 금액이 달라 틀린 것처럼 보였다(2026-12-25).
	String principalLabel = MessageUtil.getMessage("stock.item.detail.chart.cost");
	String totalAssetDatasetLabel = MessageUtil.getMessage("stock.asset.growth.dataset.total.asset");
	// 범례의 ■ 는 차트의 선 색과 <b>같은 값</b>이라야 한다(assetGrowth.ts 의 dividendChart 데이터셋).
	// 2026-09-12 까지는 tailwind 의 -400 계열을 써서 실제 선 색과 달랐고, 흰 바탕에서 green-400 은 대비 1.78 로
	// 사실상 보이지 않았다(indigo 129,140,248 vs 선 99,102,241 / green 74,222,128 vs 선 29,167,80).
	// 낱말이 바로 옆에 이름을 적고 있으므로 이 글자 자체는 보조기술에서 숨긴다.
	String assetGrowthRealizedSwatch = "rgb(99, 102, 241)";
	String assetGrowthDividendSwatch = "rgb(29, 167, 80)";
	String cumulativeRealizedDatasetLabel = MessageUtil.getMessage("stock.asset.growth.dataset.cumulative.realized");
	String cumulativeDividendLabel = MessageUtil.getMessage("stock.summary.label.cumulative.dividend");
	String cumulativeTotalDatasetLabel = MessageUtil.getMessage("stock.asset.growth.dataset.cumulative.total");
	String unrealizedProfitLabel = MessageUtil.getMessage("stock.asset.growth.tooltip.unrealized.profit");
	String clickTradeHistoryLabel = MessageUtil.getMessage("stock.asset.growth.tooltip.click.trade.history");
	String tradeCountLabel = MessageUtil.getMessage("stock.asset.growth.tooltip.trade.count");
	String dailyRealizedProfitLabel = MessageUtil.getMessage("stock.asset.growth.tooltip.daily.realized.profit");
	String totalAssetAxisLabel = MessageUtil.getMessage("stock.asset.growth.axis.total.asset");
	String cumulativeProfitAxisLabel = MessageUtil.getMessage("stock.asset.growth.axis.cumulative.profit");

	// Detail search filter labels (reuse realized-profit keys)
	String detailSearchLabel = MessageUtil.getMessage("common.label.detail") + " " + MessageUtil.getMessage("common.button.search");
	String accountLabel = MessageUtil.getMessage("common.label.account");
	String stockNameLabel = MessageUtil.getMessage("stock.activity.label.stock.name");
}

<%-- 이 화면만 카드 안에 카드가 들어 있다. 휴대폰에서는 바깥 카드의 테두리와 여백을 빼 표가 34px 넓어진다. --%>
@template._components.card(id = "assetGrowthFragment", bodyClass = "p-0 gap-0", cssClass = "max-sm:border-0 max-sm:bg-transparent max-sm:shadow-none", body = @`
	<div class="card-body max-sm:p-0">
		<%-- 화면 제목(h1)이 바로 위에 같은 글자로 있어 카드 제목이 그대로 겹쳤다(실측 2026-09-10: 이 화면만
		     제목 중복 1건). 화면 낭독기의 제목 목록에서도 같은 이름이 두 번 읽혀 지웠다. --%>

		@template.stock.htmx.fragments.components.dateRangeNavBar(
			pickerName = "assetPicker",
			btnClass = "asset-range-btn",
			canPrev = canPrev,
			canNext = canNext,
			rangeMode = rangeMode,
			startDate = startLocal,
			endDate = endLocal,
			showRangeText = true,
			coveredStartDate = coveredRange.startDate(),
			coveredEndDate = coveredRange.endDate()
		)

		<%-- 핵심 보유 제외 토글. 어느 종목이 핵심인지는 '핵심' 태그가 정한다. 태그를 단 종목이 없으면 나오지 않는다.
			 버튼은 폼(hidden 기간 값)과 함께 보내지고, 제외 상태는 폼의 hidden 으로 기간을 바꿔도 유지된다. --%>
		@if(coreHoldingTagged)
			!{
				String coreToggleName = coreHoldingName != null
					? coreHoldingName
					: StockViewSupport.msg("stock.summary.core.multi", coreHoldingCount);
				// 여럿이어도 무엇을 몇 개 빼는지 말한다: "핵심 보유 3종목 제외".
				String coreExcludeLabel = StockViewSupport.msg("stock.asset.growth.exclude.core", coreToggleName);
				String coreExcludingLabel = StockViewSupport.msg("stock.asset.growth.exclude.core.active", coreToggleName);
			}
			@if(coreHoldingExcluded)
				<div class="mb-2 flex flex-wrap items-center gap-2" data-exclude-core="active">
					<span class="badge badge-warning badge-outline badge-sm">${coreExcludingLabel}</span>
					<button type="button" class="btn btn-xs btn-outline" data-exclude-core-clear
							hx-get="/stock/htmx/asset-growth/view" hx-include="#assetGrowthSearchForm" hx-vals='{"excludeCore": "false"}'
							hx-target="#assetGrowthFragment" hx-select="#assetGrowthFragment" hx-swap="outerHTML">${MessageUtil.getMessage("stock.asset.growth.exclude.core.clear")}</button>
				</div>
			@else
				<div class="mb-2 flex flex-wrap items-center gap-2" data-exclude-core="available">
					<button type="button" class="btn btn-xs btn-outline" data-exclude-core-apply
							hx-get="/stock/htmx/asset-growth/view" hx-include="#assetGrowthSearchForm" hx-vals='{"excludeCore": "true"}'
							hx-target="#assetGrowthFragment" hx-select="#assetGrowthFragment" hx-swap="outerHTML">${coreExcludeLabel}</button>
					@if(coreHoldingWeightPct != null)
						<span class="text-xs text-base-content/60">${StockViewSupport.msg("stock.asset.growth.exclude.core.hint", coreHoldingWeightPct)}</span>
					@endif
				</div>
			@endif
		@endif

		@template.stock.htmx.fragments.components.listSearchForm(
			formId = "assetGrowthSearchForm",
			contentUrl = "/stock/htmx/asset-growth/view",
			fragmentId = "assetGrowthFragment",
			idPrefix = "asset",
			summaryLabel = detailSearchLabel,
			accountLabel = accountLabel,
			stockLabel = stockNameLabel,
			accountList = accountList,
			stockItemList = stockItemList,
			stockTagList = stockTagList,
			selectedAccountId = null,
			selectedStockItemId = null,
			selectedAccountIds = selectedAccountIds,
			selectedStockItemIds = selectedStockItemIds,
			selectedStockTags = selectedStockTags,
			startDate = startDate,
			endDate = endDate,
			timeZone = timeZone,
			rangeMode = rangeMode,
			zone = zone,
			extraFields = coreHoldingExcluded ? @`<input type="hidden" name="excludeCore" value="true">` : null
		)

		<script type="module" src="/js/stock/assetGrowth.js"></script>

		<div class="w-full flex flex-col gap-4">
			@if(ts == null || ts.isEmpty())
				<div class="w-full flex justify-center items-center" style="height: 600px;">
					@template._components.emptyState(message = noDataLabel, action = !isAllMode ? @`@template._components.ui.widenRangeButton()` : null)
				</div>
			@else
				<%-- 이 화면도 평가액을 보여 주므로 그 값이 어느 날 종가 기준인지 적는다
				     (실측 2026-09-11: 평가값을 보여 주는 여섯 화면 중 여기와 월배당 탭만 빠져 있었다). --%>
				@if(priceBasisDate != null)
				<p class="min-w-0 text-xs text-base-content/60">!{String priceBasisMessage = StockPriceBasisUtil.basisMessage(priceBasisIntradayTime); int priceBasisAt = priceBasisMessage.indexOf("{0}");}<span>${priceBasisAt >= 0 ? priceBasisMessage.substring(0, priceBasisAt) : priceBasisMessage + " "}<span class="whitespace-nowrap date-whole">${priceBasisDate.toString()}</span>${priceBasisAt >= 0 ? priceBasisMessage.substring(priceBasisAt + 3) : ""}</span></p>
				@endif
				<%-- 요약은 시리즈와 같은 호출에서 이미 계산돼 왔으므로 별도 요청 없이 바로 렌더한다. --%>
				@template.stock.htmx.fragments.assetGrowthPeriodReturnSummary(
					fromDate = startLocal != null ? startLocal.toString() : "",
					toDate = endDisplayLocal != null ? endDisplayLocal.toString() : "",
					closingIsToday = endDisplayLocal == null || !endDisplayLocal.isBefore(today),
					periodReturnRatePct = periodReturnRatePct,
					returnCalculable = returnCalculable,
					timeWeightedReturnPct = timeWeightedReturnPct,
					periodProfit = periodProfit,
					principalDelta = principalDelta,
					unrealizedStart = unrealizedStart,
					unrealizedEnd = unrealizedEnd,
					unrealizedEndPct = unrealizedEndPct,
					recoveredAmount = recoveredAmount,
					netNewProfit = netNewProfit,
					maxDrawdownPct = maxDrawdownPct,
					maxDrawdownPeakDate = maxDrawdownPeakDate,
					maxDrawdownTroughDate = maxDrawdownTroughDate,
					currentDrawdownPct = currentDrawdownPct,
					openingValue = openingValue,
					closingValue = closingValue,
					periodProfitRatePct = periodProfitRatePct,
					peakValue = peakValue,
					peakValueDate = peakValueDate,
					troughValue = troughValue,
					troughValueDate = troughValueDate,
					marketReturnPct = marketReturnPct
				)
				<div class="flex flex-wrap items-center gap-x-2 gap-y-1">
					<h2 class="section-title" data-page-section>${MessageUtil.getMessage("stock.asset.growth.chart.title")}</h2>
					@template._components.ui.infoTip(desc = chartDescriptionLabel)
					<span class="text-xs text-base-content/60">${clickDateHoldingsLabel}</span>
					<div class="ml-auto">@template.stock.htmx.fragments.components.chartScaleToggle(canvasId = "assetGrowthChart")</div>
				</div>
				<div class="chart-box chart-box-full w-full relative h-[300px] sm:h-[450px]">
					<canvas id="assetGrowthChart" role="img" aria-label="${MessageUtil.getMessage("stock.page.asset.growth.title")}" class="amount-chart"></canvas>
				</div>
				<div class="flex flex-wrap items-center gap-x-2 gap-y-1">
					<h2 class="section-title" data-page-section="${profitAnalysisLabel}">${profitAnalysisLabel}</h2>
					@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.asset.growth.profit.analysis.tip"))
					<span class="text-xs text-base-content/60"><span aria-hidden="true" style="color:${assetGrowthRealizedSwatch}">■</span> ${cumulativeRealizedDatasetLabel} + <span aria-hidden="true" style="color:${assetGrowthDividendSwatch}">■</span> ${cumulativeDividendLabel} = ${cumulativeTotalDatasetLabel}</span>
				</div>
				<div class="chart-box w-full h-[250px]">
					<canvas id="dividendChart" role="img" aria-label="${profitAnalysisLabel}" class="amount-chart"></canvas>
				</div>
				<%-- 표 넷을 탭으로 묶는다. 세로로 쌓으면 아래쪽은 스크롤해야 나와서 있는 줄도 모르게
					 된다(실측 2026-09-07: 이 화면이 5,075px = 5.6 화면, 카드 9 개). 서버가 이미 다
					 그려 보낸 조각을 보이고 숨기기만 하므로 탭을 눌러도 왕복이 없다.

					 탭은 내용이 있는 것만 낸다 - 표마다 안 그리는 조건이 달라서(구간이 하나뿐이거나,
					 그 해에 아무 일도 없었거나) 빈 탭이 생기면 눌렀을 때 아무것도 안 나온다.
					 조건은 각 조각의 것과 같아야 하며, 어긋나면 아래 렌더 검사가 잡는다.

					 월별 표를 못 내는 기간('전체' 등 3년 초과)이면 안내문뿐인 월별 탭 대신 연도별 탭을 먼저 연다. --%>
				!{
					boolean hasBreakdownPanel = (periodBreakdown != null && periodBreakdown.size() > 1)
							|| (periodBreakdownNote != null && !periodBreakdownNote.isEmpty());
					boolean hasContributionPanel = stockContributions != null && stockContributionTotal != null
							&& stockContributions.size() + stockContributionOthersCount > 1;
					boolean hasYearlyPanel = yearlySummaries != null && !yearlySummaries.isEmpty();
					boolean hasCostPanel = yearlyCosts != null && !yearlyCosts.isEmpty();
					int panelCount = (hasBreakdownPanel ? 1 : 0) + (hasContributionPanel ? 1 : 0)
							+ (hasYearlyPanel ? 1 : 0) + (hasCostPanel ? 1 : 0);
				}

				@if(panelCount > 1)
					<%-- 탭이 하나뿐이면 고를 것이 없어 자리만 차지한다. --%>
					<div role="tablist" class="tabs tabs-scroll tabs-box w-full bg-base-200/70 p-1 mb-4" data-panel-tab-group="assetGrowthTables" data-panel-tab-default="${hasYearlyPanel && (periodBreakdown == null || periodBreakdown.size() <= 1) ? "yearly" : null}" data-page-section="${MessageUtil.getMessage("stock.asset.growth.tables.section")}">
						@if(hasBreakdownPanel)
							<a role="tab" data-panel-tab="breakdown" aria-controls="assetGrowthPanel-breakdown" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${MessageUtil.getMessage("stock.asset.growth.monthly.title")}</a>
						@endif
						@if(hasContributionPanel)
							<a role="tab" data-panel-tab="contribution" aria-controls="assetGrowthPanel-contribution" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${MessageUtil.getMessage("stock.asset.growth.contribution.title")}</a>
						@endif
						@if(hasYearlyPanel)
							<a role="tab" data-panel-tab="yearly" aria-controls="assetGrowthPanel-yearly" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${MessageUtil.getMessage("stock.asset.growth.yearly.title")}</a>
						@endif
						@if(hasCostPanel)
							<a role="tab" data-panel-tab="cost" aria-controls="assetGrowthPanel-cost" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${MessageUtil.getMessage("stock.asset.growth.cost.title")}</a>
						@endif
					</div>
				@endif

				<%-- 기간별 손익 - 달 단위로 쪼갠 성과. '연도별 성과' 는 해 단위라, 짧은 구간을 고르면
					 한 줄로 끝나 아무것도 말해 주지 않는다(실측 2026-09-01 '올해': 연도별 1행 vs 월별 8행). --%>
				<div id="assetGrowthPanel-breakdown" role="tabpanel" data-panel-group="assetGrowthTables" data-panel="breakdown">
					@template.stock.htmx.fragments.periodBreakdownTable(periodBreakdown = periodBreakdown, periodBreakdownNote = periodBreakdownNote, titleClass = "card-title", marketIndex = marketIndex)
				</div>

				<%-- 종목별 기여 - 같은 기간 손익을 시간이 아니라 종목으로 쪼갠 것이다.
					 그 기간에 다 판 종목까지 들어오므로, 자산 현황(보유 중인 것만)이
					 답하지 못하던 자리를 여기서 채운다. --%>
				<div id="assetGrowthPanel-contribution" role="tabpanel" data-panel-group="assetGrowthTables" data-panel="contribution">
					@template.stock.htmx.fragments.stockContributionTable(
						stockContributions = stockContributions,
						stockContributionTotal = stockContributionTotal,
						stockContributionOthers = stockContributionOthers,
						stockContributionOthersCount = stockContributionOthersCount
					)
				</div>

				<%-- 연도별 성과: 시리즈와 같은 시뮬레이션에서 함께 계산돼 온다(추가 호출 없음). --%>
				<div id="assetGrowthPanel-yearly" role="tabpanel" data-panel-group="assetGrowthTables" data-panel="yearly">
					@template.stock.htmx.fragments.assetGrowthYearlySummary(yearlySummaries = yearlySummaries, marketIndex = marketIndex)
				</div>

				<%-- 연도별 세금·비용 - 원장에는 다 있는데 합계를 내는 화면이 없던 값들이다. --%>
				<div id="assetGrowthPanel-cost" role="tabpanel" data-panel-group="assetGrowthTables" data-panel="cost">
					@template.stock.htmx.fragments.yearlyCostSummary(yearlyCosts = yearlyCosts)
				</div>
				<%-- 연도별 계좌 · 종목 손익. 조회 기간이 아니라 전체 연도라 탭에 넣지 않고 따로 둔다. 계좌마다 원격 조회가 있어 화면을 먼저 보이고 뒤이어 부른다.
				     화면에 닿을 때 부르면(intersect) 내려가지 않고 인쇄하거나 찾을 때 비고, 이동 막대 · 뒤로 가기의 자리가 어긋난다. --%>
				<div id="yearly-profit-flow" hx-get="/stock/htmx/asset-growth/yearly-flow?timeZone=${timeZone != null ? timeZone : ""}${snapshotFilterQuery}" hx-trigger="load" hx-swap="outerHTML" data-page-section="${MessageUtil.getMessage("stock.asset.growth.flow.title")}">
					@template.stock.htmx.fragments.cardSkeleton()
				</div>
				<%-- 보유 스냅샷 키보드 경로(실측 2026-09-09): 차트 점 클릭은 마우스 전용이라 같은 조각을 날짜 입력으로도 부른다. --%>
				<form class="flex flex-wrap items-end gap-2 mt-3" hx-get="/stock/htmx/holdings-snapshot" hx-target="#holdings-snapshot-container" hx-swap="innerHTML" data-holdings-snapshot-form>
					<input type="hidden" name="timeZone" value="${timeZone != null ? timeZone : ""}">
					<%-- 화면 필터를 같이 보낸다(차트 점 클릭과 같은 스냅숏, 2026-10-29). --%>
					@for(String pair : snapshotFilterQuery.split("&"))
						@if(pair.contains("="))<input type="hidden" name="${pair.substring(0, pair.indexOf("="))}" value="${pair.substring(pair.indexOf("=") + 1)}">@endif
					@endfor
					<%-- 날짜 칸은 글꼴을 키우면 제 폭(연 · 월 · 일 + 달력 단추)이 카드 안쪽보다 넓어 페이지를 밀었다(320px + 글꼴 200%: 칸 253px / 안쪽 158px, 실측 2026-09-17) - 칸이 줄어들 수 있게 한다. --%>
					<label class="form-control min-w-0 max-w-full">
						<span class="label-text text-xs">${MessageUtil.getMessage("stock.holdings.snapshot.date.label")}</span>
						<input type="date" name="date" required class="input input-sm input-bordered max-w-full">
					</label>
					<button type="submit" class="btn btn-sm btn-outline">${MessageUtil.getMessage("common.button.search")}</button>
				</form>
				<div id="holdings-snapshot-container"></div>
				<%-- 매매 이력은 이 응답과 같은 기간으로 서버에서 함께 계산해 넣는다(추가 왕복 없음).
					 페이징/정렬은 그대로 /stock/htmx/trade-history 를 다시 불러 이 패널만 교체한다. --%>
				@if(tradeHistoryData != null)
					@template.stock.htmx.tradeHistory(
						zone = zone,
						trades = tradeHistoryData.trades(),
						totalItems = tradeHistoryData.totalItems(),
						totalPages = tradeHistoryData.totalPages(),
						pageSize = tradeHistoryData.pageSize(),
						from = tradeHistoryData.from(),
						to = tradeHistoryData.to(),
						totalBuy = tradeHistoryData.totalBuy(),
						totalSell = tradeHistoryData.totalSell(),
						totalRealizedProfit = tradeHistoryData.totalRealizedProfit(),
						totalFee = tradeHistoryData.totalFee(),
						totalTax = tradeHistoryData.totalTax(),
						totalSellCount = tradeHistoryData.totalSellCount(),
						accountNames = tradeHistoryData.accountNames(),
						tradePeriod = tradeHistoryData.tradePeriod(),
						pagination = tradeHistoryData.pagination(),
						tradeHistoryFilterQuery = tradeHistoryFilterQuery)
				@else
					<div id="trade-history-panel"
						 hx-get="/stock/htmx/trade-history?from=${startLocal != null ? startLocal.toString() : ""}&to=${endDisplayLocal != null ? endDisplayLocal.toString() : ""}${tradeHistoryFilterQuery}"
						 hx-trigger="load"
						 hx-swap="outerHTML"></div>
				@endif
			@endif
		</div>
	</div>

	<%-- 서버가 아는 것만 넘긴다(타임존 · 선택기 minDate · 라벨). 동작은 /js/stock/assetGrowth.js 에 있다
	 (2026-09-08 까지 여기 인라인 스크립트 둘, 308 줄). 시계열 배열은 아래 @if 안의 블록이 싣는다. --%>
<script nonce="${CspNonceHolder.getNonce()}">
	window.assetGrowthConfig = {
		snapshotTz: '${timeZone != null ? timeZone : ""}',
		snapshotFilter: '${snapshotFilterQuery}',
		minDate: '${dataFirstDate != null ? dataFirstDate : ""}',
		series: null,
		labels: {
			totalAsset: '${totalAssetDatasetLabel}',
			principal: '${principalLabel}',
			totalAssetAxis: '${totalAssetAxisLabel}',
			unrealizedProfit: '${unrealizedProfitLabel}',
			rangeMax: '${rangeMaxLabel}',
			rangeMin: '${rangeMinLabel}',
			rangeMaxGap: '${rangeMaxGapLabel}',
			rangeMinGap: '${rangeMinGapLabel}',
			noHoldings: '${MessageUtil.getMessage("stock.message.no.holdings")}',
			clickTradeHistory: '${clickTradeHistoryLabel}',
			tradeCount: '${tradeCountLabel}',
			dailyRealizedProfit: '${dailyRealizedProfitLabel}',
			cumulativeRealized: '${cumulativeRealizedDatasetLabel}',
			cumulativeTotal: '${cumulativeTotalDatasetLabel}',
			cumulativeDividend: '${cumulativeDividendLabel}',
			cumulativeProfitAxis: '${cumulativeProfitAxisLabel}'
		}
	};
</script>

	@if(ts != null && !ts.isEmpty())
	<script nonce="${CspNonceHolder.getNonce()}">
		(function() {
			<%-- 점마다 push 8줄을 내면 전체 기간(203점)에서 57KB 였다(실측 2026-09-09). 배열 리터럴 8개로 낸다 - 값·순서는 같다. --%>
			!{
				StringBuilder sbLabels = new StringBuilder(), sbValue = new StringBuilder(), sbCost = new StringBuilder(),
					sbRealized = new StringBuilder(), sbDividend = new StringBuilder(), sbTrades = new StringBuilder(),
					sbBuys = new StringBuilder(), sbDaily = new StringBuilder();
				Function<BigDecimal, String> won = v -> v != null ? v.setScale(0, RoundingMode.HALF_UP).toPlainString() : "0";
				boolean firstPoint = true;
				for (Object _pt : ts) {
					TradeProfitTimeSeriesPoint pt = (TradeProfitTimeSeriesPoint) _pt;
					if (!firstPoint) { for (StringBuilder sb : new StringBuilder[] {sbLabels, sbValue, sbCost, sbRealized, sbDividend, sbTrades, sbBuys, sbDaily}) sb.append(","); }
					firstPoint = false;
					sbLabels.append('"').append(formatter.format(pt.timestamp())).append('"');
					sbValue.append(won.apply(pt.totalHoldingsValue()));
					sbCost.append(won.apply(pt.totalHoldingsCost()));
					sbRealized.append(won.apply(pt.cumulativeRealizedProfit()));
					sbDividend.append(won.apply(pt.cumulativeDividend()));
					sbTrades.append(pt.tradeCount());
					sbBuys.append(pt.buyCount());
					sbDaily.append(won.apply(pt.dailyRealizedProfit()));
				}
			}
			var labels = [$unsafe{sbLabels.toString()}];
			var totalValueData = [$unsafe{sbValue.toString()}];
			var totalCostData = [$unsafe{sbCost.toString()}];
			var cumulativeRealizedProfitData = [$unsafe{sbRealized.toString()}];
			var cumulativeDividendData = [$unsafe{sbDividend.toString()}];
			var tradeCountData = [$unsafe{sbTrades.toString()}];
			var buyCountData = [$unsafe{sbBuys.toString()}];
			var dailyRealizedProfitData = [$unsafe{sbDaily.toString()}];
			window.assetGrowthConfig.series = {
				labels: labels, totalValueData: totalValueData, totalCostData: totalCostData,
				cumulativeRealizedProfitData: cumulativeRealizedProfitData, cumulativeDividendData: cumulativeDividendData,
				tradeCountData: tradeCountData, buyCountData: buyCountData, dailyRealizedProfitData: dailyRealizedProfitData
			};
		})();
	</script>
	@endif
`)
