@import io.github.luversof.boot.context.support.MessageUtil
<%-- 공통 컴포넌트 견본(/dev/components) 바로 가기(2026-12-04 사용자). 사용 화면 메뉴(가계부 · 주식 · PoE)와 성격이 달라 가운데 메뉴가 아닌
     오른쪽 도구 줄에 테마 단추와 같은 아이콘 단추로 둔다. --%>
<a href="/dev/components" class="btn btn-ghost btn-circle"
		aria-label="${MessageUtil.getMessage("layout.navbar.components")}" title="${MessageUtil.getMessage("layout.navbar.components")}">
	<svg xmlns="http://www.w3.org/2000/svg" class="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2" aria-hidden="true">
		<path stroke-linecap="round" stroke-linejoin="round" d="M4 5a1 1 0 011-1h4a1 1 0 011 1v4a1 1 0 01-1 1H5a1 1 0 01-1-1V5zm10 0a1 1 0 011-1h4a1 1 0 011 1v4a1 1 0 01-1 1h-4a1 1 0 01-1-1V5zM4 15a1 1 0 011-1h4a1 1 0 011 1v4a1 1 0 01-1 1H5a1 1 0 01-1-1v-4zm10 0a1 1 0 011-1h4a1 1 0 011 1v4a1 1 0 01-1 1h-4a1 1 0 01-1-1v-4z" />
	</svg>
</a>
