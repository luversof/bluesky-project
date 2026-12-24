@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@param SettingsPage page
@param boolean synced = false
@param java.util.Map<java.util.UUID, Long> entryCounts = null
<%-- 한 번도 안 쓴 분류(BookkeepingSettingsViewController.unused). 비어 있으면 권하지 않는다 --%>
@param java.util.List<net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category> unused = java.util.List.of()

<%-- 분류: 수입 · 지출마다 대분류와 그 소분류. 이름 · 숨김은 ?editRow= 로 그 줄을 폼으로 그린다. 쓰인 분류는 지우면 숨겨진다. --%>
!{ String base = "/bookkeeping/" + page.book().id() + "/settings"; }
<section aria-labelledby="bk-set-categories" class="mb-6">
	<h2 data-page-section id="bk-set-categories" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.settings.categories")}</h2>
	@if(!unused.isEmpty())
		<details class="mb-3">
			<summary class="tap-target-24 cursor-pointer text-sm">${BookkeepingView.msg("bookkeeping.settings.category.unused", unused.size())}</summary>
			<form method="post" action="${base}/categories/hide" class="mt-2">
				<input type="hidden" name="categoryIds" value="${unused.stream().map(c -> c.id().toString()).collect(java.util.stream.Collectors.joining(","))}" />
				<p class="text-sm">${unused.stream().map(c -> c.name()).collect(java.util.stream.Collectors.joining(" · "))}</p>
				<p class="mt-1 mb-2 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.settings.category.unused.hint")}</p>
				<button type="submit" class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.settings.category.unused.hide", unused.size())}</button>
			</form>
		</details>
	@endif
	<div class="grid gap-4 md:grid-cols-2">
		@for(var kind : CategoryKind.values())
			@template._components.card(bodyClass = "p-3", cssClass = "", body = @`<div>
				<h3 class="text-sm font-semibold mb-2">${BookkeepingView.msg("bookkeeping.kind." + kind.name())}</h3>
				<ul class="divide-y divide-base-200">
					@for(var c : page.categories())
						@if(c.kind() == kind && c.parentId() == null)
							@template.bookkeeping.fragments.settingsCategoryRow(page = page, c = c, child = false, entryCounts = entryCounts, synced = synced)
							@for(var child : page.categories())
								@if(c.id().equals(child.parentId()))
									@template.bookkeeping.fragments.settingsCategoryRow(page = page, c = child, child = true, entryCounts = entryCounts, synced = synced)
								@endif
							@endfor
						@endif
					@endfor
				</ul>
				<form method="post" action="${base}/categories" class="mt-3 flex flex-wrap items-end gap-2">
					<input type="hidden" name="kind" value="${kind.name()}" />
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.category.parent")}</span>
						<select name="parentId" class="select select-sm select-bordered">
							<option value="">${BookkeepingView.msg("bookkeeping.settings.category.top")}</option>
							@for(var c : page.categories())
								@if(c.kind() == kind && c.parentId() == null && !c.hidden())
									<option value="${c.id().toString()}">${c.name()}</option>
								@endif
							@endfor
						</select>
					</label>
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.category.name")}</span>
						<input type="text" name="name" required maxlength="100" class="input input-sm input-bordered w-36" />
					</label>
					<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.settings.add")}</button>
				</form>
			</div>`)
		@endfor
	</div>
</section>
