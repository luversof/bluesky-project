@import io.github.luversof.boot.context.support.MessageUtil
<%-- 배당 화면 탭(2026-11-28): 배당 내역 조회 | 종소세 신고. 종소세 신고는 귀속연도 단위라 기간 · 필터와 무관해 따로 둔다(사용자 요청). --%>
@param String current = "history"
<nav aria-label="${MessageUtil.getMessage("stock.page.dividend.title")}">
	<div class="tabs tabs-box w-full bg-base-200/70 p-1">
		@template._components.ui.pageTab(href = "/stock/dividend", label = MessageUtil.getMessage("stock.page.dividend.tab.history"), current = "history".equals(current))
		@template._components.ui.pageTab(href = "/stock/dividend/tax", label = MessageUtil.getMessage("stock.page.dividend.tab.tax"), current = "tax".equals(current))
	</div>
</nav>
