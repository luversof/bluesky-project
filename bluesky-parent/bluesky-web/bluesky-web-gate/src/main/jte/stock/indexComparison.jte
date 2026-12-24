@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
@import java.util.stream.Stream
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil

@param net.luversof.web.gate.view.PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param boolean loadError = false
<%-- false 면 종목과 코스피200 모두 배당을 빼고 견준다(?dividends=false) --%>
@param boolean dividends = true
@param IndexComparisonViewSupport.DividendEffectTable effect = null
<%-- 배당을 뺀 코스피200 시세가 늦게 시작할 때 그 첫날 --%>
@param java.time.LocalDate excludedSince = null
@param IndexComparisonClient.Comparison comparison = null
<%-- 배당을 반대로 센 비교. 손익 흐름에 점선으로 겹친다 --%>
@param IndexComparisonClient.Comparison otherComparison = null
<%-- 산 돈을 견줄 종목. 월배당 ETF 에 가진 개별 주식을 더한 것(2026-12-24) --%>
@param List<IndexComparisonClient.Item> moneyItems = List.of()
@param List<IndexComparisonViewSupport.Group> groups = List.of()
@param List<Integer> years = List.of()
@param IndexComparisonViewSupport.TrendChart trend = null
@param tools.jackson.databind.json.JsonMapper jsonMapper = null

<%-- 판 금액은 열로 두면 표가 노트북 폭을 넘는다. 판 종목에만 산 금액 아래에 적는다 --%>
!{java.util.function.Function<BigDecimal, String> soldNote = sold -> sold.signum() == 0 ? null : StockViewSupport.msg("stock.indexComparison.money.sold", StockFormatUtil.compactKrw(StockFormatUtil.displayWon(sold)));}
!{java.util.function.BiFunction<BigDecimal, BigDecimal, String> ofPaid = StockIndexComparisonLabelUtil::ofPaid;}
<%-- "80%" 대신 "코스피200 이 10% 움직일 때 8%" 로 읽는다 --%>
!{String dividendNote = dividends ? MessageUtil.getMessage("stock.indexComparison.dividends.included.note") : MessageUtil.getMessage("stock.indexComparison.dividends.excluded.note");}
!{String reinvestNote = dividends ? MessageUtil.getMessage("stock.indexComparison.dividends.reinvested.note") : dividendNote;}
!{java.util.function.Function<BigDecimal, String> perTen = v -> v == null ? "-" : StockFormatUtil.signedPct(v.doubleValue() / 10, 1);}

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.indexComparison.title"),
	ctx = ctx,
	contentStock = @`
		<div id="indexComparison" class="space-y-6">
			@template._components.pageHeader(title = MessageUtil.getMessage("stock.indexComparison.title"), description = MessageUtil.getMessage("stock.indexComparison.description") + " " + dividendNote + (comparison == null || comparison.asOf() == null ? "" : " " + StockViewSupport.msg("stock.indexComparison.note", StockViewSupport.unbrokenDate(comparison.asOf()))))
			@template.stock.fragments.stockCompareTabs(current = "compare")

			@if(loadError || comparison == null)
				@template._components.alert(message = MessageUtil.getMessage("stock.indexComparison.loadError"), tone = "warning", cssClass = "")
			@elseif(comparison.asOf() == null)
				@template._components.alert(message = dividends ? MessageUtil.getMessage("stock.indexComparison.empty") : MessageUtil.getMessage("stock.indexComparison.dividends.excluded.empty"), tone = "info", cssClass = "")
				<%-- 자료가 없으면 구역마다 있는 단추도 없다. 배당 포함으로 돌아갈 길을 남긴다 --%>
				@template.stock.fragments.dividendSwitch(dividends = dividends)
			@else
				@if(!dividends && excludedSince != null)
					@template._components.alert(message = StockViewSupport.msg("stock.indexComparison.dividends.excluded.since", excludedSince.toString()), tone = "info", cssClass = "")
				@endif
				<%-- 어느 종목이 더 나은가부터(2026-12-24). 산 돈을 견주는 부분은 그 아래에 둔다 --%>
				<div>
					@if(trend != null)
						!{String trendTitle = StockViewSupport.msg("stock.indexComparison.trend.title", trend.start().toString());}
						@template._components.ui.chartCard(id = "indexTrend", title = trendTitle, nav = MessageUtil.getMessage("stock.indexComparison.trend.nav"), tip = MessageUtil.getMessage("stock.indexComparison.trend.tip") + " " + reinvestNote + (dividends ? " " + MessageUtil.getMessage("stock.indexComparison.stocks.note") : ""), actions = @`@template.stock.fragments.dividendSwitch(dividends = dividends, key = "indexTrend")`, controls = @`
					<div class="flex flex-wrap items-center gap-2" role="group" aria-label="${MessageUtil.getMessage("stock.indexComparison.trend.period")}">
						@for(var entry : trend.starts().entrySet())
							<button type="button" class="btn btn-sm ${entry.getValue().equals(trend.start()) ? "btn-primary" : "btn-outline"}" aria-pressed="${entry.getValue().equals(trend.start()) ? "true" : "false"}" data-range-start="${entry.getValue().toString()}">${StockIndexComparisonLabelUtil.period(entry.getKey())}</button>
						@endfor
						<button type="button" class="tooltip btn btn-sm btn-outline" aria-pressed="false" data-range-common data-tip="${MessageUtil.getMessage("stock.indexComparison.trend.common.tip")}">${MessageUtil.getMessage("stock.indexComparison.trend.common")}</button>
					</div>
						`, chart = @`<canvas data-rate-only data-bk-chart="line" data-bk-data="${jsonMapper.writeValueAsString(trend.data())}" data-legend-none="${MessageUtil.getMessage("stock.indexComparison.trend.none")}" data-legend-all="${MessageUtil.getMessage("stock.indexComparison.trend.all")}" data-legend-group-none="${MessageUtil.getMessage("stock.indexComparison.trend.groupNone")}" data-legend-more="${StockViewSupport.msg("stock.indexComparison.trend.more", comparison.others().size())}" data-chart-keep="indexTrend" data-range-since="${MessageUtil.getMessage("stock.indexComparison.since")}" data-range-title="${MessageUtil.getMessage("stock.indexComparison.trend.title")}" data-range-from="${MessageUtil.getMessage("stock.indexComparison.trend.from")}" data-range-to="${MessageUtil.getMessage("stock.indexComparison.trend.to")}" data-range-missing-more="${MessageUtil.getMessage("stock.indexComparison.trend.missingMore")}" data-range-missing="${MessageUtil.getMessage("stock.indexComparison.trend.missing")}" role="img" aria-label="${trendTitle}"></canvas>`)
					@endif
				</div>

				!{String returnsHelp = dividends ? MessageUtil.getMessage("stock.indexComparison.returns.help") : MessageUtil.getMessage("stock.indexComparison.returns.help.excluded");}
				<%-- 기간별 · 연도별은 같은 모양의 표라 한 번에 하나만 보인다. 고른 탭은 이 브라우저가 기억한다(common.ts restorePanelTabs) --%>
				<div id="indexReturns" data-page-section="${MessageUtil.getMessage("stock.indexComparison.returns.nav")}">
					<div role="tablist" class="tabs tabs-box mb-3 w-full bg-base-200/70 p-1" aria-label="${MessageUtil.getMessage("stock.indexComparison.returns.nav")}" data-panel-tab-group="indexReturns">
						<a role="tab" data-panel-tab="period" aria-controls="indexReturns-period" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${MessageUtil.getMessage("stock.indexComparison.period.nav")}</a>
						<a role="tab" data-panel-tab="year" aria-controls="indexReturns-year" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${MessageUtil.getMessage("stock.indexComparison.year.nav")}</a>
					</div>
					<div id="indexReturns-period" role="tabpanel" data-panel-group="indexReturns" data-panel="period">
						@template.stock.fragments.indexReturnTable(
							key = "period",
							sortColumn = 0,
							title = MessageUtil.getMessage("stock.indexComparison.period.title"),
							help = MessageUtil.getMessage("stock.indexComparison.period.help") + " " + returnsHelp,
							dividends = dividends,
							columns = Stream.concat(IndexComparisonViewSupport.PERIOD_MONTHS.stream().map(StockIndexComparisonLabelUtil::period), Stream.of(MessageUtil.getMessage("stock.indexComparison.period.all"))).toList(),
							indexCells = IndexComparisonViewSupport.indexPeriodCells(comparison, IndexComparisonViewSupport.PERIOD_MONTHS),
							items = comparison.items(),
							others = comparison.others(),
							markets = comparison.markets(),
							drawdownOf = IndexComparisonViewSupport::yearDrawdown,
							indexDrawdown = IndexComparisonViewSupport.indexYearDrawdown(comparison),
							cellsOf = item -> IndexComparisonViewSupport.periodCells(item, IndexComparisonViewSupport.PERIOD_MONTHS))
					</div>
					<div id="indexReturns-year" role="tabpanel" data-panel-group="indexReturns" data-panel="year" class="hidden">
						@template.stock.fragments.indexReturnTable(
							key = "year",
							title = MessageUtil.getMessage("stock.indexComparison.year.title"),
							help = MessageUtil.getMessage("stock.indexComparison.year.help") + " " + returnsHelp,
							dividends = dividends,
							columns = years.stream().map(String::valueOf).toList(),
							indexCells = IndexComparisonViewSupport.indexYearCells(comparison, years),
							items = comparison.items(),
							others = comparison.others(),
							markets = comparison.markets(),
							cellsOf = item -> IndexComparisonViewSupport.yearCells(item, years),
							note = MessageUtil.getMessage("stock.indexComparison.year.note"))
					</div>
				</div>

				<%-- 산 돈의 결론: 같은 날 같은 돈으로 지수를 샀을 때와의 차이 --%>
				!{var all = IndexComparisonViewSupport.total(moneyItems);}
				@template._components.ui.statStrip(cols = groups.size() > 2 ? "grid-cols-1 sm:grid-cols-2 lg:grid-cols-4" : "grid-cols-1 sm:grid-cols-3", content = @`
					@if(groups.size() > 1)
						@template._components.ui.statCard(
							label = MessageUtil.getMessage("stock.indexComparison.summary.labelAll"),
							value = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(all.gap())),
							valueTitle = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(all.gap())),
							tone = StockFormatUtil.amountTone(all.gap()),
							subAmountTone = "text-base-content/70",
							subAmount = StockViewSupport.msg("stock.indexComparison.summary.amounts", StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(all.profit())), StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(all.indexProfit()))))
					@endif
					@for(var group : groups)
						@template._components.ui.statCard(
							label = StockViewSupport.msg("stock.indexComparison.summary.label", StockIndexComparisonLabelUtil.kind(group.kind())),
							value = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(group.total().gap())),
							valueTitle = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(group.total().gap())),
							tone = StockFormatUtil.amountTone(group.total().gap()),
							subAmountTone = "text-base-content/70",
							subAmount = StockViewSupport.msg("stock.indexComparison.summary.amounts", StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(group.total().profit())), StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(group.total().indexProfit()))),
							subAfter = " \u00B7 " + StockViewSupport.msg("stock.indexComparison.summary.ahead", String.valueOf(group.items().size()), String.valueOf(group.ahead())))
					@endfor
				`)

				<div id="indexMoney">
				!{String moneyChartTitle = MessageUtil.getMessage("stock.indexComparison.money.chart");}
				@template._components.ui.chartCard(id = "indexMoneyChart", title = moneyChartTitle, nav = MessageUtil.getMessage("stock.indexComparison.money.nav"), tip = MessageUtil.getMessage("stock.indexComparison.money.chart.tip") + " " + dividendNote, actions = @`@template.stock.fragments.dividendSwitch(dividends = dividends, key = "indexMoneyChart")`, boxClass = "chart-box-full h-96", chart = @`<canvas data-rate-only data-bk-chart="bar" data-bk-data="${jsonMapper.writeValueAsString(IndexComparisonViewSupport.moneyChart(moneyItems, MessageUtil.getMessage("stock.indexComparison.money.totalAll"), MessageUtil.getMessage("stock.indexComparison.money.mine"), MessageUtil.getMessage("stock.indexComparison.index")))}" role="img" aria-label="${moneyChartTitle}"></canvas>`)
				@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.money.title"), sortable = true, tableClass = "table data-table print-tight phone-tight", help = MessageUtil.getMessage("stock.indexComparison.money.help") + " " + dividendNote, actions = @`@template.stock.fragments.dividendSwitch(dividends = dividends, key = "indexMoneyTable")`, id = "indexMoneyTable", bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					<%-- 배당 제외면 손익이 곧 시세 손익이라 시세 손익 · 받은 배당 열이 없다 --%>
					@if(dividends)
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.profit.held"), tip = MessageUtil.getMessage("stock.indexComparison.money.profit.tip"))
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.gap"), tip = MessageUtil.getMessage("stock.indexComparison.money.gap.tip"))
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.indexProfit"), tip = MessageUtil.getMessage("stock.indexComparison.money.indexProfit.tip"))
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.priceProfit"), tip = MessageUtil.getMessage("stock.indexComparison.money.priceProfit.tip"))
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.dividends"), tip = MessageUtil.getMessage("stock.indexComparison.money.dividends.tip"))
					@else
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.priceProfit"), tip = MessageUtil.getMessage("stock.indexComparison.money.priceProfit.tip"))
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.gap"), tip = MessageUtil.getMessage("stock.indexComparison.money.gap.tip.excluded"))
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.indexProfit"), tip = MessageUtil.getMessage("stock.indexComparison.money.indexProfit.tip.excluded"))
					@endif
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.paid"), tip = MessageUtil.getMessage("stock.indexComparison.money.paid.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.value"), tip = MessageUtil.getMessage("stock.indexComparison.money.value.tip"))
				`, rows = @`
					@for(var item : moneyItems)
						<tr>
							<th scope="row" class="sticky left-0 z-1 min-w-24 bg-base-100 font-normal sm:min-w-40">
								<div>@template.stock.fragments.stockItemLink(stockItemId = item.stockItemId(), name = item.name())</div>
								<div class="text-xs text-base-content/60 max-sm:hidden">${String.join(", ", item.money().accountNames())}</div>
							</th>
							@template._components.ui.amountCell(value = item.money().profit(), signed = true, bold = true, note = ofPaid.apply(item.money().profit(), item.money().paid()))
							@template._components.ui.amountCell(value = item.money().gap(), signed = true, bold = true, note = ofPaid.apply(item.money().gap(), item.money().paid()))
							@template._components.ui.amountCell(value = item.money().indexProfit(), signed = true)
							@if(dividends)
								@template._components.ui.amountCell(value = item.money().priceProfit(), signed = true)
								@template._components.ui.amountCell(value = item.money().dividends(), signed = true)
							@endif
							@template._components.ui.amountCell(value = item.money().paid(), note = soldNote.apply(item.money().sold()), noteAmount = true)
							@template._components.ui.amountCell(value = item.money().value())
						</tr>
					@endfor
				`, foot = @`
					@for(var group : groups)
						<tr>
							<th scope="row" class="sticky left-0 z-1 bg-base-100">${StockViewSupport.msg("stock.indexComparison.money.total", StockIndexComparisonLabelUtil.kind(group.kind()))}</th>
							@template._components.ui.amountCell(value = group.total().profit(), signed = true, bold = true, note = ofPaid.apply(group.total().profit(), group.total().paid()))
							@template._components.ui.amountCell(value = group.total().gap(), signed = true, bold = true, note = ofPaid.apply(group.total().gap(), group.total().paid()))
							@template._components.ui.amountCell(value = group.total().indexProfit(), signed = true)
							@if(dividends)
								@template._components.ui.amountCell(value = group.total().priceProfit(), signed = true)
								@template._components.ui.amountCell(value = group.total().dividends(), signed = true)
							@endif
							@template._components.ui.amountCell(value = group.total().paid(), note = soldNote.apply(group.total().sold()), noteAmount = true)
							@template._components.ui.amountCell(value = group.total().value())
						</tr>
					@endfor
					@if(groups.size() > 1)
						<tr>
							<th scope="row" class="sticky left-0 z-1 bg-base-100">${MessageUtil.getMessage("stock.indexComparison.money.totalAll")}</th>
							@template._components.ui.amountCell(value = all.profit(), signed = true, bold = true, note = ofPaid.apply(all.profit(), all.paid()))
							@template._components.ui.amountCell(value = all.gap(), signed = true, bold = true, note = ofPaid.apply(all.gap(), all.paid()))
							@template._components.ui.amountCell(value = all.indexProfit(), signed = true)
							@if(dividends)
								@template._components.ui.amountCell(value = all.priceProfit(), signed = true)
								@template._components.ui.amountCell(value = all.dividends(), signed = true)
							@endif
							@template._components.ui.amountCell(value = all.paid(), note = soldNote.apply(all.sold()), noteAmount = true)
							@template._components.ui.amountCell(value = all.value())
						</tr>
					@endif
				`)
				</div>

				@template.stock.fragments.alternativeTable(comparison = comparison, items = moneyItems, groups = groups, dividends = dividends)

				!{String otherLabel = dividends ? MessageUtil.getMessage("stock.indexComparison.dividends.excluded") : MessageUtil.getMessage("stock.indexComparison.dividends.included");}
				!{var moneyFlow = IndexComparisonViewSupport.moneyFlow(comparison, otherComparison, MessageUtil.getMessage("stock.indexComparison.money.mine"), MessageUtil.getMessage("stock.indexComparison.index"), otherLabel, MessageUtil.getMessage("stock.indexComparison.money.gap"));}
				@if(moneyFlow != null)
					<div>
						!{String moneyFlowTitle = MessageUtil.getMessage("stock.indexComparison.moneyFlow.title");}
						@template._components.ui.chartCard(id = "indexMoneyFlow", title = moneyFlowTitle, nav = MessageUtil.getMessage("stock.indexComparison.moneyFlow.nav"), tip = MessageUtil.getMessage("stock.indexComparison.moneyFlow.tip") + " " + dividendNote + " " + StockViewSupport.msg("stock.indexComparison.moneyFlow.tip.dashed", otherLabel), actions = @`@template.stock.fragments.dividendSwitch(dividends = dividends, key = "indexMoneyFlow")`, chart = @`<canvas class="amount-chart" data-bk-chart="line" data-bk-data="${jsonMapper.writeValueAsString(moneyFlow)}" role="img" aria-label="${moneyFlowTitle}"></canvas>`)
					</div>
				@endif

				<%-- 결론(내 손익 · 다른 ETF · 흐름) 다음에 그 까닭인 배당을 놓는다 --%>
				@if(effect != null)
					@template.stock.fragments.dividendEffect(effect = effect, ofPaid = ofPaid)
				@endif

				<%-- 보유 · 미보유를 섞어 좋은 것부터 놓는다. 보유를 앞에 모으면 스위치를 켜도 화면 밖에서만 바뀐다 --%>
				!{List<IndexComparisonClient.Item> allEtfs = Stream.concat(comparison.items().stream(), comparison.others().stream()).toList();}
				<div id="indexFollow" data-page-section="${MessageUtil.getMessage("stock.indexComparison.follow.nav")}">
				@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.follow.title"), sortable = true, tableClass = "table data-table phone-tight print-tight", help = MessageUtil.getMessage("stock.indexComparison.follow.help") + " " + reinvestNote, actions = @`@if(!comparison.others().isEmpty())@template.stock.fragments.otherRowsSwitch(key = "indexFollowOthers")@endif@template.stock.fragments.dividendSwitch(dividends = dividends, key = "indexFollow")`, bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.follow.up"), tip = MessageUtil.getMessage("stock.indexComparison.follow.up.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.follow.down"), tip = MessageUtil.getMessage("stock.indexComparison.follow.down.tip"), sortedDesc = true)
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.follow.drawdown"), tip = MessageUtil.getMessage("stock.indexComparison.follow.drawdown.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.follow.current"), tip = MessageUtil.getMessage("stock.indexComparison.follow.current.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.follow.hold"), tip = MessageUtil.getMessage("stock.indexComparison.follow.hold.tip"))
				`, rows = @`
					@for(var item : IndexComparisonViewSupport.bestFirst(allEtfs, item -> item.downCapturePct() == null ? null : item.downCapturePct().negate()))
						<tr data-other-row="${item.money() == null ? "" : null}">
							<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-50">
								<div>@template.stock.fragments.stockItemLink(stockItemId = item.stockItemId(), name = item.name())</div>
								<div class="text-xs text-base-content/60">@if(item.money() == null)${MessageUtil.getMessage("stock.monthly.etf.filter.holding.not.held")} · @endif<span class="whitespace-nowrap">${StockViewSupport.msg("stock.indexComparison.since", item.startDate().toString())}</span></div>
							</th>
							<td class="text-right tabular-nums">${perTen.apply(item.upCapturePct())}</td>
							<td class="text-right tabular-nums">${perTen.apply(item.downCapturePct() == null ? null : item.downCapturePct().negate())}</td>
							<td class="sm:whitespace-nowrap text-right tabular-nums">
								<div>${StockFormatUtil.signedPct(item.maxDrawdownPct().doubleValue(), 1)}</div>
								@if(item.indexMaxDrawdownPct() != null)<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.cell.index", StockFormatUtil.signedPct(item.indexMaxDrawdownPct().doubleValue(), 1))}</div>@endif
							</td>
							<td class="sm:whitespace-nowrap text-right tabular-nums">
								<div>${item.currentDrawdownPct() != null ? StockFormatUtil.signedPct(item.currentDrawdownPct().doubleValue(), 1) : "-"}</div>
								@if(item.indexCurrentDrawdownPct() != null)<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.cell.index", StockFormatUtil.signedPct(item.indexCurrentDrawdownPct().doubleValue(), 1))}</div>@endif
							</td>
							<td class="sm:whitespace-nowrap text-right tabular-nums">
								@if(item.holdYear() != null)
									<div>${StockFormatUtil.pct(100.0 * item.holdYear().wins() / item.holdYear().starts(), 0)}</div>
									<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.follow.holdDetail", String.valueOf(item.holdYear().starts()), String.valueOf(item.holdYear().wins()), StockFormatUtil.signedPct(item.holdYear().medianGapPct().doubleValue(), 1))}</div>
								@else
									-
								@endif
							</td>
						</tr>
					@endfor
				`)
				</div>

				!{var paying = IndexComparisonViewSupport.bestFirst(allEtfs.stream().filter(item -> item.payoutChange() != null).toList(), item -> item.payoutChange().recentChangePct());}
				@if(!paying.isEmpty())
					<div id="indexPayout" data-page-section="${MessageUtil.getMessage("stock.indexComparison.payout.nav")}">
					@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.payout.title"), sortable = true, tableClass = "table data-table phone-tight print-tight", help = MessageUtil.getMessage("stock.indexComparison.payout.help"), actions = @`@if(paying.stream().anyMatch(item -> item.money() == null))@template.stock.fragments.otherRowsSwitch(key = "indexPayoutOthers")@endif`, bodyClass = "p-4", cssClass = "", head = @`
						<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.payout.year"), tip = MessageUtil.getMessage("stock.indexComparison.payout.year.tip"))
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.payout.recent"), tip = MessageUtil.getMessage("stock.indexComparison.payout.recent.tip"), sortedDesc = true)
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.payout.monthly"), tip = MessageUtil.getMessage("stock.indexComparison.payout.monthly.tip"))
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.payout.net"), tip = MessageUtil.getMessage("stock.indexComparison.payout.net.tip"))
					`, rows = @`
						@for(var item : paying)
							!{var change = item.payoutChange();}
							!{Long net = IndexComparisonViewSupport.netMonthlyOfHundredMillion(item);}
							<tr data-other-row="${item.money() == null ? "" : null}">
								<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-50">
									<div>@template.stock.fragments.stockItemLink(stockItemId = item.stockItemId(), name = item.name())</div>
									<div class="text-xs text-base-content/60">@if(item.money() == null)${MessageUtil.getMessage("stock.monthly.etf.filter.holding.not.held")} · @endif<span class="whitespace-nowrap">${StockViewSupport.msg("stock.indexComparison.payout.latest", item.latestPayoutDate().toString())}</span></div>
								</th>
								<td class="whitespace-nowrap text-right tabular-nums">
									@if(change.yearChangePct() != null)
										<div class="font-semibold ${StockFormatUtil.rateTone(change.yearChangePct(), 1)}">${StockFormatUtil.signedPct(change.yearChangePct().doubleValue(), 1)}</div>
										<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.payout.perShare", StockFormatUtil.wonFormat().format(change.previousYear()), StockFormatUtil.wonFormat().format(change.lastYear()))}</div>
									@else
										-
									@endif
								</td>
								<td class="whitespace-nowrap text-right tabular-nums">
									<div class="font-semibold ${StockFormatUtil.rateTone(change.recentChangePct(), 1)}">${StockFormatUtil.signedPct(change.recentChangePct().doubleValue(), 1)}</div>
									<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.payout.perShare", StockFormatUtil.wonFormat().format(change.baseAverage()), StockFormatUtil.wonFormat().format(change.recentAverage()))}</div>
								</td>
								<td class="whitespace-nowrap text-right tabular-nums">
									<div>&#8361;${StockFormatUtil.wonFormat().format(IndexComparisonViewSupport.monthlyOfHundredMillion(change))}</div>
									<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.payout.annual", StockFormatUtil.pct(change.monthlyYieldPct().doubleValue() * 12, 1))}</div>
								</td>
								<td class="whitespace-nowrap text-right tabular-nums">
									@if(net != null)
										<div>&#8361;${StockFormatUtil.wonFormat().format(net)}</div>
										<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.payout.taxed", StockFormatUtil.pct(item.taxableRatioPct().doubleValue(), 0))}</div>
									@else
										-
									@endif
								</td>
							</tr>
						@endfor
					`)
					<p class="mt-2 text-xs text-base-content/60">${MessageUtil.getMessage("stock.indexComparison.payout.note")}</p>
					</div>
				@endif
			@endif
		</div>
		<%-- 배당 단추가 위 상자를 바꿔 끼워도 차트 라이브러리를 다시 싣지 않게 밖에 둔다 --%>
		@template.bookkeeping.fragments.charts()
	`
)
