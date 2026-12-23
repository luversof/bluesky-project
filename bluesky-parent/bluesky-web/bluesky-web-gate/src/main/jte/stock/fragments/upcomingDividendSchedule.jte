@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import net.luversof.web.gate.stock.dto.view.DividendCalendarView
@import net.luversof.web.gate.stock.dto.view.UpcomingDividendScheduleView
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.time.LocalDate
@import java.util.List

<%-- 다가올 배당 - 이번 달 남은 날과 다음 달에 받을 것으로 예상되는 월배당(사용자 결정 2026-09-17: 캘린더 탭을 실수령 배당에 통합하고
     '앞으로' 는 화면 위 이 구역으로, 범위는 이번 달 남은 날 + 다음 달).
     금액은 월배당 기준 데이터(스냅샷) x 지금 스냅샷 수량이라, 옛 캘린더 탭 위에 있던 예상치 안내(기준일 · 수량 어긋남 · 원장 조회 실패 ·
     짧은 이력)가 이 구역으로 따라왔다 - 같은 숫자가 화면에 따라 밝혀지기도 하고 조용히 나가기도 하면 안 된다(실측 2026-08-23). --%>
@param boolean hasRows = false
@param UpcomingDividendScheduleView schedule = null
@param LocalDate asOfOldest = null
@param LocalDate asOfNewest = null
@param long staleQuantityCount = 0L
@param boolean currentQuantityUnavailable = false
@param BigDecimal currentQuantityTotal = BigDecimal.ZERO
<%-- 같은 안내의 최근 기준 합계 - 카드가 최근을 앞에 두므로 안내도 최근 · 평균을 함께(2026-10-13). --%>
@param BigDecimal currentQuantityLatestTotal = BigDecimal.ZERO
@param List<String> shortHistorySymbols = List.of()

!{
	String avgLabel = MessageUtil.getMessage("stock.dividend.calendar.basis.average");
	String latestLabel = MessageUtil.getMessage("stock.dividend.calendar.basis.latest");
}
<section class="surface p-4" data-upcoming-dividends>
	<h2 data-page-section>${MessageUtil.getMessage("stock.dashboard.upcoming.dividend")}</h2>
	@if(!hasRows)
		<%-- 빈 상태엔 다음 행동을 준다(공용 emptyState 의 규칙) - 문구가 '월배당 기준 데이터에서 등록하라' 고 말하므로 그리로 가는 링크를 그 자리에 둔다. --%>
		<div class="mt-2">
			@template._components.emptyState(message = MessageUtil.getMessage("stock.dividend.calendar.empty"), boxed = true, action = @`<a href="/stock/admin?tab=monthly-reference" class="btn btn-sm btn-outline">${MessageUtil.getMessage("stock.page.dividend.tab.monthly.reference")}</a>`)
		</div>
	@else
		<p class="mt-1 text-xs text-base-content/60" data-upcoming-desc>${MessageUtil.getMessage("stock.dividend.upcoming.desc")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.upcoming.desc.tip"))</p>
		<%-- 스냅샷은 사람이 갱신해야 하고 종목마다 시점이 달라 실제로 뒤처진다(실측 2026-08-22: 최대 33 일). --%>
		@if(asOfOldest != null)
			<div class="mt-1 text-xs text-base-content/60">
				${MessageUtil.getMessage("stock.simulator.monthly.summary.as.of.date")}
				<span class="tabular-nums"><span class="whitespace-nowrap date-whole">${asOfOldest.toString()}</span>@if(asOfNewest != null && !asOfNewest.equals(asOfOldest)) ~ <span class="whitespace-nowrap date-whole">${asOfNewest.toString()}</span>@endif</span>
			</div>
		@endif
		<%-- 조회가 실패하면 어긋난 줄이 0 이라 아래 안내가 사라진다 - 안내 없는 화면은 "원장과 같다" 로 읽힌다. --%>
		@if(currentQuantityUnavailable)
			<div class="mt-1 text-2xs text-warning" data-ledger-unavailable="true">${MessageUtil.getMessage("stock.holdings.ledger.unavailable")}</div>
		@endif
		@if(staleQuantityCount > 0)
			<div class="mt-1 text-2xs text-warning amount-value" data-upcoming-stale-quantity="${staleQuantityCount}" data-stale-quantity-notice>
				${StockViewSupport.msg("stock.summary.upcoming.dividend.stale.quantity.both", staleQuantityCount,
					StockFormatUtil.fullKrw(StockFormatUtil.displayWon(currentQuantityLatestTotal)),
					StockFormatUtil.fullKrw(StockFormatUtil.displayWon(currentQuantityTotal)))}
			</div>
		@endif
		<%-- "평균" 기준은 최근 12 건을 평균한다. 이력이 그보다 짧은 종목은 그만큼 짧은 평균이다(실측 2026-08-23: 8 종목 중 2 종목이 10 건). --%>
		@if(shortHistorySymbols != null && !shortHistorySymbols.isEmpty())
			<div class="mt-1 text-xs text-base-content/60" data-short-history-count="${shortHistorySymbols.size()}">
				${StockViewSupport.msg("stock.dividend.calendar.short.history", String.join(", ", shortHistorySymbols))}
			</div>
		@endif
		@if(schedule != null && schedule.hasDays())
			<%-- 이번 달 남은 예정과 다음 달 예정을 따로 더한다 - 한 줄로 합치면 "한 달 예상" 으로 읽힌다. 칸마다 보이는 값의 합. 최근을 앞에, 평균을 뒤에(2026-10-13 사용자 선택 "최근을 우선으로" - 대시보드와 같은 두 값). --%>
			<div class="mt-2 flex flex-wrap items-baseline gap-x-3 gap-y-1 text-xs" data-upcoming-totals>
				<span><span class="text-base-content/60">${MessageUtil.getMessage("stock.dividend.upcoming.this.month")}</span> <span class="tabular-nums"><span class="text-base-content/60">${latestLabel}</span> <span class="font-medium text-dividend amount-value" data-upcoming-this-month-total>${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(schedule.thisMonthTotal()))}</span> <span class="text-base-content/60">· ${avgLabel} <span class="amount-value" data-upcoming-this-month-average-total>${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(schedule.thisMonthAverageTotal()))}</span></span></span></span>
				<span><span class="text-base-content/60">${MessageUtil.getMessage("stock.dividend.upcoming.next.month")}</span> <span class="tabular-nums"><span class="text-base-content/60">${latestLabel}</span> <span class="font-medium text-dividend amount-value" data-upcoming-next-month-total>${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(schedule.nextMonthTotal()))}</span> <span class="text-base-content/60">· ${avgLabel} <span class="amount-value" data-upcoming-next-month-average-total>${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(schedule.nextMonthAverageTotal()))}</span></span></span></span>
			</div>
			<%-- 넓은 화면은 날짜를 둘씩 나란히 - 한 줄에 하나면 종목명과 금액이 1,000px 떨어졌다(2026-12-23). --%>
			<ul class="mt-3 grid grid-cols-[minmax(0,1fr)] gap-2 ${schedule.days().size() > 1 ? "2xl:grid-cols-2" : ""}" data-upcoming-daylist="${schedule.days().size()}">
				@for(DividendCalendarView.Day day : schedule.days())
					@template.stock.fragments.dividendCalendarDayCard(day = day, avgLabel = avgLabel, latestLabel = latestLabel, showMonth = true)
				@endfor
			</ul>
		@else
			<p class="mt-2 text-sm text-base-content/60" data-upcoming-none>${MessageUtil.getMessage("stock.dividend.upcoming.none")}</p>
		@endif
		<%-- 이번 달 예정일이 지났는데 원장에 받은 기록이 없다 - 늦는 지급이거나 원장 반영 전이다. 조용히 빼면 사라진 돈처럼 보인다. --%>
		@if(schedule != null && schedule.hasOverdue())
			<div class="mt-3 rounded-box bg-warning/10 px-3 py-2 text-xs" data-upcoming-overdue="${schedule.overdue().size()}">
				<div class="mb-1 font-medium text-base-content/70">${MessageUtil.getMessage("stock.dividend.upcoming.overdue.title")}</div>
				<ul class="space-y-0.5">
					@for(DividendCalendarView.Entry entry : schedule.overdue())
						<li class="flex items-center justify-between gap-2">
							<span class="max-w-full min-w-0 inline-block tooltip" data-tip="${entry.name()}"><span class="truncate block">${entry.name()}</span></span>
							<span class="hidden sm:block min-w-4 flex-1 self-center border-b border-dotted border-base-content/20" aria-hidden="true" data-calendar-entry-leader></span>
							<span class="shrink-0 tabular-nums"><span class="text-base-content/60">${StockViewSupport.msg("stock.dividend.upcoming.overdue.day", String.valueOf(entry.payDay()))}</span> <span class="text-base-content/60">${latestLabel}</span> <span class="text-dividend amount-value">${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(entry.latest()))}</span> <span class="text-base-content/60">· ${avgLabel} <span class="amount-value">${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(entry.average()))}</span></span></span>
						</li>
					@endfor
				</ul>
			</div>
		@endif
		<%-- 지급 이력이 없으면 날짜를 지어낼 수 없다. 목록에서 빼되 어느 종목인지는 밝힌다. --%>
		@if(schedule != null && schedule.hasUndated())
			<div class="mt-3 rounded-box bg-base-200/60 px-3 py-2 text-xs" data-upcoming-undated="${schedule.undated().size()}">
				<div class="mb-1 font-medium text-base-content/70">${MessageUtil.getMessage("stock.dividend.calendar.undated")}</div>
				<ul class="space-y-0.5">
					@for(DividendCalendarView.Entry entry : schedule.undated())
						<li class="flex items-center justify-between gap-2">
							<span class="max-w-full min-w-0 inline-block tooltip" data-tip="${entry.name()}"><span class="truncate block">${entry.name()}</span></span>
							<span class="hidden sm:block min-w-4 flex-1 self-center border-b border-dotted border-base-content/20" aria-hidden="true" data-calendar-entry-leader></span>
							<span class="shrink-0 tabular-nums"><span class="text-base-content/60">${latestLabel}</span> <span class="text-dividend amount-value">${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(entry.latest()))}</span> <span class="text-base-content/60">· ${avgLabel} <span class="amount-value">${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(entry.average()))}</span></span></span>
						</li>
					@endfor
				</ul>
			</div>
		@endif
	@endif
</section>
