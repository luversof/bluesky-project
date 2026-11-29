@param String href
@param String label
@param boolean active = false
@param String messageCode = ""
@param String cssClass = ""
<%-- 모바일 하단 dock 한 칸(주식 · PoE · 가계부 공통). --%>
<a href="${href}" class="${cssClass} ${active ? "dock-active text-primary" : "text-base-content/60"}" aria-current="${active ? "page" : null}">
	@template._components.menuIcon(messageCode = messageCode, name = label)
	<span class="dock-label text-2xs">${label}</span>
</a>
