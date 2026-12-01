@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage
@param MonthPage page

<%-- 검색(내용 · 메모 · 분류 · 자산, 기간은 이 달 또는 고른 날)과 날짜별 내역. 줄을 누르면 수정 모달이 열린다. --%>
!{ var book = page.book(); }
!{ var month = page.range().month(); }
!{ String title = BookkeepingView.msg("bookkeeping.entries.title"); }
<section aria-labelledby="bk-entries-title">
	<h2 id="bk-entries-title" class="text-base font-semibold mb-2">${title}</h2>
	<%-- 상세 조회: 주식과 같은 공용 틀(ui/filterPanel). 주식처럼 조건이 걸렸을 때만 펼친다 - 늘 펼치면 모바일에서 목록이 300px 밀렸다(2026-12-02). --%>
	!{ boolean filtered = !page.q().isEmpty() || page.categoryId() != null || page.assetId() != null; }
	@template._components.ui.filterPanel(label = BookkeepingView.msg("bookkeeping.search.title"), active = filtered, open = filtered || page.day() != null, body = @`
		<form method="get" action="/bookkeeping/${book.id().toString()}" class="filter-panel" role="search">
			<input type="hidden" name="month" value="${month.toString()}" />
			@if(page.day() != null)
				<input type="hidden" name="day" value="${page.day().toString()}" />
			@endif
			<div class="filter-grid">
				<div class="form-control w-full">
					<label class="label p-1" for="bk-search-q"><span class="label-text text-xs">${BookkeepingView.msg("bookkeeping.search.q")}</span></label>
					<input id="bk-search-q" type="search" name="q" value="${page.q()}" maxlength="100" class="input input-sm input-bordered w-full" />
				</div>
				<div class="form-control w-full">
					<label class="label p-1" for="bk-search-category"><span class="label-text text-xs">${BookkeepingView.msg("bookkeeping.field.category")}</span></label>
					<select id="bk-search-category" name="categoryId" class="select select-sm select-bordered w-full">
						<option value="">${BookkeepingView.msg("bookkeeping.search.all")}</option>
						@for(var kind : CategoryKind.values())
							<optgroup label="${BookkeepingView.msg("bookkeeping.kind." + kind.name())}">
								@for(var o : BookkeepingView.categoryOptions(page.categories(), kind, page.categoryId()))
									<option value="${o.id().toString()}" selected="${o.id().equals(page.categoryId())}">${o.child() ? "  · " + o.label() : o.label()}</option>
								@endfor
							</optgroup>
						@endfor
					</select>
				</div>
				<div class="form-control w-full">
					<label class="label p-1" for="bk-search-asset"><span class="label-text text-xs">${BookkeepingView.msg("bookkeeping.field.asset")}</span></label>
					<select id="bk-search-asset" name="assetId" class="select select-sm select-bordered w-full">
						<option value="">${BookkeepingView.msg("bookkeeping.search.all")}</option>
						@for(var o : BookkeepingView.assetOptions(page.assets(), page.assetId()))
							<option value="${o.id().toString()}" selected="${o.id().equals(page.assetId())}">${o.label()}</option>
						@endfor
					</select>
				</div>
				<div class="flex justify-end gap-2 xl:self-end">
					<button type="submit" class="btn btn-sm btn-primary">${BookkeepingView.msg("bookkeeping.search.submit")}</button>
					@if(page.day() != null || filtered)
						<a href="${BookkeepingView.href(book.id(), month)}" class="btn btn-sm text-xs btn-outline">${BookkeepingView.msg("bookkeeping.search.clear")}</a>
					@endif
				</div>
			</div>
		</form>
	`)
	@if(page.day() != null)
		<p class="text-sm mb-2">${BookkeepingView.msg("bookkeeping.entries.day", BookkeepingView.dayLabel(page.day()))}</p>
	@endif

	@if(page.entries().isEmpty())
		@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.entries.empty"), boxed = true)
	@else
		@template._components.ui.tableCard(body = @`!{ java.time.LocalDate current = null; }<ul class="divide-y divide-base-200">
			@for(var e : page.entries())
				@if(!e.entryDate().equals(current))
					!{ current = e.entryDate(); }
					<li class="bg-base-200/50 px-3 py-1 text-xs font-semibold text-base-content/70">${BookkeepingView.dayLabel(e.entryDate())}</li>
				@endif
				!{ String currency = BookkeepingView.assetCurrency(page.assetsById(), e.assetId()); }
				!{ String sign = e.amount().signum() == 0 ? "" : e.type() == EntryType.INCOME ? "+" : e.type() == EntryType.EXPENSE ? "-" : ""; }
				<li>
					<a href="${BookkeepingView.href(book.id(), month, "day", BookkeepingView.str(page.day()), "q", page.q(), "categoryId", BookkeepingView.str(page.categoryId()), "assetId", BookkeepingView.str(page.assetId()), "edit", e.id().toString())}" class="flex items-center gap-3 px-3 py-2 hover:bg-base-200">
						<span class="badge badge-sm shrink-0 ${e.type() == EntryType.INCOME ? "badge-info" : e.type() == EntryType.EXPENSE ? "badge-error" : "badge-ghost"}">${BookkeepingView.msg("bookkeeping.type." + e.type().name())}</span>
						<span class="min-w-0 flex-1">
							<span class="block truncate text-sm" title="${BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById())}">${BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById())}</span>
							@if(e.content() != null || e.type() != EntryType.TRANSFER)
								!{ String sub = (e.content() == null ? "" : e.content() + " · ") + BookkeepingView.assetName(page.assetsById(), e.assetId()) + (e.installmentMonths() == null ? "" : " · " + BookkeepingView.msg("bookkeeping.field.installment.months", e.installmentMonths())); }
								<span class="block truncate text-xs text-base-content/60" title="${sub}">${sub}</span>
							@endif
						</span>
						<span class="shrink-0 text-right text-sm font-semibold amount-value">
							${sign}${BookkeepingView.amount(e.amount(), currency)}
							@if(e.type() == EntryType.TRANSFER && !currency.equals(BookkeepingView.assetCurrency(page.assetsById(), e.toAssetId())))
								<span class="block text-xs font-normal text-base-content/60">→ ${BookkeepingView.amount(e.toAmount(), BookkeepingView.assetCurrency(page.assetsById(), e.toAssetId()))} ${BookkeepingView.assetCurrency(page.assetsById(), e.toAssetId())}</span>
							@endif
						</span>
					</a>
				</li>
			@endfor
		</ul>`)
	@endif
</section>
