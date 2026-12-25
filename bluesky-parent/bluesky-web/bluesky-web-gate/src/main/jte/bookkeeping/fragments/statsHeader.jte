@import java.time.LocalDate
@import java.util.UUID
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param UUID bookId
@param String label
<%-- 내역이 들어온 마지막 날. 보고 있는 기간에 들지 않으면 null --%>
@param LocalDate enteredUntil = null
@param boolean synced = false

<%-- 통계 화면 셋의 제목 줄. 동기화로 채우는 가계부면 "며칟날까지 입력"을 보고 바로 백업을 올리러 간다(설정 · 데이터 · 편한가계부로 세 번 들어가던 곳) --%>
@template._components.pageHeader(
	title = BookkeepingView.msg("bookkeeping.title.stats"),
	description = enteredUntil == null ? label : BookkeepingView.msg("bookkeeping.stats.enteredUntil", label, BookkeepingView.dayLabel(enteredUntil, false)),
	actions = !synced ? null : @`<a href="/bookkeeping/${bookId.toString()}/import/mmbak" class="btn btn-sm btn-outline print:hidden">${BookkeepingView.msg("bookkeeping.mmbak.title")}</a>`)
