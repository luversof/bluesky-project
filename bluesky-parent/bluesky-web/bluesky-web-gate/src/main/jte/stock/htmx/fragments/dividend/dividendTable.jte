@import java.util.List
@import java.math.BigDecimal
@import java.text.DecimalFormat
@import java.time.format.DateTimeFormatter
@import net.luversof.web.gate.stock.dto.response.DividendView
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.time.Instant
@import java.time.ZoneId
@import java.util.function.Function
@import net.luversof.web.gate.stock.util.StockZoneUtil

@param List<DividendView> dividendList
<%-- 날짜 칸에 쓸 존. 이 화면의 기간 표시·필터와 같은 존이어야 한다(부모가 요청 타임존으로 푼 값). --%>
@param ZoneId zone
@param String sort
@param DecimalFormat decimalFormat
@param Function<BigDecimal, String> percentFormat
@param String detailSummaryLabel
@param BigDecimal totalGrossAmount
@param BigDecimal totalNetAmount
@param BigDecimal totalTax
@param BigDecimal totalTaxableAmount
@param String accountLabel
@param String stockNameLabel
@param String grossAmountLabel
@param String netAmountLabel
@param String taxLabel
@param String taxableAmountLabel
@param String totalLabel
<%-- 빈 기간일 때 '기간 넓히기' 를 띄울지. 부모 화면이 '전체' 인지 알고 있다. --%>
@param boolean widenRangeAction = false

!{
	String zeroAmountTitle = MessageUtil.getMessage("stock.dividend.zero.amount.title");
	// 합계 줄에서 합계가 성립하지 않는 열(수량·기준 가격·기준일 원금·수익률)의 "-".
	// 이 행에는 다른 까닭이 없어 낭독기가 하이픈 네 번만 듣게 된다.
	String noTotalTitle = MessageUtil.getMessage("common.total.none");
	String sortField = sort != null && !sort.isEmpty() ? sort.split(",")[0] : "payDate";
	String sortDir = sort != null && !sort.isEmpty() ? (sort.contains(",") ? sort.split(",")[1] : "") : "desc";
	DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
	// 기준 가격·기준일 원금이 비는 줄이 왜 비었는지 그 자리에서 말한다. 실측 2026-09-11(전체 기간 202건 중 5건):
	// 한 종목 2건은 매매 기록 자체가 없고, 한 종목·한 종목·한 종목 3건은 결산배당인데 배당 기준일이 기록돼 있지 않아
	// 지급일로 되짚는다 - 그 사이에 팔았으니 그 날 보유가 0 이다(api 의 원장 점검도 같은 이유로 이 3건을 지적하지 않는다).
	// 이 줄들은 수익률 분자·분모에서 함께 빠진다. 수익률 칸의 근거(stock.dividend.yield.basis.excluded)와 짝이다.
	// 근거는 "항상 보이는" 수익률 칸 한 곳에만 단다. 세 칸에 달았더니 행 하나가 1,146B 가 되어
	// 행당 1KB 상한(DividendTableCompactOutputTest)을 넘었다 - 실측 2026-09-11. 기준 가격·기준일 원금 칸은
	// xl 이상에서만 보이고 그때도 이 칸이 바로 옆이다.
	Function<DividendView, String> basisMissingTitle = item -> {
		if (item.principalCost() != null) {
			return null;
		}
		Instant basisInstant = item.recordDate() != null ? item.recordDate() : item.payDate();
		if (basisInstant == null) {
			return null;
		}
		String basisDay = dateFormatter.format(basisInstant.atZone(zone));
		String note = StockViewSupport.msg("stock.dividend.basis.missing", basisDay);
		// "기준일이 따로 적혀 있지 않다" 는 비어 있는 경우만이 아니다 - 실측 2026-09-11: 이 5건은 모두 기준일이
		// 지급일과 같은 날로 적혀 있었다. api 의 원장 점검도 같은 기준(hasOwnRecordDate: 기준일이 있고 지급일과 다를 것)으로
		// 이 줄들을 지적하지 않는다. 그래서 같은 날이면 "지급일로 되짚었다" 고 밝힌다.
		boolean ownRecordDate = item.recordDate() != null && item.payDate() != null
			&& !dateFormatter.format(StockZoneUtil.recordedDate(item.recordDate(), zone)).equals(dateFormatter.format(StockZoneUtil.recordedDate(item.payDate(), zone)));
		return ownRecordDate ? note : note + " " + MessageUtil.getMessage("stock.dividend.basis.missing.paydate");
	};
	String dateLabel = MessageUtil.getMessage("common.label.date");
	String quantityLabel = MessageUtil.getMessage("common.label.quantity");
	String referencePriceLabel = MessageUtil.getMessage("stock.column.reference.price");
	String basisCostLabel = MessageUtil.getMessage("stock.dividend.yield.column.basis.cost");
	String yieldOnBasisCostLabel = MessageUtil.getMessage("stock.dividend.yield.column.yield.on.basis.cost");
	String noDividendHistoryLabel = MessageUtil.getMessage("stock.dividend.message.no.period.history");
}

	<%-- Collapsible Detail List --%>
	<details id="detailSection" class="mb-4" data-persist-open="dividendDetail" data-page-section="${detailSummaryLabel}">
		<summary class="cursor-pointer select-none flex items-center gap-2 font-semibold text-sm p-3 bg-base-200 rounded-box hover:bg-base-300 transition-colors">
			<svg xmlns="http://www.w3.org/2000/svg" class="h-4 w-4 transition-transform detail-arrow" viewBox="0 0 20 20" fill="currentColor">
				<path fill-rule="evenodd" d="M7.293 14.707a1 1 0 010-1.414L10.586 10 7.293 6.707a1 1 0 011.414-1.414l4 4a1 1 0 010 1.414l-4 4a1 1 0 01-1.414 0z" clip-rule="evenodd"/>
			</svg>
			${detailSummaryLabel}
		</summary>

		<%-- 표 기준 B3(2026-11-10): 표는 카드 안에 둔다 - 공용 tableCard. id 는 htmx 가 목록을 갈아 끼우는 자리라 그대로. --%>
		<%-- 정렬 머리는 <th> 에 hx-get 만 있어 마우스 전용이었다(실측 2026-09-09: 포커스 불가). tabindex 로 닿게 하고(Enter/Space 는 common.ts),
		     정렬 상태는 ▲▼ 글자 외에 aria-sort 로도 알린다. --%>
		<%-- 1280px 대는 숫자 머리글이 값보다 넓게 자리를 잡아 종목 · 계좌 이름이 두세 줄로 접혔다 - 177줄에 한국어 1,300px, 영어 2,900px(2026-12-23).
		     머리글을 접어 그 폭을 이름에 준다(table-tight-heads). --%>
		@template._components.ui.tableCard(id = "dividendListContainer", label = detailSummaryLabel, cssClass = "relative mt-2", bodyClass = "p-0 gap-0", scrollClass = "flex-1 min-h-0 overflow-x-auto table-head-sticky-xl", tableClass = "table data-table phone-tight w-full table-pin-rows pin-top-nav print-dense print-tight table-tight-heads", head = @`
						@template.stock.htmx.fragments.components.sortHeader(field = "payDate", label = dateLabel, cellClass = "cursor-pointer hover:bg-base-300", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/dividend/list", fragmentId = "dividendListFragment", formId = "dividendSearchForm")
						@template.stock.htmx.fragments.components.sortHeader(field = "stockItemName", label = stockNameLabel, cellClass = "cursor-pointer hover:bg-base-300 max-sm:min-w-30", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/dividend/list", fragmentId = "dividendListFragment", formId = "dividendSearchForm")
						@template.stock.htmx.fragments.components.sortHeader(field = "accountName", label = accountLabel, cellClass = "cursor-pointer hover:bg-base-300 hidden sm:table-cell", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/dividend/list", fragmentId = "dividendListFragment", formId = "dividendSearchForm")
						@template.stock.htmx.fragments.components.sortHeader(field = "grossAmount", label = grossAmountLabel, cellClass = "text-right cursor-pointer hover:bg-base-300 hidden sm:table-cell", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/dividend/list", fragmentId = "dividendListFragment", formId = "dividendSearchForm")
						@template.stock.htmx.fragments.components.sortHeader(field = "tax", label = taxLabel, cellClass = "text-right cursor-pointer hover:bg-base-300 hidden lg:table-cell print:table-cell", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/dividend/list", fragmentId = "dividendListFragment", formId = "dividendSearchForm")
						@template.stock.htmx.fragments.components.sortHeader(field = "netAmount", label = netAmountLabel, cellClass = "text-right cursor-pointer hover:bg-base-300", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/dividend/list", fragmentId = "dividendListFragment", formId = "dividendSearchForm")
						<th scope="col" class="text-right hidden md:table-cell">${quantityLabel}</th>
						<th scope="col" class="text-right hidden xl:table-cell print:table-cell">${referencePriceLabel}</th>
						<th scope="col" class="text-right hidden xl:table-cell print:table-cell">${basisCostLabel}</th>
						<th scope="col" class="text-right">${yieldOnBasisCostLabel}</th>
						@template.stock.htmx.fragments.components.sortHeader(field = "taxableAmount", label = taxableAmountLabel, cellClass = "text-right cursor-pointer hover:bg-base-300", sortField = sortField, sortDir = sortDir, contentUrl = "/stock/htmx/dividend/list", fragmentId = "dividendListFragment", formId = "dividendSearchForm")
		`, rows = @`
					@for(DividendView item : dividendList)
					<tr>
						<td class="whitespace-nowrap date-whole">${item.payDate() != null ? dateFormatter.format(StockZoneUtil.recordedDate(item.payDate(), zone)) : ""}</td>
						<td class="font-semibold"><a href="${StockDetailLinkUtil.item(item.stockItemId() != null ? item.stockItemId().toString() : "")}" class="link link-hover">${item.stockItemName()}</a></td>
						<td class="hidden sm:table-cell xl:whitespace-nowrap"><a href="${StockDetailLinkUtil.account(item.accountId() != null ? item.accountId().toString() : "")}" class="link link-hover">${item.accountName()}</a></td>
						<td class="text-right amount-value hidden sm:table-cell">${item.grossAmount() != null ? decimalFormat.format(item.grossAmount()) : "0"}</td>
						<%-- 이 표에서 "-" 는 두 뜻으로 읽힌다 - 0 원(세금 147 · 과세금액 119 줄)과 값 없음(기준 가격 등 5 줄, 까닭 tooltip 있음).
						     0 을 그대로 적으면 표가 0 으로 도배되므로(2026-09-08 결정) 기호는 두고 0 쪽에만 까닭을 붙인다. --%>
						<td class="text-right hidden lg:table-cell print:table-cell amount-value tooltip" data-tip="${item.tax() != null && item.tax().signum() == 0 ? zeroAmountTitle : null}" aria-label="${item.tax() != null && item.tax().signum() == 0 ? zeroAmountTitle : null}">${item.tax() != null && item.tax().signum() != 0 ? decimalFormat.format(item.tax()) : "-"}</td>
						<td class="text-right text-dividend font-semibold amount-value">${item.netAmount() != null ? decimalFormat.format(item.netAmount()) : "0"}</td>
						<td class="text-right hidden md:table-cell amount-value">${item.quantity() != null ? decimalFormat.format(item.quantity()) : "-"}</td>
						<td class="text-right hidden xl:table-cell print:table-cell amount-value">${item.referencePrice() != null ? decimalFormat.format(item.referencePrice()) : "-"}</td>
						<td class="text-right hidden xl:table-cell print:table-cell amount-value">${item.principalCost() != null ? decimalFormat.format(item.principalCost()) : "-"}</td>
						<td class="text-right text-dividend font-medium tooltip" data-tip="${basisMissingTitle.apply(item)}">${percentFormat.apply(item.yieldOnCostPct())}@if(basisMissingTitle.apply(item) != null)<span class="sr-only">${basisMissingTitle.apply(item)}</span>@endif</td>
						<td class="text-right amount-value tooltip" data-tip="${item.taxableAmount() != null && item.taxableAmount().signum() == 0 ? zeroAmountTitle : null}" aria-label="${item.taxableAmount() != null && item.taxableAmount().signum() == 0 ? zeroAmountTitle : null}">${item.taxableAmount() != null && item.taxableAmount().signum() != 0 ? decimalFormat.format(item.taxableAmount()) : "-"}</td>
					</tr>
					@endfor
					@if(dividendList == null || dividendList.isEmpty())
					@template._components.emptyState(message = noDividendHistoryLabel, action = widenRangeAction ? @`@template._components.ui.widenRangeButton()` : null, colspan = 11, padding = "py-10")
					@endif
		`, foot = @`
						<tr class="font-semibold bg-base-200">
							<%-- 합계 라벨의 colspan 은 고정인데 그 범위 안의 계좌 열은 sm 미만에서 숨는다. 그대로 두면 합계 줄이 헤더보다
						     한 칸 넓어져 값이 다른 열 밑에 붙는다 - 실측 2026-09-11 375px: 헤더 보임 6 칸인데 합계 줄은 7 칸.
						     숨는 열은 colspan 밖으로 빼고 헤더와 같은 클래스를 단 빈 칸으로 둔다. --%>
							<th scope="row" colspan="2" class="text-center sm:text-right sm:pr-4">${totalLabel}</th>
							<td class="hidden sm:table-cell"></td>
							<td class="text-right amount-value hidden sm:table-cell">${totalGrossAmount != null ? decimalFormat.format(totalGrossAmount) : "0"}</td>
							<td class="text-right hidden lg:table-cell print:table-cell amount-value">@if(totalTax == null || totalTax.signum() == 0)<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@else${decimalFormat.format(totalTax)}@endif</td>
							<td class="text-right text-dividend amount-value">${totalNetAmount != null ? decimalFormat.format(totalNetAmount) : "0"}</td>
							<td class="text-right hidden md:table-cell" aria-label="${noTotalTitle}"><span class="tooltip" aria-hidden="true" data-tip="${noTotalTitle}">-</span></td>
							<td class="text-right hidden xl:table-cell print:table-cell" aria-label="${noTotalTitle}"><span class="tooltip" aria-hidden="true" data-tip="${noTotalTitle}">-</span></td>
							<td class="text-right hidden xl:table-cell print:table-cell" aria-label="${noTotalTitle}"><span class="tooltip" aria-hidden="true" data-tip="${noTotalTitle}">-</span></td>
							<td class="text-right" aria-label="${noTotalTitle}"><span class="tooltip" aria-hidden="true" data-tip="${noTotalTitle}">-</span></td>
							<td class="text-right amount-value">@if(totalTaxableAmount == null || totalTaxableAmount.signum() == 0)<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@else${decimalFormat.format(totalTaxableAmount)}@endif</td>
						</tr>
		`)
	</details>
