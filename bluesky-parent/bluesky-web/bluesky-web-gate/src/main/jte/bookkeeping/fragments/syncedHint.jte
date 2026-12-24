@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param boolean synced
<%-- 편한가계부에서 온 행은 원본이 이긴다(docs/design/bookkeeping-mmbak-sync.md) - 고치는 자리에서 미리 알린다 --%>
@if(synced)
	<p class="mt-1 w-full break-keep text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.mmbak.overwrites")}</p>
@endif
