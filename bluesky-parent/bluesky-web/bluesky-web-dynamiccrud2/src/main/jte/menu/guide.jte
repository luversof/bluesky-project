<%-- 사용 안내(상단 오른쪽 "가이드"). 본문은 언어별 조각(menu/guideKo · guideEn) - 문단이 길어 메시지 키로 나누지 않는다.
     구성(사용자 결정 12-02): 위 탭 설정(관리 화면) · 사용 화면. 설정은 만드는 순서대로 1 프로젝트 · 메뉴(권한 · 숨기기 포함) → 2 조회 쿼리 · 검색 →
     3 입력 · 수정 · 삭제(쿼리 실행) → 4 테이블 필드 → 이력 · 망복사 · JSON, 사용 화면은 메뉴 이동 · 검색 · 목록 · 입력 · 수정 · 삭제 · 엑셀 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
<%-- setup: 설정(관리 화면) 탭을 보일지 - 관리 권한(ROLE_ADMIN 이상)일 때만(DMT2 12-03, MenuPageController.guide) --%>
@param boolean setup = false

@template._layout.layout(title = t("guide.title"), content = @`
	<div class="guide-doc max-w-4xl">
		@if("ko".equals(net.luversof.web.dynamiccrud2.config.Msg.locale().getLanguage()))
			@template.menu.guideKo(setup = setup)
		@else
			@template.menu.guideEn(setup = setup)
		@endif
	</div>
	<%-- 탭([data-guide-tabs] 안 role=tab · tabpanel, 단추 aria-controls = 칸 id). #id 링크 · 주소가 다른 탭 안이면 그 탭(바깥 탭까지)을 열고
	     제목이 헤더에 가리지 않게 옮긴다(scroll-margin, main.css .guide-doc). 탭을 누르면 탭 줄이 화면 위에 오게 --%>
	<script>
		(() => {
			const open = (panel) => {
				for (let p = panel; p; p = p.parentElement.closest('[role="tabpanel"]')) {
					const group = p.parentElement.closest('[data-guide-tabs]');
					group.querySelectorAll(':scope > [role="tablist"] > [role="tab"]').forEach((tab) => {
						const on = tab.getAttribute('aria-controls') === p.id;
						tab.classList.toggle('tab-active', on);
						tab.setAttribute('aria-selected', String(on));
					});
					group.querySelectorAll(':scope > [role="tabpanel"]').forEach((other) => { other.hidden = other !== p; });
				}
			};
			const go = (id) => {
				const el = id && document.getElementById(id);
				if (!el) return false;
				const panel = el.matches('[role="tabpanel"]') ? el : el.closest('[role="tabpanel"]');
				if (panel) open(panel);
				// 탭 칸 자체로 가면(#query 등) 그 탭 줄부터 보이게 - 어느 탭이 열렸는지 보인다
				const anchor = el === panel ? panel.parentElement.querySelector(':scope > [role="tablist"]') : el;
				anchor.scrollIntoView({ block: 'start' });
				return true;
			};
			document.addEventListener('click', (event) => {
				const tab = event.target.closest('[data-guide-tabs] [role="tab"]');
				if (tab) {
					const id = tab.getAttribute('aria-controls');
					const bar = tab.parentElement;
					open(document.getElementById(id));
					// 탭 줄이 화면 위로 지나갔을 때만 올린다(위에 보이면 그대로)
					if (bar.getBoundingClientRect().top < 0) bar.scrollIntoView({ block: 'start' });
					history.replaceState(null, '', '#' + id);
					return;
				}
				const link = event.target.closest('.guide-doc a[href^="#"]');
				if (link && go(link.hash.slice(1))) {
					event.preventDefault();
					history.pushState(null, '', link.hash);
				}
			});
			window.addEventListener('popstate', () => go(location.hash.slice(1)));
			if (location.hash) go(location.hash.slice(1));
		})();
	</script>
`)
