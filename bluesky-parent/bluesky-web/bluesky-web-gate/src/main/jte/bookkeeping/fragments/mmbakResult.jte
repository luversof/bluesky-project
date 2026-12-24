@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.MmbakView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingMmbakImportController.MmbakResult
@import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.Counts
@import net.luversof.web.gate.bookkeeping.constant.EntryType
@param MmbakResult result
<%-- 반영 뒤 "내역 보기" 가 열 달(yyyy-MM). null 이면 이번 달 --%>
@param String month = null

<%-- 동기화 결과 조각(htmx). 미리보기면 바뀔 개수, 반영이면 바뀐 개수. --%>
!{ var r = result.result(); }
@if(result.error() != null)
	@template._components.alert(message = result.error(), cssClass = "")
@elseif(r != null)
	@if(r.dryRun())
		@template._components.alert(message = BookkeepingView.msg("bookkeeping.mmbak.previewDone"), tone = "info", cssClass = "mb-3")
	@else
		@template._components.alert(tone = "success", cssClass = "mb-3", content = @`<span>${BookkeepingView.msg("bookkeeping.mmbak.applied")}</span> <a href="${BookkeepingView.href(result.bookId(), null, "month", month)}" class="link">${BookkeepingView.msg("bookkeeping.import.toMonth")}</a>`)
	@endif
	@if(r.monthStartDay() != null)
		<p class="mb-3 text-sm">${BookkeepingView.msg("bookkeeping.mmbak.monthStartDay", String.valueOf(r.monthStartDay().from()), String.valueOf(r.monthStartDay().to()))}</p>
	@endif
	@template._components.ui.tableCard(cssClass = "overflow-x-auto", bodyClass = "p-0 gap-0", scrollClass = "", head = @`
					<th scope="col"></th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.created")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.linked")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.updated")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.hidden")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.deleted")}</th>
					<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.mmbak.unchanged")}</th>
	`, rows = @`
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
	`)
	@if(r.changes() != null && !r.changes().isEmpty())
		<%-- 어느 내역이 지워지고 바뀌는지: 지워지는 것을 먼저 본다 --%>
		<h3 class="mt-4 mb-2 text-sm font-semibold">${BookkeepingView.msg(r.dryRun() ? "bookkeeping.mmbak.change.preview" : "bookkeeping.mmbak.change.applied")}</h3>
		@template._components.card(cssClass = "", bodyClass = "p-0 gap-0", body = @`<ul class="divide-y divide-base-200 text-sm">
			@for(var c : r.changes())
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
			@endfor
		</ul>`)
		!{ int more = r.entries().created() + r.entries().updated() + r.entries().deleted() - r.changes().size(); }
		@if(more > 0)
			<p class="mt-2 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.import.more", more)}</p>
		@endif
	@endif
	@if(r.dryRun())
		<%-- 결과를 본 뒤 반영한다. 파일은 서버에 없으므로 올리기 폼의 파일을 다시 보낸다 --%>
		<button type="button" class="btn btn-primary mt-4" hx-post="/bookkeeping/${result.bookId().toString()}/import/mmbak" hx-include="#bk-mmbak-form" hx-encoding="multipart/form-data" hx-target="#bk-mmbak-result" hx-swap="innerHTML show:#bk-mmbak-result:top" hx-disabled-elt="this" hx-vals='{"dryRun": "false"}' hx-confirm="${BookkeepingView.msg("bookkeeping.mmbak.applyConfirm")}">${BookkeepingView.msg("bookkeeping.mmbak.apply")}</button>
	@endif
@endif
