@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.page.trade.title"),
	ctx = ctx,
	contentStock = @`
		<div class="space-y-6" data-sync-url="/stock/htmx/trade/list">
			@template._components.pageHeader(title = MessageUtil.getMessage("stock.page.trade.title"))

			<div style="min-height:200px;" data-params-from-query="true" hx-get="/stock/htmx/trade/list" hx-trigger="load" hx-target="this" hx-swap="outerHTML" hx-include="#globalDateRangeInputs input">
				@template._components.ui.spinner()
			</div>
		</div>
	`
)