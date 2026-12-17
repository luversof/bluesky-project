@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.page.asset.growth.title"),
	ctx = ctx,
	contentStock = @`
		<div class="space-y-6" data-sync-url="/stock/htmx/asset-growth/view">
			@template._components.pageHeader(title = MessageUtil.getMessage("stock.page.asset.growth.title"))
			<div class="mb-8">
				<div data-params-from-query="true" hx-get="/stock/htmx/asset-growth/view" hx-trigger="load" hx-swap="outerHTML" hx-include="#globalDateRangeInputs input">
					<div class="flex justify-center p-10">
						@template._components.ui.spinner()
					</div>
				</div>
			</div>
		</div>
	`
)
