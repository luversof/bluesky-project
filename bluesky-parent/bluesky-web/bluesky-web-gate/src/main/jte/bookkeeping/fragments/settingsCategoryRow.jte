@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@param SettingsPage page
@param Category c
@param boolean child
@param boolean synced = false
<%-- 분류마다 내역 건수. null 이면(못 불러옴) 적지 않는다 --%>
@param java.util.Map<java.util.UUID, Long> entryCounts = null

!{ String base = "/bookkeeping/" + page.book().id() + "/settings/categories/" + c.id(); }
<%-- 순서는 같은 상위 · 같은 종류 안에서 바뀐다(API). 맨 앞의 ↑ · 맨 뒤의 ↓ 는 눌러도 그대로라 끈다. --%>
!{ var sibs = page.categories().stream().filter(o -> o.kind() == c.kind() && java.util.Objects.equals(o.parentId(), c.parentId())).map(o -> o.id()).toList(); }
<li id="bk-row-${c.id().toString()}" class="scroll-mt-24 -mx-2 py-2 pr-2 ${child ? "pl-7" : "pl-2"}">
	@if(c.id().equals(page.editRow()))
		<form method="post" action="${base}" class="flex flex-wrap items-center gap-2">
			<input type="text" name="name" value="${c.name()}" required maxlength="100" aria-label="${BookkeepingView.msg("bookkeeping.settings.category.name")}" class="input input-sm input-bordered w-36" />
			<label class="flex items-center gap-1 text-xs">
				<input type="checkbox" name="hidden" value="1" checked="${c.hidden()}" class="checkbox checkbox-sm" />
				${BookkeepingView.msg("bookkeeping.settings.hidden")}
			</label>
			!{ String sx = "cat-" + c.id() + "-statsExcluded"; }
			<label class="flex items-center gap-1 text-xs">
				<input id="${sx}" aria-describedby="${sx}-tip" type="checkbox" name="statsExcluded" value="1" checked="${c.statsExcluded()}" class="checkbox checkbox-sm" />
				${BookkeepingView.msg("bookkeeping.settings.statsExcluded")} @template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.statsExcluded"), forId = sx)
			</label>
			<button type="submit" class="btn btn-xs btn-primary">${BookkeepingView.msg("bookkeeping.settings.save")}</button>
			<a href="/bookkeeping/${page.book().id().toString()}/settings/categories#bk-row-${c.id().toString()}" class="btn btn-xs btn-ghost">${BookkeepingView.msg("bookkeeping.settings.cancel")}</a>
		</form>
		@template.bookkeeping.fragments.syncedHint(synced = synced)
		<%-- 합치기: 비슷한 분류를 하나로. 소분류가 있으면 옮길 곳이 정해지지 않아 두지 않는다. 되돌릴 수 없어 두 번 눌러야 한다(펼치기 - 단추). --%>
		!{ var targets = BookkeepingView.categoryOptions(page.categories(), c.kind(), java.util.Set.of()).stream().filter(o -> !o.id().equals(c.id())).toList(); }
		@if(!targets.isEmpty() && page.categories().stream().noneMatch(o -> c.id().equals(o.parentId())))
			<details class="mt-2">
				<summary class="tap-target-24 cursor-pointer text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.settings.category.merge")}</summary>
				<form method="post" action="${base}/merge" class="mt-2 flex flex-wrap items-center gap-2">
					<p class="w-full text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.settings.category.merge.hint", c.name())}</p>
					<select name="targetId" required aria-label="${BookkeepingView.msg("bookkeeping.settings.category.merge.target")}" class="select select-bordered select-sm">
						<option value="">${BookkeepingView.msg("bookkeeping.settings.category.merge.target")}</option>
						@for(var o : targets)
							<option value="${o.id().toString()}">${o.child() ? "  · " + o.label() : o.label()}</option>
						@endfor
					</select>
					<button type="submit" class="btn btn-sm btn-error">${BookkeepingView.msg("bookkeeping.settings.category.merge.apply")}</button>
				</form>
			</details>
		@endif
	@else
		<div class="flex flex-wrap items-center gap-2">
			<span class="min-w-0 flex-1 text-sm wrap-anywhere ${c.hidden() ? "text-base-content/60" : ""}">${child ? "· " : ""}${c.name()}
				@if(c.hidden())<span class="badge badge-sm badge-ghost ml-1">${BookkeepingView.msg("bookkeeping.settings.hidden")}</span>@endif
				@if(c.statsExcluded())<span class="badge badge-sm badge-ghost ml-1">${BookkeepingView.msg("bookkeeping.settings.statsExcluded")}</span>@endif
			</span>
			@if(entryCounts != null)
				<span class="text-xs tabular-nums text-base-content/60">${BookkeepingView.msg("bookkeeping.settings.category.entries", entryCounts.getOrDefault(c.id(), 0L))}</span>
			@endif
			<form method="post" action="${base}/move" class="contents">
				<input type="hidden" name="direction" value="up" />
				<button type="submit" class="btn btn-xs btn-ghost" disabled="${sibs.get(0).equals(c.id())}" aria-label="${BookkeepingView.msg("bookkeeping.settings.up", c.name())}">↑</button>
			</form>
			<form method="post" action="${base}/move" class="contents">
				<input type="hidden" name="direction" value="down" />
				<button type="submit" class="btn btn-xs btn-ghost" disabled="${sibs.get(sibs.size() - 1).equals(c.id())}" aria-label="${BookkeepingView.msg("bookkeeping.settings.down", c.name())}">↓</button>
			</form>
			<a href="/bookkeeping/${page.book().id().toString()}/settings/categories?editRow=${c.id().toString()}#bk-row-${c.id().toString()}" class="btn btn-xs btn-ghost">${BookkeepingView.msg("bookkeeping.settings.edit")}</a>
			<form method="post" action="${base}/delete" class="contents" data-confirm="${BookkeepingView.msg("bookkeeping.settings.delete.confirmUsed", c.name())}">
				<button type="submit" class="btn btn-xs btn-ghost text-error">${BookkeepingView.msg("bookkeeping.settings.delete")}</button>
			</form>
		</div>
	@endif
</li>
