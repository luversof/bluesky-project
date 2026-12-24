@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param java.time.LocalDate lastDate = null
<%-- 반영 결과와 함께 와서 파일 칸 위의 날짜를 바꿔 끼운다(htmx oob) --%>
@param boolean oob = false
<div id="bk-mmbak-last" hx-swap-oob="${oob ? "true" : null}">
	@if(lastDate != null)
		<p class="text-sm mb-3">${BookkeepingView.msg("bookkeeping.mmbak.lastDate", lastDate.toString())}</p>
	@endif
</div>
