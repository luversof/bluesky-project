@import net.luversof.web.gate.util.CspNonceHolder
@import io.github.luversof.boot.context.support.MessageUtil
@param gg.jte.Content menu
@param gg.jte.Content dock
@param gg.jte.Content content
@param String label
@param gg.jte.Content header = null
@param String frameClass = ""
@param String dockClass = ""
@param boolean tooltipBounds = false
<%-- 좌측 메뉴 화면 틀(주식 · PoE · 가계부 공통, 2026-11-30 세 벌을 하나로 모았다). _components/ui 가 아닌 까닭: 접힌 메뉴는
     아이콘만 남아 이름을 title 로 보여 준다 - fixed · overflow 메뉴 안에서는 CSS 툴팁(ui/tooltip)이 잘린다.
     lg 이상: 고정 좌측 메뉴(w-56, 접으면 4rem - html.sidebar-collapsed 는 localStorage 로 화면 사이에 이어진다) + 나머지 폭 전부 본문.
     lg 미만: 좌측 메뉴를 숨기고 하단 dock. 메뉴 항목은 쓰는 쪽이 menu(sidebarLink 묶음) · dock(dockItem 묶음)으로 넘긴다.
     tooltipBounds: 툴팁 끝 맞춤의 경계(common.ts tooltipBounds). 옆 메뉴가 fixed 라 화면 가장자리로 재면 말풍선이 메뉴 밑으로 들어가 가려졌다(2026-10-21). --%>
<div class="${frameClass} flex flex-col lg:flex-row min-h-[calc(100vh-4rem)]">
	<div class="hidden lg:block lg:w-56 shrink-0 stock-sidebar-spacer">
		<nav aria-label="${label}" class="fixed top-16 left-0 z-40 h-[calc(100vh-4rem)] w-56 overflow-y-auto border-r border-base-200 bg-base-100 py-4 flex flex-col stock-sidebar">
			@if(header != null)
				${header}
			@endif
			<ul class="menu p-2 gap-1 w-full">
				${menu}
			</ul>
			<div class="mt-auto border-t border-base-200 px-2 pt-2">
				<button type="button" class="sidebar-collapse-btn w-full font-medium rounded-box flex items-center justify-end gap-3 px-4 py-3 text-base-content/60 hover:bg-base-200 hover:text-base-content transition-colors duration-300 hover:duration-75"
						data-sidebar-collapse-toggle
						title="${MessageUtil.getMessage("layout.sidebar.toggle")}" aria-label="${MessageUtil.getMessage("layout.sidebar.toggle")}">
					<svg xmlns="http://www.w3.org/2000/svg" class="h-5 w-5 shrink-0 sidebar-toggle-icon transition-transform" fill="none" viewBox="0 0 24 24" stroke="currentColor">
						<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M11 19l-7-7 7-7m8 14l-7-7 7-7" />
					</svg>
				</button>
			</div>
		</nav>
	</div>
	<script nonce="${CspNonceHolder.getNonce()}">
		(function() {
			var button = document.querySelector('[data-sidebar-collapse-toggle]');
			if (!button) {
				return;
			}
			button.addEventListener('click', function() {
				document.documentElement.classList.toggle('sidebar-collapsed');
				try {
					localStorage.setItem('sidebarCollapsed', document.documentElement.classList.contains('sidebar-collapsed'));
				} catch (e) {}
			});
		})();
	</script>
	<div class="flex-1 min-w-0 p-4 pb-20 lg:pb-4 relative" data-tooltip-bounds="${tooltipBounds ? "" : null}">
		${content}
	</div>
</div>

<!-- 모바일 하단 탭바 (lg 이상에서 숨김) -->
<nav class="dock dock-sm lg:hidden z-50 border-t border-base-200 bg-base-100/95 backdrop-blur ${dockClass}" aria-label="${label}">
	${dock}
</nav>
<script nonce="${CspNonceHolder.getNonce()}">
	// dock 이 좌우 스크롤이라 현재 메뉴가 화면 밖일 수 있음 — 로드 시 가운데로 보이게.
	// scrollIntoView 는 쓰지 않는다: Chromium 이 순차 포커스 시작점을 그 요소로 옮겨 375px 에서 첫 Tab 이
	// 스킵 링크가 아니라 독의 다음 항목(시뮬레이터)에 떨어졌다(실측 2026-09-09). scrollLeft 계산은 포커스에 무관.
	(function() {
		var nav = document.querySelector('nav.dock');
		var active = nav && nav.querySelector('.dock-active');
		if (nav && active) nav.scrollLeft = active.offsetLeft + active.offsetWidth / 2 - nav.clientWidth / 2;
	})();
</script>
