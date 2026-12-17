@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

@template._layout.stockLayout(
		pageTitle = MessageUtil.getMessage("layout.menu.stock.dashboard"),
		dashboard = true,
		ctx = ctx,
		contentStock = @`
				<%-- 다른 주식 화면과 달리 보이는 제목이 없어 h1 이 하나도 없었다(실측).
					 화면에는 영향 없이 낭독기에서 화면 이름을 알 수 있도록 숨김 제목을 둔다. --%>
				<h1 class="sr-only">${MessageUtil.getMessage("layout.menu.stock.dashboard")}</h1>
				@template.stock.htmx.dashboardContent()
		`
)