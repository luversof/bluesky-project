@import java.math.BigDecimal
@import java.time.YearMonth
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param String currency

<%-- 연간 지출 달력(통계 월별에서 기간 줄의 "연간", 2026-12-06 사용자): 열두 달 칸을 그 달 지출로 칠한다(spendCalendar 와 같은 4단계, 그 해 가장 큰 달에 견줌).
     오지 않은 달과 아직 입력하지 않은 달은 칠하지 않는다. 칸을 누르면 기간 줄에서 그 달을 고른 것과 같다(data-bk-pick, 다시 불러오지 않음). --%>
!{ String title = BookkeepingView.msg("bookkeeping.stats.thisMonth.calendar"); }
!{ var current = net.luversof.web.gate.bookkeeping.support.Period.currentMonth(page.book().monthStartDay()); }
!{ BigDecimal max = page.rows().stream().map(r -> r.expense()).reduce(BigDecimal.ZERO, BigDecimal::max); }
<section aria-labelledby="bk-st-calendar-year" class="mb-6 min-w-0">
	<div class="flex flex-wrap items-baseline justify-between gap-x-3 mb-2">
		<h2 id="bk-st-calendar-year">${title} (${BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(page.month().getYear()))} · ${currency})</h2>
		<p class="text-xs text-base-content/70">@template.bookkeeping.fragments.spendHeatLegend()</p>
	</div>
	<ul class="grid grid-cols-3 gap-1 text-xs sm:grid-cols-4" aria-label="${title}">
		@for(var r : page.rows())
			!{ var m = YearMonth.parse(r.label()); }
			!{ boolean future = m.isAfter(page.spending().entered()); }
			<li>
				<a href="${page.selectHref(r.label())}" data-bk-pick="${r.label()}" class="spend-heat block rounded-box px-1 py-2 text-center hover:ring-1 hover:ring-base-content/30" data-heat="${future ? -1 : StatsView.heatLevel(r.expense(), max)}" title="${future || r.expense().signum() == 0 ? null : BookkeepingView.amount(r.expense(), currency)}">
					<span class="${m.equals(current) ? "font-semibold text-primary" : ""}">${BookkeepingView.msg("bookkeeping.nav.monthOption", m.getMonthValue())}</span>
					<span class="block truncate amount-value text-[0.65rem] leading-tight min-h-[1em]">${future || r.expense().signum() == 0 ? "" : BookkeepingView.shortAmount(r.expense())}</span>
				</a>
			</li>
		@endfor
	</ul>
</section>
