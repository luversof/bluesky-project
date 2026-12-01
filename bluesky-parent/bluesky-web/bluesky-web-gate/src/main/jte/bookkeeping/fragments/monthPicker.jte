@import java.time.YearMonth
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param String action
@param YearMonth month
@param String[] keep = new String[0]

<%-- 원하는 달로 바로 가기(내역 · 월간 리포트 머리). 이전 · 다음 달 단추만으로는 몇 년 전 달에 가기 어려웠다(2026-12-02).
     keep 은 이름 · 값 순서로 함께 넘길 파라미터(검색 조건 등). --%>
<%-- 좁은 화면은 한 줄 전체(이전 · 다음 달 단추 옆에 두면 375px 에서 머리 줄이 넘쳤다) --%>
<form method="get" action="${action}" class="join w-full sm:w-auto">
	@for(int i = 0; i + 1 < keep.length; i += 2)
		@if(keep[i + 1] != null && !keep[i + 1].isEmpty())
			<input type="hidden" name="${keep[i]}" value="${keep[i + 1]}" />
		@endif
	@endfor
	<input type="month" name="month" value="${month.toString()}" required aria-label="${BookkeepingView.msg("bookkeeping.month.pick")}" class="input input-sm input-bordered join-item min-w-0 flex-1 sm:flex-none" />
	<button type="submit" class="btn btn-sm join-item">${BookkeepingView.msg("bookkeeping.month.go")}</button>
</form>
