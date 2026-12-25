@import java.util.List
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.StatsClient.LargeExpense
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.Column
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param List<LargeExpense> rows
@param Column column

<%-- 통계 한 칸(기간 전체 · 달 · 해)에서 금액이 큰 지출 몇 건. 지출이 튄 까닭을 분류를 하나씩 열지 않고 본다. 줄을 누르면 그날 내역. --%>
@if(rows != null && !rows.isEmpty())
!{ String title = BookkeepingView.msg("bookkeeping.stats.largest") + " (" + column.label() + ")"; }
!{ String id = "bk-st-largest" + (column.key().isEmpty() ? "" : "-" + column.key()); }
<section aria-labelledby="${id}" class="mb-6 min-w-0">
<h2 id="${id}" class="mb-2">${title} @template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.largest"))</h2>
@template._components.ui.tableCard(
	label = title,
	bodyClass = "p-0 gap-0",
	cssClass = "overflow-x-auto",
	scrollClass = "",
	head = @`
		<th scope="col">${BookkeepingView.msg("bookkeeping.field.date")}</th>
		<th scope="col">${BookkeepingView.msg("bookkeeping.field.content")}</th>
		<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
	`,
	rows = @`
			@for(var e : rows)
				!{ var category = e.categoryId() == null ? null : page.filter().categoriesById().get(e.categoryId()); }
				<tr>
					<td class="whitespace-nowrap"><a href="${page.dayHref(e.month(), e.date())}" class="link link-hover">${BookkeepingView.dayLabel(e.date(), page.year())}</a></td>
					<td class="min-w-24 break-keep wrap-anywhere">${e.content() == null ? BookkeepingView.msg("bookkeeping.stats.contents.none") : e.content()}
						@if(category != null)
							<span class="block text-xs text-base-content/60">${category.name()}</span>
						@endif
					</td>
					<td class="text-right amount-value">${BookkeepingView.amount(e.amount(), page.stats().displayCurrency())}</td>
				</tr>
			@endfor
	`)
</section>
@endif
