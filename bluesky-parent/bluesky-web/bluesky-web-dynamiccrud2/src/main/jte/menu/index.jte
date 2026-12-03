@import static net.luversof.web.dynamiccrud2.config.Msg.t
@import java.util.List
@import net.luversof.web.dynamiccrud2.admin.service.MenuService.ProjectNode

@param List<ProjectNode> tree

<%-- 전체 메뉴(/, DMT2 12-03): 프로젝트마다 메뉴 수가 크게 달라(1 ~ 32개) 2열 격자는 한 줄의 짧은 카드가 긴 카드 높이로 늘어 빈칸이 대부분이었다.
     카드는 화면을 열 때 관리자 순서대로 그때 가장 짧은 열에 한 번 넣고(아래 스크립트) 그 열에 고정 - 펼치고 접어도 다른 열로 가지 않고 같은 열 아래만 밀린다.
     CSS 다단(columns)은 하나를 펼치면 열 높이를 다시 맞추느라 다른 카드가 옆 열로 옮겨 갔다(DMT2 12-03). 다시 놓는 것은 찾기 결과 · 모두 접기 · 펼치기 · 열 수가 바뀔 때만.
     프로젝트마다 접고 펼치며(이 브라우저에 기억), 위 찾기 칸은 프로젝트 · 메인 메뉴 · 메뉴 이름으로 거른다 --%>
@template._layout.layout(title = t("menu.index.title"), brand = t("menu.index.title"), content = @`
	@if(tree.isEmpty())
		@template._components.emptyState(message = t("menu.index.empty"))
	@else
		<div class="flex flex-wrap items-center gap-2 mb-4" role="search">
			<input class="input input-sm w-full sm:w-80" type="search" placeholder="${t("menu.index.search")}" aria-label="${t("menu.index.search")}" data-index-search />
			<span class="hint text-sm" data-index-count data-template="${t("menu.index.count")}" aria-live="polite"></span>
			<button type="button" class="btn btn-sm ml-auto" data-index-all
				data-label-collapse="${t("menu.nav.collapseAll")}" data-label-expand="${t("menu.nav.expandAll")}">${t("menu.nav.collapseAll")}</button>
		</div>
		<p class="hint mb-4" data-index-empty hidden>${t("menu.index.noMatch")}</p>
		<div class="index-grid" data-index-grid>
			@for(var project : tree)
				!{var menuCount = project.mainMenus().stream().mapToInt(m -> m.menus().size()).sum();}
				<details class="card p-4 index-card" data-index-project="${project.project().getCode()}" data-index-name="${project.project().getName().toLowerCase()}" open>
					<summary class="index-summary">
						<svg class="dc2-chev" viewBox="0 0 16 16" width="14" height="14" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M4.5 6 8 9.5 11.5 6"/></svg>
						<a class="text-lg font-semibold hover:underline" href="/${project.project().getCode()}">${project.project().getName()}</a>
						<span class="hint text-xs">(${menuCount})</span>
					</summary>
					<div class="mt-1">
						@for(var mainMenu : project.mainMenus())
							<section data-index-mm data-index-name="${mainMenu.mainMenu().getName().toLowerCase()}">
								<h3 class="font-semibold mt-2 text-sm">${mainMenu.mainMenu().getName()}</h3>
								<ul class="mt-1 ml-4 list-disc text-sm">
									@for(var menu : mainMenu.menus())
										<li data-index-name="${menu.getName().toLowerCase()}"><a class="hover:underline" href="/${project.project().getCode()}/${mainMenu.mainMenu().getCode()}/${menu.getCode()}">${menu.getName()}</a></li>
									@endfor
								</ul>
							</section>
						@endfor
					</div>
				</details>
			@endfor
		</div>
		<%-- 접은 프로젝트를 그리기 바로 뒤에 되살린다(깜빡임 없게). 찾는 동안은 맞는 프로젝트만 펼쳐 보이고, 찾기를 비우면 기억한 접힘으로 돌아간다 --%>
		<script>
			(() => {
				const KEY = 'dc2-index-closed';
				const cards = [...document.querySelectorAll('[data-index-project]')];
				const all = document.querySelector('[data-index-all]');
				const input = document.querySelector('[data-index-search]');
				const count = document.querySelector('[data-index-count]');
				const empty = document.querySelector('[data-index-empty]');
				const stored = () => { try { return JSON.parse(localStorage.getItem(KEY) || '[]'); } catch (e) { return []; } };
				const restore = () => { const closed = stored(); cards.forEach((card) => { card.open = !closed.includes(card.dataset.indexProject); }); };
				const sync = () => {
					const anyOpen = cards.some((card) => card.open && !card.hidden);
					all.textContent = anyOpen ? all.dataset.labelCollapse : all.dataset.labelExpand;
				};
				let searching = false;
				const save = () => {
					if (!searching) { try { localStorage.setItem(KEY, JSON.stringify(cards.filter((card) => !card.open).map((card) => card.dataset.indexProject))); } catch (e) {} }
					sync();
				};
				// 열 고정 배치: 폭에 맞는 열 수(1 · 2 · 3)만큼 열을 만들고, 관리자 순서대로 지금 가장 짧은 열에 넣는다(보이는 카드만)
				const grid = document.querySelector('[data-index-grid]');
				const columnCount = () => (matchMedia('(min-width: 80rem)').matches ? 3 : matchMedia('(min-width: 48rem)').matches ? 2 : 1);
				let columns = 0;
				const place = () => {
					columns = columnCount();
					const cols = Array.from({ length: columns }, () => Object.assign(document.createElement('div'), { className: 'index-col' }));
					grid.style.setProperty('--index-cols', columns);
					grid.replaceChildren(...cols);
					const heights = cols.map(() => 0);
					cards.forEach((card) => {
						if (card.hidden) { cols[0].append(card); return; }
						const k = heights.indexOf(Math.min(...heights));
						cols[k].append(card);
						heights[k] += card.getBoundingClientRect().height;
					});
				};
				restore();
				place();
				sync();
				addEventListener('resize', () => { if (columnCount() !== columns) place(); });
				// 누른 뒤 접힘이 바뀐 다음에 저장(링크인 프로젝트 이름은 접지 않는다). 찾는 동안 바꾼 접힘은 기억하지 않는다
				cards.forEach((card) => card.querySelector('summary').addEventListener('click', () => setTimeout(save)));
				all.addEventListener('click', () => {
					const open = !cards.some((card) => card.open && !card.hidden);
					cards.forEach((card) => { if (!card.hidden) card.open = open; });
					// 모두 접기 · 펼치기는 화면 전체가 바뀌므로 다시 놓는다(하나씩 펼칠 때는 그대로)
					place();
					save();
				});
				const run = () => {
					const q = input.value.trim().toLowerCase();
					searching = q !== '';
					let shown = 0;
					cards.forEach((card) => {
						const projectHit = card.dataset.indexName.includes(q);
						let cardHit = false;
						card.querySelectorAll('[data-index-mm]').forEach((mm) => {
							const mmHit = projectHit || mm.dataset.indexName.includes(q);
							let any = false;
							mm.querySelectorAll('li[data-index-name]').forEach((li) => {
								const hit = mmHit || li.dataset.indexName.includes(q);
								li.hidden = !hit;
								if (hit) { any = true; shown++; }
							});
							mm.hidden = !any;
							cardHit ||= any;
						});
						card.hidden = !cardHit;
						if (searching) card.open = cardHit;
					});
					if (!searching) restore();
					place();
					count.textContent = searching ? count.dataset.template.replace('{0}', shown) : '';
					empty.hidden = !searching || shown > 0;
					sync();
				};
				input.addEventListener('input', run);
				input.addEventListener('keydown', (event) => { if (event.key === 'Escape' && input.value) { input.value = ''; run(); } });
			})();
		</script>
	@endif
`)
