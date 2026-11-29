@param String href
@param String label
@param boolean active = false
@param String messageCode = ""
<%-- 좌측 메뉴 한 줄(주식 · PoE · 가계부 공통). 라벨은 absolute(흐름 밖)라 접힐 때 아이콘 x 가 라벨 길이에 흔들리지 않는다. 아이콘은 패딩 트랜지션으로만 이동. --%>
<li>
	<a class="sidebar-link relative overflow-hidden font-medium rounded-box flex items-center px-4 py-3 border-l-4 transition-[background-color,color,border-color,padding] duration-300 hover:duration-75 ${active ? "bg-primary/10 text-primary border-primary font-semibold" : "border-transparent hover:bg-base-200 text-base-content/80 hover:text-base-content"}" href="${href}" title="${label}" aria-current="${active ? "page" : null}">
		@template._components.menuIcon(messageCode = messageCode, name = label)
		<span class="sidebar-label absolute inset-y-0 left-12 right-3 flex items-center truncate">${label}</span>
	</a>
</li>
