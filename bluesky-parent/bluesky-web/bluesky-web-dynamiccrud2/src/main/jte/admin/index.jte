@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import java.util.List
@import net.luversof.web.dynamiccrud2.admin.service.MenuService.ProjectNode

@param List<ProjectNode> tree
@param ProjectNode selected = null
@param String error = null
<%-- 망복사로 내보낼 수 있는 망(bluesky.dynamiccrud2.netcopy-targets, NetCopyController.TargetsAdvice). 없으면 단추가 없다 --%>
@param List<String> netcopyTargets = List.of()

<%-- 전체 설정 변경 이력은 화면 제목(프로젝트 관리) 줄 오른쪽 끝, 그 프로젝트의 이력은 프로젝트 줄 오른쪽 끝(사용자 결정 11-24) --%>
@template._layout.layout(title = t("admin.index.title"), titleActions = @`
	<a class="btn btn-sm" href="/admin/history">@template._components.btnIcon(name = "history")${t("admin.history.allTitle")}</a>
`, content = @`
	@template._components.alert(message = error)

	<%-- 프로젝트 목록 칸 폭: 오른쪽 경계를 끌어 바꾸고 이 브라우저에 기억(사용 화면 왼쪽 메뉴와 같은 손잡이, 따로 기억 - DMT2 b3f6552). 두 번 누르면 처음 폭(16rem) --%>
	<div class="grid gap-6 md:grid-cols-[var(--dc2-admin-nav-w,16rem)_1fr] items-start">
		<nav id="admin-projects-nav" aria-label="${t("admin.projects")}" class="relative grid gap-2">
			<h2 class="font-semibold">${t("admin.projects")}</h2>
			@if(tree.isEmpty())
				@template._components.emptyState(message = t("admin.project.empty"))
			@endif
			<ul class="grid gap-0.5" data-reorder-url="/admin/project/order">
				@for(var projectNode : tree)
					!{var project = projectNode.project();}
					!{var current = selected != null && selected.project().getId().equals(project.getId());}
					<%-- reveal-row · reveal-icons: 아이콘은 줄에 올리거나 초점이 들어올 때만 스르륵(숨김 상태 빗금 눈은 늘 보임, 사용자 결정 11-24, main.css) --%>
					<li class="reveal-row flex items-center gap-1 rounded ${current ? "bg-base-200" : ""}" data-id="${project.getId().toString()}">
						@template._components.dragHandle(name = project.getName())
						<a class="min-w-0 py-1 truncate hover:underline ${current ? "font-semibold" : ""}" href="/admin?project=${project.getId().toString()}" aria-current="${current ? "page" : null}">${project.getName()}</a>
						<%-- 주소는 이름 바로 옆에(사용자 요청 11-24), 보이기 토글만 오른쪽 끝 --%>
						<a class="hint font-mono text-xs hover:underline" href="/${project.getCode()}" title="${t("admin.openUse")}">/${project.getCode()}</a>
						<%-- 보이기 · 숨기기를 목록에서 바로(사용자 요청 11-24). 끝나면 보던 프로젝트로(back) --%>
						<span class="reveal-icons ml-auto pr-1">@template._components.displayToggle(action = "/admin/project/" + project.getId() + "/display", name = project.getName(),
							shown = project.isEnableDisplay(), back = selected == null ? null : selected.project().getId().toString())</span>
					</li>
				@endfor
			</ul>
			<%-- 프로젝트 추가도 메인 메뉴 · 메뉴 추가처럼 목록 맨 아래, 프로젝트와 같은 깊이(DMT2 cccd7b4) --%>
			@template._components.addToggle(target = "add-project", label = t("admin.project.new"))
			@template._components.codeNameForm(formId = "add-project", action = "/admin/project", noun = t("noun.project"), stacked = true)
			@if(tree.size() > 1)
				<p class="hint text-xs">${t("admin.reorderHint")}</p>
			@endif
			<div class="dc2-sidebar-resize" data-sidebar-resize="dc2-admin-nav-w" role="separator" aria-orientation="vertical" tabindex="0"
				aria-controls="admin-projects-nav" aria-label="${t("admin.projects.resize")}" title="${t("admin.projects.resize")}"></div>
		</nav>

		@if(selected != null)
			!{var project = selected.project();}
			!{var projectId = project.getId().toString();}
			<section class="min-w-0">
				<%-- ✎ 를 누르면 이 줄(이름 /주소)이 그 자리에서 입력칸으로 바뀐다(data-hidden-by, js/toggle.js) --%>
				<div class="flex flex-wrap items-center gap-1 min-h-9">
					<div class="reveal-row flex items-center gap-1" data-hidden-by="rename-p-${projectId}">
						<%-- 메인 메뉴 모두 접기 · 펼치기는 제목 앞, 늘 보이게 - 메인 메뉴 꺾쇠와 같은 왼쪽(DMT2 be14d49 · cccd7b4) --%>
						@if(selected.mainMenus().size() > 1)
							<button type="button" class="icon-btn" data-all-toggle data-label-collapse="${t("menu.nav.collapseAll")}" data-label-expand="${t("menu.nav.expandAll")}" aria-label="${t("menu.nav.collapseAll")}" title="${t("menu.nav.collapseAll")}"><svg class="mm-all-close" viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 2.5 8 6l3.5-3.5M4.5 13.5 8 10l3.5 3.5"/></svg><svg class="mm-all-open" viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 6 8 2.5 11.5 6M4.5 10 8 13.5 11.5 10"/></svg></button>
						@endif
						<h2 class="text-lg font-semibold">${project.getName()}</h2>
						<a class="hint font-mono mr-1 hover:underline" href="/${project.getCode()}" title="${t("admin.openUse")}">/${project.getCode()}</a>
						<span class="icon-group reveal-icons">
							@template._components.iconToggle(target = "rename-p-" + projectId, icon = "✎", label = t("admin.rename", project.getName()))
							@template._components.displayToggle(action = "/admin/project/" + projectId + "/display", name = project.getName(), shown = project.isEnableDisplay())
							@template._components.iconDelete(action = "/admin/project/" + projectId + "/delete", label = t("admin.deleteItem", project.getName()), confirm = t("admin.project.deleteConfirm"),
								blockedReason = selected.mainMenus().isEmpty() ? null : t("admin.project.deleteBlocked", selected.mainMenus().size()))
						</span>
					</div>
					@template._components.codeNameForm(formId = "rename-p-" + projectId, action = "/admin/project", noun = t("noun.project"),
						itemId = projectId, code = project.getCode(), name = project.getName(), submitText = t("common.save"), inline = true, nameClass = "text-lg font-semibold")
					<%-- 이 프로젝트의 설정 변경 이력(프로젝트 · 메인 메뉴 · 메뉴 · 쿼리 · 검색, 지운 메뉴 포함)은 이 줄 오른쪽 끝 --%>
					<span class="ml-auto flex gap-1">
						<%-- 망복사: 이 프로젝트의 메뉴를 골라 다른 망 dynamiccrud2 로 설정 복사 --%>
						@for(var target : netcopyTargets)
							<a class="btn btn-sm" href="/admin/netcopy?project=${projectId}&target=${target}"
								hx-get="/admin/netcopy?project=${projectId}&target=${target}" hx-target="#netcopyPanel">@template._components.btnIcon(name = "send")${t("netcopy.button", target)}</a>
						@endfor
						<a class="btn btn-sm" href="/admin/project/${projectId}/history">@template._components.btnIcon(name = "history")${t("admin.history.settingsTitle")}</a>
					</span>
				</div>

				@if(selected.mainMenus().isEmpty())
					@template._components.emptyState(message = t("admin.mainMenu.empty"), cssClass = "mt-3")
				@endif
				<%-- 메인 메뉴 접기 · 펼치기(사용 화면 왼쪽과 같게, 사용자 요청 11-30). 접은 메인 메뉴는 이 브라우저에 프로젝트별로 기억(아래 스크립트).
				     접힌 메인 메뉴 안으로는 메뉴를 끌어 놓을 수 없다 - 펼친 뒤 옮긴다 --%>
				<div class="mt-3 ml-1 pl-4 border-l border-base-300" data-reorder-url="/admin/project/${projectId}/mainMenu/order">
					@for(var mainMenuNode : selected.mainMenus())
						!{var mainMenu = mainMenuNode.mainMenu();}
						!{var mainMenuId = mainMenu.getId().toString();}
						<%-- id: 설정 변경 이력의 메인 메뉴 대상 링크가 여기로 온다(#mm-) --%>
						<div id="mm-${mainMenuId}" class="py-1.5 bg-base-100 scroll-mt-20" data-id="${mainMenuId}">
							<div class="reveal-row flex flex-wrap items-center gap-1 min-h-9">
								@template._components.dragHandle(name = mainMenu.getName())
								<button type="button" class="icon-btn" data-amm-toggle="${mainMenuId}" aria-controls="amm-body-${mainMenuId}" aria-expanded="true"
									aria-label="${t("admin.mainMenu.toggle", mainMenu.getName())}"><svg class="dc2-chev" viewBox="0 0 16 16" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 6 8 9.5 11.5 6"/></svg></button>
								<div class="flex items-center gap-1" data-hidden-by="rename-mm-${mainMenuId}">
									<h3 class="font-semibold">${mainMenu.getName()}</h3>
									<span class="hint text-xs" data-amm-count hidden>(${mainMenuNode.menus().size()})</span>
									<a class="hint font-mono mr-1 hover:underline" href="/${project.getCode()}/${mainMenu.getCode()}" title="${t("admin.openUse")}">/${mainMenu.getCode()}</a>
									<span class="icon-group reveal-icons">
										@template._components.iconToggle(target = "rename-mm-" + mainMenuId, icon = "✎", label = t("admin.rename", mainMenu.getName()))
										@template._components.displayToggle(action = "/admin/mainMenu/" + mainMenuId + "/display", name = mainMenu.getName(), shown = mainMenu.isEnableDisplay())
										@template._components.iconDelete(action = "/admin/mainMenu/" + mainMenuId + "/delete", label = t("admin.deleteItem", mainMenu.getName()), confirm = t("admin.mainMenu.deleteConfirm"),
											blockedReason = mainMenuNode.menus().isEmpty() ? null : t("admin.mainMenu.deleteBlocked", mainMenuNode.menus().size()))
									</span>
								</div>
								@template._components.codeNameForm(formId = "rename-mm-" + mainMenuId, action = "/admin/project/" + projectId + "/mainMenu",
									noun = t("noun.mainMenu"), itemId = mainMenuId, code = mainMenu.getCode(), name = mainMenu.getName(), submitText = t("common.save"), inline = true, nameClass = "font-semibold")
							</div>
							<div id="amm-body-${mainMenuId}">
							<%-- 메뉴 목록은 메뉴가 없어도 둔다: 다른 메인 메뉴의 메뉴를 끌어 놓는 자리(data-reorder-group, 사용자 결정 11-24) --%>
								<ul class="ml-6 mt-1 grid gap-0.5 text-sm" data-reorder-url="/admin/mainMenu/${mainMenuId}/menu/order" data-reorder-group="menu">
									@for(var menu : mainMenuNode.menus())
										!{var menuId = menu.getId().toString();}
										<li class="reveal-row flex flex-wrap items-center gap-1 bg-base-100 min-h-8" data-id="${menuId}">
											@template._components.dragHandle(name = menu.getName())
											<%-- 프로젝트 · 메인 메뉴와 같게 ✎ 로 그 자리에서 이름 · 주소 이름을 고친다(나머지 설정은 이름을 눌러 메뉴 설정 화면) --%>
											<div class="flex items-center gap-2" data-hidden-by="rename-m-${menuId}">
												<a class="link link-hover" href="/admin/menu/${menuId}" title="${t("admin.openMenu")}">${menu.getName()}</a>
												<a class="hint font-mono hover:underline" href="/${project.getCode()}/${mainMenu.getCode()}/${menu.getCode()}" title="${t("admin.openUse")}">/${menu.getCode()}</a>
												@if(menu.getAuthority() != null)
													<span class="badge">${menu.getAuthority()}</span>
												@endif
												<%-- 메인 메뉴와 같게 ✎ · 눈(보이기 · 숨기기) · 휴지통(삭제)(사용자 요청 11-24).
												     복사: 이름을 묻지 않고 "이름 복사본" · code-copy 로 숨김 메뉴를 만들고 이 화면에 머문다(MenuService.copyMenu(id), 사용자 결정 11-24) --%>
												<span class="icon-group reveal-icons">
													@template._components.iconToggle(target = "rename-m-" + menuId, icon = "✎", label = t("admin.rename", menu.getName()))
													<form method="post" action="/admin/menu/${menuId}/copy" class="inline-flex">
														<button class="icon-btn" aria-label="${t("admin.menu.copy.item", menu.getName())}" data-tip="${t("admin.menu.copy.tip")}">
															<svg viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><rect x="5.5" y="5.5" width="8" height="8" rx="1.5"/><path d="M10.5 3.5v-1a1 1 0 0 0-1-1h-6a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h1"/></svg>
														</button>
													</form>
													@template._components.displayToggle(action = "/admin/menu/" + menuId + "/display", name = menu.getName(), shown = menu.isEnableDisplay(), menu = true)
													@template._components.iconDelete(action = "/admin/menu/" + menuId + "/delete", label = t("admin.deleteItem", menu.getName()), confirm = t("admin.menu.deleteConfirm"))
												</span>
											</div>
											@template._components.codeNameForm(formId = "rename-m-" + menuId, action = "/admin/menu/" + menuId + "/rename",
												noun = t("noun.menu"), itemId = menuId, code = menu.getCode(), name = menu.getName(), submitText = t("common.save"), inline = true)
										</li>
									@endfor
								</ul>
							<%-- 메뉴 추가는 그 메인 메뉴의 메뉴 목록 맨 아래, 메뉴와 같은 깊이(ml-6)(이름 옆 + 는 메인 메뉴를 만드는 것으로 읽힌다) --%>
							@template._components.addToggle(target = "add-menu-" + mainMenuId, label = t("admin.menu.add"), cssClass = "ml-6 mt-0.5")
							@template.admin.menuCreateForm(mainMenuId = mainMenuId, mainMenuName = mainMenu.getName())
							</div>
						</div>
					@endfor
					<%-- 메인 메뉴 추가는 메인 메뉴 목록(세로줄) 안 맨 아래, 메인 메뉴와 같은 깊이. data-id 가 없어 순서 바꾸기 대상은 아니다
					     (프로젝트 이름 옆 + 는 왼쪽 프로젝트 + 와 같은 자리라 프로젝트 추가로 읽힌다) --%>
					@template._components.addToggle(target = "add-mm-" + projectId, label = t("admin.mainMenu.add"), cssClass = "mt-1")
					@template._components.codeNameForm(formId = "add-mm-" + projectId, action = "/admin/project/" + projectId + "/mainMenu",
						noun = t("noun.mainMenu"), cssClass = "mt-2")
				</div>
				<%-- 그리기 바로 뒤에 접은 상태를 되살린다(펼쳤다 접히는 깜빡임 없게) --%>
				<script>
					(() => {
						const key = 'dc2-admin-mm-closed:${projectId}';
						const toggles = [...document.querySelectorAll('[data-amm-toggle]')];
						let closed = [];
						try { closed = JSON.parse(localStorage.getItem(key) || '[]'); } catch (e) {}
						// animate: 누를 때만 높이가 움직인다(사용자 요청 12-02, js/ui.js dc2Slide) - 처음 그릴 때 되살리기는 바로
						const set = (button, open, animate) => {
							const body = document.getElementById(button.getAttribute('aria-controls'));
							if (!animate || !window.dc2Slide) body.hidden = !open;
							else if (open) { body.hidden = false; dc2Slide(body, true); }
							else dc2Slide(body, false, () => { body.hidden = true; });
							button.setAttribute('aria-expanded', String(open));
							button.closest('[data-id]').querySelector('[data-amm-count]').hidden = open;
						};
						const all = document.querySelector('[data-all-toggle]');
						const anyOpen = () => toggles.some((b) => b.getAttribute('aria-expanded') === 'true');
						const sync = () => {
							if (!all) return;
							all.toggleAttribute('data-all-closed', !anyOpen());
							const label = anyOpen() ? all.dataset.labelCollapse : all.dataset.labelExpand;
							all.setAttribute('aria-label', label);
							all.title = label;
						};
						const save = () => { try { localStorage.setItem(key, JSON.stringify(toggles.filter((b) => b.getAttribute('aria-expanded') === 'false').map((b) => b.dataset.ammToggle))); } catch (e) {} sync(); };
						toggles.forEach((b) => {
							if (closed.includes(b.dataset.ammToggle)) set(b, false);
							b.addEventListener('click', () => { set(b, b.getAttribute('aria-expanded') === 'false', true); save(); });
						});
						if (all) all.addEventListener('click', () => {
							const open = !anyOpen();
							toggles.forEach((b) => { if ((b.getAttribute('aria-expanded') === 'true') !== open) set(b, open, true); });
							save();
						});
						sync();
					})();
				</script>
			</section>
		@endif
	</div>
	@if(!netcopyTargets.isEmpty())
		@template._components.modal(id = "netcopyDialog", panelId = "netcopyPanel", label = t("netcopy.dialog"), wide = true)
	@endif
`)
