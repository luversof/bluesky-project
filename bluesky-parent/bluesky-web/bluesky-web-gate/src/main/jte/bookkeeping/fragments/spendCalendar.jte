@import java.time.DayOfWeek
@import java.time.format.TextStyle
@import org.springframework.context.i18n.LocaleContextHolder
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.ThisMonth
@param net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen page
@param ThisMonth month
@param String currency
@param String id = "bk-st-calendar"

<%-- 지출 달력(통계 월별의 고른 달, 2026-12-06 사용자): 날짜 칸을 그날 지출로 칠한다(data-heat 0~4, 0 = 무지출, 그 달 가장 큰 날에 견준 4등분).
     오지 않은 날과 아직 입력하지 않은 날(마지막 내역 뒤)은 칠하지 않고, 입력이 밀렸으면 마지막 내역 날짜를 밝힌다. 칸을 누르면 그날 내역(달력 보기). 손익 색과 헷갈리지 않게 금액에 색을 박지 않는다(AmountColorConventionTest).
     구역 막대에는 감싸는 쪽이 올린다(달마다 한 벌이라). --%>
!{ String title = BookkeepingView.msg("bookkeeping.stats.thisMonth.calendar"); }
!{ var yearMonth = month.range().month(); }
<section aria-labelledby="${id}" class="mb-6 min-w-0">
	<div class="flex flex-wrap items-baseline justify-between gap-x-3 mb-2">
		<h2 id="${id}">${title} (${BookkeepingView.rangeLabel(month.range())} · ${currency})</h2>
		<p class="text-xs text-base-content/70">
			@if(month.behind())
				${BookkeepingView.msg("bookkeeping.stats.thisMonth.lastEntry", month.until().getMonthValue() + "." + month.until().getDayOfMonth())} ·
			@endif
			${BookkeepingView.msg("bookkeeping.stats.thisMonth.noSpend", String.valueOf(month.noSpendDays()))}
			@template.bookkeeping.fragments.spendHeatLegend()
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
								<a href="${page.dayHref(yearMonth, cell.date())}" class="spend-heat block rounded-box px-1 py-1.5 text-center hover:ring-1 hover:ring-base-content/30" data-heat="${month.level(cell)}" title="${amount}">
									<span class="${cell.today() ? "spend-heat-now" : ""}">${BookkeepingView.calendarDay(cell.date(), month.range())}</span>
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
