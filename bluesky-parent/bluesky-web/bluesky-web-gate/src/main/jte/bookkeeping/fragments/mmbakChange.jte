@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.EntryChange
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.MmbakView
@param EntryChange c
<%-- 동기화로 바뀌는 내역 한 줄(지움 · 바뀜 · 추가) --%>
!{ var line = c.before() == null || c.after() != null ? c.after() : c.before(); }
!{ String kind = c.after() == null ? "deleted" : c.before() == null ? "created" : "updated"; }
<li class="flex items-start gap-3 px-3 py-2">
	<span class="badge badge-sm shrink-0 ${kind.equals("deleted") ? "badge-error" : kind.equals("created") ? "badge-info" : "badge-warning"}">${BookkeepingView.msg("bookkeeping.mmbak." + kind)}</span>
	<span class="min-w-0 flex-1">
		<span class="block break-words">${MmbakView.title(line)}</span>
		<span class="block text-xs text-base-content/60">${BookkeepingView.dayLabel(line.entryDate(), true)}</span>
		@if(kind.equals("updated"))
			@for(var d : MmbakView.diff(c.before(), c.after()))
				<span class="block break-words text-xs text-base-content/70">${d}</span>
			@endfor
		@endif
	</span>
	<span class="shrink-0 font-semibold amount-value">${line.type() == EntryType.INCOME ? "+" : line.type() == EntryType.EXPENSE ? "-" : ""}${MmbakView.amount(line.amount())}</span>
</li>
