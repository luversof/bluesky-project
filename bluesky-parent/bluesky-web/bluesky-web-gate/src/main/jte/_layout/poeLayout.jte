@import io.github.luversof.boot.context.support.MessageUtil
@param gg.jte.Content contentPoe
@param String title = "Bluesky PoE"
@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
<%-- 좌측 메뉴 묶음 — PoE1 은 "poe", PoE2 화면은 "poe2" 를 넘긴다(같은 틀·같은 툴팁 스타일을 쓴다) --%>
@param String menu = "poe"

<%-- PoE 섹션 공용 레이아웃 — stockLayout 과 같은 좌측 서브메뉴 구조 (menu.poe 설정 기반) --%>
<%-- PoE1·PoE2 화면은 인게임 UI 색으로 고정(10-01 사용자 결정: 인게임 다크 고정) — 사이트 전환과 무관하게 다크 + html.poe-theme 토큰.
     다크로 고정하므로 기존 PoE 전용 다크 규칙(툴팁·등급색 등)이 그대로 적용된다. --%>
@template._layout.defaultLayout(
	title = title,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	hideHamburger = true,
	fixedTheme = "dark",
	htmlClass = "poe-theme",
	extraFontCss = "https://cdn.jsdelivr.net/gh/spoqa/spoqa-han-sans@3.3.0/css/SpoqaHanSansNeo.css",
	content = @`
		<%-- dock: 메뉴 7개가 좁은 화면(375px)에서 안 접혀 "시뮬레이터·데이터 관리"가 화면 밖으로 잘렸다(모바일 감사) — 가로 스크롤을 허용하고 항목 수축을 막아 전 항목 접근 가능하게 한다 --%>
		@template._components.sidebar.frame(
			label = "poe2".equals(menu) ? MessageUtil.getMessage("layout.menu.main.poe2") : MessageUtil.getMessage("layout.menu.main.poe"),
			frameClass = "poe-scope",
			dockClass = "overflow-x-auto",
			menu = @`@template._components.navmenu(menu = menu)`,
			dock = @`@template._components.navdock(menu = menu, itemClass = "shrink-0 min-w-16")`,
			content = @`${contentPoe}`
		)
	`
)
