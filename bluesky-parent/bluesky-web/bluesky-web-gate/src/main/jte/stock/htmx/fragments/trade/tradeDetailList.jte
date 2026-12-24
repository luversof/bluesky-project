@import net.luversof.web.gate.stock.util.StockFormatUtil
@import java.util.List
@import java.util.Map
@import java.util.UUID
@import java.math.BigDecimal
@import java.time.format.DateTimeFormatter
@import java.text.DecimalFormat
@import net.luversof.web.gate.stock.dto.response.TradeResponse
@import net.luversof.web.gate.stock.constant.TradeType
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import java.time.ZoneId
@import java.util.function.Function
@import net.luversof.web.gate.stock.util.StockZoneUtil

@param List<TradeResponse> tradeList
<%-- 날짜 칸에 쓸 존. 이 화면의 기간 표시·필터와 같은 존이어야 한다(부모가 요청 타임존으로 푼 값). --%>
@param ZoneId zone
@param int totalItems
@param Map<UUID, String> accountNames
@param String sort
@param BigDecimal totalFee
@param BigDecimal totalTax
@param BigDecimal totalRealizedProfit
@param DecimalFormat decimalFormat
@param Function<Object, String> countMessage
@param String accountLabel
@param String stockLabel
@param String realizedProfitLabel
@param String feeLabel
@param String tradingTaxLabel
@param String buyLabel
<%-- 빈 기간일 때 '기간 넓히기' 를 띄울지. 부모 화면이 '전체' 인지 알고 있다. --%>
@param boolean widenRangeAction = false
@param String sellLabel

!{
	String sortField = sort != null && !sort.isEmpty() ? sort.split(",")[0] : "tradeDate";
	String sortDir = sort != null && !sort.isEmpty() ? (sort.contains(",") ? sort.split(",")[1] : "") : "desc";
	DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
	String detailListLabel = MessageUtil.getMessage("stock.trade.label.detail.list");
	// 0 원과 "해당 없음" 을 숫자 0 으로 적으면 잰 값처럼 읽힌다. 같은 화면의 기간 쪼갬 표와 연도별 세금 · 비용 표는
	// 이미 "-" 와 까닭을 단다 - 실측 2026-09-13: 이 표만 매매 258 건 중 거래세 228 행 · 수수료 51 행이 "0" 이었고,
	// 매수 203 행의 실현 손익 칸은 아예 빈 칸이라 낭독기에 아무것도 남지 않았다.
	String zeroAmountTitle = MessageUtil.getMessage("common.amount.zero.title");
	String buyNoRealizedTitle = MessageUtil.getMessage("stock.trade.realized.buy.none");
	String noDataTitle = MessageUtil.getMessage("common.message.no.data");
	String dateLabel = MessageUtil.getMessage("common.label.date");
	String typeLabel = MessageUtil.getMessage("common.label.type");
	String unitPriceLabel = MessageUtil.getMessage("stock.trade.column.unit.price");
	String quantityLabel = MessageUtil.getMessage("common.label.quantity");
	// 머리글은 짧게(영어 "Qty") - 영어 1280px 에서 표가 상자보다 16px 넓어 가로 스크롤이 생겼다(2026-10-02). 낭독기 · 툴팁에는 원래 이름.
	String quantityShortLabel = MessageUtil.getMessage("stock.trade.col.quantity.short");
	String amountLabel = MessageUtil.getMessage("common.label.amount");
	String noTradeDataLabel = MessageUtil.getMessage("stock.trade.message.no.data");
	String totalLabelText = MessageUtil.getMessage("common.label.total");
	Function<TradeType, String> tradeTypeLabel = type -> type == TradeType.BUY ? buyLabel : sellLabel;
}

	<%-- Collapsible Detail List --%>
	<details id="tradeDetailSection" class="mb-4" data-persist-open="tradeDetail" data-page-section="${detailListLabel}">
		<summary class="cursor-pointer select-none flex items-center gap-2 font-semibold text-sm p-3 bg-base-200 rounded-box hover:bg-base-300 transition-colors">
			<svg xmlns="http://www.w3.org/2000/svg" class="h-4 w-4 transition-transform detail-arrow" viewBox="0 0 20 20" fill="currentColor">
				<path fill-rule="evenodd" d="M7.293 14.707a1 1 0 010-1.414L10.586 10 7.293 6.707a1 1 0 011.414-1.414l4 4a1 1 0 010 1.414l-4 4a1 1 0 01-1.414 0z" clip-rule="evenodd"/>
			</svg>
			${detailListLabel} (${countMessage.apply(totalItems)})
		</summary>

		<%-- 표 기준 B3(2026-11-10): 표는 카드 안에 둔다 - 공용 tableCard. id 는 htmx 가 목록을 갈아 끼우는 자리라 그대로. --%>
		@template._components.ui.tableCard(id = "tradeListContainer", label = detailListLabel, cssClass = "relative mt-2", bodyClass = "p-0 gap-0", scrollClass = "flex-1 min-h-0 overflow-x-auto table-head-sticky-xl", tableClass = "table data-table phone-tight w-full table-pin-rows pin-top-nav print-dense", head = @`
						@template.stock.htmx.fragments.components.sortHeader(field = "tradeDate", label = dateLabel, cellClass = "cursor-pointer hover:bg-base-300", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/trade/list", fragmentId = "tradeListFragment", formId = "tradeSearchForm")
						<th scope="col" class="hidden sm:table-cell">${typeLabel}</th>
						@template.stock.htmx.fragments.components.sortHeader(field = "stockItemName", label = stockLabel, cellClass = "cursor-pointer hover:bg-base-300 max-sm:min-w-30", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/trade/list", fragmentId = "tradeListFragment", formId = "tradeSearchForm")
						<%-- 수수료·거래세 열은 lg(1024px)에서 폈는데, 그 폭에서 사이드바(224px)가 함께 나타나 본문 열이 991px -> 768px 로 줄어든다.
						     실측 2026-09-10: 1023px 은 8열 · 표 991px · 넘침 0 인데 1024px 은 10열 · 표 1,033px · 컨테이너 768px 로 넘침 265px 이 됐다
						     (1100px 189 · 1200px 89 · 1280px 9 · 1300px 0). 넓혔는데 더 나빠지는 구간이라 실제로 들어가는 폭에서 편다. --%>
						<th scope="col" class="hidden sm:table-cell">${accountLabel}</th>
						<th scope="col" class="text-right hidden sm:table-cell">${unitPriceLabel}</th>
						<th scope="col" class="text-right hidden sm:table-cell" aria-label="${quantityLabel}"><abbr data-tip="${quantityLabel}" class="no-underline tooltip">${quantityShortLabel}</abbr></th>
						@template.stock.htmx.fragments.components.sortHeader(field = "amount", label = amountLabel, cellClass = "text-right cursor-pointer hover:bg-base-300", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/trade/list", fragmentId = "tradeListFragment", formId = "tradeSearchForm")
						@template.stock.htmx.fragments.components.sortHeader(field = "fee", label = feeLabel, cellClass = "text-right cursor-pointer hover:bg-base-300 hidden min-[1300px]:table-cell print:table-cell", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/trade/list", fragmentId = "tradeListFragment", formId = "tradeSearchForm")
						<th scope="col" class="text-right hidden min-[1300px]:table-cell print:table-cell">${tradingTaxLabel}</th>
						@template.stock.htmx.fragments.components.sortHeader(field = "realizedProfit", label = realizedProfitLabel, cellClass = "text-right cursor-pointer hover:bg-base-300", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/trade/list", fragmentId = "tradeListFragment", formId = "tradeSearchForm")
		`, rows = @`
					@for(TradeResponse trade : tradeList)
					<tr>
						<td class="whitespace-nowrap date-whole">${trade.tradeDate() != null ? dateFormatter.format(StockZoneUtil.recordedDate(trade.tradeDate(), zone)) : ""}<div class="sm:hidden print:hidden"><span class="${trade.type() == TradeType.BUY ? "badge badge-error badge-outline badge-sm" : "badge badge-info badge-outline badge-sm"}">${tradeTypeLabel.apply(trade.type())}</span></div></td>
						<td class="hidden sm:table-cell">
							<span class="${trade.type() == TradeType.BUY ? "badge badge-error badge-outline badge-sm" : "badge badge-info badge-outline badge-sm"}">
								${tradeTypeLabel.apply(trade.type())}
							</span>
						</td>
						<%-- 휴대폰에서는 구분은 날짜 아래, 단가 · 수량은 이름 아래에 적는다 - 이름이 한 줄로 묶여 금액부터 화면 밖이었다. --%><td class="font-semibold sm:whitespace-nowrap lg:max-xl:whitespace-normal print:whitespace-normal"><a href="${StockDetailLinkUtil.item(trade.stockItemId() != null ? trade.stockItemId().toString() : "")}" class="link link-hover">${trade.stockItemName()}</a><div class="text-xs font-normal text-base-content/60 sm:hidden print:hidden"><span class="whitespace-nowrap">${quantityLabel} <span class="amount-value">${decimalFormat.format(trade.quantity())}</span></span> <span class="whitespace-nowrap">${unitPriceLabel} <span class="amount-value">${trade.price() != null ? decimalFormat.format(trade.price()) : "0"}</span></span></div></td>
						<td class="whitespace-nowrap lg:max-xl:whitespace-normal hidden sm:table-cell"><a href="${StockDetailLinkUtil.account(trade.accountId() != null ? trade.accountId().toString() : "")}" class="link link-hover">${accountNames != null ? accountNames.getOrDefault(trade.accountId(), "") : ""}</a></td>
						<td class="text-right amount-value hidden sm:table-cell">${trade.price() != null ? decimalFormat.format(trade.price()) : "0"}</td>
						<td class="text-right amount-value hidden sm:table-cell">${decimalFormat.format(trade.quantity())}</td>
						<td class="text-right amount-value">${trade.amount() != null ? decimalFormat.format(trade.amount()) : "0"}</td>
						<td class="text-right text-xs text-base-content/60 amount-value hidden min-[1300px]:table-cell print:table-cell">@if(trade.fee() == null || trade.fee().signum() == 0)<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@else${decimalFormat.format(trade.fee())}@endif</td>
						<td class="text-right text-xs text-base-content/60 amount-value hidden min-[1300px]:table-cell print:table-cell">@if(trade.tax() == null || trade.tax().signum() == 0)<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@else${decimalFormat.format(trade.tax())}@endif</td>
						<td class="text-right font-semibold amount-value ${StockFormatUtil.amountTone(trade.realizedProfit())}">
							<%-- 손익은 부호가 뜻을 바꾼다 - 실측 2026-09-12: 이 열의 55 값 중 음수 6 개만 "-" 를 달고 양수 49 개는
								 맨 숫자였다. 색만으로 방향을 말하면 고대비 모드(실측: 손익 색이 모두 검정 한 가지로 합쳐짐)와
								 색을 구분하기 어려운 눈에는 뜻이 사라진다. 다른 화면은 StockFormatUtil.signedWon 으로 이미 부호를 붙인다. --%>
							@if(trade.realizedProfit() != null && trade.type() == TradeType.SELL)${StockFormatUtil.signedWon(StockFormatUtil.displayWon(trade.realizedProfit()))}@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${trade.type() == TradeType.BUY ? buyNoRealizedTitle : noDataTitle}">-</span><span class="sr-only">${trade.type() == TradeType.BUY ? buyNoRealizedTitle : noDataTitle}</span>@endif
						</td>
					</tr>
					@endfor
					@if(tradeList == null || tradeList.isEmpty())
					@template._components.emptyState(message = noTradeDataLabel, action = widenRangeAction ? @`@template._components.ui.widenRangeButton()` : null, colspan = 10, padding = "py-10")
					@endif
		`, foot = @`
						<tr class="font-semibold bg-base-200">
							<%-- 합계 라벨의 colspan 은 고정인데 그 범위 안의 계좌 열은 sm 미만에서 숨는다. 그대로 두면 합계 줄이 헤더보다
						     한 칸 넓어져 값이 다른 열 밑에 붙는다 - 실측 2026-09-11 375px: 헤더 보임 7 칸인데 합계 줄은 8 칸.
						     숨는 열은 colspan 밖으로 빼고 헤더와 같은 클래스를 단 빈 칸으로 둔다. --%>
							<th scope="row" colspan="2" class="text-right pr-4">${totalLabelText}</th>
							<td class="hidden sm:table-cell"></td>
							<td class="hidden sm:table-cell"></td>
							<td colspan="2" class="hidden sm:table-cell"></td>
							<td class="text-right amount-value"></td>
							<td class="text-right amount-value hidden min-[1300px]:table-cell print:table-cell">${totalFee != null ? decimalFormat.format(totalFee) : "0"}</td>
							<td class="text-right amount-value hidden min-[1300px]:table-cell print:table-cell">${totalTax != null ? decimalFormat.format(totalTax) : "0"}</td>
							<td class="text-right amount-value ${StockFormatUtil.amountTone(totalRealizedProfit)}">
								${totalRealizedProfit != null ? StockFormatUtil.signedWon(StockFormatUtil.displayWon(totalRealizedProfit)) : "0"}
							</td>
						</tr>
		`)
	</details>
