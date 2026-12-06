@import net.luversof.web.gate.bookkeeping.support.BookkeepingView

<%-- 지출 달력(달 · 연간)의 진하기 범례: 적음 □□□□□ 많음 --%>
<span class="ml-2" aria-hidden="true">${BookkeepingView.msg("bookkeeping.stats.thisMonth.less")}
	@for(int level = 0; level <= 4; level++)
		<span class="spend-heat-swatch" data-heat="${level}"></span>
	@endfor
	${BookkeepingView.msg("bookkeeping.stats.thisMonth.more")}</span>
