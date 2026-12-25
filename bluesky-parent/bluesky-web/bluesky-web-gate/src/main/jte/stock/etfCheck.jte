@import io.github.luversof.boot.context.support.MessageUtil
@import java.util.List
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient
@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil

<%-- 내 주식 점검(2026-12-23, 개별 주식은 2026-12-24): 가진 것이 시장과 같은 종류에 견줘 괜찮은지 한 표로. 자세한 비교는 옆 탭. --%>
@param net.luversof.web.gate.view.PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param boolean loadError = false
@param IndexComparisonClient.Comparison comparison = null
@param List<EtfCheckSupport.EtfCheck> checks = List.of()
@param List<EtfCheckSupport.KindLeaders> leaders = List.of()

!{var total = checks.stream().map(check -> check.item().money().value()).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);}
!{java.util.function.Function<java.math.BigDecimal, String> weight = value -> total.signum() <= 0 ? "" : StockViewSupport.msg("stock.etf.check.weight", String.format("%.1f", 100 * value.doubleValue() / total.doubleValue()));}

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.etf.check.title"),
	ctx = ctx,
	contentStock = @`
		<div class="space-y-6">
			@template._components.pageHeader(title = MessageUtil.getMessage("stock.indexComparison.title"), description = MessageUtil.getMessage("stock.etf.check.desc") + (comparison == null || comparison.asOf() == null ? "" : " " + StockViewSupport.msg("stock.indexComparison.note", StockViewSupport.unbrokenDate(comparison.asOf()))))
			@template.stock.fragments.stockCompareTabs(current = "check")

			@if(loadError || comparison == null)
				@template._components.alert(message = MessageUtil.getMessage("stock.etf.check.loadError"), tone = "warning", cssClass = "")
			@elseif(checks.isEmpty())
				@template._components.alert(message = MessageUtil.getMessage("stock.etf.check.empty"), tone = "info", cssClass = "")
			@else
				@template.stock.fragments.etfCheckCounts(checks = checks)

				@template._components.ui.tableCard(id = "etfCheckTable", title = MessageUtil.getMessage("stock.etf.check.title"), sortable = true, tableClass = "table data-table print-tight", help = MessageUtil.getMessage("stock.etf.check.help"), bodyClass = "p-4", cssClass = "", note = MessageUtil.getMessage("stock.etf.check.note"), head = @`
					<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					<th scope="col">${MessageUtil.getMessage("stock.etf.check.verdict")}</th>
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.year"), tip = MessageUtil.getMessage("stock.etf.check.year.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.quarter"), tip = MessageUtil.getMessage("stock.etf.check.quarter.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.rank"), tip = MessageUtil.getMessage("stock.etf.check.rank.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.payout"), tip = MessageUtil.getMessage("stock.indexComparison.payout.recent.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.drawdown"), tip = MessageUtil.getMessage("stock.indexComparison.follow.current.tip"), cssClass = "hidden min-[88rem]:table-cell print:table-cell")
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.profit"), tip = MessageUtil.getMessage("stock.etfCheck.profit.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.sinceBuy"), tip = MessageUtil.getMessage("stock.etf.check.sinceBuy.tip"))
				`, rows = @`
					@for(var check : checks)
						!{var item = check.item();}
						!{var change = item.payoutChange();}
						!{var gap = check.sinceBuy();}
						<tr data-etf-check="${check.verdict().name()}">
							<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal min-[30rem]:min-w-46">
								<div>@template.stock.fragments.stockItemLink(stockItemId = item.stockItemId(), name = item.name())</div>
								<div class="text-xs text-base-content/60">${StockIndexComparisonLabelUtil.kind(item.kind())} · <span class="whitespace-nowrap">${weight.apply(item.money().value())}</span></div>
								<a href="/stock/analysis?symbol=${java.net.URLEncoder.encode(item.symbol(), java.nio.charset.StandardCharsets.UTF_8)}" class="link link-hover text-xs tap-target-24 print:hidden" aria-label="${item.name()} ${MessageUtil.getMessage("stock.etf.check.analysis")}">${MessageUtil.getMessage("stock.etf.check.analysis")}</a>
							</th>
							<td class="min-w-28" data-sort-value="${String.valueOf(check.verdict().ordinal())}">
								@template.stock.fragments.etfCheckVerdict(check = check)
								<%-- 휴대폰 폭에서는 수익률 열이 화면 밖이라 결과의 까닭이 안 보인다 - 같은 값을 결과 아래에 한 번 더 적는다. --%>
								@if(check.year() != null)
									<div class="mt-1 text-xs text-base-content/70 min-[30rem]:hidden print:hidden" data-check-year>
										<div>${MessageUtil.getMessage("stock.etf.check.year")} <span class="whitespace-nowrap font-semibold tabular-nums ${StockFormatUtil.rateTone(check.year().returnPct(), 1)}">${StockFormatUtil.signedPct(check.year().returnPct().doubleValue(), 1)}</span></div>
										@if(check.year().indexReturnPct() != null)<div class="tabular-nums">${StockViewSupport.msg("stock.etf.check.gap", StockFormatUtil.signedPct(check.year().returnPct().subtract(check.year().indexReturnPct()).doubleValue(), 1))}</div>@endif
										@if(gap != null)<div>${MessageUtil.getMessage("stock.etf.check.sinceBuy")} <span class="whitespace-nowrap font-semibold tabular-nums amount-value ${StockFormatUtil.amountTone(gap)}">${StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(gap))}</span></div>@endif
									</div>
								@endif
							</td>
							@for(var period : new net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.PeriodReturn[] {check.year(), check.quarter()})
								<td class="whitespace-nowrap text-right tabular-nums">
									@if(period != null)
										<div class="font-semibold ${StockFormatUtil.rateTone(period.returnPct(), 1)}">${StockFormatUtil.signedPct(period.returnPct().doubleValue(), 1)}</div>
										@if(period.indexReturnPct() != null)<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.etf.check.gap", StockFormatUtil.signedPct(period.returnPct().subtract(period.indexReturnPct()).doubleValue(), 1))}</div>@endif
									@else
										-
									@endif
								</td>
							@endfor
							<td class="text-right tabular-nums" data-sort-value="${check.rank() > 0 ? String.valueOf(check.rank()) : "-"}">
								@if(check.rank() > 0)
									<div class="whitespace-nowrap">${StockViewSupport.msg("stock.etf.check.rank.value", check.peerCount(), check.rank())}</div>
									@if(check.best() != null)<div class="min-w-24 text-xs text-base-content/60">@template.stock.fragments.etfCheckBest(check = check)</div>@endif
									@if(check.quarterRank() > 0)<div class="min-w-24 text-xs text-base-content/60" data-quarter-rank>${StockViewSupport.msg("stock.etf.check.rank.quarter", check.quarterPeerCount(), check.quarterRank())}</div>@endif
								@else
									-
								@endif
							</td>
							<td class="whitespace-nowrap text-right tabular-nums">
								@if(change != null && change.recentChangePct() != null)
									<div class="font-semibold ${StockFormatUtil.rateTone(change.recentChangePct(), 1)}">${StockFormatUtil.signedPct(change.recentChangePct().doubleValue(), 1)}</div>
								@else
									-
								@endif
							</td>
							<%-- 노트북 폭에서 열이 다 들어가지 않는다. 옆 탭에도 있는 값이라 이 열을 숨긴다 --%>
							<td class="hidden min-[88rem]:table-cell print:table-cell whitespace-nowrap text-right tabular-nums">${item.currentDrawdownPct() != null ? StockFormatUtil.signedPct(item.currentDrawdownPct().doubleValue(), 1) : "-"}</td>
							@template._components.ui.amountCell(value = item.money().totalProfit(), signed = true, bold = true, note = StockIndexComparisonLabelUtil.ofPaid(item.money().totalProfit(), item.money().totalPaid()))
							@template._components.ui.amountCell(value = gap, signed = true, bold = true, note = gap == null ? null : StockIndexComparisonLabelUtil.ofPaid(gap, item.money().paid()))
						</tr>
					@endfor
				`)
			@endif
			@if(!leaders.isEmpty())
				@template._components.ui.tableCard(id = "etfLeaders", title = MessageUtil.getMessage("stock.etf.leaders.title"), tableClass = "table data-table print-tight", help = MessageUtil.getMessage("stock.etf.leaders.help"), bodyClass = "p-4", cssClass = "", note = MessageUtil.getMessage("stock.etf.leaders.note"), intro = @`
					!{var quarterIndex = leaders.stream().map(kind -> kind.quarter().indexReturnPct()).filter(java.util.Objects::nonNull).findFirst().orElse(null);}
					!{var yearIndex = leaders.stream().map(kind -> kind.year().indexReturnPct()).filter(java.util.Objects::nonNull).findFirst().orElse(null);}
					@if(quarterIndex != null && yearIndex != null)
						<p class="mb-2 text-sm" data-leaders-index>${StockViewSupport.msg("stock.etf.leaders.index", StockFormatUtil.signedPct(quarterIndex.doubleValue(), 1), StockFormatUtil.signedPct(yearIndex.doubleValue(), 1))}</p>
					@endif
				`, head = @`
					<th scope="col" class="max-sm:hidden">${MessageUtil.getMessage("stock.etf.leaders.kind")}</th>
					<th scope="col" class="max-sm:hidden">${MessageUtil.getMessage("stock.etf.leaders.quarter")}</th>
					<th scope="col" class="max-sm:hidden">${MessageUtil.getMessage("stock.etf.leaders.year")}</th>
				`, rows = @`
					<%-- 휴대폰에서는 두 기간을 위아래로 쌓는다 - 옆에 두면 12개월이 화면 밖이라 나란히 볼 수 없다. --%>
					@for(var kind : leaders)
						<tr class="max-sm:block">
							<th scope="row" class="whitespace-nowrap align-top font-normal max-sm:block max-sm:pb-0 max-sm:font-semibold">${StockIndexComparisonLabelUtil.kind(kind.kind())}</th>
							@for(var period : new EtfCheckSupport.Leaders[] {kind.quarter(), kind.year()})
								<td class="min-w-56 align-top max-sm:block">
									<div class="text-xs text-base-content/60"><span class="sm:hidden">${MessageUtil.getMessage(period == kind.quarter() ? "stock.etf.leaders.quarter" : "stock.etf.leaders.year")} · </span>${StockViewSupport.msg("stock.etf.leaders.count", period.count(), period.ahead())}</div>
									<ol class="list-inside list-decimal">
										@for(var leader : period.top())
											<li>@template.stock.fragments.stockItemLink(stockItemId = leader.item().stockItemId(), name = leader.item().name()) <span class="whitespace-nowrap tabular-nums ${StockFormatUtil.rateTone(leader.returnPct(), 1)}">${StockFormatUtil.signedPct(leader.returnPct().doubleValue(), 1)}</span>@if(leader.item().money() != null) <span class="badge badge-sm badge-outline" data-held>${MessageUtil.getMessage("stock.monthly.etf.filter.holding.held")}</span>@endif</li>
										@endfor
									</ol>
								</td>
							@endfor
						</tr>
					@endfor
				`)
			@endif
		</div>
	`
)
