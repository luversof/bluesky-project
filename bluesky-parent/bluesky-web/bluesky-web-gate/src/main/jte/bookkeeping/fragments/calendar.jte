@import java.time.DayOfWeek
@import java.time.format.TextStyle
@import org.springframework.context.i18n.LocaleContextHolder
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage
@param MonthPage page

<%-- 달력: 날짜를 누르면 그날 내역만 보이고, 고른 날을 다시 누르거나 제목 옆 칩의 ✕ 로 푼다. 기간은 월 시작일 기준이라 달력 달과 다를 수 있다.
     금액은 부호(+수입 · -지출)로만 가른다 - 손익 색과 헷갈리지 않게 색을 박지 않는다(AmountColorConventionTest). --%>
!{ var book = page.book(); }
!{ var month = page.range().month(); }
!{ String title = BookkeepingView.msg("bookkeeping.calendar.title"); }
<section aria-labelledby="bk-calendar-title" class="mb-4">
	!{ String monthHref = BookkeepingView.href(book.id(), month, net.luversof.web.gate.bookkeeping.support.Period.with(page.keepFilters(), "view", "calendar")); }
	<div class="mb-2 flex flex-wrap items-center gap-2">
		<h2 id="bk-calendar-title" class="text-base font-semibold">${title}</h2>
		@if(page.day() != null)
			!{ String dayLabel = BookkeepingView.dayLabel(page.day(), false); }
			<a href="${monthHref}" class="badge badge-outline gap-1" aria-label="${BookkeepingView.msg("bookkeeping.filter.remove", dayLabel)}">${dayLabel} ✕</a>
		@endif
	</div>
	<div class="overflow-x-auto">
		<table class="table data-table table-fixed w-full min-w-[20rem] text-xs" aria-label="${title}">
			<thead>
				<tr>
					@for(var dow : new DayOfWeek[] {DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY})
						<th scope="col" class="text-center px-1">${dow.getDisplayName(TextStyle.SHORT, LocaleContextHolder.getLocale())}</th>
					@endfor
				</tr>
			</thead>
			<tbody>
				@for(var week : page.weeks())
					<tr>
						@for(var cell : week)
							@if(cell.date() == null)
								<td class="p-1"></td>
							@else
								<td class="px-0 py-1 sm:px-1 align-top">
									<a href="${cell.date().equals(page.day()) ? monthHref : BookkeepingView.href(book.id(), month, net.luversof.web.gate.bookkeeping.support.Period.with(page.keepFilters(), "view", "calendar", "day", cell.date().toString()))}" class="block rounded-box px-0.5 py-1 sm:px-1 min-h-14 hover:bg-base-200 ${cell.date().equals(page.day()) ? "bg-primary/10 ring-1 ring-primary" : ""}" aria-current="${cell.date().equals(page.day()) ? "date" : null}">
										<span class="font-semibold ${cell.today() ? "text-primary" : ""}">${BookkeepingView.calendarDay(cell.date(), page.range())}</span>
										@for(var t : cell.totals())
											@if(t.income().signum() > 0)
												!{ String income = "+" + BookkeepingView.amount(t.income(), t.currency(), book.baseCurrency()); }
												<%-- 좁은 화면은 칸이 좁아 "+2,…" 로 잘렸다(2026-12-02) - sm 미만은 짧은 금액(221.8만) --%>
												<span class="block truncate max-sm:text-[0.65rem] amount-value" title="${income}"><span class="sm:hidden">+${BookkeepingView.shortAmount(t.income())}</span><span class="hidden sm:inline">${income}</span></span>
											@endif
											@if(t.expense().signum() > 0)
												!{ String expense = "-" + BookkeepingView.amount(t.expense(), t.currency(), book.baseCurrency()); }
												<span class="block truncate max-sm:text-[0.65rem] text-base-content/70 amount-value" title="${expense}"><span class="sm:hidden">-${BookkeepingView.shortAmount(t.expense())}</span><span class="hidden sm:inline">${expense}</span></span>
											@endif
										@endfor
										!{ int planned = page.dueOn(cell.date()).size(); }
										@if(planned > 0)
											<span class="block truncate max-sm:text-[0.65rem] text-base-content/60">${BookkeepingView.msg("bookkeeping.calendar.planned", planned)}</span>
										@endif
									</a>
								</td>
							@endif
						@endfor
					</tr>
				@endfor
			</tbody>
		</table>
	</div>
</section>
