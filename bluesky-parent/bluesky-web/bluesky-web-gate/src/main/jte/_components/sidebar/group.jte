@param String label
<%-- 좌측 메뉴 묶음 제목(주식 · PoE · 가계부 공통 틀에서 쓴다). 라벨은 link 처럼 absolute 라 접힐 때 폭이 흔들리지 않고,
     접히면 라벨 대신 구분선(main.css .sidebar-group). 링크가 아니라 role=none 으로 목록 항목 수에서 뺀다. --%>
<li role="none" class="sidebar-group relative h-7 mt-2 pointer-events-none">
	<span class="sidebar-label absolute inset-x-4 bottom-1 truncate text-xs font-semibold text-base-content/60">${label}</span>
</li>
