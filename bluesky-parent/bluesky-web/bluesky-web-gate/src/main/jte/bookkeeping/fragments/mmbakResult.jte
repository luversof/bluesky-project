@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingMmbakImportController.MmbakResult
@import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.Counts
@param MmbakResult result

<%-- 동기화 결과 조각(htmx). 미리보기면 바뀔 개수, 반영이면 바뀐 개수. --%>
!{ var r = result.result(); }
@if(result.error() != null)
	@template._components.alert(message = result.error(), cssClass = "")
@elseif(r != null)
	@if(r.dryRun())
		@template._components.alert(message = BookkeepingView.msg("bookkeeping.mmbak.previewDone"), tone = "info", cssClass = "mb-3")
	@else
		@template._components.alert(tone = "success", cssClass = "mb-3", content = @`<span>${BookkeepingView.msg("bookkeeping.mmbak.applied")}</span> <a href="/bookkeeping/${result.bookId().toString()}" class="link">${BookkeepingView.msg("bookkeeping.import.toMonth")}</a>`)
	@endif
	@if(r.monthStartDay() != null)
		<p class="mb-3 text-sm">${BookkeepingView.msg("bookkeeping.mmbak.monthStartDay", String.valueOf(r.monthStartDay().from()), String.valueOf(r.monthStartDay().to()))}</p>
	@endif
	@template._components.card(cssClass = "overflow-x-auto", bodyClass = "p-0 gap-0", body = @`
		<table class="table data-table">
			<thead>
				<tr>
					<th scope="col"></th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.created")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.linked")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.updated")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.hidden")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.deleted")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.unchanged")}</th>
				</tr>
			</thead>
			<tbody>
				@for(var row : java.util.List.of(
						java.util.Map.entry("bookkeeping.mmbak.assets", r.assets()),
						java.util.Map.entry("bookkeeping.mmbak.categories", r.categories()),
						java.util.Map.entry("bookkeeping.mmbak.entries", r.entries())))
					!{ Counts c = row.getValue(); }
					<tr>
						<th scope="row">${BookkeepingView.msg(row.getKey())}</th>
						<td class="text-right tabular-nums">${c.created()}</td>
						<td class="text-right tabular-nums">${c.linked()}</td>
						<td class="text-right tabular-nums">${c.updated()}</td>
						<td class="text-right tabular-nums">${c.hidden()}</td>
						<td class="text-right tabular-nums">${c.deleted()}</td>
						<td class="text-right tabular-nums">${c.unchanged()}</td>
					</tr>
				@endfor
			</tbody>
		</table>
	`)
@endif
