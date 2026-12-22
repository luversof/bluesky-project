@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param String titleKey = "stock.error.notfound.title"
@param String descKey = "stock.error.notfound.desc"

<%-- 주식 밖의 주소가 4xx 일 때(GatePageErrorResolver). 어느 메뉴인지 모르므로 첫 화면(메뉴 카드)으로 돌아갈 길을 준다. --%>
@template._layout.defaultLayout(
	title = MessageUtil.getMessage(titleKey),
	ctx = ctx,
	content = @`
		<div class="mx-auto w-full max-w-6xl p-4">
			@template._components.pageHeader(title = MessageUtil.getMessage(titleKey))
			@template._components.alert(message = MessageUtil.getMessage(descKey), cssClass = "")
			<a href="/" class="btn btn-sm btn-outline mt-4">${MessageUtil.getMessage("layout.error.home")}</a>
		</div>
	`
)
