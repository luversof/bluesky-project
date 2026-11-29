@param String menu = "main"
@param String itemClass = ""
<%-- 설정 메뉴 묶음(bluesky.web.common.menu.<menu>)으로 만든 dock 칸들. 좌측 메뉴의 navmenu 와 짝이다. --%>
@for(var menuItem : net.luversof.web.gate.util.TemplateUtil.getMenuList(menu))
	@if(menuItem instanceof net.luversof.web.common.menu.domain.Menu m)
		@if(m.isDisplay())
			@template._components.sidebar.dockItem(href = m.getUrl(), label = m.getName(), active = m.isCurrentMenu(), messageCode = m.getMessageCode(), cssClass = itemClass)
		@endif
	@endif
@endfor
