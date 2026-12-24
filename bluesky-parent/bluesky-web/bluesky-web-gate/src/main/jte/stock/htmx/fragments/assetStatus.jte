@import net.luversof.web.gate.stock.util.StockTagLabelUtil
@import net.luversof.web.gate.util.CspNonceHolder
@import java.math.BigDecimal
@import java.util.List
@import java.util.Map
@import net.luversof.web.gate.stock.domain.StockItem
@import net.luversof.web.gate.stock.domain.TradeProfit
@import net.luversof.web.gate.stock.dto.response.AssetStatusAccountHoldingView
@import net.luversof.web.gate.stock.dto.response.AssetStatusStockAccountView
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockAssetStatusUtil
@import net.luversof.web.gate.stock.util.StockHoldingReturnUtil
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.math.RoundingMode
@import java.text.MessageFormat
@import java.time.LocalDate
@import java.util.ArrayList
@import java.util.HashMap
@import java.util.Set
@import java.util.UUID
@import java.util.function.Function
@import net.luversof.web.gate.stock.dto.response.StockCashFlowResponse
@import net.luversof.web.gate.stock.util.StockCombinedProfitUtil
@import net.luversof.web.gate.stock.util.StockPriceBasisUtil
@import net.luversof.web.gate.stock.util.StockSparklineUtil

@param Map<UUID, TradeProfit> accountTotalMap
@param Map<UUID, BigDecimal> accountProfitBasisMap
@param Set<UUID> manualPrincipalAccountIds = Set.of()
<%-- 계좌별 총손익(평가 + 실현 + 배당). 원금을 입력한 계좌와 아닌 계좌를 같은 잣대로 견주는 값이다. --%>
@param Map<UUID, StockCombinedProfitUtil.Breakdown> accountProfitBreakdown = Map.of()
@param Map<UUID, List<AssetStatusAccountHoldingView>> accountHoldingMap
<%-- 종목마다 그 종목을 가진 계좌 - 종목 줄의 "보유 계좌 보기" 가 펼친다(사용자 요청 2026-09-17). --%>
@param Map<UUID, List<AssetStatusStockAccountView>> stockHoldingAccountMap = Map.of()
@param List<StockItem> stockItemList = List.of()
@param List<TradeProfit> stockAggregated
@param Map<UUID, StockCombinedProfitUtil.Breakdown> stockProfitBreakdown = Map.of()
@param StockCombinedProfitUtil.Breakdown stockProfitBreakdownTotal = StockCombinedProfitUtil.Breakdown.ZERO
@param int notListedAccountCount = 0
@param BigDecimal notListedAccountProfit = BigDecimal.ZERO
@param int soldOutStockCount = 0
@param BigDecimal soldOutRealizedProfit = BigDecimal.ZERO
@param BigDecimal soldOutDividend = BigDecimal.ZERO
@param BigDecimal totalEvaluationAmount
@param BigDecimal totalEvaluationProfit
@param LocalDate priceBasisDate = null
@param String priceBasisIntradayTime = null
<%-- 종목별 최초 매수일과 '오늘'(요청 존). 보유 기간·연평균 수익률이 쓴다. --%>
@param Map<UUID, LocalDate> firstBuyDateByStockItem = Map.of()
@param LocalDate holdingBasisDate = null
<%-- 종목별 하루치 순현금흐름 - 연평균 수익률(XIRR)의 재료(사용자 결정 2026-09-17). 없으면 연평균을 비운다. --%>
@param Map<UUID, List<StockCashFlowResponse>> cashFlowsByStockItem = Map.of()
@param Map<UUID, BigDecimal> dividendAnnualizedByStockItem = Map.of()
<%-- 종목별 최근 6개월 종가 추이선(2026-12-02). 못 받은 종목은 빠져 있다 - 그 행은 선 없이 그린다. --%>
@param Map<UUID, StockSparklineUtil.Sparkline> sparklineByStockItem = Map.of()

!{
	String accountSectionTitle = MessageUtil.getMessage("stock.analytics.section.account.status");
	String stockSectionTitle = MessageUtil.getMessage("stock.analytics.section.stock.status");
	String allAccountsLabel = MessageUtil.getMessage("stock.analytics.section.all.accounts");
	String accountLabel = MessageUtil.getMessage("common.label.account");
	String buyAmountLabel = MessageUtil.getMessage("stock.trade.label.buy.amount");
	String stockNameLabel = MessageUtil.getMessage("stock.activity.label.stock.name");
	String quantityLabel = MessageUtil.getMessage("common.label.quantity");
	// 종목 표 머리글만 짧은 이름(영어 "Shares") - 영어 1440px 에서 표가 상자보다 28px 넓어 비중 열이 잘렸다(2026-10-01). 공통 "수량" 키는 다른 화면이 쓴다.
	String stockTableQuantityLabel = MessageUtil.getMessage("stock.asset.status.col.quantity");
	String averageCostLabel = MessageUtil.getMessage("stock.column.average.cost");
	String currentPriceLabel = MessageUtil.getMessage("stock.column.current.price");
	String weightLabel = MessageUtil.getMessage("stock.analytics.account.holdings.weight");
	String accountWeightLabel = MessageUtil.getMessage("stock.analytics.account.holdings.weight.account");
	String totalWeightLabel = MessageUtil.getMessage("stock.analytics.account.holdings.weight.total");
	String evaluationAmountLabel = MessageUtil.getMessage("stock.profit.evaluation.amount");
	String principalLabel = MessageUtil.getMessage("stock.label.principal");
	String evaluationProfitLabel = MessageUtil.getMessage("stock.profit.unrealized");
	String principalReturnLabel = MessageUtil.getMessage("stock.analytics.label.principal.return");
	String totalLabel = MessageUtil.getMessage("common.label.total");
	String noHoldingsLabel = MessageUtil.getMessage("stock.message.no.holdings");
	// 종목 상세와 같은 문구를 쓴다 - 같은 값을 다른 이름으로 부르면 견줄 수 없다.
	String realizedProfitLabel = MessageUtil.getMessage("stock.profit.realized");
	String dividendTotalLabel = MessageUtil.getMessage("stock.asset.status.col.dividend.total");
	String combinedProfitLabel = MessageUtil.getMessage("stock.asset.status.col.combined.profit");
	// 보유 기간 · 연평균 수익률 · 배당 상쇄율. 셋 다 표의 값에서 나온 것이라 새 열을 만들지 않고
	// 각자 자기 값이 있는 칸 안에 둔다 - 이 표는 열을 하나 더 붙이면 넓은 화면에서도 넘친다
	// (실측 2026-09-10: 11 열 최소폭 1,063px, 1340px 부터 넘침 0).
	String holdingPeriodLabel = MessageUtil.getMessage("stock.asset.status.col.holding.period");
	String holdingPeriodUnknownLabel = MessageUtil.getMessage("stock.asset.status.col.holding.period.unknown");
	String holdingSincePattern = MessageUtil.getMessage("stock.asset.status.cell.holding.since");
	String annualizedNameLabel = MessageUtil.getMessage("stock.asset.status.cell.annualized.name");
	String annualizedPattern = MessageUtil.getMessage("stock.asset.status.cell.annualized");
	String annualizedShortPattern = MessageUtil.getMessage("stock.asset.status.cell.annualized.short");
	String coveragePattern = MessageUtil.getMessage("stock.asset.status.cell.coverage");
	String coverageAllLabel = MessageUtil.getMessage("stock.asset.status.cell.coverage.all");
	String heldOnlyNote = MessageUtil.getMessage("stock.asset.status.combined.held.only");
	String heldOnlyDetailNote = MessageUtil.getMessage("stock.asset.status.combined.held.only.detail");
	String showHoldingsLabel = MessageUtil.getMessage("stock.analytics.account.holdings.show");
	String hideHoldingsLabel = MessageUtil.getMessage("stock.analytics.account.holdings.hide");
	String accountHoldingsDetailLabel = MessageUtil.getMessage("stock.analytics.account.holdings.detail");
	// 계좌마다 펼쳐지는 표가 전부 같은 이름이면 낭독기의 표 목록에서 구분이 안 된다
	// (실측 2026-09-12: "계좌 보유 종목 상세" 다섯 개). 이름에 계좌를 넣는다.
	String accountHoldingsDetailNamedPattern = MessageUtil.getMessage("stock.analytics.account.holdings.detail.named");
	String showStockAccountsLabel = MessageUtil.getMessage("stock.analytics.stock.accounts.show");
	String hideStockAccountsLabel = MessageUtil.getMessage("stock.analytics.stock.accounts.hide");
	String stockAccountsDetailLabel = MessageUtil.getMessage("stock.analytics.stock.accounts.detail.title");
	String stockAccountsDetailNamedPattern = MessageUtil.getMessage("stock.analytics.stock.accounts.detail.named");
	String stockWeightInStockLabel = MessageUtil.getMessage("stock.analytics.stock.accounts.weight.stock");
	// 보이는 글자는 짧게 - "보유 종목 보기 (3)" 은 좁은 이름 칸에서 세 줄로 접혀 줄이 두 배로 높았다(2026-12-24). 긴 이름은 aria-label 이 든다.
	String stocksToggleLabel = MessageUtil.getMessage("stock.analytics.toggle.stocks");
	String accountsToggleLabel = MessageUtil.getMessage("stock.analytics.toggle.accounts");
	String closeToggleLabel = MessageUtil.getMessage("stock.analytics.toggle.close");
	// 펼침 버튼도 줄마다 같은 글자다 - 실측 2026-09-12: "보유 종목 보기 (3) ▼" 2개 · "(4) ▼" 3개가 이름으로 갈리지 않았다.
	String accountHoldingsToggleAriaPattern = MessageUtil.getMessage("stock.page.dividend.monthly.reference.profile.action.aria");
	String accountSelectionHelpLabel = MessageUtil.getMessage("stock.analytics.account.selection.helper");
	String accountSelectionSummaryLabel = MessageUtil.getMessage("stock.analytics.account.selection.summary");
	String accountSelectionCountTemplate = MessageUtil.getMessage("stock.analytics.account.selection.count");
	String stockSelectionHelpLabel = MessageUtil.getMessage("stock.analytics.selection.helper");
	String stockSelectionSummaryLabel = MessageUtil.getMessage("stock.analytics.selection.summary");
	String stockSelectionCountTemplate = MessageUtil.getMessage("stock.analytics.selection.count");
	String stockSelectionClearLabel = MessageUtil.getMessage("stock.analytics.selection.clear");
	String stockSelectionWeightLabel = MessageUtil.getMessage("stock.analytics.selection.weight");
	String tagLabel = MessageUtil.getMessage("common.label.tag");
	String noDataLabel = MessageUtil.getMessage("common.message.no.data");
	Function<UUID, String> stockTagTooltipById = stockItemId -> {
		if (stockItemId == null || stockItemList == null) {
			return tagLabel + ": " + noDataLabel;
		}

		return stockItemList.stream()
			.filter(stockItem -> stockItem != null && stockItemId.equals(stockItem.id()))
			.findFirst()
			.map(stockItem -> stockItem.tags() != null && !stockItem.tags().isEmpty()
				? tagLabel + ": " + StockTagLabelUtil.join(stockItem.tags())
				: tagLabel + ": " + noDataLabel)
			.orElse(tagLabel + ": " + noDataLabel);
	};
}

<div class="flex flex-col gap-6">

	<%-- Section 1: 계좌별 현황 테이블 --%>
	<div data-asset-status-account-section>
		<%-- "현재가"는 마지막으로 수집된 종가라, 오늘 시세가 없으면 며칠 전 값일 수 있다.
			 어느 날 기준인지 밝혀 사용자가 실시간 시세로 오해하지 않게 한다. --%>
		<div class="flex flex-wrap items-baseline gap-2 mb-3">
			<h2 data-page-section>${accountSectionTitle}</h2>
			@if(priceBasisDate != null)
				<span class="text-xs text-base-content/60">${StockPriceBasisUtil.basisText(priceBasisIntradayTime, priceBasisDate)}</span>
			@endif
		</div>
		@if(accountTotalMap != null && !accountTotalMap.isEmpty())
			<div class="mb-3 flex flex-col gap-3">
				<p class="text-xs text-base-content/60 print:hidden">${accountSelectionHelpLabel}</p>
			<%-- 합계의 총손익이 대시보드보다 작거나 큰 까닭(다 비운 계좌의 몫)을 숫자로 적는다 - 종목 표와 같은 방식. --%>
			@if(notListedAccountCount > 0)
				!{String notListedAccountNote = MessageFormat.format(MessageUtil.getMessage("stock.asset.status.combined.held.only.account"), String.valueOf(notListedAccountCount), StockFormatUtil.signedWon(StockFormatUtil.displayWon(notListedAccountProfit)));}
				<p class="text-xs text-base-content/60" data-asset-status-account-gap-note data-amount-basis-text data-amount-basis="${notListedAccountNote}">${notListedAccountNote}</p>
			@endif
				<div class="selection-reveal"><div>
				<div class="rounded-box border border-secondary/15 bg-secondary/5 px-4 py-3"
					 data-asset-status-account-selection-summary
					 data-count-template="${accountSelectionCountTemplate}"
					 data-total-evaluation-amount="${totalEvaluationAmount != null ? totalEvaluationAmount.toPlainString() : BigDecimal.ZERO.toPlainString()}"
					 aria-live="polite">
					<div class="flex flex-wrap items-center justify-between gap-2">
						<div class="flex flex-wrap items-center gap-2">
							<h3 class="text-sm font-semibold">${accountSelectionSummaryLabel}</h3>
							<span class="badge badge-outline badge-sm" data-account-selection-count>${accountSelectionSummaryLabel}</span>
						</div>
						<button type="button" class="btn btn-xs self-start btn-outline" data-account-selection-clear>${stockSelectionClearLabel}</button>
					</div>
					<div class="selection-grid">
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${buyAmountLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-account-selection-buy-amount>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${evaluationAmountLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value text-principal" data-account-selection-evaluation-amount>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${evaluationProfitLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-account-selection-evaluation-profit>0</div>
							<div class="text-xs text-base-content/60" data-account-selection-profit-rate>(0.0%)</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${combinedProfitLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-account-selection-combined-profit data-selection-key>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${principalLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-account-selection-principal>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${principalReturnLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-account-selection-principal-return>0</div>
							<div class="text-xs text-base-content/60" data-account-selection-principal-return-rate>(0.0%)</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${weightLabel}</div>
							<div class="mt-1 tabular-nums font-semibold" data-account-selection-weight>0.0%</div>
						</div>
					</div>
				</div>
				</div></div>
			</div>
		@endif
		<style>
			<%-- 행의 첫 칸은 th(scope=row)다 - td 만 칠하면 체크박스 · 이름 칸만 선택 배경이 빠지고 왼쪽 선택 막대(td:first-child)는 아예 안 그려진다(사용자 제보 2026-09-28). --%>
			.asset-status-account-row-selected > :is(th, td) {
				background-color: color-mix(in oklch, var(--color-secondary) 10%, var(--color-base-100));
			}

			.asset-status-account-row-selected > :first-child {
				box-shadow: inset 3px 0 0 color-mix(in oklch, var(--color-secondary) 65%, transparent);
			}
		</style>
		@template._components.card(cssClass = "overflow-x-auto", bodyClass = "p-0 gap-0", body = @`
			<%-- 투자원금 열은 총손익 열까지 든 표(한국어 815px · 영어 919px)가 옆 메뉴 옆에 들어가는 1200px 부터 편다(실측 2026-12-24: 1024px 에서 컨테이너 751px 라 비중이 잘렸다).
			     매수 금액 열도 같은 이유로 md 부터다(700px 에서 703/666). 인쇄에는 스크롤이 없어 둘 다 항상 보인다. --%>
			<table class="table data-table phone-tight print-tight w-full" data-sortable-table data-asset-status-account-table aria-label="${accountSectionTitle}">
				<thead>
					<tr>
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "account", sortType = "text", label = accountLabel, buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "buyAmount", sortType = "number", label = buyAmountLabel, cellClass = "text-right hidden md:table-cell print:table-cell", hint = MessageUtil.getMessage("stock.asset.status.tip.buy.amount"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "evaluationAmount", sortType = "number", label = evaluationAmountLabel, cellClass = "text-right", buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "evaluationProfit", sortType = "number", label = evaluationProfitLabel, cellClass = "text-right hidden sm:table-cell print:table-cell", hint = MessageUtil.getMessage("stock.asset.status.tip.evaluation.profit"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "combinedProfit", sortType = "number", label = combinedProfitLabel, sub = MessageUtil.getMessage("stock.asset.status.col.combined.profit.sub"), cellClass = "text-right", hint = MessageUtil.getMessage("stock.asset.status.tip.combined.profit.account"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "principal", sortType = "number", label = principalLabel, cellClass = "text-right hidden min-[1200px]:table-cell print:table-cell", hint = MessageUtil.getMessage("stock.asset.status.tip.principal"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "principalReturn", sortType = "number", label = principalReturnLabel, cellClass = "text-right", hint = MessageUtil.getMessage("stock.asset.status.tip.principal.return"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "weight", sortType = "number", label = weightLabel, cellClass = "text-right", buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
					</tr>
				</thead>
				<tbody>
				@for(Map.Entry<UUID, TradeProfit> entry : accountTotalMap.entrySet())
					!{TradeProfit acc = entry.getValue();}
					!{List<AssetStatusAccountHoldingView> holdings = accountHoldingMap != null && accountHoldingMap.get(entry.getKey()) != null ? accountHoldingMap.get(entry.getKey()) : List.of();}
					<%-- 파생 수치는 StockAssetStatusUtil 이 계산하고 검사한다. 여기서는 꺼내 쓰기만 한다. --%>
					!{var accountRow = StockAssetStatusUtil.accountRow(acc, accountProfitBasisMap != null ? accountProfitBasisMap.get(entry.getKey()) : null, totalEvaluationAmount);}
					!{BigDecimal buyAmount = accountRow.buyAmount();}
					!{BigDecimal evaluationAmount = accountRow.evaluationAmount();}
					!{BigDecimal accountWeightPct = accountRow.weightPct();}
					!{BigDecimal evaluationProfitAmount = accountRow.evaluationProfit();}
					!{double evaluationProfitRate = accountRow.evaluationProfitRate();}
					!{BigDecimal profitBasis = accountRow.principal();}
					!{BigDecimal principalReturnAmount = accountRow.principalReturn();}
					!{double rate = accountRow.principalReturnRate();}
					!{var accountBreakdown = accountProfitBreakdown.getOrDefault(entry.getKey(), StockCombinedProfitUtil.Breakdown.ZERO);}
					!{String detailRowId = "asset-status-account-detail-" + (entry.getKey() != null ? entry.getKey().toString() : "account");}
					<tr
						data-account-selectable-row
						data-sortable-row
						data-selected="false"
						tabindex="0"
						aria-selected="false"
						data-row-select="${MessageUtil.getMessage("stock.table.row.select")}"
						data-account="${entry.getValue().accountName() != null ? entry.getValue().accountName() : ""}"
						data-buy-amount="${buyAmount.toPlainString()}"
						data-evaluation-amount="${evaluationAmount.toPlainString()}"
						data-evaluation-profit="${evaluationProfitAmount.toPlainString()}"
						data-combined-profit="${accountBreakdown.combinedProfit().toPlainString()}"
						data-principal="${profitBasis.toPlainString()}"
						data-principal-return="${principalReturnAmount.toPlainString()}"
						data-weight="${accountWeightPct.toPlainString()}"
						data-detail-row-id="${detailRowId}">
						<th scope="row">
							<%-- 넓은 화면에서는 버튼을 이름 옆에 둔다 - 아래에 두면 줄마다 15px 씩 높아진다. --%>
							<div class="min-[1440px]:flex min-[1440px]:items-center min-[1440px]:gap-2">
							<div class="font-semibold"><a href="${StockDetailLinkUtil.account(entry.getKey() != null ? entry.getKey().toString() : "")}" class="link link-hover">${entry.getValue().accountName()}</a></div>
							@if(holdings.isEmpty())
								<div class="text-xs text-base-content/60">${noHoldingsLabel}</div>
							@else
								<button type="button"
										class="btn btn-xs h-auto min-h-6 max-w-full whitespace-normal text-left max-sm:inline-block px-1 mt-1 min-[1440px]:mt-0 min-[1440px]:whitespace-nowrap text-xs text-base-content/60 hover:text-base-content btn-outline"
										data-account-detail-toggle="${detailRowId}"
										aria-controls="${detailRowId}"
										aria-expanded="false"
										aria-label="${MessageFormat.format(accountHoldingsToggleAriaPattern, showHoldingsLabel, entry.getValue().accountName() != null ? entry.getValue().accountName() : "")}"
										data-expand-label="${stocksToggleLabel}"
										data-collapse-label="${closeToggleLabel}"
										data-expand-aria="${MessageFormat.format(accountHoldingsToggleAriaPattern, showHoldingsLabel, entry.getValue().accountName() != null ? entry.getValue().accountName() : "")}"
										data-collapse-aria="${MessageFormat.format(accountHoldingsToggleAriaPattern, hideHoldingsLabel, entry.getValue().accountName() != null ? entry.getValue().accountName() : "")}">
									<span data-label>${stocksToggleLabel}</span>
									<span class="text-base-content/60">(${holdings.size()})</span>
									<span data-icon class="opacity-85">▼</span>
								</button>
							@endif
							</div>
						</th>
						<td class="text-right hidden md:table-cell print:table-cell amount-value text-base-content/60">
							${String.format("%,d", StockFormatUtil.displayWon(buyAmount))}
						</td>
						<td class="text-right font-semibold amount-value text-principal">
							${String.format("%,d", StockFormatUtil.displayWon(evaluationAmount))}
						</td>
						<td class="text-right hidden sm:table-cell print:table-cell">
							<div class="font-semibold amount-value ${StockFormatUtil.amountTone(evaluationProfitAmount)}">
								${StockFormatUtil.signedWon(StockFormatUtil.displayWon(evaluationProfitAmount))}
							</div>
							<div class="text-xs font-semibold ${StockFormatUtil.amountTone(evaluationProfitAmount)}">
								(${StockFormatUtil.signedPct(evaluationProfitRate, 1)})
							</div>
						</td>
						<td class="text-right font-semibold ${StockFormatUtil.amountTone(accountBreakdown.combinedProfit())}" data-account-total-profit>@template.stock.htmx.fragments.components.totalProfitCell(breakdown = accountBreakdown, evaluationRate = StockFormatUtil.signedPct(evaluationProfitRate, 1), alwaysBreakdown = true)</td>
						<%-- 원금이 계좌 설정의 수동 입력값이면 그 사실을 드러낸다. 표시가 없으면 계산 원가와
							 구분되지 않아, 그 설정이 사라져도 수익률만 조용히 달라진다. --%>
						!{boolean manualPrincipal = manualPrincipalAccountIds != null && manualPrincipalAccountIds.contains(entry.getKey());}
						<td class="text-right hidden min-[1200px]:table-cell print:table-cell amount-value text-base-content/60">
							${String.format("%,d", StockFormatUtil.displayWon(profitBasis))}
							@if(manualPrincipal)
								<span class="badge align-middle ml-1 badge-sm badge-outline">
									${MessageUtil.getMessage("stock.asset.status.label.manual.principal")}
								</span>
							@endif
						</td>
						<td class="text-right ${StockFormatUtil.amountTone(principalReturnAmount)}">
							<div class="font-semibold amount-value">
								${StockFormatUtil.signedWon(StockFormatUtil.displayWon(principalReturnAmount))}
							</div>
							<div class="text-xs font-semibold">
								(${StockFormatUtil.signedPct(rate, 1)})
							</div>
						</td>
						<td class="text-right text-base-content/70" style="${StockFormatUtil.weightBarStyle(accountWeightPct)}">${StockFormatUtil.pct(accountWeightPct.doubleValue(), 1)}</td>
					</tr>
					@if(!holdings.isEmpty())
						<tr id="${detailRowId}" class="hidden bg-base-200/40" data-account-detail-row>
							<td colspan="8" class="p-0">
								<%-- 휴대폰: 펼친 표가 바깥 표의 구르는 폭을 따라가 평가 손익이 잘렸다. 보이는 폭에 맞춰 붙여 둔다. --%>
								<div class="px-3 py-3 max-sm:sticky max-sm:left-0 max-sm:w-[calc(100vw-2.125rem)]">
									<div class="text-xs font-semibold text-base-content/60 mb-2">${accountHoldingsDetailLabel}</div>
									<div class="overflow-x-auto">
										<table class="table data-table phone-tight w-full" aria-label="${entry.getValue().accountName() != null && !entry.getValue().accountName().isBlank() ? MessageFormat.format(accountHoldingsDetailNamedPattern, entry.getValue().accountName()) : accountHoldingsDetailLabel}">
											<thead>
												<tr>
													<th scope="col">${stockNameLabel}</th>
													<th scope="col" class="text-right hidden sm:table-cell print:table-cell">${quantityLabel}</th>
													<th scope="col" class="text-right hidden lg:table-cell print:table-cell">${averageCostLabel}</th>
													<th scope="col" class="text-right hidden md:table-cell print:table-cell">${buyAmountLabel}</th>
													<th scope="col" class="text-right hidden lg:table-cell print:table-cell">${currentPriceLabel}</th>
													<th scope="col" class="text-right">${evaluationAmountLabel}</th>
													<th scope="col" class="text-right">${evaluationProfitLabel}</th>
													<th scope="col" class="text-right hidden xl:table-cell print:table-cell">${weightLabel}</th>
												</tr>
											</thead>
											<tbody>
												<%-- 같은 이유로 계좌 안 비중도 함께 배분한다(실측: 다섯 표 중 둘이 100.1%). --%>
												!{
													List<BigDecimal> holdingWeightValues = new ArrayList<>();
													for (AssetStatusAccountHoldingView weightHolding : holdings) {
														holdingWeightValues.add(weightHolding.accountWeightPct() != null ? weightHolding.accountWeightPct() : BigDecimal.ZERO);
													}
													List<String> holdingWeightShown = StockFormatUtil.balancedPct(holdingWeightValues, 1);
													Map<UUID, String> holdingWeightLabelById = new HashMap<>();
													int holdingWeightIndex = 0;
													for (AssetStatusAccountHoldingView weightHolding : holdings) {
														holdingWeightLabelById.put(weightHolding.stockItemId(), holdingWeightShown.get(holdingWeightIndex++));
													}
												}
												@for(AssetStatusAccountHoldingView holding : holdings)
													<tr>
														<th scope="row" class="font-semibold"><a href="${StockDetailLinkUtil.item(holding.stockItemId() != null ? holding.stockItemId().toString() : "")}" class="link link-hover">${holding.stockItemName() != null ? holding.stockItemName() : "-"}</a></th>
														<td class="text-right hidden sm:table-cell print:table-cell amount-value">${String.format("%,d", holding.holdingQuantity())}</td>
														<td class="text-right hidden lg:table-cell print:table-cell amount-value">${String.format("%,d", holding.averageBuyPrice() != null ? holding.averageBuyPrice().setScale(0, RoundingMode.HALF_UP).longValue() : 0)}</td>
														<td class="text-right hidden md:table-cell print:table-cell amount-value text-base-content/60">${String.format("%,d", StockFormatUtil.displayWon(holding.buyAmount()))}</td>
														<td class="text-right hidden lg:table-cell print:table-cell amount-value">${String.format("%,d", StockFormatUtil.displayWon(holding.currentPrice()))}</td>
														<td class="text-right amount-value text-principal">${String.format("%,d", StockFormatUtil.displayWon(holding.evaluationAmount()))}</td>
														<%-- 금액만 가린다 - 수익률(%)은 금액 숨김에도 보여야 한다(사용자 요청 2026-09-23). --%>
														<td class="text-right font-semibold ${StockFormatUtil.amountTone(holding.evaluationProfit())}">
															<span class="amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(holding.evaluationProfit()))}</span>
															<span class="text-xs print:block">(${StockFormatUtil.signedPct(holding.evaluationProfitRatePct() != null ? holding.evaluationProfitRatePct().doubleValue() : 0.0, 1)})</span>
														</td>
														<td class="text-right hidden xl:table-cell print:table-cell">
															<%-- 넓은 화면에서는 두 비중을 한 줄에 둔다. 종이와 좁은 화면은 두 줄. --%>
															<div class="min-[1440px]:flex min-[1440px]:justify-end min-[1440px]:gap-2 print:block">
																<div class="whitespace-nowrap date-whole text-xs text-base-content/70">${accountWeightLabel} ${holdingWeightLabelById.getOrDefault(holding.stockItemId(), StockFormatUtil.pct(holding.accountWeightPct() != null ? holding.accountWeightPct().doubleValue() : 0.0, 1))}</div>
																<div class="whitespace-nowrap date-whole text-xs text-base-content/60">${totalWeightLabel} ${StockFormatUtil.pct(holding.totalWeightPct() != null ? holding.totalWeightPct().doubleValue() : 0.0, 1)}</div>
															</div>
														</td>
													</tr>
												@endfor
											</tbody>
										</table>
									</div>
								</div>
							</td>
						</tr>
					@endif
				@endfor
				</tbody>
				<tfoot class="bg-base-200 font-semibold">
					!{var accountTotals = StockAssetStatusUtil.accountTotals(accountTotalMap, accountProfitBasisMap);}
					!{BigDecimal totalAccountEvaluationAmount = accountTotals.evaluationAmount();}
					!{BigDecimal totalBuyAmount = accountTotals.buyAmount();}
					!{BigDecimal totalPrincipal = accountTotals.principal();}
					!{BigDecimal totalAccountEvaluationProfit = accountTotals.evaluationProfit();}
					!{BigDecimal totalPrincipalReturnAmount = accountTotals.principalReturn();}
					!{double totalEvaluationProfitRate = accountTotals.evaluationProfitRate();}
					!{double totalPrincipalReturnRate = accountTotals.principalReturnRate();}
					<tr>
						<th scope="row">${totalLabel}</th>
						<td class="text-right hidden md:table-cell print:table-cell amount-value text-base-content/60">
							${String.format("%,d", StockFormatUtil.displayWon(totalBuyAmount))}
						</td>
						<td class="text-right amount-value text-principal">
							${String.format("%,d", StockFormatUtil.displayWon(totalAccountEvaluationAmount))}
						</td>
						<td class="text-right hidden sm:table-cell print:table-cell ${StockFormatUtil.amountTone(totalAccountEvaluationProfit)}">
							<div class="font-semibold amount-value">
								${StockFormatUtil.signedWon(StockFormatUtil.displayWon(totalAccountEvaluationProfit))}
							</div>
							<div class="text-xs font-semibold">
								(${StockFormatUtil.signedPct(totalEvaluationProfitRate, 1)})
							</div>
						</td>
						!{var accountBreakdownTotal = StockCombinedProfitUtil.total(accountProfitBreakdown);}
						<td class="text-right font-semibold ${StockFormatUtil.amountTone(accountBreakdownTotal.combinedProfit())}">@template.stock.htmx.fragments.components.totalProfitCell(breakdown = accountBreakdownTotal, evaluationRate = StockFormatUtil.signedPct(totalEvaluationProfitRate, 1), alwaysBreakdown = true)</td>
						<td class="text-right hidden min-[1200px]:table-cell print:table-cell amount-value text-base-content/60">
							${String.format("%,d", StockFormatUtil.displayWon(totalPrincipal))}
						</td>
						<td class="text-right ${StockFormatUtil.amountTone(totalPrincipalReturnAmount)}">
							<div class="font-semibold amount-value">
								${StockFormatUtil.signedWon(StockFormatUtil.displayWon(totalPrincipalReturnAmount))}
							</div>
							<div class="text-xs font-semibold">
								(${StockFormatUtil.signedPct(totalPrincipalReturnRate, 1)})
							</div>
						</td>
						<td class="text-right text-base-content/70">100.0%</td>
					</tr>
				</tfoot>
			</table>
		`)
	</div>

	<%-- Section 2: 종목별 집계 테이블 (계좌 통합) --%>
	<div data-asset-status-stock-section>
		<h2 class="mb-3" data-page-section="${stockSectionTitle}">${stockSectionTitle} <span class="text-xs font-normal text-base-content/60">(${allAccountsLabel})</span></h2>
		@if(stockAggregated != null && !stockAggregated.isEmpty())
			<div class="mb-3 flex flex-col gap-3">
				<p class="text-xs text-base-content/60 print:hidden">${stockSelectionHelpLabel}</p>
				<%-- 이 표에는 보유 중인 종목만 나온다. 실현손익·배당을 열로 넣으면서 밝히지 않으면
					 합계를 전체 누적으로 오해한다(실측 2026-09-03: 이미 다 판 34 종목에
					 실현 N · 배당 N 이 더 있다). --%>
				<%-- 얼마나 작은지도 적는다 - 실측 2026-09-11: 이 합계의 실현손익은 N 인데 대시보드·매매·
					 자산 성장은 N 를 적는다(차이 37.8%). 차이를 숫자로 밝히지 않으면
					 같은 이름의 값이 화면마다 다른 이유를 알 길이 없다. 판 종목이 없으면 종전 문구 그대로. --%>
				<p class="text-xs text-base-content/60" data-asset-status-held-only-note data-amount-basis-text data-amount-basis="${soldOutStockCount > 0 ? MessageFormat.format(heldOnlyDetailNote, String.valueOf(soldOutStockCount), String.format("%,d", StockFormatUtil.displayWon(soldOutRealizedProfit)), String.format("%,d", StockFormatUtil.displayWon(soldOutDividend))) : heldOnlyNote}">${soldOutStockCount > 0 ? MessageFormat.format(heldOnlyDetailNote, String.valueOf(soldOutStockCount), String.format("%,d", StockFormatUtil.displayWon(soldOutRealizedProfit)), String.format("%,d", StockFormatUtil.displayWon(soldOutDividend))) : heldOnlyNote}</p>
				<div class="selection-reveal"><div>
				<div class="rounded-box border border-info/15 bg-info/5 px-4 py-3"
					 data-asset-status-stock-selection-summary
					 data-count-template="${stockSelectionCountTemplate}"
					 data-total-evaluation-amount="${totalEvaluationAmount != null ? totalEvaluationAmount.toPlainString() : BigDecimal.ZERO.toPlainString()}"
					 aria-live="polite">
					<div class="flex flex-wrap items-center justify-between gap-2">
						<div class="flex flex-wrap items-center gap-2">
							<h3 class="text-sm font-semibold">${stockSelectionSummaryLabel}</h3>
							<span class="badge badge-info badge-outline badge-sm" data-selection-count>${stockSelectionSummaryLabel}</span>
						</div>
						<button type="button" class="btn btn-xs self-start btn-outline" data-selection-clear>${stockSelectionClearLabel}</button>
					</div>
					<div class="selection-grid">
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${buyAmountLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-selection-buy-amount>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${evaluationAmountLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value text-principal" data-selection-evaluation-amount>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${evaluationProfitLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-selection-evaluation-profit>0</div>
							<div class="text-xs text-base-content/60" data-selection-profit-rate>(0.0%)</div>
						</div>
						<%-- 표의 열과 같은 차례로 실현손익 · 누적 배당 · 합산 손익(사용자 요청 2026-10-27). 값은 행의 data-realized-profit ·
						     data-dividend-total · data-combined-profit 을 더한다 - 합산 손익 = 평가손익 + 실현손익 + 배당(행마다 서버가 낸 값의 합). --%>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${realizedProfitLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-selection-realized-profit>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${dividendTotalLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value text-dividend" data-selection-dividend-total>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${combinedProfitLabel}</div>
							<div class="mt-1 tabular-nums font-semibold amount-value" data-selection-combined-profit data-selection-key>0</div>
						</div>
						<div class="rounded-box bg-base-100/80 px-3 py-2">
							<div class="text-xs text-base-content/60">${stockSelectionWeightLabel}</div>
							<%-- 비중은 금액이 아니라 비율이다 - 금액 숨김에도 보인다(사용자 결정 2026-09-23, 계좌 쪽 선택 합산과 같게). --%>
							<div class="mt-1 tabular-nums font-semibold" data-selection-weight>0.0%</div>
						</div>
					</div>
				</div>
				</div></div>
			</div>
		@endif
		<style>
			.asset-status-stock-row {
				cursor: pointer;
			}

			<%-- 행의 첫 칸은 th(scope=row)다 - td 만 칠하면 체크박스 · 이름 칸만 선택 배경이 빠지고 왼쪽 선택 막대(td:first-child)는 아예 안 그려진다(사용자 제보 2026-09-28). --%>
			.asset-status-stock-row.asset-status-stock-row-selected > :is(th, td) {
				background-color: color-mix(in oklch, var(--color-info) 10%, var(--color-base-100));
			}

			.asset-status-stock-row.asset-status-stock-row-selected > :first-child {
				box-shadow: inset 3px 0 0 color-mix(in oklch, var(--color-info) 65%, transparent);
			}

			.asset-status-stock-row:focus-visible {
				outline: 2px solid color-mix(in oklch, var(--color-info) 35%, transparent);
				outline-offset: -2px;
			}
		</style>
		@template._components.card(cssClass = "overflow-x-auto", bodyClass = "p-0 gap-0", body = @`
			<%-- 평균 단가·실현 손익·누적 배당 열은 xl(1280px)에서 폈는데, 그 폭에서 이 표는 1,125px 이 필요하고 본문 열은 1,022px 뿐이다.
			     실측 2026-09-10: 1279px 8열·표 N·넘침 0 → 1280px 11열·표 N·컨테이너 N·넘침 103 → 1366px 17 → 1400px 0. 2026-09-10 헤더 접기 뒤 최소폭이 1,063px 이 되어 1340px 부터 넘침 0(1320px 1).
			     2026-12-18 재측정: 금액이 길어져 1345px 에서 80px 넘쳤다(총손익 칸이 잘림) -> 1440px 부터 편다. 그 아래 폭은 총손익 칸의 내역이 실현 · 배당을 보인다.
			     넓혔는데 더 나빠지는 구간이라 실제로 들어가는 폭에서 편다. 같은 파일의 계좌별 보유 상세 표(47열)는 xl 에서 들어가므로 그대로 둔다.
			     총손익은 모든 폭에서 보인다(사용자 요청 2026-12-18). 자리를 내려고 보유 기간 · 비중은 xl 아래에서 이름 · 평가 금액 밑으로, 평가 손익은 sm 아래에서 총손익 내역으로 접는다 -
			     칸만 켜면 375px 에서 287px 넘쳐 총손익이 화면 밖에 있었다. 종이도 접은 모양으로 찍는다 - 열로 다 펴면 A4(여백 뺀 718px)에서 775px 이라 비중이 잘렸고, 접으면 684px 로 들어간다.
			     세로 인쇄에서는 평균 단가 · 현재가도 매수 금액 · 평가 금액 밑으로 접는다 - 종목명 칸이 44px 로 눌려 이름이 네댓 줄로 쌓였다(사용자 요청 2026-12-18). --%>
			<table class="table data-table w-full print-dense" data-sortable-table data-asset-status-stock-table aria-label="${stockSectionTitle}">
				<thead>
					<tr>
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "stockName", sortType = "text", label = stockNameLabel, cellClass = "max-sm:px-1.5 max-sm:text-xs min-[1440px]:min-w-48", buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						<%-- 보유 기간은 종목 이름 다음에 온다 - "이 종목을 언제부터 들고 있나" 는 이름 바로 옆에서 읽힌다.
						     정렬 값은 행의 data-holding-days(일수)다. '6년 6개월' 같은 표시 문자열로 정렬하면 6개월이 6년보다 뒤에 온다. --%>
						<th scope="col" class="hidden xl:table-cell">
							<button type="button"
									class="btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content"
									data-sort-key="holdingDays"
									data-sort-type="number">
								<%-- 한국어는 음절 사이에서도 줄을 바꿔 좁은 화면 + 큰 글꼴에서 "보/유/기/간" 한 글자씩 쌓였다(2026-10-02) - 띄어쓰기에서만 바꾼다. --%>
								<span class="break-keep">${holdingPeriodLabel}</span>
								<span data-sort-indicator aria-hidden="true" class="sort-arrow">↕</span>
							</button>
						</th>
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "quantity", sortType = "number", label = stockTableQuantityLabel, cellClass = "text-right hidden lg:table-cell print:table-cell", buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "averageCost", sortType = "number", label = averageCostLabel, cellClass = "text-right hidden min-[1440px]:table-cell print:table-cell print:portrait:hidden", buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "buyAmount", sortType = "number", label = buyAmountLabel, cellClass = "text-right hidden sm:table-cell print:table-cell", hint = MessageUtil.getMessage("stock.asset.status.tip.buy.amount"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "currentPrice", sortType = "number", label = currentPriceLabel, cellClass = "text-right hidden lg:table-cell print:table-cell print:portrait:hidden", buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "evaluationAmount", sortType = "number", label = evaluationAmountLabel, cellClass = "text-right max-sm:px-1 max-sm:text-xs", buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "evaluationProfit", sortType = "number", label = evaluationProfitLabel, cellClass = "text-right hidden sm:table-cell print:table-cell", hint = MessageUtil.getMessage("stock.asset.status.tip.evaluation.profit"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "realizedProfit", sortType = "number", label = realizedProfitLabel, cellClass = "text-right hidden min-[1440px]:table-cell print:table-cell", hint = MessageUtil.getMessage("stock.realized.basis.note"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "dividendTotal", sortType = "number", label = dividendTotalLabel, cellClass = "text-right hidden min-[1440px]:table-cell print:table-cell", hint = MessageUtil.getMessage("stock.asset.status.tip.dividend.total"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "combinedProfit", sortType = "number", label = combinedProfitLabel, sub = MessageUtil.getMessage("stock.asset.status.col.combined.profit.sub"), cellClass = "text-right max-sm:px-1 max-sm:text-xs", hint = MessageUtil.getMessage("stock.asset.status.tip.combined.profit"), buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
						@template.stock.htmx.fragments.components.sortButtonHeader(sortKey = "weight", sortType = "number", label = weightLabel, cellClass = "text-right hidden xl:table-cell", buttonClass = "btn btn-ghost btn-xs h-auto min-h-6 px-1 text-xs text-base-content/60 hover:text-base-content")
					</tr>
				</thead>
				<tbody>
					@if(stockAggregated == null || stockAggregated.isEmpty())
						@template._components.emptyState(message = noHoldingsLabel, colspan = 12, padding = "py-10")
					@else
						<%-- 비중은 행마다 따로 반올림하면 표시값의 합이 어긋난다(실측 2026-09-11: 이 표 9행이 99.9%).
						     한 번에 최대잔여법으로 배분해 합이 100.0% 가 되게 한다. --%>
						!{
							List<BigDecimal> stockWeightValues = new ArrayList<>();
							for (TradeProfit weightItem : stockAggregated) {
								stockWeightValues.add(StockAssetStatusUtil.stockRow(weightItem, totalEvaluationAmount).totalWeightPct());
							}
							List<String> stockWeightShown = StockFormatUtil.balancedPct(stockWeightValues, 1);
							Map<UUID, String> stockWeightLabelById = new HashMap<>();
							int stockWeightIndex = 0;
							for (TradeProfit weightItem : stockAggregated) {
								stockWeightLabelById.put(weightItem.stockItemId(), stockWeightShown.get(stockWeightIndex++));
							}
						}
						@for(TradeProfit item : stockAggregated)
							!{var stockRow = StockAssetStatusUtil.stockRow(item, totalEvaluationAmount);}
							!{BigDecimal evalProfitRate = stockRow.evaluationProfitRatePct();}
							!{BigDecimal totalWeightPct = stockRow.totalWeightPct();}
							!{String stockTagTooltip = stockTagTooltipById.apply(item.stockItemId());}
							!{var breakdown = stockProfitBreakdown != null && stockProfitBreakdown.get(item.stockItemId()) != null
								? stockProfitBreakdown.get(item.stockItemId())
								: StockCombinedProfitUtil.Breakdown.ZERO;}
							!{LocalDate firstBuyDate = firstBuyDateByStockItem == null ? null : firstBuyDateByStockItem.get(item.stockItemId());}
							!{List<AssetStatusStockAccountView> holdingAccounts = stockHoldingAccountMap != null && stockHoldingAccountMap.get(item.stockItemId()) != null ? stockHoldingAccountMap.get(item.stockItemId()) : List.of();}
							!{String stockDetailRowId = "asset-status-stock-detail-" + (item.stockItemId() != null ? item.stockItemId().toString() : "stock");}
							!{String stockRowName = item.stockItemName() != null ? item.stockItemName() : "";}
							!{var holdingReturn = StockHoldingReturnUtil.of(firstBuyDate, holdingBasisDate, cashFlowsByStockItem == null ? null : cashFlowsByStockItem.get(item.stockItemId()), item.evaluationAmount(), item.evaluationProfit(), breakdown.dividendTotal());}
							!{String holdingPeriodText = holdingReturn.periodText();}
							<%-- 배당 상쇄율은 평가손익이 마이너스일 때만 뜻이 있다 - 덮을 것이 없으면 적지 않는다. --%>
							!{String coverageText = holdingReturn.coveragePct() == null || breakdown.dividendTotal().signum() <= 0 ? ""
								: (holdingReturn.coveragePct() >= 100 ? coverageAllLabel : MessageFormat.format(coveragePattern, String.valueOf(holdingReturn.coveragePct())));}
							!{String annualizedText = holdingReturn.annualizedPct() == null ? ""
								: MessageFormat.format(annualizedPattern, StockFormatUtil.signedPct(holdingReturn.annualizedPct().doubleValue(), 1));}
							<%-- 보유 1 년 미만은 연환산이 확대된 값이다(실측 2026-09-14: 117 일 -6.0% -> 연 -17.5%). 무슨 값인지 근거를 함께 준다. --%>
							!{String annualizedNote = holdingReturn.shortTerm()
								? MessageFormat.format(annualizedShortPattern, String.valueOf(holdingReturn.holdingDays()))
								: annualizedNameLabel;}
							<tr class="asset-status-stock-row"
								data-sortable-row
								data-stock-selectable-row
								tabindex="0"
								aria-selected="false"
								data-row-select="${MessageUtil.getMessage("stock.table.row.select")}"
								data-stock-name="${item.stockItemName() != null ? item.stockItemName() : ""}"
								data-quantity="${BigDecimal.valueOf(item.holdingQuantity()).toPlainString()}"
								data-average-cost="${item.averageBuyPrice() != null ? item.averageBuyPrice().toPlainString() : BigDecimal.ZERO.toPlainString()}"
								data-buy-amount="${item.totalBuyCost() != null ? item.totalBuyCost().toPlainString() : BigDecimal.ZERO.toPlainString()}"
								data-current-price="${item.currentPrice() != null ? item.currentPrice().toPlainString() : BigDecimal.ZERO.toPlainString()}"
								data-evaluation-amount="${item.evaluationAmount() != null ? item.evaluationAmount().toPlainString() : BigDecimal.ZERO.toPlainString()}"
								data-evaluation-profit="${item.evaluationProfit() != null ? item.evaluationProfit().toPlainString() : BigDecimal.ZERO.toPlainString()}"
								data-weight="${totalWeightPct.toPlainString()}"
								data-realized-profit="${breakdown.realizedProfit().toPlainString()}"
								data-dividend-total="${breakdown.dividendTotal().toPlainString()}"
								data-combined-profit="${breakdown.combinedProfit().toPlainString()}"
								data-holding-days="${holdingReturn.holdingDays()}"
								data-detail-row-id="${stockDetailRowId}">
								<th scope="row" class="font-semibold max-sm:px-1.5 max-sm:text-xs">
									<%-- 한 덩어리로 감싸야 이름 · 단추 · 작은 그래프가 체크박스 옆 같은 자리에서 시작한다(.row-select-box + div). --%>
									<div>
									<div>@if(stockTagTooltip != null && !stockTagTooltip.isBlank())@template._components.ui.tooltip(text = stockTagTooltip, placement = "top", focusable = false, content = @`<a href="${StockDetailLinkUtil.item(item.stockItemId() != null ? item.stockItemId().toString() : "")}" class="link link-hover">${item.stockItemName() != null ? item.stockItemName() : "-"}</a>`)@else<a href="${StockDetailLinkUtil.item(item.stockItemId() != null ? item.stockItemId().toString() : "")}" class="link link-hover">${item.stockItemName() != null ? item.stockItemName() : "-"}</a>@endif</div>
									@if(holdingReturn.hasPeriod())
										<div class="text-xs font-normal text-base-content/60 break-keep clear-left xl:hidden" data-holding-period-folded>${holdingPeriodLabel} ${holdingPeriodText}</div>
									@endif
									<%-- 계좌 표의 "보유 종목 보기" 와 같은 모양 · 같은 여닫기(assetStatus.ts). 이름에 종목을 넣는다 - 줄마다 같은 글자면 버튼끼리 갈리지 않는다. --%>
									@if(!holdingAccounts.isEmpty())
										<button type="button"
												class="btn btn-xs h-auto min-h-6 max-w-full whitespace-normal max-sm:inline-block min-[1440px]:whitespace-nowrap text-left px-1 mt-1 text-xs font-normal text-base-content/60 hover:text-base-content btn-outline"
												data-stock-detail-toggle="${stockDetailRowId}"
												aria-controls="${stockDetailRowId}"
												aria-expanded="false"
												aria-label="${MessageFormat.format(accountHoldingsToggleAriaPattern, showStockAccountsLabel, stockRowName)}"
												data-expand-label="${accountsToggleLabel}"
												data-collapse-label="${closeToggleLabel}"
												data-expand-aria="${MessageFormat.format(accountHoldingsToggleAriaPattern, showStockAccountsLabel, stockRowName)}"
												data-collapse-aria="${MessageFormat.format(accountHoldingsToggleAriaPattern, hideStockAccountsLabel, stockRowName)}">
											<span data-label>${accountsToggleLabel}</span>
											<span class="text-base-content/60">(${holdingAccounts.size()})</span>
											<span data-icon class="opacity-85">▼</span>
										</button>
									@endif
									<%-- 최근 6개월 종가 추이(2026-12-02). 열을 늘리면 인쇄 지면 폭(782px)을 넘어 이름 칸 둘째 줄에 둔다 - 종이에는 찍지 않는다. --%>
									!{var sparkline = sparklineByStockItem == null ? null : sparklineByStockItem.get(item.stockItemId());}
									@if(sparkline != null)@template._components.ui.sparkline(points = sparkline.points(), tone = sparkline.trend() > 0 ? "text-profit" : sparkline.trend() < 0 ? "text-loss" : "text-base-content/60", tip = java.text.MessageFormat.format(io.github.luversof.boot.context.support.MessageUtil.getMessage("stock.asset.status.sparkline.tip"), net.luversof.web.gate.stock.util.StockFormatUtil.signedPct(sparkline.changePct().doubleValue(), 1), sparkline.from().toString(), sparkline.to().toString()), cssClass = "mt-1 ml-1")@endif
									</div>
								</th>
								<%-- "6년 6개월" 이 "6개 / 월" 로 갈리지 않게 띄어쓰기에서만 줄을 바꾼다(2026-10-02, 375px · 글꼴 200%). --%>
								<td class="text-base-content/70 break-keep hidden xl:table-cell" data-holding-period>
									@if(holdingReturn.hasPeriod())
										<span class="tooltip" data-tip="${MessageFormat.format(holdingSincePattern, firstBuyDate.toString())}">${holdingPeriodText}</span><span class="sr-only">, ${MessageFormat.format(holdingSincePattern, firstBuyDate.toString())}</span>
									@else
										<%-- 최초 매수일을 모르는 종목. 빈 칸은 "0 일"로 읽히므로 사유를 적는다. --%>
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${holdingPeriodUnknownLabel}">-</span><span class="sr-only">${holdingPeriodUnknownLabel}</span>
									@endif
								</td>
								<td class="text-right hidden lg:table-cell print:table-cell amount-value">${String.format("%,d", item.holdingQuantity())}</td>
								<td class="text-right hidden min-[1440px]:table-cell print:table-cell print:portrait:hidden amount-value">${String.format("%,d", item.averageBuyPrice() != null ? item.averageBuyPrice().setScale(0, RoundingMode.HALF_UP).longValue() : 0)}</td>
								<td class="text-right hidden sm:table-cell print:table-cell text-base-content/60">
									<span class="amount-value">${String.format("%,d", StockFormatUtil.displayWon(item.totalBuyCost()))}</span>
									<div class="hidden print:portrait:block date-whole text-2xs font-normal text-base-content/60" data-average-cost-folded>${averageCostLabel} <span class="amount-value">${String.format("%,d", item.averageBuyPrice() != null ? item.averageBuyPrice().setScale(0, RoundingMode.HALF_UP).longValue() : 0)}</span></div>
								</td>
								<td class="text-right hidden lg:table-cell print:table-cell print:portrait:hidden amount-value">${String.format("%,d", StockFormatUtil.displayWon(item.currentPrice()))}</td>
								<td class="text-right font-semibold max-sm:px-1 max-sm:text-xs">
									<span class="amount-value text-principal">${String.format("%,d", StockFormatUtil.displayWon(item.evaluationAmount()))}</span>
									<div class="hidden print:portrait:block date-whole text-2xs font-normal text-base-content/60" data-current-price-folded>${currentPriceLabel} <span class="amount-value">${String.format("%,d", StockFormatUtil.displayWon(item.currentPrice()))}</span></div>
									<div class="text-xs font-normal text-base-content/60 xl:hidden" data-weight-folded>${weightLabel} ${stockWeightLabelById.getOrDefault(item.stockItemId(), StockFormatUtil.pct(totalWeightPct.doubleValue(), 1))}</div>
								</td>
								<td class="text-right font-semibold hidden sm:table-cell print:table-cell ${StockFormatUtil.amountTone(item.evaluationProfit())}">
									<span class="amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(item.evaluationProfit()))}</span>
									<%-- 비율은 계좌 표처럼 늘 아랫줄에 둔다 - 옆에 두면 칸이 넓어져 1536px 에서 종목명이 세 줄로 눌렸고, 줄마다 옆 · 아래가 섞였다. --%>
									<div class="text-xs">(${StockFormatUtil.signedPct(evalProfitRate.doubleValue(), 1)})</div>
								@if(!coverageText.isEmpty())
									<%-- 배당이 이 평가손실의 얼마를 덮었나. 자산 현황에 따로 있던 카드가 막대 두 개로 말하던 값인데, 막대는 줄 안에서 정규화돼 늘 한쪽이 100%였다(=배지와 같은 말). --%>
									<div class="text-xs font-normal text-dividend break-keep" data-dividend-coverage data-coverage-pct="${holdingReturn.coveragePct()}">${coverageText}</div>
								@endif
								</td>
								<%-- 판 적이 없으면 실현손익은 0 이 아니라 '없음' 이다. 배당도 마찬가지. --%>
								<td class="text-right hidden min-[1440px]:table-cell print:table-cell">
									@if(breakdown.realizedProfit().signum() != 0)
										<span class="amount-value ${StockFormatUtil.amountTone(breakdown.realizedProfit())}">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(breakdown.realizedProfit()))}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${MessageUtil.getMessage("stock.profit.realized.none")}">-</span><span class="sr-only">${MessageUtil.getMessage("stock.profit.realized.none")}</span>
									@endif
								</td>
								<td class="text-right hidden min-[1440px]:table-cell print:table-cell">
									@if(breakdown.dividendTotal().signum() != 0)
										<span class="amount-value text-dividend">${String.format("%,d", StockFormatUtil.displayWon(breakdown.dividendTotal()))}</span>
										<%-- 누적 배당의 연 수익률(사용자 요청 2026-09-28) - 배당 탭 연 수익률과 같은 잣대: 누적 배당 x 365 / 첫 매수일부터 날마다 들고 있던 원금의 합. --%>
										@if(dividendAnnualizedByStockItem != null && dividendAnnualizedByStockItem.get(item.stockItemId()) != null)
											<div class="text-xs font-normal text-dividend tooltip" data-dividend-annualized data-tip="${MessageUtil.getMessage("stock.asset.status.dividend.annualized.desc")}">${StockViewSupport.msg("stock.dividend.yield.ttm.value", StockFormatUtil.pct(dividendAnnualizedByStockItem.get(item.stockItemId()).doubleValue(), 2))}</div>
										@endif
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${MessageUtil.getMessage("stock.dividend.received.none")}">-</span><span class="sr-only">${MessageUtil.getMessage("stock.dividend.received.none")}</span>
									@endif
								</td>
								<td class="text-right font-semibold max-sm:px-1 max-sm:text-xs ${StockFormatUtil.amountTone(breakdown.combinedProfit())}">
									@template.stock.htmx.fragments.components.totalProfitCell(breakdown = breakdown, annualizedText = annualizedText, annualizedNote = annualizedNote, shortTerm = holdingReturn.shortTerm(), evaluationRate = StockFormatUtil.signedPct(evalProfitRate.doubleValue(), 1))
								</td>
								<%-- 비중 막대(2026-10-28): 숫자만으로는 82% 와 5% 의 차이를 읽어야 했다. 글자는 그대로, 배경만. --%>
								<td class="text-right text-base-content/70 hidden xl:table-cell" style="${StockFormatUtil.weightBarStyle(totalWeightPct)}">${stockWeightLabelById.getOrDefault(item.stockItemId(), StockFormatUtil.pct(totalWeightPct.doubleValue(), 1))}</td>
							</tr>
							<%-- 이 종목을 가진 계좌들. 계좌 표의 보유 종목 상세와 같은 계좌 x 종목 행이라, 종이에는 계좌 표 쪽만 펼쳐 찍는다(같은 내용이 두 번 찍히지 않게). --%>
							@if(!holdingAccounts.isEmpty())
								<tr id="${stockDetailRowId}" class="hidden bg-base-200/40" data-stock-detail-row>
									<td colspan="12" class="p-0">
										<div class="px-3 py-3 max-sm:px-1.5">
											<div class="text-xs font-semibold text-base-content/60 mb-2">${stockAccountsDetailLabel}</div>
											<%-- contain: 안쪽 표의 폭이 바깥 표를 밀지 않는다 - 펼치면 360px 에서 45px 넘쳐 총손익이 잘렸다(2026-12-18). --%>
											<div class="overflow-x-auto contain-inline-size">
												<table class="table data-table phone-tight w-full" aria-label="${!stockRowName.isBlank() ? MessageFormat.format(stockAccountsDetailNamedPattern, stockRowName) : stockAccountsDetailLabel}">
													<thead>
														<tr>
															<th scope="col" class="max-sm:px-1 max-sm:text-xs">${accountLabel}</th>
															<th scope="col" class="text-right hidden sm:table-cell print:table-cell">${quantityLabel}</th>
															<th scope="col" class="text-right hidden lg:table-cell print:table-cell">${averageCostLabel}</th>
															<th scope="col" class="text-right hidden md:table-cell print:table-cell">${buyAmountLabel}</th>
															<th scope="col" class="text-right max-sm:px-1 max-sm:text-xs">${evaluationAmountLabel}</th>
															<th scope="col" class="text-right max-sm:px-1 max-sm:text-xs">${evaluationProfitLabel}</th>
															<th scope="col" class="text-right hidden xl:table-cell print:table-cell">${weightLabel}</th>
														</tr>
													</thead>
													<tbody>
														<%-- 종목 안 비중은 함께 배분해 합이 100.0% 가 되게 한다(계좌 표 펼침과 같은 이유). --%>
														!{
															List<BigDecimal> accountShareValues = new ArrayList<>();
															for (AssetStatusStockAccountView shareAccount : holdingAccounts) {
																accountShareValues.add(shareAccount.stockWeightPct() != null ? shareAccount.stockWeightPct() : BigDecimal.ZERO);
															}
															List<String> accountShareShown = StockFormatUtil.balancedPct(accountShareValues, 1);
														}
														@for(int accountIndex = 0; accountIndex < holdingAccounts.size(); accountIndex++)
															!{AssetStatusStockAccountView holdingAccount = holdingAccounts.get(accountIndex);}
															<tr data-stock-detail-account="${holdingAccount.accountId() != null ? holdingAccount.accountId().toString() : ""}">
																<th scope="row" class="font-semibold max-sm:px-1 max-sm:text-xs"><a href="${StockDetailLinkUtil.account(holdingAccount.accountId() != null ? holdingAccount.accountId().toString() : "")}" class="link link-hover">${holdingAccount.accountName() != null ? holdingAccount.accountName() : "-"}</a></th>
																<td class="text-right hidden sm:table-cell print:table-cell amount-value">${String.format("%,d", holdingAccount.holdingQuantity())}</td>
																<td class="text-right hidden lg:table-cell print:table-cell amount-value">${String.format("%,d", holdingAccount.averageBuyPrice() != null ? holdingAccount.averageBuyPrice().setScale(0, RoundingMode.HALF_UP).longValue() : 0)}</td>
																<td class="text-right hidden md:table-cell print:table-cell amount-value text-base-content/60">${String.format("%,d", StockFormatUtil.displayWon(holdingAccount.buyAmount()))}</td>
																<td class="text-right amount-value text-principal max-sm:px-1 max-sm:text-xs">${String.format("%,d", StockFormatUtil.displayWon(holdingAccount.evaluationAmount()))}</td>
																<%-- 금액만 가린다 - 수익률(%)은 금액 숨김에도 보여야 한다(사용자 요청 2026-09-23). --%>
																<td class="text-right font-semibold max-sm:px-1 max-sm:text-xs ${StockFormatUtil.amountTone(holdingAccount.evaluationProfit())}">
																	<span class="amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(holdingAccount.evaluationProfit()))}</span>
																	<span class="text-xs print:block">(${StockFormatUtil.signedPct(holdingAccount.evaluationProfitRatePct() != null ? holdingAccount.evaluationProfitRatePct().doubleValue() : 0.0, 1)})</span>
																</td>
																<td class="text-right hidden xl:table-cell print:table-cell">
																	<%-- 넓은 화면에서는 두 비중을 한 줄에 둔다. 종이와 좁은 화면은 두 줄. --%>
																	<div class="min-[1440px]:flex min-[1440px]:justify-end min-[1440px]:gap-2 print:block">
																		<div class="whitespace-nowrap date-whole text-xs text-base-content/70">${stockWeightInStockLabel} ${accountShareShown.get(accountIndex)}</div>
																		<div class="whitespace-nowrap date-whole text-xs text-base-content/60">${totalWeightLabel} ${StockFormatUtil.pct(holdingAccount.totalWeightPct() != null ? holdingAccount.totalWeightPct().doubleValue() : 0.0, 1)}</div>
																	</div>
																</td>
															</tr>
														@endfor
													</tbody>
												</table>
											</div>
										</div>
									</td>
								</tr>
							@endif
						@endfor
					@endif
				</tbody>
				<tfoot class="bg-base-200 font-semibold">
					!{BigDecimal totalStockBuyAmount = StockAssetStatusUtil.totalBuyCost(stockAggregated);}
					<tr>
						<th scope="row" class="max-sm:px-1.5 max-sm:text-xs">${totalLabel}</th>
						<%-- 보유 기간 열은 합계가 없다(기간을 더할 수는 없다). 칸 수만 맞춘다. --%>
						<td class="hidden xl:table-cell"></td>
						<td class="hidden lg:table-cell print:table-cell"></td>
						<td class="hidden min-[1440px]:table-cell print:table-cell print:portrait:hidden"></td>
						<td class="text-right hidden sm:table-cell print:table-cell amount-value text-base-content/60">${String.format("%,d", StockFormatUtil.displayWon(totalStockBuyAmount))}</td>
						<td class="hidden lg:table-cell print:table-cell print:portrait:hidden"></td>
						<td class="text-right amount-value text-principal max-sm:px-1 max-sm:text-xs">${String.format("%,d", StockFormatUtil.displayWon(totalEvaluationAmount))}</td>
						<td class="text-right font-semibold amount-value hidden sm:table-cell print:table-cell ${StockFormatUtil.amountTone(totalEvaluationProfit)}">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(totalEvaluationProfit))}<div class="text-xs">(${StockFormatUtil.signedPct(StockAssetStatusUtil.ratePct(totalEvaluationProfit, totalStockBuyAmount), 1)})</div></td>
						<td class="text-right hidden min-[1440px]:table-cell print:table-cell ${StockFormatUtil.amountTone(stockProfitBreakdownTotal.realizedProfit())}"><span class="amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(stockProfitBreakdownTotal.realizedProfit()))}</span></td>
						<td class="text-right hidden min-[1440px]:table-cell print:table-cell"><span class="amount-value text-dividend">${String.format("%,d", StockFormatUtil.displayWon(stockProfitBreakdownTotal.dividendTotal()))}</span></td>
						<td class="text-right font-semibold max-sm:px-1 max-sm:text-xs ${StockFormatUtil.amountTone(stockProfitBreakdownTotal.combinedProfit())}">@template.stock.htmx.fragments.components.totalProfitCell(breakdown = stockProfitBreakdownTotal)</td>
						<td class="text-right text-base-content/70 hidden xl:table-cell">${totalEvaluationAmount != null && totalEvaluationAmount.compareTo(BigDecimal.ZERO) > 0 ? "100.0%" : "0.0%"}</td>
					</tr>
				</tfoot>
			</table>
		`)
	</div>

</div>

<%-- 브라우저 동작(상세 펼침·정렬·선택 합계)은 /js/stock/assetStatus.js 에 있다(태그 툴팁은 공용 _components/ui/tooltip.jte).
	 2026-09-08 까지 여기 669 줄 인라인 스크립트였다 - JTE 식이 없는 순수 JS 라 파일로 뺐다.
	 모듈 스크립트는 문서당 한 번 실행되고, 재스왑은 htmx:afterSettle 에서 다시 초기화한다. --%>
<script type="module" src="/js/stock/assetStatus.js"></script>
