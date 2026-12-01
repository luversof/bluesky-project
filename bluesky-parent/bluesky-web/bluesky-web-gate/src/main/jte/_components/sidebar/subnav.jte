@param String label
@param gg.jte.Content items
<%-- lg 미만(좌측 메뉴가 숨는 폭)에서만 보이는 같은 묶음 화면 사이 이동 줄. 하단 dock 은 5칸이라 묶음 안의 나머지 화면으로 갈 길이 없었다
     (2026-12-02 - 모바일에서 분류별 · 자산 추이 · 월간 리포트 · 가져오기에 닿을 수 없었다). 항목은 sidebar/subnavItem. --%>
<nav aria-label="${label}" data-subnav class="lg:hidden -mx-4 mb-4 overflow-x-auto px-4">
	<ul class="flex gap-2 whitespace-nowrap">${items}</ul>
</nav>
