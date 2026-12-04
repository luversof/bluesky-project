@import net.luversof.web.gate.util.CspNonceHolder
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage
@param MonthPage page

<%-- 검색 · 필터(GLOSSARY.md). 검색칸: 내용 · 메모, 두 글자부터 자동완성(많이 쓴 순), 검색어가 있으면 전체 기간. 필터: 분류 · 자산 여러 개 -
     같은 종류끼리 "또는", 다른 종류끼리 "그리고". 걸린 조건은 칩으로 보이고 ✕ 로 하나씩 푼다. 필터만 걸면 한 달 단위 그대로다. --%>
!{ var book = page.book(); }
!{ var month = page.range().month(); }
!{ String action = "/bookkeeping/" + book.id(); }
<section aria-label="${BookkeepingView.msg("bookkeeping.search.title")}" class="mb-3">
	<div class="flex flex-wrap items-start gap-2">
		<form method="get" action="${action}" role="search" class="join min-w-0 flex-1 sm:flex-none sm:w-80">
			@for(var c : page.categoryIds())
				<input type="hidden" name="categoryId" value="${c.toString()}" />
			@endfor
			@for(var a : page.assetIds())
				<input type="hidden" name="assetId" value="${a.toString()}" />
			@endfor
			<input type="search" name="q" value="${page.q()}" maxlength="100" autocomplete="off" list="bk-suggest" placeholder="${BookkeepingView.msg("bookkeeping.search.q")}" aria-label="${BookkeepingView.msg("bookkeeping.search.q")}" class="input input-sm input-bordered join-item min-w-0 flex-1" data-bk-suggest />
			<button type="submit" class="btn btn-sm join-item">${BookkeepingView.msg("bookkeeping.search.submit")}</button>
		</form>
		<datalist id="bk-suggest"></datalist>
		<details class="dropdown" open="${false}">
			<summary class="btn btn-sm ${page.filtered() ? "btn-primary" : "btn-outline"}">${BookkeepingView.msg("bookkeeping.filter.title")}@if(page.filtered()) <span class="badge badge-sm">${page.categoryIds().size() + page.assetIds().size()}</span>@endif</summary>
			<form method="get" action="${action}" class="dropdown-content z-40 mt-1 w-[min(36rem,90vw)] rounded-box border border-base-300 bg-base-100 p-3 shadow">
				@if(page.search())
					<input type="hidden" name="q" value="${page.q()}" />
				@else
					<input type="hidden" name="month" value="${month.toString()}" />
					@if(page.calendar())
						<input type="hidden" name="view" value="calendar" />
					@endif
				@endif
				<div class="grid gap-3 sm:grid-cols-3 max-h-80 overflow-y-auto">
					@for(var kind : CategoryKind.values())
						<fieldset>
							<legend class="label-text text-xs font-semibold mb-1">${BookkeepingView.msg("bookkeeping.kind." + kind.name())}</legend>
							@for(var o : BookkeepingView.categoryOptions(page.categories(), kind, null))
								<label class="flex items-center gap-2 py-0.5 text-sm ${o.child() ? "pl-4" : ""}">
									<input type="checkbox" name="categoryId" value="${o.id().toString()}" checked="${page.categoryIds().contains(o.id())}" class="checkbox checkbox-sm" />
									<span class="truncate">${o.label()}</span>
								</label>
							@endfor
						</fieldset>
					@endfor
					<fieldset>
						<legend class="label-text text-xs font-semibold mb-1">${BookkeepingView.msg("bookkeeping.field.asset")}</legend>
						@for(var o : BookkeepingView.assetOptions(page.assets(), null))
							<label class="flex items-center gap-2 py-0.5 text-sm">
								<input type="checkbox" name="assetId" value="${o.id().toString()}" checked="${page.assetIds().contains(o.id())}" class="checkbox checkbox-sm" />
								<span class="truncate">${o.label()}</span>
							</label>
						@endfor
					</fieldset>
				</div>
				<div class="mt-3 flex justify-end">
					<button type="submit" class="btn btn-sm btn-primary">${BookkeepingView.msg("bookkeeping.stats.apply")}</button>
				</div>
			</form>
		</details>
	</div>
	@if(page.search() || page.filtered())
		<ul class="mt-2 flex flex-wrap items-center gap-2" aria-label="${BookkeepingView.msg("bookkeeping.filter.active")}">
			@if(page.search())
				<li><a href="${page.without("q", null)}" class="badge badge-outline gap-1" aria-label="${BookkeepingView.msg("bookkeeping.filter.remove", page.q())}">"${page.q()}" ✕</a></li>
			@endif
			@for(var c : page.categoryIds())
				!{ String name = BookkeepingView.categoryPath(page.categoriesById(), c); }
				<li><a href="${page.without("categoryId", c)}" class="badge badge-outline gap-1" aria-label="${BookkeepingView.msg("bookkeeping.filter.remove", name)}">${name} ✕</a></li>
			@endfor
			@for(var a : page.assetIds())
				!{ String name = BookkeepingView.assetName(page.assetsById(), a); }
				<li><a href="${page.without("assetId", a)}" class="badge badge-outline gap-1" aria-label="${BookkeepingView.msg("bookkeeping.filter.remove", name)}">${name} ✕</a></li>
			@endfor
			<li><a href="${BookkeepingView.href(book.id(), month)}" class="link link-hover text-xs">${BookkeepingView.msg("bookkeeping.search.clear")}</a></li>
		</ul>
	@endif
</section>
<%-- 자동완성: 두 글자부터 서버(/suggestions)에 묻고 datalist 를 채운다. 실패하면 그냥 비운다 - 검색은 그대로 된다. --%>
<script nonce="${CspNonceHolder.getNonce()}">
	(function () {
		var list = document.getElementById("bk-suggest");
		var timer;
		document.querySelectorAll("input[data-bk-suggest]").forEach(function (input) {
			input.addEventListener("input", function () {
				clearTimeout(timer);
				var q = input.value.trim();
				if (q.length < 2) { list.replaceChildren(); return; }
				timer = setTimeout(function () {
					fetch("${"/bookkeeping/" + book.id() + "/suggestions"}?q=" + encodeURIComponent(q), { headers: { Accept: "application/json" } })
						.then(function (r) { return r.ok ? r.json() : []; })
						.then(function (items) {
							list.replaceChildren.apply(list, items.map(function (t) { var o = document.createElement("option"); o.value = t; return o; }));
						})
						.catch(function () { list.replaceChildren(); });
				}, 200);
			});
		});
	})();
</script>
