@param String menu = "main"
<%-- 설정 메뉴 묶음(bluesky.web.common.menu.<menu>)으로 만든 좌측 메뉴 줄(li)들. 감싸는 ul.menu 는 쓰는 쪽(sidebar/frame 등)이 둔다. --%>
@for(var menuItem : net.luversof.web.gate.util.TemplateUtil.getMenuList(menu))
	@if(menuItem instanceof net.luversof.web.common.menu.domain.Menu m)
		@if(m.isDisplay())
			@template._components.sidebar.link(href = m.getUrl(), label = m.getName(), active = m.isCurrentMenu(), messageCode = m.getMessageCode())
		@endif
	@endif
@endfor
