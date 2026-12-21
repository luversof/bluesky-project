@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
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
!{List<Integer> periodMonths = List.of(1, 3, 6, 12, 24, 36);}
!{java.util.function.Function<BigDecimal, String> plainPct = v -> v == null ? "-" : StockFormatUtil.pct(v.doubleValue(), 0);}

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
				@template._components.ui.statStrip(cols = "grid-cols-1 sm:grid-cols-2", content = @`
					@for(var group : groups)
						@template._components.ui.statCard(
							label = StockViewSupport.msg("stock.indexComparison.summary.label", StockIndexComparisonLabelUtil.kind(group.kind())),
							value = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(group.total().gap())),
							valueTitle = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(group.total().gap())),
							tone = StockFormatUtil.amountTone(group.total().gap()),
							subAmount = StockViewSupport.msg("stock.indexComparison.summary.amounts", StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(group.total().profit())), StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(group.total().priceProfit())), StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(group.total().dividends())), StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(group.total().indexProfit()))))
					@endfor
				`)

				@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.money.title"), help = MessageUtil.getMessage("stock.indexComparison.money.help"), bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.money.priceProfit")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.money.dividends")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.money.profit")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.money.indexProfit")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.money.gap")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.money.paid")}</th>
					@if(anySold)
						<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.money.sold")}</th>
					@endif
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.money.value")}</th>
					<th scope="col">${MessageUtil.getMessage("stock.indexComparison.money.accounts")}</th>
				`, rows = @`
					@for(var item : comparison.items())
						<tr>
							<td class="min-w-32">${item.name()}</td>
							@template._components.ui.amountCell(value = item.money().priceProfit(), signed = true)
							@template._components.ui.amountCell(value = item.money().dividends(), signed = true)
							@template._components.ui.amountCell(value = item.money().profit(), signed = true, bold = true)
							@template._components.ui.amountCell(value = item.money().indexProfit(), signed = true)
							@template._components.ui.amountCell(value = item.money().gap(), signed = true, bold = true)
							@template._components.ui.amountCell(value = item.money().paid())
							@if(anySold)
								@template._components.ui.amountCell(value = item.money().sold())
							@endif
							@template._components.ui.amountCell(value = item.money().value())
							<td class="min-w-32 text-xs text-base-content/70">${String.join(", ", item.money().accountNames())}</td>
						</tr>
					@endfor
				`, foot = @`
					@for(var group : groups)
						<tr>
							<th scope="row">${StockViewSupport.msg("stock.indexComparison.money.total", StockIndexComparisonLabelUtil.kind(group.kind()))}</th>
							@template._components.ui.amountCell(value = group.total().priceProfit(), signed = true)
							@template._components.ui.amountCell(value = group.total().dividends(), signed = true)
							@template._components.ui.amountCell(value = group.total().profit(), signed = true, bold = true)
							@template._components.ui.amountCell(value = group.total().indexProfit(), signed = true)
							@template._components.ui.amountCell(value = group.total().gap(), signed = true, bold = true)
							@template._components.ui.amountCell(value = group.total().paid())
							@if(anySold)
								@template._components.ui.amountCell(value = group.total().sold())
							@endif
							@template._components.ui.amountCell(value = group.total().value())
							<td></td>
						</tr>
					@endfor
				`)

				@for(var group : groups)
					@if(group.yearChart() != null)
						!{String chartTitle = StockViewSupport.msg("stock.indexComparison.year.chart", StockIndexComparisonLabelUtil.kind(group.kind()));}
						@template._components.ui.chartCard(id = "indexYear" + group.kind(), title = chartTitle, tip = MessageUtil.getMessage("stock.indexComparison.year.tip"), chart = @`<canvas class="amount-chart" data-bk-chart="bar" data-bk-data="${jsonMapper.writeValueAsString(group.yearChart())}" role="img" aria-label="${chartTitle}"></canvas>`)
					@endif
				@endfor

				@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.year.title"), note = MessageUtil.getMessage("stock.indexComparison.table.note"), bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					@for(Integer year : years)
						<th scope="col" class="text-right">${String.valueOf(year)}</th>
					@endfor
				`, rows = @`
					@for(var item : comparison.items())
						<tr>
							<td class="min-w-40">${item.name()}</td>
							@for(Integer year : years)
								!{var row = IndexComparisonViewSupport.yearOf(item, year);}
								@template.stock.fragments.indexReturnCell(value = row != null ? row.returnPct() : null, index = row != null ? row.indexReturnPct() : null, from = row != null && row.partial() ? row.from() : null)
							@endfor
						</tr>
					@endfor
				`)

				<div>
					@if(trend != null)
						!{String trendTitle = StockViewSupport.msg("stock.indexComparison.trend.title", String.valueOf(months));}
						@template._components.ui.chartCard(id = "indexTrend", title = trendTitle, tip = MessageUtil.getMessage("stock.indexComparison.trend.tip"), controls = @`
					<nav class="flex flex-wrap items-center gap-2" aria-label="${MessageUtil.getMessage("stock.indexComparison.trend.period")}">
						@for(Integer option : IndexComparisonViewSupport.CHART_MONTHS)
							<a href="/stock/index-comparison?months=${String.valueOf(option)}#indexTrend" class="btn btn-sm ${option == months ? "btn-primary" : "btn-outline"}" aria-current="${option == months ? "true" : null}">${StockViewSupport.msg("stock.indexComparison.months", String.valueOf(option))}</a>
						@endfor
					</nav>
						`, chart = @`<canvas class="amount-chart" data-bk-chart="line" data-bk-data="${jsonMapper.writeValueAsString(trend.data())}" role="img" aria-label="${trendTitle}"></canvas>`)
						@if(!trend.excluded().isEmpty())
							<p class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.trend.excluded", String.join(", ", trend.excluded()))}</p>
						@endif
					@endif
				</div>

				@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.period.title"), note = MessageUtil.getMessage("stock.indexComparison.table.note"), bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					@for(Integer option : periodMonths)
						<th scope="col" class="text-right">${StockViewSupport.msg("stock.indexComparison.months", String.valueOf(option))}</th>
					@endfor
					<th scope="col" class="text-right">${MessageUtil.getMessage("stock.indexComparison.period.all")}</th>
				`, rows = @`
					@for(var item : comparison.items())
						<tr>
							<td class="min-w-40">${item.name()}</td>
							@for(Integer option : periodMonths)
								!{var row = IndexComparisonViewSupport.periodOf(item, option);}
								@template.stock.fragments.indexReturnCell(value = row != null ? row.returnPct() : null, index = row != null ? row.indexReturnPct() : null)
							@endfor
							@template.stock.fragments.indexReturnCell(value = item.totalReturnPct(), index = item.indexTotalReturnPct(), from = item.startDate())
						</tr>
					@endfor
				`)

				@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.follow.title"), help = MessageUtil.getMessage("stock.indexComparison.follow.help"), bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.follow.up")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.follow.down")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.follow.drawdown")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.follow.taxable")}</th>
					<th scope="col" class="break-keep text-right">${MessageUtil.getMessage("stock.indexComparison.follow.latestPayout")}</th>
				`, rows = @`
					@for(var item : comparison.items())
						<tr>
							<td class="min-w-40">${item.name()}</td>
							<td class="text-right tabular-nums">${plainPct.apply(item.upCapturePct())}</td>
							<td class="text-right tabular-nums">${plainPct.apply(item.downCapturePct())}</td>
							@template.stock.fragments.indexReturnCell(value = item.maxDrawdownPct(), index = item.indexMaxDrawdownPct())
							<td class="text-right tabular-nums">${plainPct.apply(item.taxableRatioPct())}</td>
							<td class="whitespace-nowrap text-right tabular-nums">${item.latestPayoutDate() != null ? item.latestPayoutDate().toString() : "-"}</td>
						</tr>
					@endfor
				`)

				<p class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.note", comparison.asOf().toString())}</p>
				@template.bookkeeping.fragments.charts()
			@endif
		</div>
	`
)
