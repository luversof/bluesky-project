@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.page.analytics.title"),
	ctx = ctx,
	contentStock = @`
		<div class="space-y-6">
			@template._components.pageHeader(
				title = MessageUtil.getMessage("stock.page.analytics.title"),
				description = MessageUtil.getMessage("stock.page.analytics.desc"))

			<%-- 계좌별 카드 + 종목별 집계 테이블 (요약·비중 차트는 대시보드에서 제공) --%>
			<div hx-get="/stock/htmx/asset-status" hx-trigger="load" hx-swap="innerHTML">
				<div class="flex justify-center p-10">
					@template._components.ui.spinner()
				</div>
			</div>

		</div>
	`
)