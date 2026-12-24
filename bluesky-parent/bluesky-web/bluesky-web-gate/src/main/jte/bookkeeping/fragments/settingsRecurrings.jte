@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.support.RecurringView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@param SettingsPage page
@param java.util.List<net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.Entry> suggestions = java.util.List.of()

<%-- 반복 내역: 만들기는 "반복 추가"나 입력 모달의 "반복으로 저장", 여기서는 보기 · 고치기(?editRow=) · 지우기(이미 넣은 내역은 남는다) · 건너뛴 회차 되돌리기. --%>
!{ String base = "/bookkeeping/" + page.book().id() + "/settings"; }
!{ var assets = net.luversof.web.gate.bookkeeping.support.BookkeepingView.assetsById(page.assets()); }
!{ var categories = net.luversof.web.gate.bookkeeping.support.BookkeepingView.categoriesById(page.categories()); }
<section aria-labelledby="bk-set-recurrings" class="mb-6">
	<h2 data-page-section id="bk-set-recurrings" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.recurring.title")}</h2>
	@if(page.recurrings() == null)
		<p role="status" class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.unavailable")}</p>
	@elseif(page.recurrings().isEmpty())
		<p class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.empty")}</p>
	@else
		@template._components.card(bodyClass = "p-0 gap-0", cssClass = "", body = @`<ul class="divide-y divide-base-200">
			@for(var r : page.recurrings())
				!{ String currency = BookkeepingView.assetCurrency(assets, r.assetId()); }
				!{ var skipped = page.skips().stream().filter(s -> s.recurringId().equals(r.id())).toList(); }
				<li id="bk-row-${r.id().toString()}" class="scroll-mt-24 flex flex-wrap items-center gap-3 px-3 py-2">
				@if(r.id().equals(page.editRow()))
					@template.bookkeeping.fragments.settingsTemplateForm(page = page, action = base + "/recurrings/" + r.id(), id = r.id(), type = r.type(), amount = r.amount(), toAmount = r.toAmount(), assetId = r.assetId(), toAssetId = r.toAssetId(), categoryId = r.categoryId(), content = r.content(), memo = r.memo(), recurring = true, startDate = r.startDate().toString(), schedule = RecurringView.cycleLabel(r) + " · " + BookkeepingView.msg("bookkeeping.recurring.period", r.startDate().toString(), ""), endDate = r.endDate() == null ? "" : r.endDate().toString())
				@else
					<span class="badge badge-sm">${BookkeepingView.msg("bookkeeping.type." + r.type().name())}</span>
					<span class="min-w-0 flex-1 text-sm">
						<span class="block truncate">${RecurringView.title(r, assets, categories)}</span>
						<span class="block text-xs text-base-content/60">${RecurringView.cycleLabel(r)} · ${BookkeepingView.msg("bookkeeping.recurring.period", r.startDate().toString(), r.endDate() == null ? "" : r.endDate().toString())}</span>
					</span>
					<span class="shrink-0 text-sm amount-value">${BookkeepingView.amount(r.amount(), currency)}</span>
					<a href="${base}/plan?editRow=${r.id().toString()}#bk-row-${r.id().toString()}" class="btn btn-xs btn-ghost">${BookkeepingView.msg("bookkeeping.settings.edit")}</a>
					<form method="post" action="${base}/recurrings/${r.id().toString()}/delete" data-confirm="${BookkeepingView.msg("bookkeeping.settings.delete.confirm", RecurringView.title(r, assets, categories))}">
						<button type="submit" class="btn btn-xs btn-ghost">${BookkeepingView.msg("bookkeeping.recurring.delete")}</button>
					</form>
					@if(!skipped.isEmpty())
						<details class="w-full">
							<summary class="tap-target-24 cursor-pointer text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.skipped", skipped.size())}</summary>
							<ul class="mt-1 flex flex-wrap gap-x-4 gap-y-1">
								@for(var s : skipped)
									<li class="flex items-center gap-1 text-sm">${s.date().toString()}
										<form method="post" action="${base}/recurrings/${r.id().toString()}/unskip">
											<input type="hidden" name="date" value="${s.date().toString()}" />
											<button type="submit" class="btn btn-xs btn-ghost" aria-label="${BookkeepingView.msg("bookkeeping.recurring.unskip.label", s.date().toString())}">${BookkeepingView.msg("bookkeeping.recurring.unskip")}</button>
										</form>
									</li>
								@endfor
							</ul>
						</details>
					@endif
				@endif
				</li>
			@endfor
		</ul>`)
	@endif
	@if(page.recurrings() != null)
		<a href="/bookkeeping/${page.book().id().toString()}?new=1&recurring=1" class="btn btn-sm mt-2">${BookkeepingView.msg("bookkeeping.recurring.add")}</a>
	@endif
	@if(!suggestions.isEmpty())
		<%-- 매달 나오는데 반복에 없는 내역. 골라서 한 번에 만들거나, 하나씩 입력 창에서 고쳐 만든다. --%>
		<details class="mt-2">
			<summary class="tap-target-24 cursor-pointer text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.suggest", suggestions.size())}</summary>
			<p class="mt-1 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.suggest.hint", RecurringView.SUGGEST_MONTHS)}</p>
			<form method="post" action="${base}/recurrings/suggested" class="group">
				<ul class="divide-y divide-base-200">
					@for(var e : suggestions)
						<li class="flex flex-wrap items-center gap-3 px-3 py-2">
							<label class="flex min-w-0 flex-1 cursor-pointer items-center gap-3 text-sm">
								<input type="checkbox" name="entryId" value="${e.id().toString()}" class="checkbox checkbox-sm" />
								<span class="badge badge-sm">${BookkeepingView.msg("bookkeeping.type." + e.type().name())}</span>
								<span class="min-w-0 flex-1">
									<span class="block truncate">${RecurringView.title(e, assets, categories)}</span>
									<span class="block text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.suggest.last", e.entryDate().toString())}</span>
								</span>
								<span class="shrink-0 amount-value">${BookkeepingView.amount(e.amount(), BookkeepingView.assetCurrency(assets, e.assetId()))}</span>
							</label>
							<a href="/bookkeeping/${page.book().id().toString()}?month=${Period.monthOf(e.entryDate(), page.book().monthStartDay()).toString()}&new=1&edit=${e.id().toString()}&date=${e.entryDate().plusMonths(1).toString()}&recurring=1" class="btn btn-xs btn-ghost" aria-label="${BookkeepingView.msg("bookkeeping.recurring.suggest.make.label", e.content().strip())}">${BookkeepingView.msg("bookkeeping.recurring.suggest.make")}</a>
						</li>
					@endfor
				</ul>
				<%-- 하나라도 골라야 보인다: 빈 채로 누를 일이 없다. --%>
				<button type="submit" class="btn btn-sm btn-primary mt-2 hidden [.group:has(:checked)_&]:inline-flex">${BookkeepingView.msg("bookkeeping.recurring.suggest.makeAll")}</button>
			</form>
		</details>
	@endif
</section>
