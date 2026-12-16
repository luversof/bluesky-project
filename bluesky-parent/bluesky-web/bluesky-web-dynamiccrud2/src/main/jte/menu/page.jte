@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import net.luversof.web.dynamiccrud2.menu.service.MenuPageService.UsePage

@param UsePage usePage
<%-- 망복사 데이터(UDP-6626): 내보낼 수 있는 망(bluesky.dynamiccrud2.netcopy-targets)과 관리 권한(ROLE_ADMIN) - NetCopyController.TargetsAdvice --%>
@param java.util.List<String> netcopyTargets = java.util.List.of()
@param boolean netcopyAdmin = false
@param String searchQuery
@param String menuPath
@param int listTimeoutSeconds = 10
<%-- 이 메뉴의 목록 조회가 느리다는 기록이 있으면 안내(MenuPageService.slowListNotice, 없으면 null) --%>
@param String slowListNotice = null
@param net.luversof.web.dynamiccrud2.admin.service.MenuService.ProjectNode nav = null
@param java.util.List<net.luversof.web.dynamiccrud2.domain.Project> projects = java.util.List.of()

!{var menu = usePage.menu();}
!{var base = menuPath + "?" + searchQuery;}
!{var sortPart = usePage.sort() == null ? "" : "&sort=" + java.net.URLEncoder.encode(usePage.sort(), java.nio.charset.StandardCharsets.UTF_8) + "&desc=" + usePage.descending();}
!{var lastPage = usePage.total() <= 0 ? 0 : (int) ((usePage.total() - 1) / usePage.pageSize());}

<%-- 행 체크박스: 선택 삭제 작업이 있거나 망복사로 내보낼 수 있을 때 --%>
!{var checkable = !usePage.deleteActions().isEmpty() || (netcopyAdmin && !netcopyTargets.isEmpty());}
@template._layout.layout(title = menu.getName(), brand = nav == null ? null : nav.project().getName(), brandUrl = nav == null ? "/" : "/" + nav.project().getCode(),
	brandMenu = nav == null || projects.size() < 2 ? null : @`@template._components.projectSwitcher(current = nav.project(), projects = projects)`, sidebar = nav == null ? null : @`
	<%-- 즐겨찾기(별)한 메뉴는 맨 위 묶음에 한 번 더 - 메인 메뉴를 접어도 보인다(DMT2 b4cc9a2, 이 프로젝트 것만) --%>
	<nav class="grid gap-4 text-sm" data-fav-list="dc2-fav-menus:${nav.project().getCode()}">
		<%-- 메인 메뉴마다 접기 · 펼치기 + 모두 접기 · 펼치기(DMT2 be89f64 · 0ff5095 - 메뉴가 많으면 스크롤이 넘어간다). 접은 메인 메뉴는 이 브라우저에
		     프로젝트별로 기억하고(아래 스크립트), 지금 메뉴가 든 메인 메뉴는 늘 펼친다. 모두 접기 · 펼치기는 아이콘 하나로 왼쪽 메뉴 접기 단추와 같은 줄 오른쪽 끝 --%>
		@if(nav.mainMenus().size() > 1)
			<button type="button" class="icon-btn dc2-sidebar-tool" data-all-toggle data-label-collapse="${t("menu.nav.collapseAll")}" data-label-expand="${t("menu.nav.expandAll")}" aria-label="${t("menu.nav.collapseAll")}" title="${t("menu.nav.collapseAll")}"><svg class="mm-all-close" viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 2.5 8 6l3.5-3.5M4.5 13.5 8 10l3.5 3.5"/></svg><svg class="mm-all-open" viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 6 8 2.5 11.5 6M4.5 10 8 13.5 11.5 10"/></svg></button>
		@endif
		<section class="fav-group" data-fav-group hidden aria-label="${t("layout.fav.title")}">
			<%-- 제목 앞 별은 메인 메뉴 꺾쇠 자리(14px + 4px) - 이름 줄이 메인 메뉴 이름과 맞는다 --%>
			<p class="fav-heading font-semibold mb-1"><svg viewBox="0 0 16 16" width="14" height="14" aria-hidden="true"><path d="M8 1.8l1.9 3.9 4.3.6-3.1 3 .7 4.3L8 11.6l-3.8 2 .7-4.3-3.1-3 4.3-.6z" fill="currentColor"/></svg>${t("layout.fav.title")}</p>
			<ul class="grid gap-0.5 ml-1.5 border-l border-base-300" data-fav-items></ul>
		</section>
		@for(var mainMenuNode : nav.mainMenus())
			<%-- 같은 메인 메뉴의 다른 메뉴로 갈 때 지금 검색 조건(q · s. · f.)을 그대로 넘긴다(DMT2 ed3997b). 그 메뉴에 없는 칸은 무시된다 --%>
			!{var carry = !searchQuery.isEmpty() && mainMenuNode.menus().stream().anyMatch(x -> x.getId().equals(menu.getId())) ? "?" + searchQuery : "";}
			<details class="dc2-mm" data-mm="${mainMenuNode.mainMenu().getCode()}" open>
				<summary class="dc2-mm-summary font-semibold mb-1"><svg class="dc2-chev" viewBox="0 0 16 16" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 6 8 9.5 11.5 6"/></svg>${mainMenuNode.mainMenu().getName()}</summary>
				<%-- 꺾쇠는 이름 앞(늘 보임, DMT2 a635520). 세로줄은 꺾쇠 가운데 아래(ml-1.5), 메뉴 이름은 메인 메뉴 이름 줄에 맞는다 --%>
				<ul class="grid gap-0.5 ml-1.5 border-l border-base-300">
					@for(var item : mainMenuNode.menus())
						!{var current = item.getId().equals(menu.getId());}
						<%-- data-fav-context: 즐겨찾기 묶음에서 메뉴 이름 아래 작게 보이는 메인 메뉴 이름(이름이 비슷한 메뉴가 여러 메인 메뉴에 있으면 구별, DMT2 12-03) --%>
						<li class="fav-item" data-fav-key="${mainMenuNode.mainMenu().getCode()}/${item.getCode()}" data-fav-context="${mainMenuNode.mainMenu().getName()}">
							<a class="block pl-3 py-1 -ml-px border-l-2 ${current ? "border-primary text-primary font-semibold" : "border-transparent hover:border-base-300 hover:bg-base-200"}"
								href="/${nav.project().getCode()}/${mainMenuNode.mainMenu().getCode()}/${item.getCode()}${carry}"
								aria-current="${current ? "page" : null}">${item.getName()}</a>
							@template._components.favStar(name = item.getName())
						</li>
					@endfor
				</ul>
			</details>
		@endfor
	</nav>
	<script>dc2Fav(document.currentScript.previousElementSibling)</script>
	<%-- 그리기 바로 뒤에 접은 상태를 되살린다(defer 스크립트를 기다리면 펼쳤다 접히는 깜빡임) --%>
	<script>
		(() => {
			const key = 'dc2-mm-closed:${nav.project().getCode()}';
			const groups = [...document.querySelectorAll('details[data-mm]')];
			let closed = [];
			try { closed = JSON.parse(localStorage.getItem(key) || '[]'); } catch (e) {}
			groups.forEach((d) => { if (closed.includes(d.dataset.mm) && !d.querySelector('[aria-current="page"]')) d.open = false; });
			const all = document.querySelector('[data-all-toggle]');
			// 하나라도 펼쳐져 있으면 "모두 접기", 다 접혀 있으면 "모두 펼치기"
			const sync = () => {
				if (!all) return;
				const anyOpen = groups.some((d) => d.open);
				all.toggleAttribute('data-all-closed', !anyOpen);
				const label = anyOpen ? all.dataset.labelCollapse : all.dataset.labelExpand;
				all.setAttribute('aria-label', label);
				all.title = label;
			};
			const save = () => { try { localStorage.setItem(key, JSON.stringify(groups.filter((d) => !d.open).map((d) => d.dataset.mm))); } catch (e) {} sync(); };
			groups.forEach((d) => d.addEventListener('toggle', save));
			// 펼치고 접을 때 목록 높이가 움직인다(사용자 요청 12-02, js/ui.js dc2Slide). 접는 동안은 .closing(꺾쇠가 먼저 돈다), 끝나면 open 을 끈다.
			// 저장 · 모두 단추 표시는 바로 맞춘다(toggle 이벤트는 화면을 그릴 때까지 미뤄진다)
			const slide = (d, open) => {
				const body = d.querySelector('ul');
				if (!window.dc2Slide) { d.open = open; return; }
				if (open) { d.classList.remove('closing'); d.open = true; save(); dc2Slide(body, true); return; }
				if (!d.open || d.classList.contains('closing')) return;
				d.classList.add('closing');
				dc2Slide(body, false, () => { d.open = false; d.classList.remove('closing'); save(); });
			};
			groups.forEach((d) => d.querySelector('summary').addEventListener('click', (event) => {
				event.preventDefault();
				slide(d, !d.open || d.classList.contains('closing'));
			}));
			if (all) all.addEventListener('click', () => {
				const open = !groups.some((d) => d.open && !d.classList.contains('closing'));
				groups.forEach((d) => slide(d, open));
			});
			sync();
		})();
	</script>
`, stickyHead = @`
	<%-- 검색 폼 · 총 건수 줄은 제목과 함께 화면 위에 붙어 있다(layout stickyHead, 사용자 요청 11-24) --%>
	<%-- 검색: 통합 검색 · 메뉴 검색 설정 칸 · 쿼리 :파라미터 칸을 한 폼으로. 페이지 · 정렬은 새 검색에서 처음으로 돌린다 --%>
	@if(usePage.keyword() != null || !usePage.filterFields().isEmpty() || !usePage.searchFields().isEmpty())
		<%-- 상자 없이 한 줄(DMT2 ed3997b - 목록을 한 화면에 더 보이게) --%>
		<form method="get" action="${menuPath}" class="mb-2 flex flex-wrap items-center gap-x-4 gap-y-2" role="search" aria-label="${t("menu.page.searchLabel", menu.getName())}">
			@if(usePage.keyword() != null)
				@template._components.field(label = t("menu.page.keyword"), forId = "q", inline = true, content = @`
					<input id="q" class="input input-sm w-64" type="search" name="q" value="${usePage.keyword().value()}"
						placeholder="${String.join(" · ", usePage.keyword().headers())}" aria-describedby="q-hint" />
					<span id="q-hint" class="sr-only">${t("menu.page.keyword.hint", String.join(", ", usePage.keyword().headers()))}</span>
				`)
			@endif
			@for(var i = 0; i < usePage.filterFields().size(); i++)
				@template._components.searchFilter(field = usePage.filterFields().get(i), index = i)
			@endfor
			@for(var field : usePage.searchFields())
				@template._components.field(label = field.header(), forId = "s-" + field.name(), required = field.required(), inline = true, content = @`
					@template._components.typedInput(id = "s-" + field.name(), name = "s." + field.name(), value = field.value(), inputType = field.inputType(), small = true, options = field.options(), placeholder = field.placeholder())
				`)
			@endfor
			<div class="flex gap-2">
				<button class="btn btn-sm btn-primary">@template._components.btnIcon(name = "search")${t("menu.page.search")}</button>
				<a class="btn btn-sm btn-ghost" href="${menuPath}">@template._components.btnIcon(name = "reset")${t("menu.page.reset")}</a>
			</div>
		</form>
		<%-- 인덱스를 못 쓰는 검색칸 · 통합 검색 안내(DMT2 b9cae9c, 메뉴 관리 위 경고와 같은 판정) - 느릴 수 있음을 미리 알린다 --%>
		!{var slowNames = new java.util.ArrayList<String>();}
		!{usePage.filterFields().stream().filter(f -> f.slow()).forEach(f -> slowNames.add(f.header()));}
		!{if (usePage.keyword() != null) slowNames.add(t("menu.page.keyword"));}
		<%-- 좁힐 다른 검색칸(인덱스를 쓰는 칸 · 쿼리 검색칸)이 있으면 그 이름을, 없으면(필수 검색칸 하나뿐 등) 시간 제한을 알린다(사용자 지적 12-02) --%>
		!{var fastNames = new java.util.ArrayList<String>();}
		!{usePage.filterFields().stream().filter(f -> !f.slow()).forEach(f -> fastNames.add(f.header()));}
		!{usePage.searchFields().forEach(f -> fastNames.add(f.header()));}
		@if(!slowNames.isEmpty())
			<p class="slow-search-hint mb-2">@template._components.btnIcon(name = "warning")<span>${fastNames.isEmpty() && slowNames.size() > 1
				? t("menu.search.slow.all", String.join(" · ", slowNames), listTimeoutSeconds)
				: fastNames.isEmpty()
				? t("menu.search.slow.only", String.join(" · ", slowNames), listTimeoutSeconds)
				: t("menu.search.slow", String.join(" · ", slowNames), String.join(" · ", fastNames))}</span></p>
		@endif
	@endif

	<div class="flex flex-wrap items-center gap-2">
		<span class="text-sm">${t("menu.page.total", usePage.total())}</span>
		<span class="ml-auto flex flex-wrap gap-2">
			@for(var action : usePage.insertActions())
				<button class="btn btn-sm" hx-post="${menuPath}/action/${action.getId().toString()}/form" hx-target="#actionPanel">@template._components.btnIcon(name = "plus")${action.getName()}</button>
				<%-- 엑셀로 여러 행 넣기(양식 내려받기 · 올리기, menu/bulkForm, 사용자 결정 11-26) --%>
				<button class="btn btn-sm btn-ghost" hx-post="${menuPath}/action/${action.getId().toString()}/bulk-form" hx-target="#actionPanel">@template._components.btnIcon(name = "upload")${t("menu.bulk.open", action.getName())}</button>
			@endfor
			<%-- 망복사: 고른 행을 다른 망 같은 메뉴로(NetCopyController /admin/netcopy/data, DMT2 3265fb4) --%>
			@if(netcopyAdmin)
				@for(var target : netcopyTargets)
					<button class="btn btn-sm btn-ghost" hx-post="/admin/netcopy/data/prepare?target=${target}&menu=${menu.getId().toString()}"
						hx-include="[name='rows']:checked" hx-target="#netcopyPanel">@template._components.btnIcon(name = "send")${t("netcopy.button", target)}</button>
				@endfor
			@endif
			@for(var action : usePage.deleteActions())
				<button class="btn btn-sm btn-error" hx-post="${menuPath}/action/${action.getId().toString()}/form" hx-include="[name='rows']:checked" hx-target="#actionPanel" data-row-delete="${action.getName()}">@template._components.btnIcon(name = "trash")${t("menu.page.selected", action.getName())}</button>
			@endfor
			@if(menu.isEnableExcel())
				<a class="btn btn-sm" href="${menuPath}/excel?${searchQuery}${sortPart}">@template._components.btnIcon(name = "download")${t("menu.page.excel")}</a>
			@endif
			<%-- 관리 권한이 있으면 이 메뉴의 메뉴 관리 화면으로 바로(DMT2 b2c3308). netcopyAdmin = 관리 권한 --%>
			@if(netcopyAdmin)
				<a class="btn btn-sm" href="/admin/menu/${menu.getId().toString()}">@template._components.btnIcon(name = "settings")${t("menu.page.manage")}</a>
			@endif
			<%-- JSON 호출 설명(메뉴 관리 "JSON 호출"과 같은 것)을 레이어로 - 볼 수 있는 조회 · 실행할 수 있는 작업만(DMT2 0c5a3d4) --%>
			<button type="button" class="btn btn-sm" hx-get="${menuPath}/api-doc" hx-target="#apiDocPanel">@template._components.btnIcon(name = "info")${t("menu.page.api")}</button>
		</span>
	</div>
`, content = @`

	<%-- 메뉴 관리 위 느린 조회 경고와 같은 기록(DMT2 e505fa6) - 이 검색 탓이 아니라 메뉴 쿼리가 느릴 수 있음을 알린다 --%>
	@template._components.alert(message = slowListNotice, tone = "warning")
	@if(usePage.message() != null)
		@template._components.alert(message = usePage.message(), tone = "warning")
	@endif

	<%-- 작업 폼은 목록 위 레이어로 띄워 스크롤 위치를 바꾸지 않는다 --%>
	@template._components.modal(id = "actionDialog", panelId = "actionPanel", label = t("menu.page.actionLabel"))
	@template._components.modal(id = "apiDocDialog", panelId = "apiDocPanel", label = t("admin.menu.api"), wide = true)
	@if(netcopyAdmin && !netcopyTargets.isEmpty())
		@template._components.modal(id = "netcopyDialog", panelId = "netcopyPanel", label = t("netcopy.dialog"), wide = true)
	@endif
	<%-- 행 자세히(줄 끝 아이콘): 그 행 모든 컬럼을 세로로. 화면에 있는 값으로 js/row-detail.js 가 그린다(사용자 결정 11-26) --%>
	<div id="rowDetail" data-title="${t("menu.page.detail.title")}" data-close="${t("common.close")}">
		@template._components.modal(id = "rowDialog", panelId = "rowPanel", label = t("menu.page.detail.title"))
	</div>
	<script src="/js/row-detail.js" defer></script>

	<%-- .table-scroll: 가로 스크롤 상자. 화면을 내리면 표 머리(thead)가 위에 붙은 제목 · 검색 밑에 따라 붙는다(사용자 요청 11-24) --%>
	<div class="relative table-scroll">
		<table class="table" aria-label="${menu.getName()}">
			<thead>
				<tr>
					@if(checkable)<th class="w-8"><input class="checkbox" type="checkbox" data-check-all="rows" aria-label="${t("menu.page.checkAll")}" /></th>@endif
					@for(var column : usePage.columns())
						<%-- 제목도 칸과 같은 쪽으로(숫자 오른쪽 · 참거짓 가운데). 값 목록이 있으면 칸이 글자로 보여 왼쪽 --%>
						<%-- hidden: 메뉴 설정 "목록 표시 여부"에서 끈 칸 - 칸은 두어 행 자세히에는 보인다 --%>
						<th class="${column.options().isEmpty() ? column.inputType().align() : null}" hidden="${column.hidden()}">
							@if(column.sortable())
								!{var active = column.label().equals(usePage.sort());}
								!{var nextDesc = active && !usePage.descending();}
								<a class="hover:underline" href="${base}&sort=${java.net.URLEncoder.encode(column.label(), java.nio.charset.StandardCharsets.UTF_8)}&desc=${nextDesc}">
									${column.header()}${active ? (usePage.descending() ? " ▼" : " ▲") : ""}
								</a>
							@else
								${column.header()}
							@endif
						</th>
					@endfor
					<%-- 자세히 · 수정 단추 칸은 가로 스크롤과 상관없이 오른쪽 끝에 붙어 보인다(.sticky-end, 사용자 요청 11-24). 자세히가 있어 늘 둔다 --%>
					<th class="sticky-end"><span class="sr-only">${t("menu.page.detail.column")}</span></th>
				</tr>
			</thead>
			<tbody>
				@for(var row : usePage.rows())
					<tr>
						@if(checkable)
							<td><input class="checkbox" type="checkbox" name="rows" value="${row.json()}" aria-label="${t("menu.page.checkRow")}" /></td>
						@endif
						@for(var i = 0; i < row.values().size(); i++)
							@template._components.cellValue(value = row.values().get(i),
								inputType = i < usePage.columns().size() ? usePage.columns().get(i).inputType() : null,
								options = i < usePage.columns().size() ? usePage.columns().get(i).options() : java.util.Map.of(),
								dateFormat = i < usePage.columns().size() ? usePage.columns().get(i).dateFormat() : null,
								json = i < usePage.columns().size() && usePage.columns().get(i).json(),
								hidden = i < usePage.columns().size() && usePage.columns().get(i).hidden())
						@endfor
						<td class="sticky-end whitespace-nowrap text-right">
							<span class="inline-flex items-center gap-1">
								<button type="button" class="icon-btn" data-row-detail aria-label="${t("menu.page.detail.open")}" data-tip="${t("menu.page.detail.open")}">
									<svg viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M2.5 4h11M2.5 8h11M2.5 12h7"/></svg>
								</button>
								@if(!usePage.updateActions().isEmpty())
									<input type="hidden" name="row" value="${row.json()}" />
									@for(var action : usePage.updateActions())
										<button class="btn btn-sm" hx-post="${menuPath}/action/${action.getId().toString()}/form" hx-include="closest td" hx-target="#actionPanel" data-row-action>@template._components.btnIcon(name = "edit")${action.getName()}</button>
									@endfor
								@endif
							</span>
						</td>
					</tr>
				@endfor
				@if(usePage.rows().isEmpty())
					@template._components.emptyState(message = t("menu.page.empty"), colspan = usePage.columns().size() + (checkable ? 1 : 0) + 1)
				@endif
			</tbody>
		</table>
	</div>

	@template._components.pagination(current = usePage.page(), lastPage = lastPage, pageUrl = base + sortPart + "&page=")
`)
