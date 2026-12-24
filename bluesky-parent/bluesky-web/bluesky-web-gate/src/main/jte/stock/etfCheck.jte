@import io.github.luversof.boot.context.support.MessageUtil
@import java.util.List
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient
@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.util.StockEtfCheckLabelUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil

<%-- 내 주식 점검(2026-12-23, 개별 주식은 2026-12-24): 가진 것이 시장과 같은 종류에 견줘 괜찮은지 한 표로. 자세한 비교는 옆 탭. --%>
@param net.luversof.web.gate.view.PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param boolean loadError = false
@param IndexComparisonClient.Comparison comparison = null
@param List<EtfCheckSupport.EtfCheck> checks = List.of()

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
				@template._components.ui.statStrip(cols = "grid-cols-2 lg:grid-cols-4", content = @`
					@for(var verdict : EtfCheckSupport.Verdict.values())
						!{var group = checks.stream().filter(check -> check.verdict() == verdict).toList();}
						!{int count = group.size();}
						@template._components.ui.statCard(label = StockEtfCheckLabelUtil.verdict(verdict), value = String.valueOf(count), amount = false, sub = count == 0 ? "" : weight.apply(group.stream().map(check -> check.item().money().value()).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)), tone = verdict == EtfCheckSupport.Verdict.BEHIND && count > 0 ? "warning" : "")
					@endfor
				`)

				@template._components.ui.tableCard(id = "etfCheckTable", title = MessageUtil.getMessage("stock.etf.check.title"), sortable = true, tableClass = "table data-table print-tight", help = MessageUtil.getMessage("stock.etf.check.help"), bodyClass = "p-4", cssClass = "", note = MessageUtil.getMessage("stock.etf.check.note"), head = @`
					<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					<th scope="col">${MessageUtil.getMessage("stock.etf.check.verdict")}</th>
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.year"), tip = MessageUtil.getMessage("stock.etf.check.year.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.quarter"), tip = MessageUtil.getMessage("stock.etf.check.quarter.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.rank"), tip = MessageUtil.getMessage("stock.etf.check.rank.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.payout"), tip = MessageUtil.getMessage("stock.indexComparison.payout.recent.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.drawdown"), tip = MessageUtil.getMessage("stock.indexComparison.follow.current.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.profit"), tip = MessageUtil.getMessage("stock.etfCheck.profit.tip"))
				`, rows = @`
					@for(var check : checks)
						!{var item = check.item();}
						!{var change = item.payoutChange();}
						<tr data-etf-check="${check.verdict().name()}">
							<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal min-[30rem]:min-w-46">
								<div>@if(item.stockItemId() != null)<a href="${StockDetailLinkUtil.item(item.stockItemId())}" class="link link-hover">${item.name()}</a>@else${item.name()}@endif</div>
								<div class="text-xs text-base-content/60">${StockIndexComparisonLabelUtil.kind(item.kind())} · <span class="whitespace-nowrap">${weight.apply(item.money().value())}</span></div>
								<a href="/stock/analysis?symbol=${java.net.URLEncoder.encode(item.symbol(), java.nio.charset.StandardCharsets.UTF_8)}" class="link link-hover text-xs tap-target-24 print:hidden" aria-label="${item.name()} ${MessageUtil.getMessage("stock.etf.check.analysis")}">${MessageUtil.getMessage("stock.etf.check.analysis")}</a>
							</th>
							<td class="min-w-32" data-sort-value="${String.valueOf(check.verdict().ordinal())}">
								@template.stock.fragments.etfCheckVerdict(check = check)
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
									@if(check.best() != null)<div class="min-w-32 text-xs text-base-content/60">${StockViewSupport.msg("stock.etf.check.best", check.best().name(), StockFormatUtil.signedPct(check.bestReturn().doubleValue(), 1))}</div>@endif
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
							<td class="whitespace-nowrap text-right tabular-nums">${item.currentDrawdownPct() != null ? StockFormatUtil.signedPct(item.currentDrawdownPct().doubleValue(), 1) : "-"}</td>
							@template._components.ui.amountCell(value = item.money().totalProfit(), signed = true, bold = true, note = item.money().totalPaid().signum() <= 0 ? null : StockViewSupport.msg("stock.indexComparison.money.ofPaid", StockFormatUtil.signedPct(100 * item.money().totalProfit().doubleValue() / item.money().totalPaid().doubleValue(), 1)))
						</tr>
					@endfor
				`)
			@endif
		</div>
	`
)
