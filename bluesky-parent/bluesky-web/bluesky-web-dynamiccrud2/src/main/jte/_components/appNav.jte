<%-- 앱 자체 이동(관리 · 가이드). 사용자가 만든 프로젝트 · 메뉴 이름(왼쪽)과 섞이지 않게 상단 오른쪽에 묶어 두고,
     지금 구역은 눌린 모양 + aria-current 로 보인다. 전체 메뉴(/)는 탭이 아니라 왼쪽 위치 줄(로고 · 프로젝트 목록 맨 아래)에서 - 사용 화면에서도
     "전체 메뉴" 탭이 켜져 목록 화면처럼 보였다(DMT2 12-03) --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t

@param String current = null
@param boolean showAdmin = true

<nav class="app-nav" aria-label="${t("layout.nav.label")}">
	@if(showAdmin)
		<a href="/admin" class="app-nav-link" aria-current="${"admin".equals(current) ? "page" : null}">${t("layout.nav.admin")}</a>
	@endif
	<a href="/guide" class="app-nav-link" aria-current="${"guide".equals(current) ? "page" : null}">${t("layout.nav.guide")}</a>
</nav>
