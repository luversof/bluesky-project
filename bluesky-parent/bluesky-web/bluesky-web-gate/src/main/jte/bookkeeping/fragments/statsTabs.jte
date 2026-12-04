@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param String active
@param String monthHref
@param String yearHref
@param String balanceHref

<%-- 통계 탭: 월별 | 연별 | 자산 현황. 주소에 걸린 검색 · 필터는 탭을 옮겨도 남는다. --%>
<nav class="tabs tabs-box" aria-label="${BookkeepingView.msg("bookkeeping.stats.mode")}">
	@for(var t : new String[][] {{"month", monthHref}, {"year", yearHref}, {"balance", balanceHref}})
		<a class="tab ${t[0].equals(active) ? "tab-active" : ""}" aria-current="${t[0].equals(active) ? "page" : null}" href="${t[1]}">${BookkeepingView.msg("bookkeeping.stats.mode." + t[0])}</a>
	@endfor
</nav>
