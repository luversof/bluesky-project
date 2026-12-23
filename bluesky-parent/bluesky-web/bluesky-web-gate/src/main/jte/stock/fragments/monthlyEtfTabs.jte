@import io.github.luversof.boot.context.support.MessageUtil
<%-- 월배당 ETF 화면 탭(2026-12-23): 이번에 무엇을 살까 | 가진 것이 괜찮은가 | 등록된 종목 전부. --%>
@param String current = "list"
<nav aria-label="${MessageUtil.getMessage("stock.page.monthly.etf.title")}">
	<div class="tabs tabs-scroll tabs-box w-full bg-base-200/70 p-1">
		<a href="/stock/monthly-etf?view=contribution" aria-current="${"buy".equals(current) ? "page" : null}" class="${"buy".equals(current) ? "tab tab-lg flex-1 font-semibold tab-active !bg-primary !text-primary-content shadow-sm" : "tab tab-lg flex-1 text-base-content/60 hover:text-base-content"}" data-monthly-etf-tab="buy">${MessageUtil.getMessage("stock.monthly.etf.tab.buy")}</a>
		<a href="/stock/monthly-etf/check" aria-current="${"check".equals(current) ? "page" : null}" class="${"check".equals(current) ? "tab tab-lg flex-1 font-semibold tab-active !bg-primary !text-primary-content shadow-sm" : "tab tab-lg flex-1 text-base-content/60 hover:text-base-content"}" data-monthly-etf-tab="check">${MessageUtil.getMessage("stock.monthly.etf.tab.check")}</a>
		<a href="/stock/monthly-etf" aria-current="${"list".equals(current) ? "page" : null}" class="${"list".equals(current) ? "tab tab-lg flex-1 font-semibold tab-active !bg-primary !text-primary-content shadow-sm" : "tab tab-lg flex-1 text-base-content/60 hover:text-base-content"}" data-monthly-etf-tab="list">${MessageUtil.getMessage("stock.monthly.etf.tab.list")}</a>
	</div>
</nav>
