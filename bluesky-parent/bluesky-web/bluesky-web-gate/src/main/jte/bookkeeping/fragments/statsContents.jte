@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.Column
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param StatsView.ContentView view
@param Column column

<%-- 통계의 내용(가게)별 지출 한 칸. view 가 null 이면 그 칸에 지출이 없다. 이름을 누르면 내용이 똑같은 그 기간 내역(건수 · 합계가 이 줄과 같다). --%>
!{ String cur = page.stats().displayCurrency(); }
!{ boolean fresh = view != null && view.total().before() != null && view.total().before().signum() != 0; }
!{ String title = BookkeepingView.msg("bookkeeping.stats.contents") + " (" + column.label() + ")"; }
!{ String id = "bk-st-contents" + (column.key().isEmpty() ? "" : "-" + column.key()); }
<section aria-labelledby="${id}" class="mb-6 min-w-0">
<h2 id="${id}" class="mb-2">${title} @template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.contents"))</h2>
@if(view == null)
	@template._components.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
@else
@template._components.ui.tableCard(
	label = title,
	bodyClass = "p-0 gap-0",
	cssClass = "overflow-x-auto",
	scrollClass = "",
	head = @`
		<th scope="col">${BookkeepingView.msg("bookkeeping.field.content")}</th>
		<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.contents.count")}</th>
		<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
		<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
		@if(column.compareLabel() != null)
			<th scope="col" class="text-right">${column.compareLabel()}</th>
		@endif
	`,
	rows = @`
			@for(var s : view.top())
				!{ String href = page.contentHref(s.name(), column.key()); }
				<tr>
					<td class="min-w-24 break-keep wrap-anywhere">@if(href != null)<a href="${href}" class="link link-hover">${s.name()}</a>@else${s.name() == null ? BookkeepingView.msg("bookkeeping.stats.contents.none") : s.name()}@endif</td>
					<td class="text-right">${s.count()}</td>
					<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), cur)}</td>
					<td class="text-right text-xs">${s.percentText()}</td>
					@if(column.compareLabel() != null)
						@template.bookkeeping.fragments.changeCell(now = s.amount(), before = s.before(), currency = cur, fresh = fresh)
					@endif
				</tr>
			@endfor
			@if(view.other() != null)
				<tr>
					<td class="text-base-content/70">${BookkeepingView.msg("bookkeeping.stats.kindTrend.other", view.others())}</td>
					<td class="text-right">${view.other().count()}</td>
					<td class="text-right amount-value">${BookkeepingView.amount(view.other().amount(), cur)}</td>
					<td class="text-right text-xs">${view.other().percentText()}</td>
					@if(column.compareLabel() != null)
						@template.bookkeeping.fragments.changeCell(now = view.other().amount(), before = view.other().before(), currency = cur, fresh = fresh)
					@endif
				</tr>
			@endif
			@if(column.compareLabel() != null && view.gone() > 0)
				<tr>
					<td class="text-base-content/70">${BookkeepingView.msg("bookkeeping.stats.gone.count", view.gone())}</td>
					<td class="text-right">0</td>
					<td class="text-right amount-value">${BookkeepingView.amount(BigDecimal.ZERO, cur)}</td>
					<td></td>
					@template.bookkeeping.fragments.changeCell(now = BigDecimal.ZERO, before = view.goneTotal(), currency = cur)
				</tr>
			@endif
	`,
	foot = @`
		<tr>
			<th scope="row">${BookkeepingView.msg("bookkeeping.stats.total")}</th>
			<td class="text-right font-semibold">${view.total().count()}</td>
			<td class="text-right font-semibold amount-value">${BookkeepingView.amount(view.total().amount(), cur)}</td>
			<td></td>
			@if(column.compareLabel() != null)
				@template.bookkeeping.fragments.changeCell(now = view.total().amount(), before = view.total().before(), currency = cur)
			@endif
		</tr>
	`)
@endif
</section>
