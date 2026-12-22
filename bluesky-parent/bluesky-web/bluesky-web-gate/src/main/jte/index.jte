@import net.luversof.web.common.menu.domain.Menu
@import net.luversof.web.gate.util.TemplateUtil
@import net.luversof.web.gate.view.PageContext
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

<%-- 첫 화면: 상단 메뉴마다 카드 하나, 안에는 그 메뉴의 좌측 메뉴를 그대로 편다. 메뉴 설정(bluesky.web.common.menu)이 바뀌면 여기도 따라 바뀐다. --%>
@template._layout.defaultLayout(
	ctx = ctx,
	content = @`
		<h1 class="sr-only">Bluesky</h1>
		<div class="mx-auto grid w-full max-w-6xl items-start gap-4 p-4 sm:grid-cols-2 xl:grid-cols-4" data-home-menu>
			@for(var item : TemplateUtil.getMenuList("main"))
				@if(item instanceof Menu m && m.isDisplay())
					!{var sub = TemplateUtil.getMenuList(m.getUrl().substring(1));}
					@template._components.card(title = m.getName(), cssClass = "", body = @`
						<ul class="menu w-full gap-1 p-0">
							@if(sub == null || sub.isEmpty())
								@template._components.sidebar.link(href = m.getUrl(), label = m.getName(), messageCode = m.getMessageCode())
							@else
								@template._components.navmenu(menu = m.getUrl().substring(1))
							@endif
						</ul>
					`)
				@endif
			@endfor
		</div>
	`
)
