@import io.github.luversof.boot.context.support.MessageUtil
<%-- 주식 비교 화면 탭(2026-12-24): 내가 산 것이 괜찮은가 | 어느 것이 더 나은가. --%>
@param String current = "compare"
<nav aria-label="${MessageUtil.getMessage("stock.indexComparison.title")}">
	<div class="tabs tabs-scroll tabs-box w-full bg-base-200/70 p-1">
		@template._components.ui.pageTab(href = "/stock/index-comparison/check", label = MessageUtil.getMessage("stock.etf.check.title"), current = "check".equals(current))
		@template._components.ui.pageTab(href = "/stock/index-comparison", label = MessageUtil.getMessage("stock.indexComparison.tab.compare"), current = "compare".equals(current))
	</div>
</nav>
