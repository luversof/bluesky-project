@import java.util.List
@import java.math.BigDecimal
@import java.time.ZoneId
@import java.time.format.DateTimeFormatter
@import java.text.DecimalFormat
@import java.util.Map
@import java.util.UUID
@import net.luversof.web.gate.stock.dto.response.TradeResponse
@import net.luversof.web.gate.stock.constant.TradeType
@import net.luversof.web.common.menu.domain.Pagination
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.util.function.Function
@import net.luversof.web.gate.stock.util.StockZoneUtil

@param List<TradeResponse> trades
<%-- 날짜 칸에 쓸 존. 이 화면(자산성장)의 기간 표시와 같은 존이어야 한다. --%>
@param ZoneId zone
@param int totalItems
@param int totalPages
@param int pageSize
@param String from = ""
@param String to = ""
@param BigDecimal totalBuy
@param BigDecimal totalSell
@param BigDecimal totalRealizedProfit
@param BigDecimal totalFee = BigDecimal.ZERO
@param BigDecimal totalTax = BigDecimal.ZERO
@param long totalSellCount = -1L
<%-- 계좌명이 없으면 같은 날 같은 값의 다른 계좌 거래가 화면에서 완전히 같은 줄이 된다.
     실측 2026-09-10: 258행 중 2쌍이 연금 계좌/연금 계좌 로 갈리는 별개 거래인데 구분할 길이 없었다.
     매매 화면의 같은 표(tradeDetailList)는 계좌 열을 갖고 있어 둘이 어긋나 있었다. --%>
@param Map<UUID, String> accountNames = Map.of()
@param String tradePeriod
@param Pagination pagination = null
@param String tradeHistoryFilterQuery = ""

!{
DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(zone);
DecimalFormat df = StockFormatUtil.wonFormat();
// 이 표는 매매 화면의 tradeDetailList 와 같은 표인데 두 규칙이 이쪽만 빠져 있었다 -
// 실측 2026-09-13(258 행): 거래세 228 행 · 수수료 51 행이 "0", 매수 203 행의 실현 손익은 빈 칸,
// 그리고 실현 손익 55 개 중 부호가 붙은 것은 음수 6 개뿐이고 양수 49 개는 맨 숫자였다.
String zeroAmountTitle = MessageUtil.getMessage("common.amount.zero.title");
String buyNoRealizedTitle = MessageUtil.getMessage("stock.trade.realized.buy.none");
String noDataTitle = MessageUtil.getMessage("common.message.no.data");
String safeFrom = from != null ? from : "";
String safeTo = to != null ? to : "";
String safeFilterQuery = tradeHistoryFilterQuery != null ? tradeHistoryFilterQuery : "";
// 이 카드의 금액(실현손익)은 기간 전체다. 건수도 같은 범위여야 한다 - 예전에는 현재 페이지의 행만 세어
// 자산성장 화면이 "실현손익 +N · 매도 0건(페이지 기준)" 을 보여줬다(실측 2026-09-10).
// 1페이지가 최근 매수로만 차 있으면 0 이 나온다. 매매 화면은 같은 카드를 "매도 55건" 으로 보여준다.
// 호출부가 기간 건수를 주지 않으면(-1) 예전처럼 페이지 기준으로 떨어진다.
long pageSellCount = trades != null ? trades.stream().filter(t -> t.type() == TradeType.SELL).count() : 0L;
boolean sellCountIsPeriod = totalSellCount >= 0;
long sellCount = sellCountIsPeriod ? totalSellCount : pageSellCount;

Function<Object, String> countMessage = value -> StockViewSupport.msg("common.count", value);
String historyTitle = MessageUtil.getMessage("stock.page.trade.title");
String noTradeInPeriodLabel = MessageUtil.getMessage("stock.trade.message.no.period.data");
String buyLabel = MessageUtil.getMessage("stock.trade.label.buy");
String sellLabel = MessageUtil.getMessage("stock.trade.label.sell");
String realizedProfitLabel = MessageUtil.getMessage("stock.trade.label.realized.profit");
String feeLabel = MessageUtil.getMessage("stock.trade.label.fee");
String tradingTaxLabel = MessageUtil.getMessage("stock.trade.label.trading.tax");
String dateLabel = MessageUtil.getMessage("common.label.date");
String stockLabel = MessageUtil.getMessage("common.label.stock");
String accountLabel = MessageUtil.getMessage("common.label.account");
String typeLabel = MessageUtil.getMessage("common.label.type");
String unitPriceLabel = MessageUtil.getMessage("stock.trade.column.unit.price");
String quantityLabel = MessageUtil.getMessage("common.label.quantity");
// 머리글은 짧게(영어 "Qty") - 자산 성장 매매 내역 표가 영어 1280px 에서 상자보다 16px 넓었다(2026-10-02). 낭독기 · 툴팁에는 원래 이름.
String quantityShortLabel = MessageUtil.getMessage("stock.trade.col.quantity.short");
String amountLabel = MessageUtil.getMessage("common.label.amount");
String noTradeDataLabel = MessageUtil.getMessage("stock.trade.message.no.data");
String sellCountPageLabel = sellCountIsPeriod
	? sellLabel + " " + countMessage.apply(sellCount)
	: StockViewSupport.msg("stock.trade.history.sell.count.page", sellLabel, countMessage.apply(sellCount));
}

@template._components.card(cssClass = "mt-4", id = "trade-history-panel", bodyClass = "p-4", body = @`
<div class="flex flex-wrap items-center justify-between gap-2 mb-3">
<h3 class="card-title section-title" data-page-section="${historyTitle}">
${historyTitle}
<span class="text-sm font-normal text-base-content/60 ml-2">${tradePeriod}</span>
</h3>
@if(totalItems > 0)
<span class="badge badge-sm badge-outline">${countMessage.apply(totalItems)}</span>
@endif
</div>

@if(totalItems == 0)
<%-- 기간에 거래가 하나도 없으면 여기서 끝난다 - 아래 표의 빈 상태에는 닿지 않는다.
     그래서 다음 행동(기간 넓히기)도 이 자리에 둔다. 공용 컴포넌트를 쓰면 아이콘 · 여백도 형제 화면과 같아진다. --%>
@template._components.emptyState(message = noTradeInPeriodLabel, padding = "py-6", action = !safeFrom.isEmpty() || !safeTo.isEmpty() ? @`@template._components.ui.widenRangeButton()` : null)
@else
@template.stock.htmx.fragments.trade.tradeSummaryCards(
	sellCountLabel = sellCountPageLabel,
	totalItems = totalItems,
	totalAllBuyAmount = totalBuy,
	totalAllSellAmount = totalSell,
	totalAllFee = totalFee,
	totalAllTax = totalTax,
	totalAllRealizedProfit = totalRealizedProfit,
	decimalFormat = df,
	countMessage = countMessage,
	buyLabel = buyLabel,
	sellLabel = sellLabel,
	realizedProfitLabel = realizedProfitLabel,
	feeLabel = feeLabel,
	tradingTaxLabel = tradingTaxLabel
)

<div class="overflow-x-auto">
<table class="table data-table phone-tight w-full table-pin-rows pin-top-nav print-dense" aria-label="${historyTitle}">
<thead>
<tr>
<th scope="col">${dateLabel}</th>
<th scope="col" class="hidden sm:table-cell">${typeLabel}</th>
<th scope="col" class="max-sm:min-w-30">${stockLabel}</th>
<th scope="col" class="hidden sm:table-cell">${accountLabel}</th>
<th scope="col" class="text-right hidden sm:table-cell">${unitPriceLabel}</th>
<th scope="col" class="text-right hidden sm:table-cell" aria-label="${quantityLabel}"><abbr data-tip="${quantityLabel}" class="no-underline tooltip">${quantityShortLabel}</abbr></th>
<th scope="col" class="text-right">${amountLabel}</th>
<th scope="col" class="text-right hidden xl:table-cell print:table-cell">${feeLabel}</th>
<th scope="col" class="text-right hidden xl:table-cell print:table-cell">${tradingTaxLabel}</th>
<th scope="col" class="text-right">${realizedProfitLabel}</th>
</tr>
</thead>
<tbody>
@for(TradeResponse trade : trades)
!{
boolean isBuy = trade.type() == TradeType.BUY;
boolean hasProfit = trade.realizedProfit() != null && trade.realizedProfit().compareTo(BigDecimal.ZERO) != 0;
String profitClass = StockFormatUtil.amountTone(trade.realizedProfit());
String tradeDateStr = trade.tradeDate() != null ? fmt.format(StockZoneUtil.recordedDate(trade.tradeDate(), zone)) : "-";
}
<tr>
<td class="whitespace-nowrap date-whole">${tradeDateStr}<div class="sm:hidden print:hidden"><span class="${isBuy ? "badge badge-error badge-outline badge-sm" : "badge badge-info badge-outline badge-sm"}">${isBuy ? buyLabel : sellLabel}</span></div></td>
<td class="hidden sm:table-cell">
<span class="${isBuy ? "badge badge-error badge-outline badge-sm" : "badge badge-info badge-outline badge-sm"}">
${isBuy ? buyLabel : sellLabel}
</span>
</td>
<%-- 휴대폰에서는 구분은 날짜 아래, 단가 · 수량은 이름 아래에 적는다 - 이름이 한 줄로 묶여 금액부터 화면 밖이었다. --%><td class="font-semibold sm:whitespace-nowrap lg:max-xl:whitespace-normal print:whitespace-normal"><a href="${StockDetailLinkUtil.item(trade.stockItemId() != null ? trade.stockItemId().toString() : "")}" class="link link-hover">${trade.stockItemName() != null ? trade.stockItemName() : "-"}</a><div class="text-xs font-normal text-base-content/60 sm:hidden print:hidden"><span class="whitespace-nowrap">${quantityLabel} <span class="amount-value">${df.format(trade.quantity())}</span></span> <span class="whitespace-nowrap">${unitPriceLabel} <span class="amount-value">${trade.price() != null ? df.format(trade.price()) : "0"}</span></span></div></td>
<td class="whitespace-nowrap lg:max-xl:whitespace-normal hidden sm:table-cell"><a href="${StockDetailLinkUtil.account(trade.accountId() != null ? trade.accountId().toString() : "")}" class="link link-hover">${accountNames != null ? accountNames.getOrDefault(trade.accountId(), "") : ""}</a></td>
<td class="text-right amount-value hidden sm:table-cell">${trade.price() != null ? df.format(trade.price()) : "0"}</td>
<td class="text-right amount-value hidden sm:table-cell">${df.format(trade.quantity())}</td>
<td class="text-right amount-value">${trade.amount() != null ? df.format(trade.amount()) : "0"}</td>
<td class="text-right text-xs text-base-content/60 amount-value hidden xl:table-cell print:table-cell">@if(trade.fee() == null || trade.fee().signum() == 0)<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@else${df.format(trade.fee())}@endif</td>
<td class="text-right text-xs text-base-content/60 amount-value hidden xl:table-cell print:table-cell">@if(trade.tax() == null || trade.tax().signum() == 0)<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@else${df.format(trade.tax())}@endif</td>
<td class="text-right font-semibold amount-value ${hasProfit ? profitClass : ""}">
@if(hasProfit && !isBuy)${StockFormatUtil.signedWon(StockFormatUtil.displayWon(trade.realizedProfit()))}@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${isBuy ? buyNoRealizedTitle : noDataTitle}">-</span><span class="sr-only">${isBuy ? buyNoRealizedTitle : noDataTitle}</span>@endif
</td>
</tr>
@endfor
@if(trades == null || trades.isEmpty())
@template._components.emptyState(message = noTradeDataLabel, action = !safeFrom.isEmpty() || !safeTo.isEmpty() ? @`@template._components.ui.widenRangeButton()` : null, colspan = 10, padding = "py-10")
@endif
</tbody>
</table>
</div>

@if(pagination != null && totalPages > 1)
@template._components.htmxPagination(
	pagination = pagination,
	url = "/stock/htmx/trade-history?from=" + safeFrom + "&to=" + safeTo + "&size=" + pageSize + safeFilterQuery,
	includeSelector = "this",
	targetSelector = "#trade-history-panel")
@endif
@endif
`)