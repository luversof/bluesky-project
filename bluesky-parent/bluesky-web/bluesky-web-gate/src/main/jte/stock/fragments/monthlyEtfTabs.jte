@import io.github.luversof.boot.context.support.MessageUtil
<%-- 월배당 ETF 화면 탭(2026-12-23): 이번에 무엇을 살까 | 등록된 종목 전부. --%>
@param String current = "list"
<nav aria-label="${MessageUtil.getMessage("stock.page.monthly.etf.title")}">
	<div class="tabs tabs-scroll tabs-box w-full bg-base-200/70 p-1">
		@template._components.ui.pageTab(href = "/stock/monthly-etf?view=contribution", label = MessageUtil.getMessage("stock.monthly.etf.tab.buy"), current = "buy".equals(current))
		@template._components.ui.pageTab(href = "/stock/monthly-etf", label = MessageUtil.getMessage("stock.monthly.etf.tab.list"), current = "list".equals(current))
	</div>
</nav>
