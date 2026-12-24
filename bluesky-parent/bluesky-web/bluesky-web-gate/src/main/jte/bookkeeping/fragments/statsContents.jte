@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.Column
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param StatsView.ContentView view
@param Column column

<%-- 통계의 내용(가게)별 지출 한 칸. view 가 null 이면 그 칸에 지출이 없다. 이름을 누르면 내용이 똑같은 그 기간 내역(건수 · 합계가 이 줄과 같다). --%>
!{ String cur = page.stats().displayCurrency(); }
@template._components.ui.tableCard(
	title = BookkeepingView.msg("bookkeeping.stats.contents") + " (" + column.label() + ")",
	help = BookkeepingView.msg("bookkeeping.help.contents"),
	empty = view == null,
	emptyMessage = BookkeepingView.msg("bookkeeping.stats.empty"),
	columns = 4,
	head = @`
		<th scope="col">${BookkeepingView.msg("bookkeeping.field.content")}</th>
		<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.contents.count")}</th>
		<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
		<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
	`,
	rows = @`
		@if(view != null)
			@for(var s : view.top())
				!{ String href = page.contentHref(s.name(), column.key()); }
				<tr>
					<td class="min-w-24 break-keep wrap-anywhere">@if(href != null)<a href="${href}" class="link link-hover">${s.name()}</a>@else${s.name() == null ? BookkeepingView.msg("bookkeeping.stats.contents.none") : s.name()}@endif</td>
					<td class="text-right">${s.count()}</td>
					<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), cur)}</td>
					<td class="text-right text-xs">${s.percentText()}</td>
				</tr>
			@endfor
			@if(view.other() != null)
				<tr>
					<td class="text-base-content/70">${BookkeepingView.msg("bookkeeping.stats.kindTrend.other", view.others())}</td>
					<td class="text-right">${view.other().count()}</td>
					<td class="text-right amount-value">${BookkeepingView.amount(view.other().amount(), cur)}</td>
					<td class="text-right text-xs">${view.other().percentText()}</td>
				</tr>
			@endif
		@endif
	`,
	foot = view == null ? null : @`
		<tr>
			<th scope="row">${BookkeepingView.msg("bookkeeping.stats.total")}</th>
			<td class="text-right font-semibold">${view.total().count()}</td>
			<td class="text-right font-semibold amount-value">${BookkeepingView.amount(view.total().amount(), cur)}</td>
			<td></td>
		</tr>
	`)
