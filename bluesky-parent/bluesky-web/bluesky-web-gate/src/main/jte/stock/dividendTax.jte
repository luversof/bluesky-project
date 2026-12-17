@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext
<%-- 배당 화면 "종소세 신고" 탭(2026-11-28). 배당 내역 조회와 따로 본다 - 귀속연도 단위라 기간 · 필터를 쓰지 않는다. --%>
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param net.luversof.web.gate.stock.service.DividendTaxReportSupport.View taxReport = null
@param String taxInputResult = ""

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.page.dividend.tab.tax"),
	ctx = ctx,
	contentStock = @`
		<div class="space-y-6">
			@template._components.pageHeader(title = MessageUtil.getMessage("stock.page.dividend.title"))
			@template.stock.fragments.dividendTabs(current = "tax")
			@template.stock.fragments.dividendTaxReport(view = taxReport, inputResult = taxInputResult)
		</div>
	`
)
