@import io.github.luversof.boot.context.support.MessageUtil
@import java.time.ZoneId
@import java.util.List
@import java.util.Map
@import java.util.UUID
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockZoneUtil
@import net.luversof.web.gate.stock.dto.response.DividendResponse

@param List<DividendResponse> dividends
@param ZoneId zone
@param String rangeMode
@param String emptyKey
@param Map<UUID, String> stockNameById = null
@param Map<UUID, String> accountNameById = null

!{
	String zeroAmountTitle = MessageUtil.getMessage("stock.dividend.zero.amount.title");
}
<%-- 계좌 · 종목 상세의 배당 내역 표(2026-12-13 하나로). stockNameById: 주면 종목 열을 더한다(계좌 상세). accountNameById: 주면 계좌 열을 더한다(여러 계좌에 든 종목의 상세). --%>
<%-- 배당 내역 --%>
<div>
	<h2 class="section-title mb-2" data-page-section>${MessageUtil.getMessage("stock.page.dividend.title")}</h2>
	@if(dividends == null || dividends.isEmpty())
		<%-- 빈 기간에서 다음 행동을 준다 - 실측 2026-09-13: 목록 네 화면은 "전체 기간으로 보기" 를 띄우는데
		     상세 두 화면의 기간 안내 다섯 자리만 평문 상자라 막다른 길이었다(프리셋 '전체' 단추는 있었다). --%>
		@template._components.emptyState(message = MessageUtil.getMessage(emptyKey), boxed = true, padding = "py-6", action = !"all".equals(rangeMode) ? @`@template._components.ui.widenRangeButton()` : null)
	@else
		@template._components.ui.tableCard(label = MessageUtil.getMessage("stock.page.dividend.title"), cssClass = "", bodyClass = "p-0 gap-0", scrollClass = "overflow-x-auto table-head-sticky-xl", tableClass = "table data-table phone-tight w-full table-pin-rows pin-top-nav", sortable = true, head = @`
						<th scope="col" aria-sort="descending" data-sort-dir="desc">${MessageUtil.getMessage("common.label.date")}</th>
						@if(stockNameById != null)
							<th scope="col">${MessageUtil.getMessage("stock.account.detail.col.stock")}</th>
						@endif
						@if(accountNameById != null)
							<th scope="col">${MessageUtil.getMessage("common.label.account")}</th>
						@endif
						<th scope="col" class="text-right hidden sm:table-cell">${MessageUtil.getMessage("stock.item.detail.div.gross")}</th>
						<th scope="col" class="text-right hidden sm:table-cell">${MessageUtil.getMessage("stock.item.detail.div.tax")}</th>
						<th scope="col" class="text-right">${MessageUtil.getMessage("stock.item.detail.div.net")}</th>
		`, rows = @`
					@for(DividendResponse dividend : dividends)
						!{ boolean dividendTaxZero = dividend.tax() == null || dividend.tax().signum() == 0; }
						<tr>
							<td class="tabular-nums whitespace-nowrap date-whole">${dividend.payDate() != null ? StockZoneUtil.recordedDate(dividend.payDate(), zone).toString() : "-"}</td>
							@if(stockNameById != null)
								<td class="font-semibold"><a href="${StockDetailLinkUtil.item(dividend.stockItemId() != null ? dividend.stockItemId().toString() : "")}" class="link link-hover">${dividend.stockItemName() != null ? dividend.stockItemName() : stockNameById.getOrDefault(dividend.stockItemId(), "-")}</a></td>
							@endif
							@if(accountNameById != null)
								<td>${accountNameById.getOrDefault(dividend.accountId(), "-")}</td>
							@endif
							<td class="text-right amount-value hidden sm:table-cell opacity-70">${String.format("%,d", StockFormatUtil.displayWon(dividend.grossAmount()))}</td>
							<td class="text-right amount-value hidden sm:table-cell opacity-60 tooltip" data-tip="${dividendTaxZero ? zeroAmountTitle : null}" aria-label="${dividendTaxZero ? zeroAmountTitle : null}">${dividendTaxZero ? "-" : String.format("%,d", StockFormatUtil.displayWon(dividend.tax()))}</td>
							<td class="text-right font-semibold amount-value text-dividend">${String.format("%,d", StockFormatUtil.displayWon(dividend.netAmount()))}</td>
						</tr>
					@endfor
		`)
	@endif
</div>
