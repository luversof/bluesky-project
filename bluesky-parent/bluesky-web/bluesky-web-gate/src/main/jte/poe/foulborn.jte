@import java.util.List
@import net.luversof.web.gate.poe.dto.PoeFoulbornGroup
@import net.luversof.web.gate.poe.PoeText
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param String patch = ""
@param List<PoeFoulbornGroup> groups = java.util.List.of()
@param java.util.Map<String, Integer> categories = java.util.Map.of()
@param String activeCategory = ""
@param String query = ""

!{
	String pageTitle = MessageUtil.getMessage("poe.foulborn.title");
	String patchLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.gems.patch"), patch);
	boolean ko = PoeText.isKorean();
	int modCount = groups.stream().mapToInt(g -> g.mods().size()).sum();
}

@template._layout.poeLayout(
	title = pageTitle,
	ctx = ctx,
	contentPoe = @`
		<div class="space-y-4">
			@template._components.pageHeader(title = pageTitle, size = "text-2xl", cssClass = "", after = @`
				<span class="badge badge-ghost">${patchLabel}</span>
				<span class="text-sm text-base-content/60">${ko
					? "삿된 고유 아이템에서 원래 속성 하나 대신 붙는 속성"
					: "Modifiers a Foulborn unique has in place of one of its original modifiers"}</span>
				<span id="poeFoulbornCount" class="text-xs text-base-content/60">${ko ? "아이템 " + groups.size() + "개 · 속성 " + modCount + "개" : groups.size() + " items · " + modCount + " modifiers"}</span>
			`)

			<%-- ⚠ 이름이 아니라 토큰을 보여준다. 원본 데이터에 "이 토큰이 어느 유니크인지" 매핑이 없어서
			     (Jewel85 같은 GGG 내부 식별자만 존재) 추측으로 이름을 붙이지 않는다. 사용자가 오해하지 않게
			     화면에서도 그 사실을 밝힌다 — 조용히 토큰만 띄우면 "왜 이름이 없지?" 가 된다. --%>
			@if(groups.stream().anyMatch(g -> g.uniqueName() == null))
			<div class="rounded-box border border-warning/30 bg-warning/5 px-3 py-2 text-xs text-base-content/70">
				${ko
					? "아이템별 삿된 고유 속성입니다. 이름을 못 찾은 소수는 게임 내부 식별자(예: HelmetDex2)로 남겨 뒀습니다 — 추측해서 붙이지 않습니다."
					: "Foulborn Unique Modifiers per unique item. A few could not be resolved to a name and keep the game's internal id (e.g. HelmetDex2) — names are never guessed."}
			</div>
			@endif

			<%-- 치는 대로 좁힌다(고유 · 문신 · 스킬 군 주얼 화면과 같게). JS 가 없으면 Enter 로 화면째 다시 연다 --%>
			<form class="surface flex flex-wrap items-center gap-1.5 p-3" method="get" action="/poe/foulborn"
			      hx-get="/poe/foulborn" hx-trigger="input changed delay:300ms, submit" hx-target="#poeFoulbornResult" hx-select="#poeFoulbornResult" hx-select-oob="#poeFoulbornCount" hx-swap="outerHTML" hx-push-url="true">
				@if(activeCategory != null && !activeCategory.isBlank())
					<input type="hidden" name="category" value="${activeCategory}">
				@endif
				<input id="poeFoulbornSearch" name="q" type="search" value="${query}"
				       class="input input-sm input-bordered w-full sm:w-72"
				       placeholder="${ko ? "아이템명·옵션 검색 (예: 붉은 꿈, 생명력)" : "Search item name or mod text"}" autocomplete="off" aria-label="${ko ? "아이템명·옵션 검색" : "Search item name or mod text"}">
			</form>

			<div id="poeFoulbornResult" class="space-y-4">
			<%-- 분류 칩 — 모드 페이지 클래스 칩과 같은 관례(선택 표시 + 개수 소자) --%>
			<div class="flex flex-wrap items-center gap-1.5">
				<a class="badge ${activeCategory == null || activeCategory.isBlank() ? "badge-primary" : "badge-ghost"} badge-sm"
				   href="/poe/foulborn${query == null || query.isBlank() ? "" : "?q=" + java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8)}">${ko ? "전체" : "All"}</a>
				@for(java.util.Map.Entry<String, Integer> entry : categories.entrySet())
					<a class="badge ${entry.getKey().equals(activeCategory) ? "badge-primary" : "badge-ghost"} badge-sm"
					   href="/poe/foulborn?category=${entry.getKey()}${query == null || query.isBlank() ? "" : "&q=" + java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8)}">
						${net.luversof.web.gate.poe.PoeFoulbornCategories.label(entry.getKey())}<span class="ml-1 opacity-80">${entry.getValue()}</span></a>
				@endfor
			</div>

			@if(groups.isEmpty() && (!query.isBlank() || !activeCategory.isBlank()))
				@template._components.emptyState(message = MessageUtil.getMessage("poe.list.empty"))
			@elseif(groups.isEmpty())
				@template._components.card(cssClass = "", bodyClass = "p-6 text-center text-sm text-base-content/60 block", body = @`
					${ko ? "결과가 없습니다. 데이터 갱신을 한 번도 안 돌렸다면 관리 화면에서 실행하세요." : "No results. Run the data update if you have not yet."}
				`)
			@else
				<div class="grid gap-2 md:grid-cols-2 [&>*]:min-w-0">
					@for(PoeFoulbornGroup group : groups)
						@template._components.card(cssClass = "", bodyClass = "p-3 block", body = @`
							<div class="mb-1 flex flex-wrap items-baseline gap-2">
								<span class="badge badge-outline badge-sm border-fuchsia-500/40 text-fuchsia-500">${net.luversof.web.gate.poe.PoeFoulbornCategories.label(group.categoryKo())}</span>
								<%-- 이름이 있으면 그 유니크 상세로 — 삿된은 결국 "그 아이템" 이야기다 --%>
								@if(group.uniqueName() != null)
									<%-- 이름에 호버하면 **원본 유니크의 인게임 아이템 레이어**가 뜬다(젬·고유 목록과 같은 관례).
									     삿된은 그 아이템의 옵션이라, 원본이 어떤 물건인지 바로 볼 수 있어야 고를 수 있다. --%>
									<%-- JTE 스마트 속성: 값이 null 이면 속성 자체가 안 나간다(속성 자리에 @if 는 금지). --%>
									<a class="poe-name-unique font-semibold link-hover ${group.uniqueSlug() != null ? "poe-hover cursor-pointer" : ""}"
									   href="${group.uniqueSlug() != null ? "/poe/uniques/" + group.uniqueSlug() : "/poe/uniques?q=" + group.uniqueName()}"
									   hx-get="${group.uniqueSlug() != null ? "/poe/htmx/uniques/detail?slug=" + group.uniqueSlug() : null}"
									   hx-target="${group.uniqueSlug() != null ? "#poePreview" : null}"
									   hx-trigger="${group.uniqueSlug() != null ? "mouseenter delay:100ms" : null}"
									   hx-swap="${group.uniqueSlug() != null ? "innerHTML" : null}">${PoeText.name(group.uniqueNameKo(), group.uniqueName())}</a>
									@if(ko && group.uniqueNameKo() != null)<span class="text-xs text-base-content/60">${group.uniqueName()}</span>@endif
								@else
									<span class="font-mono text-sm text-base-content/60">${group.token()}</span>
								@endif
								<span class="ml-auto text-xs font-mono text-base-content/60">${group.mods().size()}</span>
							</div>
							@template.poe.htmx.foulbornOptions(mods = group.mods())
						`)
					@endfor
				</div>
			@endif
			</div>
		</div>
	`)
