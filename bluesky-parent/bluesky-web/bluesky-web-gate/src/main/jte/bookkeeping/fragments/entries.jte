@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import java.util.List
@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.RecurringView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage
@param MonthPage page
@param boolean synced = false

<%-- 날짜별 내역(최근 날짜 먼저). 날짜 머리에 그날 수입 · 지출. 아직 안 넣은 반복 회차는 그날에 "예정" 줄로 - "넣기"를 눌러야 내역이 된다.
     줄을 누르면 수정 모달이 열린다. 검색 결과는 여러 해에 걸치므로 날짜에 연도를 붙인다. --%>
!{ var book = page.book(); }
!{ var dates = page.dates(); }
<section aria-labelledby="bk-entries-title">
	<h2 id="bk-entries-title" class="sr-only">${BookkeepingView.msg("bookkeeping.entries.title")}</h2>
	@if(page.recurringDue() == null && !page.search() && !page.filtered())
		<p role="status" class="mb-2 text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.unavailable")}</p>
	@endif
	@if(page.overdue() > 0)
		<p class="mb-2 text-sm"><a href="${BookkeepingView.href(book.id(), page.range().month().minusMonths(1))}" class="tap-target-24 link">${BookkeepingView.msg("bookkeeping.recurring.overdue", page.overdue())}</a></p>
	@endif
	!{ var ready = page.dueByToday(); }
	@if(!ready.isEmpty())
		<form method="post" action="/bookkeeping/${book.id().toString()}/recurrings/confirm" class="mb-2 flex flex-wrap items-center gap-x-3 gap-y-1">
			@for(var d : ready)
				<input type="hidden" name="occurrence" value="${d.recurring().id().toString()}/${d.date().toString()}" />
			@endfor
			@for(int i = 0; i + 1 < page.back().length; i += 2)
				<input type="hidden" name="${page.back()[i]}" value="${page.back()[i + 1]}" />
			@endfor
			<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.recurring.confirmAll", ready.size())}</button>
			<span class="text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.confirmAll.hint")}</span>
		</form>
	@endif
	@for(var bulk : page.bulkCategories())
		!{ String bulkType = BookkeepingView.msg("bookkeeping.type." + bulk.type().name()); }
		!{ int bulkCount = bulk.entryIds().size(); }
		<details class="mb-2">
			<summary class="tap-target-24 cursor-pointer text-sm">${BookkeepingView.msg("bookkeeping.bulkCategory.title", bulkType, bulkCount)}</summary>
			<form method="post" action="/bookkeeping/${book.id().toString()}/entries/category" class="mt-2 flex flex-wrap items-end gap-2">
				<input type="hidden" name="entryIds" value="${bulk.entryIds().stream().map(Object::toString).collect(java.util.stream.Collectors.joining(","))}" />
				@for(int i = 0; i + 1 < page.back().length; i += 2)
					<input type="hidden" name="${page.back()[i]}" value="${page.back()[i + 1]}" />
				@endfor
				<p class="w-full text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.bulkCategory.hint", bulkType, bulkCount)}</p>
				@template.bookkeeping.fragments.syncedHint(synced = synced)
				<label class="form-control">
					<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.bulkCategory.to")}</span>
					<select name="newCategoryId" required class="select select-bordered select-sm">
						<option value="">${BookkeepingView.msg("bookkeeping.field.category")}</option>
						@for(var o : BookkeepingView.categoryOptions(page.categories(), CategoryKind.valueOf(bulk.type().name()), java.util.Set.of()))
							<option value="${o.id().toString()}">${o.child() ? "  · " + o.label() : o.label()}</option>
						@endfor
					</select>
				</label>
				<button type="submit" class="btn btn-sm btn-primary">${BookkeepingView.msg("bookkeeping.bulkCategory.apply", bulkCount)}</button>
			</form>
		</details>
	@endfor
	@if(dates.isEmpty())
		!{ String allTime = page.allTimeHref(); String widen = allTime != null ? allTime : page.previousMonthHref(); }
		@template._components.emptyState(message = BookkeepingView.msg(page.search() || page.filtered() ? "bookkeeping.search.empty" : "bookkeeping.entries.empty"), boxed = true, action = widen == null ? null : @`<div class="flex flex-wrap justify-center gap-2">
			<a href="${widen}" class="btn btn-sm btn-outline">${BookkeepingView.msg(allTime != null ? "bookkeeping.search.allTime" : "bookkeeping.entries.previousMonth")}</a>
			<%-- 동기화로 채우는 가계부가 비었으면 다음 할 일은 백업 올리기다(설정 · 데이터 · 편한가계부로 세 번 들어가던 곳) --%>
			@if(synced && allTime == null)
				<a href="/bookkeeping/${book.id().toString()}/import/mmbak" class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.mmbak.title")}</a>
			@endif
		</div>`)
	@else
		@template._components.card(bodyClass = "p-0 gap-0", cssClass = "", body = @`<ul class="divide-y divide-base-200">
			@for(var date : dates)
				<li class="flex flex-wrap items-center gap-x-3 bg-base-200/50 px-3 py-1 text-xs">
					<span class="font-semibold text-base-content/70">${BookkeepingView.dayLabel(date, page.search() || page.spanned())}</span>
					<span class="ml-auto flex flex-wrap justify-end gap-x-3 amount-value">
						@for(var t : page.dayTotals(date))
							@if(t.income().signum() != 0)
								<span class="text-info">+${BookkeepingView.amount(t.income(), t.currency(), page.book().baseCurrency())}</span>
							@endif
							@if(t.expense().signum() != 0)
								<span class="text-error">-${BookkeepingView.amount(t.expense(), t.currency(), page.book().baseCurrency())}</span>
							@endif
						@endfor
					</span>
				</li>
				@for(var d : page.dueOn(date))
					!{ var r = d.recurring(); }
					!{ String currency = BookkeepingView.assetCurrency(page.assetsById(), r.assetId()); }
					!{ String sign = r.amount().signum() == 0 ? "" : r.type() == EntryType.INCOME ? "+" : r.type() == EntryType.EXPENSE ? "-" : ""; }
					<li class="flex flex-wrap items-center gap-x-3 gap-y-1 px-3 py-2 text-base-content/70">
						<span class="badge badge-sm badge-outline shrink-0">${BookkeepingView.msg("bookkeeping.recurring.planned")}</span>
						<span class="min-w-32 flex-1 truncate text-sm">${RecurringView.title(r, page.assetsById(), page.categoriesById())}</span>
						<%-- 금액은 이번만 고쳐 넣을 수 있다(전기요금처럼 달마다 다른 것). 통화가 다른 이체는 받는 금액도 있어야 해 글자로 둔다. --%>
						!{ boolean editable = r.toAssetId() == null || currency.equals(BookkeepingView.assetCurrency(page.assetsById(), r.toAssetId())); }
						@if(!editable)
							<span class="shrink-0 text-sm font-semibold amount-value">${sign}${BookkeepingView.amount(r.amount(), currency, page.book().baseCurrency())}</span>
						@endif
						<span class="ml-auto flex shrink-0 items-center gap-2">
							@for(var action : List.of("confirm", "skip"))
								!{ boolean skip = action.equals("skip"); }
								<form method="post" action="/bookkeeping/${book.id().toString()}/recurrings/${r.id().toString()}/${action}" data-confirm="${skip ? BookkeepingView.msg("bookkeeping.recurring.skip.ask", d.date().toString()) : null}" class="flex items-center gap-2">
									<input type="hidden" name="date" value="${d.date().toString()}" />
									@for(int i = 0; i + 1 < page.back().length; i += 2)
										<input type="hidden" name="${page.back()[i]}" value="${page.back()[i + 1]}" />
									@endfor
									@if(editable && !skip)
										<span class="text-sm font-semibold">${sign}</span>
										@template._components.ui.moneyInput(name = "amount", label = BookkeepingView.msg("bookkeeping.recurring.amount.label", RecurringView.title(r, page.assetsById(), page.categoriesById())), value = BookkeepingView.plainAmount(r.amount()), decimal = true, required = true, cssClass = "w-28 text-right")
										@if(!currency.equals(page.book().baseCurrency()))
											<span class="text-sm">${currency}</span>
										@endif
									@endif
									<button type="submit" class="btn btn-xs ${skip ? "btn-ghost" : "btn-primary"}">${BookkeepingView.msg("bookkeeping.recurring." + action)}</button>
								</form>
							@endfor
						</span>
					</li>
				@endfor
				@for(var e : page.entriesOn(date))
					!{ String currency = BookkeepingView.assetCurrency(page.assetsById(), e.assetId()); }
					!{ String sign = e.amount().signum() == 0 ? "" : e.type() == EntryType.INCOME ? "+" : e.type() == EntryType.EXPENSE ? "-" : ""; }
					<li>
						<a href="${page.here("edit", e.id().toString())}" class="flex items-center gap-3 px-3 py-2 hover:bg-base-200">
							<span class="badge badge-sm shrink-0 ${e.type() == EntryType.INCOME ? "badge-info" : e.type() == EntryType.EXPENSE ? "badge-error" : "badge-ghost"}">${BookkeepingView.msg("bookkeeping.type." + e.type().name())}</span>
							<span class="min-w-0 flex-1">
								<span class="block truncate text-sm" title="${BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById())}">${BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById())}</span>
								!{ String sub = BookkeepingView.entrySub(e, page.assetsById(), page.categoriesById()); }
								@if(!sub.isEmpty())
									<span class="block truncate text-xs text-base-content/60" title="${sub}">${sub}</span>
								@endif
								!{ String memoHit = BookkeepingView.memoHit(e.memo(), page.q()); }
								@if(!memoHit.isEmpty())
									<span class="block truncate text-xs text-base-content/60" title="${e.memo()}">${BookkeepingView.msg("bookkeeping.field.memo")}: ${memoHit}</span>
								@endif
							</span>
							<span class="shrink-0 text-right text-sm font-semibold amount-value">
								@if(page.ledger() != null)
									<%-- 자산을 골라 볼 때: 그 자산에서 늘고 준 금액과 그 뒤 잔액(통장처럼) --%>
									${page.ledger().flowText(e.id(), page.book().baseCurrency())}
									<span class="block text-xs font-normal text-base-content/60">${BookkeepingView.msg("bookkeeping.ledger.after", BookkeepingView.amount(page.ledger().after().get(e.id()), page.ledger().currency()))}</span>
								@else
									${sign}${BookkeepingView.amount(e.amount(), currency, page.book().baseCurrency())}
								@endif
								@if(page.ledger() == null && e.type() == EntryType.TRANSFER && !currency.equals(BookkeepingView.assetCurrency(page.assetsById(), e.toAssetId())))
									<span class="block text-xs font-normal text-base-content/60">→ ${BookkeepingView.amount(e.toAmount(), BookkeepingView.assetCurrency(page.assetsById(), e.toAssetId()))} ${BookkeepingView.assetCurrency(page.assetsById(), e.toAssetId())}</span>
								@endif
							</span>
						</a>
					</li>
				@endfor
			@endfor
		</ul>`)
	@endif
</section>
