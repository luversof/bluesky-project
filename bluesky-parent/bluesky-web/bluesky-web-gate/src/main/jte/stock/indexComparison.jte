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
@param IndexComparisonClient.Comparison comparison = null
@param List<IndexComparisonViewSupport.Group> groups = List.of()
@param List<Integer> years = List.of()
@param IndexComparisonViewSupport.TrendChart trend = null
@param int months = 12
@param tools.jackson.databind.json.JsonMapper jsonMapper = null

<%-- 판 적이 없으면 "-" 만 늘어서는 열이라 뺀다 --%>
!{boolean anySold = groups.stream().anyMatch(group -> group.total().sold().signum() != 0);}
<%-- 투자 규모가 다른 종목끼리 견줄 수 있게 산 금액 대비 비율을 붙인다 --%>
!{java.util.function.BiFunction<BigDecimal, BigDecimal, String> ofPaid = (amount, paid) -> paid.signum() <= 0 ? null : StockViewSupport.msg("stock.indexComparison.money.ofPaid", StockFormatUtil.signedPct(100 * amount.doubleValue() / paid.doubleValue(), 1));}
<%-- "80%" 대신 "코스피200 이 10% 움직일 때 8%" 로 읽는다 --%>
!{java.util.function.Function<BigDecimal, String> perTen = v -> v == null ? "-" : StockFormatUtil.signedPct(v.doubleValue() / 10, 1);}

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.indexComparison.title"),
	ctx = ctx,
	contentStock = @`
		<div class="space-y-6">
			@template._components.pageHeader(title = MessageUtil.getMessage("stock.indexComparison.title"), description = MessageUtil.getMessage("stock.indexComparison.description"))

			@if(loadError || comparison == null)
				@template._components.alert(message = MessageUtil.getMessage("stock.indexComparison.loadError"), tone = "warning", cssClass = "")
			@elseif(comparison.asOf() == null)
				@template._components.alert(message = MessageUtil.getMessage("stock.indexComparison.empty"), tone = "info", cssClass = "")
			@else
				<%-- 결론 먼저: 같은 날 같은 돈으로 지수를 샀을 때와의 차이 --%>
				!{var all = IndexComparisonViewSupport.total(comparison.items());}
				@template._components.ui.statStrip(cols = "grid-cols-1 sm:grid-cols-3", content = @`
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
				@template._components.ui.chartCard(id = "indexMoneyChart", title = moneyChartTitle, nav = MessageUtil.getMessage("stock.indexComparison.money.nav"), tip = MessageUtil.getMessage("stock.indexComparison.money.chart.tip"), boxClass = "chart-box-full h-96", chart = @`<canvas data-rate-only data-bk-chart="bar" data-bk-data="${jsonMapper.writeValueAsString(IndexComparisonViewSupport.moneyChart(comparison.items(), MessageUtil.getMessage("stock.indexComparison.money.totalAll"), MessageUtil.getMessage("stock.indexComparison.money.mine"), MessageUtil.getMessage("stock.indexComparison.index")))}" role="img" aria-label="${moneyChartTitle}"></canvas>`)
				@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.money.title"), sortable = true, help = MessageUtil.getMessage("stock.indexComparison.money.help"), bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.money.priceProfit"), tip = MessageUtil.getMessage("stock.indexComparison.money.priceProfit.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.money.dividends"), tip = MessageUtil.getMessage("stock.indexComparison.money.dividends.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.money.profit"), tip = MessageUtil.getMessage("stock.indexComparison.money.profit.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.money.indexProfit"), tip = MessageUtil.getMessage("stock.indexComparison.money.indexProfit.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.money.gap"), tip = MessageUtil.getMessage("stock.indexComparison.money.gap.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.money.paid"), tip = MessageUtil.getMessage("stock.indexComparison.money.paid.tip"))
					@if(anySold)
						@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.money.sold"), tip = MessageUtil.getMessage("stock.indexComparison.money.sold.tip"))
					@endif
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.money.value"), tip = MessageUtil.getMessage("stock.indexComparison.money.value.tip"))
				`, rows = @`
					@for(var item : comparison.items())
						<tr>
							<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-40">
								<div>${item.name()}</div>
								<div class="text-xs text-base-content/60 max-sm:hidden">${String.join(", ", item.money().accountNames())}</div>
							</th>
							@template._components.ui.amountCell(value = item.money().priceProfit(), signed = true)
							@template._components.ui.amountCell(value = item.money().dividends(), signed = true)
							@template._components.ui.amountCell(value = item.money().profit(), signed = true, bold = true, note = ofPaid.apply(item.money().profit(), item.money().paid()))
							@template._components.ui.amountCell(value = item.money().indexProfit(), signed = true)
							@template._components.ui.amountCell(value = item.money().gap(), signed = true, bold = true, note = ofPaid.apply(item.money().gap(), item.money().paid()))
							@template._components.ui.amountCell(value = item.money().paid())
							@if(anySold)
								@template._components.ui.amountCell(value = item.money().sold())
							@endif
							@template._components.ui.amountCell(value = item.money().value())
						</tr>
					@endfor
				`, foot = @`
					@for(var group : groups)
						<tr>
							<th scope="row" class="sticky left-0 z-1 bg-base-100">${StockViewSupport.msg("stock.indexComparison.money.total", StockIndexComparisonLabelUtil.kind(group.kind()))}</th>
							@template._components.ui.amountCell(value = group.total().priceProfit(), signed = true)
							@template._components.ui.amountCell(value = group.total().dividends(), signed = true)
							@template._components.ui.amountCell(value = group.total().profit(), signed = true, bold = true, note = ofPaid.apply(group.total().profit(), group.total().paid()))
							@template._components.ui.amountCell(value = group.total().indexProfit(), signed = true)
							@template._components.ui.amountCell(value = group.total().gap(), signed = true, bold = true, note = ofPaid.apply(group.total().gap(), group.total().paid()))
							@template._components.ui.amountCell(value = group.total().paid())
							@if(anySold)
								@template._components.ui.amountCell(value = group.total().sold())
							@endif
							@template._components.ui.amountCell(value = group.total().value())
						</tr>
					@endfor
					@if(groups.size() > 1)
						<tr>
							<th scope="row" class="sticky left-0 z-1 bg-base-100">${MessageUtil.getMessage("stock.indexComparison.money.totalAll")}</th>
							@template._components.ui.amountCell(value = all.priceProfit(), signed = true)
							@template._components.ui.amountCell(value = all.dividends(), signed = true)
							@template._components.ui.amountCell(value = all.profit(), signed = true, bold = true, note = ofPaid.apply(all.profit(), all.paid()))
							@template._components.ui.amountCell(value = all.indexProfit(), signed = true)
							@template._components.ui.amountCell(value = all.gap(), signed = true, bold = true, note = ofPaid.apply(all.gap(), all.paid()))
							@template._components.ui.amountCell(value = all.paid())
							@if(anySold)
								@template._components.ui.amountCell(value = all.sold())
							@endif
							@template._components.ui.amountCell(value = all.value())
						</tr>
					@endif
				`)
				</div>

				<div>
					@if(trend != null)
						!{String trendTitle = StockViewSupport.msg("stock.indexComparison.trend.title", StockIndexComparisonLabelUtil.period(months));}
						@template._components.ui.chartCard(id = "indexTrend", title = trendTitle, nav = MessageUtil.getMessage("stock.indexComparison.trend.nav"), tip = MessageUtil.getMessage("stock.indexComparison.trend.tip"), controls = @`
					<nav class="flex flex-wrap items-center gap-2" aria-label="${MessageUtil.getMessage("stock.indexComparison.trend.period")}">
						@for(Integer option : IndexComparisonViewSupport.CHART_MONTHS)
							<a href="/stock/index-comparison?months=${String.valueOf(option)}#indexTrend" class="btn btn-sm ${option == months ? "btn-primary" : "btn-outline"}" aria-current="${option == months ? "true" : null}">${StockIndexComparisonLabelUtil.period(option)}</a>
						@endfor
					</nav>
						`, chart = @`<canvas data-rate-only data-bk-chart="line" data-bk-data="${jsonMapper.writeValueAsString(trend.data())}" role="img" aria-label="${trendTitle}"></canvas>`)
						@if(!trend.excluded().isEmpty())
							<p class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.trend.excluded", String.join(", ", trend.excluded()))}</p>
						@endif
					@endif
				</div>

				<%-- 기간별 · 연도별은 같은 모양의 표라 한 번에 하나만 보인다. 고른 탭은 이 브라우저가 기억한다(common.ts restorePanelTabs) --%>
				<div id="indexReturns" data-page-section="${MessageUtil.getMessage("stock.indexComparison.returns.nav")}">
					<div role="tablist" class="tabs tabs-box mb-3 w-full bg-base-200/70 p-1" aria-label="${MessageUtil.getMessage("stock.indexComparison.returns.nav")}" data-panel-tab-group="indexReturns">
						<a role="tab" data-panel-tab="period" aria-controls="indexReturns-period" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${MessageUtil.getMessage("stock.indexComparison.period.nav")}</a>
						<a role="tab" data-panel-tab="year" aria-controls="indexReturns-year" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${MessageUtil.getMessage("stock.indexComparison.year.nav")}</a>
					</div>
					<div id="indexReturns-period" role="tabpanel" data-panel-group="indexReturns" data-panel="period">
						@template.stock.fragments.indexReturnTable(
							title = MessageUtil.getMessage("stock.indexComparison.period.title"),
							help = MessageUtil.getMessage("stock.indexComparison.period.help") + " " + MessageUtil.getMessage("stock.indexComparison.returns.help"),
							columns = Stream.concat(IndexComparisonViewSupport.PERIOD_MONTHS.stream().map(StockIndexComparisonLabelUtil::period), Stream.of(MessageUtil.getMessage("stock.indexComparison.period.all"))).toList(),
							indexCells = IndexComparisonViewSupport.indexPeriodCells(comparison, IndexComparisonViewSupport.PERIOD_MONTHS),
							items = comparison.items(),
							cellsOf = item -> IndexComparisonViewSupport.periodCells(item, IndexComparisonViewSupport.PERIOD_MONTHS))
					</div>
					<div id="indexReturns-year" role="tabpanel" data-panel-group="indexReturns" data-panel="year" class="hidden">
						@template.stock.fragments.indexReturnTable(
							title = MessageUtil.getMessage("stock.indexComparison.year.title"),
							help = MessageUtil.getMessage("stock.indexComparison.year.help") + " " + MessageUtil.getMessage("stock.indexComparison.returns.help"),
							columns = years.stream().map(String::valueOf).toList(),
							indexCells = IndexComparisonViewSupport.indexYearCells(comparison, years),
							items = comparison.items(),
							cellsOf = item -> IndexComparisonViewSupport.yearCells(item, years),
							note = MessageUtil.getMessage("stock.indexComparison.year.note"))
					</div>
				</div>

				<div id="indexFollow" data-page-section="${MessageUtil.getMessage("stock.indexComparison.follow.nav")}">
				@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.follow.title"), sortable = true, help = MessageUtil.getMessage("stock.indexComparison.follow.help"), bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.follow.up"), tip = MessageUtil.getMessage("stock.indexComparison.follow.up.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.follow.down"), tip = MessageUtil.getMessage("stock.indexComparison.follow.down.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.follow.drawdown"), tip = MessageUtil.getMessage("stock.indexComparison.follow.drawdown.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.follow.current"), tip = MessageUtil.getMessage("stock.indexComparison.follow.current.tip"))
					@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.follow.hold"), tip = MessageUtil.getMessage("stock.indexComparison.follow.hold.tip"))
				`, rows = @`
					@for(var item : comparison.items())
						<tr>
							<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-40">${item.name()}</th>
							<td class="text-right tabular-nums">${perTen.apply(item.upCapturePct())}</td>
							<td class="text-right tabular-nums">${perTen.apply(item.downCapturePct() == null ? null : item.downCapturePct().negate())}</td>
							<td class="whitespace-nowrap text-right tabular-nums">
								<div>${StockFormatUtil.signedPct(item.maxDrawdownPct().doubleValue(), 1)}</div>
								<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.cell.index", StockFormatUtil.signedPct(item.indexMaxDrawdownPct().doubleValue(), 1))}</div>
							</td>
							<td class="whitespace-nowrap text-right tabular-nums">
								<div>${item.currentDrawdownPct() != null ? StockFormatUtil.signedPct(item.currentDrawdownPct().doubleValue(), 1) : "-"}</div>
								@if(item.indexCurrentDrawdownPct() != null)<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.cell.index", StockFormatUtil.signedPct(item.indexCurrentDrawdownPct().doubleValue(), 1))}</div>@endif
							</td>
							<td class="whitespace-nowrap text-right tabular-nums">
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

				!{var living = IndexComparisonViewSupport.livingRows(comparison.items(), IndexComparisonClient.Item::living, comparison.asOf());}
				!{var livingFromPeak = IndexComparisonViewSupport.livingRows(comparison.items(), IndexComparisonClient.Item::livingFromPeak, comparison.asOf());}
				@if(!living.isEmpty())
					<%-- 두 표는 시작일만 다르다. 넓은 화면에서는 나란히 둬 같은 종목을 견준다 --%>
					<div id="indexLiving" class="grid gap-4 ${livingFromPeak.isEmpty() ? "" : "2xl:grid-cols-2"}" data-page-section="${MessageUtil.getMessage("stock.indexComparison.living.nav")}">
						<div class="min-w-0">
							@template.stock.fragments.indexLivingTable(title = MessageUtil.getMessage("stock.indexComparison.living.title"), help = MessageUtil.getMessage("stock.indexComparison.living.help") + " " + MessageUtil.getMessage("stock.indexComparison.living.helpStart"), rows = living)
						</div>
						@if(!livingFromPeak.isEmpty())
							<div class="min-w-0">
								@template.stock.fragments.indexLivingTable(title = MessageUtil.getMessage("stock.indexComparison.living.peakTitle"), help = MessageUtil.getMessage("stock.indexComparison.living.help") + " " + MessageUtil.getMessage("stock.indexComparison.living.peakNote"), rows = livingFromPeak)
							</div>
						@endif
					</div>
				@endif

				!{var paying = comparison.items().stream().filter(item -> item.payoutChange() != null).toList();}
				@if(!paying.isEmpty())
					<div id="indexPayout" data-page-section="${MessageUtil.getMessage("stock.indexComparison.payout.nav")}">
					@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.payout.title"), sortable = true, help = MessageUtil.getMessage("stock.indexComparison.payout.help"), bodyClass = "p-4", cssClass = "", head = @`
						<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
						@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.payout.monthly"), tip = MessageUtil.getMessage("stock.indexComparison.payout.monthly.tip"))
						@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.payout.net"), tip = MessageUtil.getMessage("stock.indexComparison.payout.net.tip"))
						@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.payout.year"), tip = MessageUtil.getMessage("stock.indexComparison.payout.year.tip"))
						@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.payout.recent"), tip = MessageUtil.getMessage("stock.indexComparison.payout.recent.tip"))
					`, rows = @`
						@for(var item : paying)
							!{var change = item.payoutChange();}
							!{Long net = IndexComparisonViewSupport.netMonthlyOfHundredMillion(item);}
							<tr>
								<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-40">
									<div>${item.name()}</div>
									<div class="whitespace-nowrap text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.payout.latest", item.latestPayoutDate().toString())}</div>
								</th>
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
							</tr>
						@endfor
					`)
					<p class="mt-2 text-xs text-base-content/60">${MessageUtil.getMessage("stock.indexComparison.payout.note")}</p>
					</div>
				@endif

				<p class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.note", comparison.asOf().toString())}</p>
				@template.bookkeeping.fragments.charts()
			@endif
		</div>
	`
)
