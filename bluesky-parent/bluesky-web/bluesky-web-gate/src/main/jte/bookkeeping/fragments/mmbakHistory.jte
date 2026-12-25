@import java.time.ZoneId
@import java.time.format.DateTimeFormatter
@import java.util.List
@import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.MmbakSync
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param List<MmbakSync> history = List.of()
<%-- 반영 결과와 함께 와서 화면의 이력을 바꿔 끼운다(htmx oob) --%>
@param boolean oob = false
<%-- 최근 동기화 이력. 첫 동기화 전이면 비어 있다. --%>
!{ String title = BookkeepingView.msg("bookkeeping.mmbak.history"); }
<div id="bk-mmbak-history" hx-swap-oob="${oob ? "true" : null}">
	@if(!history.isEmpty())
		<section aria-labelledby="bk-mmbak-history-title" class="mt-6">
			<h2 id="bk-mmbak-history-title" class="mb-2">${title}</h2>
			@template._components.ui.tableCard(
				label = title,
				bodyClass = "p-0 gap-0",
				cssClass = "overflow-x-auto",
				scrollClass = "",
				head = @`
					<th scope="col">${BookkeepingView.msg("bookkeeping.mmbak.history.when")}</th>
					<th scope="col">${BookkeepingView.msg("bookkeeping.mmbak.history.source")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.created")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.updated")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.deleted")}</th>
				`,
				rows = @`
					@for(var h : history)
						<tr>
							<td class="whitespace-nowrap">${DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(h.createdDate())}</td>
							<td class="whitespace-nowrap">${h.sourceLastDate() == null ? "-" : h.sourceLastDate().toString()}</td>
							<td class="text-right">${h.created()}</td>
							<td class="text-right">${h.updated()}</td>
							<td class="text-right">${h.deleted()}</td>
						</tr>
					@endfor
				`)
		</section>
	@endif
</div>
