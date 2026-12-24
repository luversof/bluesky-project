@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.RecurringView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage
@import net.luversof.web.gate.util.CspNonceHolder
@param MonthPage page
@param boolean synced = false
@param String error = null
@param boolean recurringOpen = false
@param String recurringCycle = null
@param String recurringEnd = null

<%-- 내역 입력 · 수정 모달(드문 칸까지 다 있는 "자세히"). ?new=1 / ?edit= 로 서버가 열어 그린다(JS 없음). 종류 버튼은 같은 모달을 그 종류로 다시 연다 -
     종류마다 받는 칸이 달라서다(수입 · 지출 = 분류, 이체 = 받는 자산 · 받는 금액). 닫기는 모달 없는 같은 화면 주소. --%>
!{ var book = page.book(); }
!{ var f = page.form(); }
!{ boolean editing = f.entryId() != null; }
!{ var cycleDate = BookkeepingView.parseDate(f.date()); }
<%-- 설정의 "반복으로 만들기"로 열었으면 반복 저장만 있는 창: 일반 "저장"과 헷갈리지 않고, 끝나면 설정으로 돌아간다. --%>
!{ boolean recurringOnly = recurringOpen && !editing && cycleDate != null; }
!{ String closeHref = recurringOnly ? "/bookkeeping/" + book.id() + "/settings/plan" : page.here(); }
!{ String title = BookkeepingView.msg(recurringOnly ? "bookkeeping.recurring.add" : editing ? "bookkeeping.entry.edit" : "bookkeeping.entry.add"); }
<%-- 이 게이트는 daisyUI 플러그인이 없어(main.css 가 컴포넌트를 직접 정의, modal 없음) 유틸리티로 그린다. 배경 링크가 닫기다. --%>
<%-- z-[60]: 하단 dock(z-50)보다 위 - 같으면 dock 이 입력 창 아래쪽(저장 단추)을 가렸다(2026-12-02) --%>
<div class="fixed inset-0 z-[60] flex items-center justify-center p-4" role="dialog" aria-modal="true" aria-labelledby="bk-entry-title">
	<a href="${closeHref}" class="absolute inset-0 bg-black/40" aria-label="${BookkeepingView.msg("bookkeeping.entry.close")}"></a>
	<div class="relative w-full max-w-lg max-h-[90vh] overflow-y-auto rounded-box bg-base-100 p-6 shadow-xl">
		<h2 id="bk-entry-title" class="text-lg font-semibold mb-3">${title}</h2>
		<a id="bk-entry-close" href="${closeHref}" class="btn btn-sm btn-circle btn-ghost absolute right-2 top-2" aria-label="${BookkeepingView.msg("bookkeeping.entry.close")}">✕</a>
		@if(error != null)
			@template._components.alert(message = error)
		@endif

		@if(!editing && !recurringOnly && !page.favorites().isEmpty())
			<div class="mb-3 flex flex-wrap items-center gap-2" role="group" aria-label="${BookkeepingView.msg("bookkeeping.favorite.title")}">
				<span class="text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.favorite.title")}</span>
				@for(var fav : page.favorites())
					<a href="${page.here("new", "1", "fav", fav.id().toString(), "date", f.date())}" class="btn btn-xs btn-outline">${fav.name()}</a>
				@endfor
			</div>
		@endif
		<div class="join mb-4" role="group" aria-label="${BookkeepingView.msg("bookkeeping.field.type")}">
			@for(var t : EntryType.values())
				!{ String typeHref = editing ? page.here("edit", f.entryId().toString(), "type", t.name()) : recurringOnly ? page.here("new", "1", "type", t.name(), "date", f.date(), "recurring", "1") : page.here("new", "1", "type", t.name(), "date", f.date()); }
				<a href="${typeHref}" data-bk-carry class="btn btn-sm join-item ${t == f.type() ? "btn-primary" : ""}" aria-current="${t == f.type() ? "true" : null}">${BookkeepingView.msg("bookkeeping.type." + t.name())}</a>
			@endfor
		</div>

		<form method="post" action="/bookkeeping/${book.id().toString()}/entries" class="grid gap-3">
			<input type="hidden" name="type" value="${f.type().name()}" />
			<%-- 저장하면 보던 화면(검색 결과 · 필터 · 달력 · 고른 날 · 여러 달)으로 돌아간다. --%>
			@for(int i = 0; i + 1 < page.back().length; i += 2)
				<input type="hidden" name="${page.back()[i]}" value="${page.back()[i + 1]}" />
			@endfor
			@if(editing)
				<input type="hidden" name="entryId" value="${f.entryId().toString()}" />
			@endif
			@if(recurringOnly)
				<input type="hidden" name="recurring" value="1" />
			@endif
			<%-- 반복 틀은 시간 · 할부를 갖지 않는다: 반복 전용 창에서는 그 칸을 빼서 적은 값이 말없이 버려지지 않게 한다. --%>
			<div class="grid ${recurringOnly ? "" : "grid-cols-2"} gap-3">
				<label class="form-control">
					<span class="label-text mb-1">${BookkeepingView.msg(recurringOnly ? "bookkeeping.recurring.startDate" : "bookkeeping.field.date")}</span>
					<input type="date" name="entryDate" value="${f.date()}" required class="input input-bordered input-sm w-full" />
				</label>
				@if(!recurringOnly)
					<label class="form-control">
						<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.time")}</span>
						<input type="time" name="entryTime" value="${f.time()}" class="input input-bordered input-sm w-full" />
					</label>
				@endif
			</div>
			<label class="form-control">
				<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.amount")}</span>
				@template._components.ui.moneyInput(name = "amount", value = f.amount(), decimal = true, required = true, autofocus = true)
			</label>
			<label class="form-control">
				<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.content")}</span>
				<input type="text" name="content" value="${f.content()}" maxlength="200" autocomplete="off" list="bk-suggest" data-bk-suggest class="input input-bordered input-sm w-full" />
			</label>
			@template.bookkeeping.fragments.entryTargetFields(type = f.type(), assets = page.assets(), categories = page.categories(), baseCurrency = book.baseCurrency(), assetId = f.assetId(), toAssetId = f.toAssetId(), toAmount = f.toAmount(), categoryId = f.categoryId())
			@if(f.type() == EntryType.EXPENSE && !recurringOnly)
				<label class="form-control" data-bk-installment>
					<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.installment")}</span>
					<select name="installmentMonths" class="select select-bordered select-sm w-full">
						<option value="">${BookkeepingView.msg("bookkeeping.field.installment.none")}</option>
						@for(int n = 2; n <= 36; n++)
							<option value="${n}" selected="${f.installmentMonths() != null && f.installmentMonths() == n}">${BookkeepingView.msg("bookkeeping.field.installment.months", n)}</option>
						@endfor
					</select>
					<span class="label-text-alt text-base-content/60 mt-1">${BookkeepingView.msg("bookkeeping.field.installment.hint")}</span>
				</label>
			@endif

			<label class="form-control">
				<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.memo")}</span>
				<textarea name="memo" maxlength="1000" rows="2" class="textarea textarea-bordered w-full">${f.memo()}</textarea>
			</label>

			@if(!recurringOnly)
			@template.bookkeeping.fragments.syncedHint(synced = synced && editing)
			<%-- 저장이 먼저 와야 Enter 가 "저장"이 된다(폼의 첫 제출 단추). --%>
			<div class="mt-2 flex flex-wrap justify-end gap-2">
				<button type="submit" class="btn btn-primary">${BookkeepingView.msg("bookkeeping.entry.save")}</button>
				@if(editing)
					<a href="${page.here("new", "1", "edit", f.entryId().toString())}" class="btn btn-outline">${BookkeepingView.msg("bookkeeping.entry.copy")}</a>
				@endif
				@if(!editing)
					<button type="submit" name="next" value="continue" class="btn btn-outline">${BookkeepingView.msg("bookkeeping.entry.saveAndContinue")}</button>
				@endif
			</div>

			<%-- 같은 폼을 즐겨찾기로 보낸다(formaction). 틀이라 필수 칸 검사를 건너뛴다(formnovalidate). --%>
			<details class="mt-1">
				<summary class="tap-target-24 cursor-pointer text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.favorite.saveAs")}</summary>
				<div class="mt-2 flex flex-wrap items-end gap-2">
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.favorite.name")}</span>
						<input type="text" name="favoriteName" maxlength="100" class="input input-sm input-bordered" />
					</label>
					<button type="submit" formaction="/bookkeeping/${book.id().toString()}/favorites" formnovalidate class="btn btn-sm">${BookkeepingView.msg("bookkeeping.favorite.save")}</button>
				</div>
			</details>

			@endif

			<%-- 반복으로 저장: 시작일 = 위 날짜, 주기의 일 · 요일 · 월도 그 날짜에서 딴다. 필수 칸 검사는 그대로(금액 · 자산 필요). --%>
			@if(cycleDate != null)
				<details open="${recurringOnly || recurringCycle != null}">
					<summary class="${recurringOnly ? "hidden" : ""} tap-target-24 cursor-pointer text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.saveAs")}</summary>
					<div class="mt-2 flex flex-wrap items-end gap-2">
						<label class="form-control">
							<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.recurring.cycle")}</span>
							<select name="cycle" class="select select-sm select-bordered">
								@for(var c : RecurringView.CYCLES)
									<option value="${c}" selected="${c.toString().equals(recurringCycle)}">${BookkeepingView.msg("bookkeeping.recurring.option." + c)}</option>
								@endfor
							</select>
						</label>
						<label class="form-control">
							<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.recurring.endDate")}</span>
							<input type="date" name="endDate" value="${recurringEnd}" class="input input-sm input-bordered" />
						</label>
						<button type="submit" formaction="/bookkeeping/${book.id().toString()}/recurrings" class="btn btn-sm ${recurringOnly ? "btn-primary" : ""}">${BookkeepingView.msg("bookkeeping.recurring.save")}</button>
					</div>
					<p class="mt-1 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.saveHint")}</p>
				</details>
			@endif
		</form>

		@if(editing)
			<%-- 삭제는 되돌릴 수 없어 두 단계로: 펼치면 안내와 실제 삭제 단추(JS 없음). 한 번 누르면 바로 지워졌다(2026-12-08). --%>
			<details class="mt-2">
				<summary class="btn btn-sm btn-ghost text-error">${BookkeepingView.msg("bookkeeping.entry.delete")}</summary>
				<form method="post" action="/bookkeeping/${book.id().toString()}/entries/${f.entryId().toString()}/delete" class="mt-2 flex flex-wrap items-center gap-2">
					@for(int i = 0; i + 1 < page.back().length; i += 2)
						<input type="hidden" name="${page.back()[i]}" value="${page.back()[i + 1]}" />
					@endfor
					<span class="text-sm text-base-content/70">${BookkeepingView.msg("bookkeeping.entry.delete.warn")}</span>
					<button type="submit" class="btn btn-sm btn-error">${BookkeepingView.msg("bookkeeping.settings.delete")}</button>
				</form>
			</details>
		@endif
	</div>
</div>
<%-- Esc 로 닫기(닫기 단추와 같은 주소). 열리면 금액 칸에 포커스(autofocus) - 예전엔 포커스가 창 밖(body)에 남고 Esc 도 듣지 않았다(2026-12-08). --%>
<script nonce="${CspNonceHolder.getNonce()}">
	document.addEventListener("keydown", function (e) {
		if (e.key === "Escape" && !e.isComposing) { location.href = document.getElementById("bk-entry-close").href; }
	});
</script>
