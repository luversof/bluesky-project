@import net.luversof.web.gate.util.CspNonceHolder
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.SearchFilter
@param SearchFilter f
<%-- 이 화면만의 조건 칩(내역의 통화 - 통계에서 넘어온 것). 있으면 칩 줄 끝에 붙고, "조건 지우기" 는 clearHref 로 그것까지 푼다. --%>
@param gg.jte.Content extraChip = null
@param String clearHref = null
@param String base = null

<%-- 검색 · 필터(GLOSSARY.md). 내역과 통계가 함께 쓴다. 검색칸: 내용 · 메모, 두 글자부터 자동완성(많이 쓴 순). 필터: 분류 · 자산 여러 개 -
     같은 종류끼리 "또는", 다른 종류끼리 "그리고". 걸린 조건은 칩으로 보이고 ✕ 로 하나씩 푼다. 자산 현황은 자산 필터만(searchable · categorizable 끔). --%>
!{ boolean filtered = !f.assetIds().isEmpty() || (f.categorizable() && !f.categoryIds().isEmpty()); }
<section aria-label="${BookkeepingView.msg("bookkeeping.search.title")}" class="mb-3">
	<div class="relative flex flex-wrap items-start gap-2 print:hidden">
		@if(f.searchable())
			<form method="get" action="${f.action()}" role="search" class="join min-w-0 flex-1 sm:flex-none sm:w-80">
				@for(int i = 0; i + 1 < f.keep().length; i += 2)
					@if(f.keep()[i + 1] != null && !f.keep()[i + 1].isEmpty())
						<input type="hidden" name="${f.keep()[i]}" value="${f.keep()[i + 1]}" />
					@endif
				@endfor
				@for(var c : f.categoryIds())
					<input type="hidden" name="categoryId" value="${c.toString()}" />
				@endfor
				@for(var a : f.assetIds())
					<input type="hidden" name="assetId" value="${a.toString()}" />
				@endfor
				<input type="search" name="q" value="${f.q()}" maxlength="100" autocomplete="off" list="bk-suggest" placeholder="${BookkeepingView.msg("bookkeeping.search.q")}" aria-label="${BookkeepingView.msg("bookkeeping.search.q")}" class="input input-sm input-bordered join-item min-w-0 flex-1" data-bk-suggest />
				<button type="submit" class="btn btn-sm join-item">${BookkeepingView.msg("bookkeeping.search.submit")}</button>
			</form>
			<datalist id="bk-suggest"></datalist>
		@endif
		<%-- 단추가 줄 오른쪽에 서면 단추에 맞춰 연 상자가 화면 밖으로 나갔다(375px 에서 페이지가 653px) - 1280px 미만은 검색 줄 왼쪽에 맞춘다. --%>
		<details class="dropdown max-xl:static" open="${false}">
			<summary class="btn btn-sm ${filtered ? "btn-primary" : "btn-outline"}">${BookkeepingView.msg("bookkeeping.filter.title")}@if(filtered) <span class="badge badge-sm">${(f.categorizable() ? f.categoryIds().size() : 0) + f.assetIds().size()}</span>@endif</summary>
			<form method="get" action="${f.action()}" class="dropdown-content z-40 mt-1 w-[36rem] max-xl:left-0 max-xl:w-[min(36rem,100%)] rounded-box border border-base-300 bg-base-100 p-3 shadow">
				@for(int i = 0; i + 1 < f.keep().length; i += 2)
					@if(f.keep()[i + 1] != null && !f.keep()[i + 1].isEmpty())
						<input type="hidden" name="${f.keep()[i]}" value="${f.keep()[i + 1]}" />
					@endif
				@endfor
				@if(f.searching())
					<input type="hidden" name="q" value="${f.q()}" />
				@endif
				@if(!f.categorizable())
					<%-- 숨긴 분류 필터도 주소에 남겨 다른 탭으로 돌아가면 다시 걸린다 --%>
					@for(var c : f.categoryIds())
						<input type="hidden" name="categoryId" value="${c.toString()}" />
					@endfor
				@endif
				<div class="grid gap-3 ${f.categorizable() ? "sm:grid-cols-3" : ""} max-h-80 overflow-y-auto">
					@if(f.categorizable())
						@for(var kind : CategoryKind.values())
							<fieldset>
								<legend class="label-text text-xs font-semibold mb-1">${BookkeepingView.msg("bookkeeping.kind." + kind.name())}</legend>
								@for(var o : BookkeepingView.categoryOptions(f.categories(), kind, f.categoryIds()))
									<label class="flex items-center gap-2 py-0.5 text-sm ${o.child() ? "pl-4" : ""}">
										<input type="checkbox" name="categoryId" value="${o.id().toString()}" checked="${f.categoryIds().contains(o.id())}" class="checkbox checkbox-sm" />
										<span class="truncate">${o.label()}</span>
									</label>
								@endfor
							</fieldset>
						@endfor
					@endif
					<fieldset>
						<legend class="label-text text-xs font-semibold mb-1">${BookkeepingView.msg("bookkeeping.field.asset")}</legend>
						@for(var o : BookkeepingView.assetOptions(f.assets(), f.assetIds(), base))
							<label class="flex items-center gap-2 py-0.5 text-sm">
								<input type="checkbox" name="assetId" value="${o.id().toString()}" checked="${f.assetIds().contains(o.id())}" class="checkbox checkbox-sm" />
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
	@if((f.searchable() && f.searching()) || filtered || extraChip != null)
		<ul class="mt-2 flex flex-wrap items-center gap-2" aria-label="${BookkeepingView.msg("bookkeeping.filter.active")}">
			@if(f.searchable() && f.searching())
				<li><a href="${f.without("q", null)}" class="badge badge-outline gap-1" aria-label="${BookkeepingView.msg("bookkeeping.filter.remove", f.q())}">"${f.q()}" ✕</a></li>
			@endif
			@if(f.categorizable())
				@for(var c : f.categoryIds())
					!{ String name = BookkeepingView.categoryPath(f.categoriesById(), c); }
					<li><a href="${f.without("categoryId", c)}" class="badge badge-outline gap-1" aria-label="${BookkeepingView.msg("bookkeeping.filter.remove", name)}">${name} ✕</a></li>
				@endfor
			@endif
			@for(var a : f.assetIds())
				!{ String name = BookkeepingView.assetName(f.assetsById(), a); }
				<li><a href="${f.without("assetId", a)}" class="badge badge-outline gap-1" aria-label="${BookkeepingView.msg("bookkeeping.filter.remove", name)}">${name} ✕</a></li>
			@endfor
			@if(extraChip != null)
				<li>${extraChip}</li>
			@endif
			<li><a href="${clearHref == null ? f.cleared() : clearHref}" class="link link-hover text-xs">${BookkeepingView.msg("bookkeeping.search.clear")}</a></li>
		</ul>
	@endif
</section>
@if(f.searchable())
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
						fetch("${"/bookkeeping/" + f.bookId() + "/suggestions"}?q=" + encodeURIComponent(q), { headers: { Accept: "application/json" } })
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
@endif
