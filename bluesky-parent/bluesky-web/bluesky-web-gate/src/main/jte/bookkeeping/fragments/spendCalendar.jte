@import java.time.DayOfWeek
@import java.time.format.TextStyle
@import org.springframework.context.i18n.LocaleContextHolder
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.ThisMonth
@param java.util.UUID bookId
@param ThisMonth month
@param String currency

<%-- 지출 달력(통계 월별의 이번 달, 2026-12-06 사용자): 날짜 칸을 그날 지출로 칠한다(data-heat 0~4, 0 = 무지출, 그 달 가장 큰 날에 견준 4등분).
     오지 않은 날은 칠하지 않는다. 칸을 누르면 그날 내역(달력 보기). 손익 색과 헷갈리지 않게 금액에 색을 박지 않는다(AmountColorConventionTest). --%>
!{ String title = BookkeepingView.msg("bookkeeping.stats.thisMonth.calendar"); }
!{ var yearMonth = month.range().month(); }
<section aria-labelledby="bk-st-calendar" class="mb-6 min-w-0">
	<div class="flex flex-wrap items-baseline justify-between gap-x-3 mb-2">
		<h2 data-page-section id="bk-st-calendar">${title} (${currency})</h2>
		<p class="text-xs text-base-content/70">
			${BookkeepingView.msg("bookkeeping.stats.thisMonth.noSpend", String.valueOf(month.noSpendDays()))}
			<span class="ml-2" aria-hidden="true">${BookkeepingView.msg("bookkeeping.stats.thisMonth.less")}
				@for(int level = 0; level <= 4; level++)
					<span class="spend-heat-swatch" data-heat="${level}"></span>
				@endfor
				${BookkeepingView.msg("bookkeeping.stats.thisMonth.more")}</span>
		</p>
	</div>
	<table class="table data-table table-fixed w-full text-xs" aria-label="${title}">
		<thead>
			<tr>
				@for(var dow : new DayOfWeek[] {DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY})
					<th scope="col" class="text-center px-1">${dow.getDisplayName(TextStyle.SHORT, LocaleContextHolder.getLocale())}</th>
				@endfor
			</tr>
		</thead>
		<tbody>
			@for(var week : month.weeks())
				<tr>
					@for(var cell : week)
						@if(cell.date() == null)
							<td class="p-0.5"></td>
						@else
							!{ var expense = month.expense(cell); }
							!{ String amount = expense.signum() > 0 ? BookkeepingView.amount(expense, currency) : null; }
							<td class="p-0.5">
								<a href="${BookkeepingView.href(bookId, yearMonth, "view", "calendar", "day", cell.date().toString())}" class="spend-heat block rounded-box px-1 py-1.5 text-center hover:ring-1 hover:ring-base-content/30" data-heat="${month.level(cell)}" title="${amount}">
									<span class="${cell.today() ? "font-semibold text-primary" : ""}">${cell.date().getDayOfMonth()}</span>
									<span class="block truncate amount-value text-[0.65rem] leading-tight min-h-[1em]">${amount == null ? "" : BookkeepingView.shortAmount(expense)}</span>
								</a>
							</td>
						@endif
					@endfor
				</tr>
			@endfor
		</tbody>
	</table>
</section>
