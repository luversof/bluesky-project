@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.MmbakView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingMmbakImportController.MmbakResult
@import net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.Counts
@import net.luversof.web.gate.bookkeeping.constant.EntryType
@param MmbakResult result
<%-- 반영 뒤 "내역 보기" 가 열 달(yyyy-MM). null 이면 이번 달 --%>
@param String month = null
<%-- 지금 가계부의 마지막 내역(반영이면 반영한 뒤) --%>
@param java.time.LocalDate lastDate = null
@param java.util.List<net.luversof.web.gate.bookkeeping.httpexchange.MmbakClient.MmbakSync> history = java.util.List.of()

<%-- 동기화 결과 조각(htmx). 미리보기면 바뀔 개수, 반영이면 바뀐 개수. --%>
!{ var r = result.result(); }
@if(result.error() != null)
	@template._components.alert(message = result.error(), cssClass = "")
@elseif(r != null)
	@if(r.dryRun() && r.noChange())
		@template._components.alert(message = BookkeepingView.msg("bookkeeping.mmbak.noChange"), tone = "success", cssClass = "mb-3")
	@elseif(r.dryRun())
		@template._components.alert(message = BookkeepingView.msg("bookkeeping.mmbak.previewDone"), tone = "info", cssClass = "mb-3")
	@else
		@template._components.alert(tone = "success", cssClass = "mb-3", content = @`<span>${BookkeepingView.msg("bookkeeping.mmbak.applied")}</span> <a href="${BookkeepingView.href(result.bookId(), null, "month", month)}" class="link">${BookkeepingView.msg("bookkeeping.import.toMonth")}</a>`)
	@endif
	@if(!r.dryRun())
		@template.bookkeeping.fragments.mmbakLastDate(lastDate = lastDate, oob = true)
		@template.bookkeeping.fragments.mmbakHistory(history = history, oob = true)
	@elseif(r.sourceLastDate() != null)
		@if(lastDate != null && r.sourceLastDate().isBefore(lastDate))
			@template._components.alert(message = BookkeepingView.msg("bookkeeping.mmbak.olderBackup", r.sourceLastDate().toString(), lastDate.toString()), tone = "warning", cssClass = "mb-3")
		@else
			<p class="mb-3 text-sm">${BookkeepingView.msg("bookkeeping.mmbak.sourceLastDate", r.sourceLastDate().toString())}</p>
		@endif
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
		<%-- 잃거나 바뀌는 것을 먼저 펼쳐 보인다. 추가는 대개 수십 건이라 접어 둔다 - 펼쳐 두면 "반영" 단추가 몇 화면 아래로 밀렸다 --%>
		!{ var kept = r.changes().stream().filter(c -> c.before() != null).toList(); }
		!{ var added = r.changes().stream().filter(c -> c.before() == null).toList(); }
		@if(!kept.isEmpty())
			<h3 class="mt-4 mb-2 text-sm font-semibold">${BookkeepingView.msg(r.dryRun() ? "bookkeeping.mmbak.change.preview" : "bookkeeping.mmbak.change.applied")}</h3>
			@template._components.card(cssClass = "", bodyClass = "p-0 gap-0", body = @`<ul class="divide-y divide-base-200 text-sm">
				@for(var c : kept.subList(0, Math.min(50, kept.size())))
					@template.bookkeeping.fragments.mmbakChange(c = c)
				@endfor
			</ul>`)
			<%-- 지워지고 바뀌는 것은 반영 전에 모두 볼 수 있어야 한다 --%>
			@if(kept.size() > 50)
				<details class="mt-2">
					<summary class="tap-target-24 cursor-pointer text-sm font-semibold">${BookkeepingView.msg("bookkeeping.mmbak.change.rest", kept.size() - 50)}</summary>
					<div class="mt-2">
						@template._components.card(cssClass = "", bodyClass = "p-0 gap-0", body = @`<ul class="divide-y divide-base-200 text-sm">
							@for(var c : kept.subList(50, kept.size()))
								@template.bookkeeping.fragments.mmbakChange(c = c)
							@endfor
						</ul>`)
					</div>
				</details>
			@endif
			!{ int more = r.entries().updated() + r.entries().deleted() - kept.size(); }
			@if(more > 0)
				<p class="mt-2 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.import.more", more)}</p>
			@endif
		@endif
		@if(!added.isEmpty())
			<details class="mt-4">
				<summary class="tap-target-24 cursor-pointer text-sm font-semibold">${BookkeepingView.msg("bookkeeping.mmbak.change.added", r.entries().created())}</summary>
				<div class="mt-2">
					@template._components.card(cssClass = "", bodyClass = "p-0 gap-0", body = @`<ul class="divide-y divide-base-200 text-sm">
						@for(var c : added)
							@template.bookkeeping.fragments.mmbakChange(c = c)
						@endfor
					</ul>`)
					@if(r.entries().created() > added.size())
						<p class="mt-2 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.import.more", r.entries().created() - added.size())}</p>
					@endif
				</div>
			</details>
		@endif
	@endif
	@if(r.dryRun() && !r.noChange())
		<%-- 결과를 본 뒤 반영한다. 지워지는 내역이 있을 때만 한 번 더 묻는다. 파일은 서버에 없으므로 올리기 폼의 파일을 다시 보낸다 --%>
		<button type="button" class="btn btn-primary mt-4" hx-post="/bookkeeping/${result.bookId().toString()}/import/mmbak" hx-include="#bk-mmbak-form" hx-encoding="multipart/form-data" hx-target="#bk-mmbak-result" hx-swap="innerHTML show:#bk-mmbak-result:top" hx-disabled-elt="this" hx-vals='{"dryRun": "false"}' hx-confirm="${r.entries().deleted() > 0 ? BookkeepingView.msg("bookkeeping.mmbak.applyConfirm", String.valueOf(r.entries().deleted())) : null}">${BookkeepingView.msg("bookkeeping.mmbak.apply")}</button>
	@endif
@endif
