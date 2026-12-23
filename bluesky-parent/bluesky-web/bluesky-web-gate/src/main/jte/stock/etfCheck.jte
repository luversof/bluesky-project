@import io.github.luversof.boot.context.support.MessageUtil
@import java.util.List
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient
@import net.luversof.web.gate.stock.service.EtfCheckSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockEtfCheckLabelUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil

<%-- 내 ETF 점검(2026-12-23): 가진 월배당 ETF 가 괜찮은지 한 표로. 자세한 비교는 지수 비교 화면. --%>
@param net.luversof.web.gate.view.PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param boolean loadError = false
@param IndexComparisonClient.Comparison comparison = null
@param List<EtfCheckSupport.EtfCheck> checks = List.of()

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.etf.check.title"),
	ctx = ctx,
	contentStock = @`
		<div class="space-y-6">
			@template._components.pageHeader(title = MessageUtil.getMessage("stock.page.monthly.etf.title"), description = MessageUtil.getMessage("stock.etf.check.desc") + (comparison == null || comparison.asOf() == null ? "" : " " + StockViewSupport.msg("stock.indexComparison.note", comparison.asOf().toString())))
			@template.stock.fragments.monthlyEtfTabs(current = "check")

			@if(loadError || comparison == null)
				@template._components.alert(message = MessageUtil.getMessage("stock.etf.check.loadError"), tone = "warning", cssClass = "")
			@elseif(checks.isEmpty())
				@template._components.alert(message = MessageUtil.getMessage("stock.etf.check.empty"), tone = "info", cssClass = "")
			@else
				@template._components.ui.statStrip(cols = "grid-cols-2 lg:grid-cols-4", content = @`
					@for(var verdict : EtfCheckSupport.Verdict.values())
						!{long count = checks.stream().filter(check -> check.verdict() == verdict).count();}
						@template._components.ui.statCard(label = StockEtfCheckLabelUtil.verdict(verdict), value = String.valueOf(count), sub = StockEtfCheckLabelUtil.verdictHelp(verdict), tone = verdict == EtfCheckSupport.Verdict.CHECK && count > 0 ? "warning" : "")
					@endfor
				`)

				@template._components.ui.tableCard(id = "etfCheckTable", title = MessageUtil.getMessage("stock.etf.check.title"), sortable = true, help = MessageUtil.getMessage("stock.etf.check.help"), bodyClass = "p-4", cssClass = "", note = MessageUtil.getMessage("stock.etf.check.note"), head = @`
					<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
					<th scope="col">${MessageUtil.getMessage("stock.etf.check.verdict")}</th>
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.year"), tip = MessageUtil.getMessage("stock.etf.check.year.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.etf.check.rank"), tip = MessageUtil.getMessage("stock.etf.check.rank.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.payout.recent"), tip = MessageUtil.getMessage("stock.indexComparison.payout.recent.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.follow.current"), tip = MessageUtil.getMessage("stock.indexComparison.follow.current.tip"))
					@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.profit"), tip = MessageUtil.getMessage("stock.indexComparison.money.profit.tip"))
				`, rows = @`
					@for(var check : checks)
						!{var item = check.item();}
						!{var change = item.payoutChange();}
						<tr data-etf-check="${check.verdict().name()}">
							<th scope="row" class="sticky left-0 z-1 min-w-26 bg-base-100 font-normal sm:min-w-40">
								<div>${item.name()}</div>
								<div class="text-xs text-base-content/60">${StockIndexComparisonLabelUtil.kind(item.kind())}</div>
							</th>
							<td class="min-w-32" data-sort-value="${String.valueOf(check.verdict().ordinal())}">
								<span class="badge badge-sm badge-outline ${check.verdict() == EtfCheckSupport.Verdict.CHECK ? "badge-warning" : (check.verdict() == EtfCheckSupport.Verdict.WATCH ? "badge-info" : (check.verdict() == EtfCheckSupport.Verdict.GOOD ? "badge-success" : "badge-neutral"))}">${StockEtfCheckLabelUtil.verdict(check.verdict())}</span>
								@for(var reason : check.reasons())
									<div class="mt-1 text-xs text-base-content/70" data-check-reason="${reason.name()}">${StockEtfCheckLabelUtil.reason(reason)}</div>
								@endfor
							</td>
							<td class="whitespace-nowrap text-right tabular-nums">
								@if(check.yearReturn() != null)
									<div class="font-semibold ${StockFormatUtil.rateTone(check.yearReturn(), 1)}">${StockFormatUtil.signedPct(check.yearReturn().doubleValue(), 1)}</div>
									@if(check.indexReturn() != null)<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.cell.index", StockFormatUtil.signedPct(check.indexReturn().doubleValue(), 1))}</div>@endif
								@else
									-
								@endif
							</td>
							<td class="text-right tabular-nums">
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
							@template._components.ui.amountCell(value = item.money().profit(), signed = true, bold = true, note = item.money().paid().signum() <= 0 ? null : StockViewSupport.msg("stock.indexComparison.money.ofPaid", StockFormatUtil.signedPct(100 * item.money().profit().doubleValue() / item.money().paid().doubleValue(), 1)))
						</tr>
					@endfor
				`)
				<p class="text-sm"><a class="link link-hover" href="/stock/index-comparison">${MessageUtil.getMessage("stock.etf.check.more")}</a></p>
			@endif
		</div>
	`
)
