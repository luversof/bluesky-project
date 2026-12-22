@import net.luversof.web.gate.stock.util.StockFormatUtil
@import java.math.BigDecimal
@import java.util.List
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.dto.response.MonthlyDividendSnapshotResponse
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.time.LocalDate
@import net.luversof.web.gate.stock.dto.view.RecordDateBuyByView
@import net.luversof.web.gate.stock.service.MonthlyDividendCalculator

@param boolean hasSnapshots = false
@param String nextWindowLabel = ""
@param boolean nextWindowIsMid = false
@param String nextPayDateLabel = ""
@param BigDecimal windowTotal = BigDecimal.ZERO
<%-- 같은 날의 최근 기준 합계 - 배당 내역의 다가올 배당과 같은 두 값(평균 · 최근)을 보인다(2026-10-13 사용자 선택). --%>
@param BigDecimal windowLatestTotal = BigDecimal.ZERO
@param List<MonthlyDividendSnapshotResponse> topDividendSnapshots = List.of()
@param LocalDate dividendAsOfOldest = null
@param LocalDate dividendAsOfNewest = null
<%-- 스냅샷의 보유 수량이 원장의 현재 수량과 어긋난 종목 수와, 현재 수량으로 다시 낸 합계. --%>
<%-- 예상일은 지급 이력의 최빈일 하나다. 실제 지급일이 퍼져 있으면 그 폭을 함께 적는다
     (실측 2026-09-11: 월중 17일x39 · 19일x20 · 18일x10 · 20일x9, 최근 두 달은 19·20일). --%>
@param int payDaySpreadFrom = 0
@param int payDaySpreadTo = 0
<%-- 규칙 날짜가 종목마다 다를 때 그 달 안의 범위(2026-10-20). --%>
@param int payDayRangeFrom = 0
@param int payDayRangeTo = 0
@param long staleQuantityCount = 0L
@param BigDecimal currentQuantityTotal = BigDecimal.ZERO
<%-- 같은 안내의 최근 기준 합계(2026-10-13 - 카드가 최근을 앞에 둔다). --%>
@param BigDecimal currentQuantityLatestTotal = BigDecimal.ZERO
@param int upcomingDividendHiddenCount = 0
<%-- 다음 분배금 매수 마감(2026-10-20) - 적립하는 날을 정할 때 본다. 계산은 KrxRecordDateUtil. --%>
@param List<RecordDateBuyByView> upcomingBuyBy = List.of()

!{
	String titleLabel = MessageUtil.getMessage("stock.dashboard.upcoming.dividend");
	String avgLabel = MessageUtil.getMessage("stock.dividend.calendar.basis.average");
	String latestLabel = MessageUtil.getMessage("stock.dividend.calendar.basis.latest");
	String dividendMenuLabel = MessageUtil.getMessage("layout.menu.stock.dividend");
	boolean hasWindow = nextWindowLabel != null && !nextWindowLabel.isEmpty();
}
<%-- outerHTML 스왑 대상이므로 데이터 유무와 무관하게 항상 최상위 요소(카드)를 출력한다 --%>
@template._components.card(cssClass = "h-full", bodyClass = "p-4", body = @`
	<div class="flex flex-wrap justify-between items-center gap-2 mb-2">
		<div class="flex flex-wrap items-center gap-2 min-w-0">
			<h2 class="card-title m-0 shrink-0 max-sm:shrink max-sm:min-w-0 max-sm:break-keep">${titleLabel}</h2>
			@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.summary.upcoming.tip"))
			@if(hasWindow)
			<%-- 아주 좁은 화면에서는 줄바꿈을 허용한다. nowrap + shrink-0 이면 이 배지가 카드의 최소 폭을
				 라벨 길이만큼 밀어 화면 밖으로 나간다(실측: 영어 320px 에서 29px). --%>
			<span class="badge badge-sm ${nextWindowIsMid ? "badge-info" : ""} badge-outline shrink-0 whitespace-nowrap max-sm:shrink max-sm:whitespace-normal max-sm:h-auto">${nextWindowLabel}@if(nextPayDateLabel != null && !nextPayDateLabel.isEmpty()) · ${nextPayDateLabel}@endif</span>
			@endif
		</div>
		<a href="/stock/dividend" class="link link-hover text-xs shrink-0 tap-target-24">${dividendMenuLabel} <span aria-hidden="true">→</span></a>
	</div>
<%-- 예상 배당은 저장된 기준 데이터(스냅샷)로 계산된다. 스냅샷은 사람이 갱신해야 하고 종목마다 시점이 달라
	 실제로 뒤처진다(실측 2026-08-22: 2026-07-20 ~ 2026-08-04, 최대 33 일 - 그만큼 보유 수량이 옛 값이라
	 예상 월배당이 1.66% 낮게 잡혔다). 어느 시점 데이터인지 밝히지 않으면 사용자는 현재값으로 읽는다.
	 문구는 월배당 시뮬레이터와 같은 키를 쓴다. --%>
	@if(dividendAsOfOldest != null)
	@if(payDayRangeFrom > 0 && payDayRangeTo > payDayRangeFrom)
	<div class="text-2xs text-base-content/60 mb-2" data-payday-range="${payDayRangeFrom}-${payDayRangeTo}">
		${StockViewSupport.msg("stock.summary.upcoming.dividend.payday.range", String.valueOf(payDayRangeFrom), String.valueOf(payDayRangeTo))}
	</div>
	@endif
	@if(payDaySpreadFrom > 0 && payDaySpreadTo > payDaySpreadFrom)
	<div class="text-2xs text-base-content/60 mb-2" data-payday-spread="${payDaySpreadFrom}-${payDaySpreadTo}">
		${StockViewSupport.msg("stock.summary.upcoming.dividend.payday.spread", String.valueOf(payDaySpreadFrom), String.valueOf(payDaySpreadTo))}
	</div>
	@endif
	<div class="text-2xs text-base-content/60 mb-2">
		${MessageUtil.getMessage("stock.simulator.monthly.summary.as.of.date")}
		<span class="font-mono"><span class="whitespace-nowrap date-whole">${dividendAsOfOldest.toString()}</span>@if(dividendAsOfNewest != null && !dividendAsOfNewest.equals(dividendAsOfOldest)) ~ <span class="whitespace-nowrap date-whole">${dividendAsOfNewest.toString()}</span>@endif</span>
	</div>
	@endif
	@if(staleQuantityCount > 0)
	<div data-stale-quantity="${staleQuantityCount}" class="text-2xs text-warning mb-2 amount-value" data-stale-quantity-notice>
		${StockViewSupport.msg("stock.summary.upcoming.dividend.stale.quantity.both", String.valueOf(staleQuantityCount),
			StockFormatUtil.fullKrw(StockFormatUtil.displayWon(currentQuantityLatestTotal)),
			StockFormatUtil.fullKrw(StockFormatUtil.displayWon(currentQuantityTotal)))}
	</div>
	@endif
	<%-- 합계는 다음 지급일 하루(예: 월말 · 10월 2일)에 받을 종목들의 평균이다. "평균 N / 월" 이라 적었더니 한 달 전체 배당(배당 내역의 이번 달
	     예정 N)으로 읽혔다(2026-10-01 자율 점검) - 어느 날 몫인지 적고 "/ 월" 은 뺀다. --%>
	@if(hasSnapshots)
	<div class="text-right leading-tight tabular-nums mb-2">
		<div class="font-mono font-semibold text-dividend amount-value tooltip" data-window-latest-total data-tip="${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(windowLatestTotal))}"><span class="mr-1 font-sans text-2xs font-normal text-base-content/60" data-window-latest-label>${nextPayDateLabel != null && !nextPayDateLabel.isBlank() ? StockViewSupport.msg("stock.summary.upcoming.window.latest", nextPayDateLabel) : latestLabel}</span>${String.format("%,d", StockFormatUtil.displayWon(windowLatestTotal))}@template._components.ui.srExact(text = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(windowLatestTotal)), visible = String.format("%,d", StockFormatUtil.displayWon(windowLatestTotal)))</div>
		<div class="font-mono text-2xs text-base-content/60 amount-value tooltip" data-window-average-total data-tip="${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(windowTotal))}"><span class="font-sans">${avgLabel}</span> ${String.format("%,d", StockFormatUtil.displayWon(windowTotal))}@template._components.ui.srExact(text = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(windowTotal)), visible = String.format("%,d", StockFormatUtil.displayWon(windowTotal)))</div>
	</div>
	<div class="space-y-1">
		!{int upcomingRank = 1;}
		@for(MonthlyDividendSnapshotResponse row : topDividendSnapshots)
			<%-- 줄 금액도 최근 기준(2026-10-13 사용자 선택 "최근을 우선으로" - 배당 내역 다가올 배당의 종목 줄과 같은 값). --%>
			!{BigDecimal rowLatest = MonthlyDividendCalculator.latestMonthlyDividend(row);}
			<div class="flex items-center justify-between text-sm py-1.5 border-b border-base-200 last:border-0">
				<span class="flex items-center gap-2 min-w-0">
					<span class="badge badge-sm w-5 h-5 p-0 flex justify-center shrink-0 badge-outline">${upcomingRank++}</span>
					<span class="max-w-full min-w-0 inline-block tooltip" data-tip="${row.stockItemName() != null ? row.stockItemName() : row.stockItemSymbol()}"><span class="truncate block">${row.stockItemName() != null ? row.stockItemName() : row.stockItemSymbol()}</span></span>
				</span>
				<span class="font-mono font-semibold text-dividend amount-value shrink-0 tooltip" data-tip="${StockFormatUtil.fullKrw(StockFormatUtil.displayWon(rowLatest))}">${String.format("%,d", StockFormatUtil.displayWon(rowLatest))}@template._components.ui.srExact(text = StockFormatUtil.fullKrw(StockFormatUtil.displayWon(rowLatest)), visible = String.format("%,d", StockFormatUtil.displayWon(rowLatest)))</span>
			</div>
		@endfor
		@if(upcomingDividendHiddenCount > 0)
			<div class="text-2xs text-base-content/60 pt-1" data-upcoming-more="${upcomingDividendHiddenCount}">
				${StockViewSupport.msg("stock.summary.upcoming.dividend.more", String.valueOf(upcomingDividendHiddenCount))}
			</div>
		@endif
	</div>
	@template.stock.fragments.recordDateBuyBy(rows = upcomingBuyBy, compact = true)
	@else
	@template._components.emptyState(message = MessageUtil.getMessage("common.message.no.data"), padding = "py-6")
	@endif
`)
