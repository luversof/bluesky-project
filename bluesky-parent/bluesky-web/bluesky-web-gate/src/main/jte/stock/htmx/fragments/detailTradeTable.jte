@import io.github.luversof.boot.context.support.MessageUtil
@import java.time.ZoneId
@import java.util.List
@import java.util.Map
@import java.util.UUID
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockZoneUtil
@import net.luversof.web.gate.stock.constant.TradeType
@import net.luversof.web.gate.stock.dto.response.TradeResponse

@param List<TradeResponse> trades
@param ZoneId zone
@param String rangeMode
@param String emptyKey
@param Map<UUID, String> stockNameById = null
@param Map<UUID, String> accountNameById = null

<%-- 계좌 · 종목 상세의 매매 내역 표. 두 상세가 거의 같은 표를 한 벌씩 들고 있었고 계좌 쪽에만 수수료 · 실현 손익 열이 없었다(2026-12-13 하나로).
     stockNameById: 주면 종목 열을 더한다(계좌 상세 - 여러 종목이 섞인다). 이때 좁은 화면에서는 단가를 숨겨 열 수를 맞춘다.
     accountNameById: 주면 계좌 열을 더한다(여러 계좌에 든 종목의 상세). 좁은 화면에서는 열 대신 날짜 아래에 적는다. --%>
<%-- 매매 내역 --%>
<div>
	<h2 class="section-title mb-2" data-page-section>${MessageUtil.getMessage("stock.page.trade.title")}</h2>
	@if(trades == null || trades.isEmpty())
		<%-- 빈 기간에서 다음 행동을 준다 - 실측 2026-09-13: 목록 네 화면은 "전체 기간으로 보기" 를 띄우는데
		     상세 두 화면의 기간 안내 다섯 자리만 평문 상자라 막다른 길이었다(프리셋 '전체' 단추는 있었다). --%>
		@template._components.emptyState(message = MessageUtil.getMessage(emptyKey), boxed = true, padding = "py-6", action = !"all".equals(rangeMode) ? @`@template._components.ui.widenRangeButton()` : null)
	@else
		@template._components.ui.tableCard(label = MessageUtil.getMessage("stock.page.trade.title"), cssClass = "", bodyClass = "p-0 gap-0", scrollClass = "overflow-x-auto table-head-sticky-xl", tableClass = "table data-table phone-tight w-full table-pin-rows pin-top-nav", sortable = true, head = @`
						<th scope="col" aria-sort="descending" data-sort-dir="desc">${MessageUtil.getMessage("common.label.date")}</th>
						@if(stockNameById != null)
							<th scope="col">${MessageUtil.getMessage("stock.account.detail.col.stock")}</th>
						@endif
						@if(accountNameById != null)
							<th scope="col" class="hidden sm:table-cell">${MessageUtil.getMessage("common.label.account")}</th>
						@endif
						<th scope="col">${MessageUtil.getMessage("stock.item.detail.col.type")}</th>
						<th scope="col" class="text-right">${MessageUtil.getMessage("common.label.quantity")}</th>
						<th scope="col" class="text-right ${stockNameById != null ? "hidden sm:table-cell" : ""}">${MessageUtil.getMessage("stock.item.detail.col.price")}</th>
						<th scope="col" class="text-right">${MessageUtil.getMessage("stock.item.detail.col.amount")}</th>
						<th scope="col" class="text-right hidden sm:table-cell">${MessageUtil.getMessage("stock.item.detail.col.fees")}</th>
						@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.profit.realized"), tip = MessageUtil.getMessage("stock.summary.tip.realized"))
		`, rows = @`
					@for(TradeResponse trade : trades)
						!{boolean isBuy = trade.type() == TradeType.BUY;}
						!{long fees = (trade.fee() != null ? trade.fee().longValue() : 0) + (trade.tax() != null ? trade.tax().longValue() : 0);}
						<tr>
							<td class="tabular-nums whitespace-nowrap date-whole">${trade.tradeDate() != null ? StockZoneUtil.recordedDate(trade.tradeDate(), zone).toString() : "-"}@if(accountNameById != null)<div class="sm:hidden text-2xs whitespace-normal text-base-content/60">${accountNameById.getOrDefault(trade.accountId(), "-")}</div>@endif</td>
							@if(stockNameById != null)
								<td class="font-semibold"><a href="${StockDetailLinkUtil.item(trade.stockItemId() != null ? trade.stockItemId().toString() : "")}" class="link link-hover">${trade.stockItemName() != null ? trade.stockItemName() : stockNameById.getOrDefault(trade.stockItemId(), "-")}</a></td>
							@endif
							@if(accountNameById != null)
								<td class="hidden sm:table-cell">${accountNameById.getOrDefault(trade.accountId(), "-")}</td>
							@endif
							<td><span class="badge badge-sm badge-outline ${isBuy ? "badge-error badge-outline" : "badge-info badge-outline"}">${isBuy ? MessageUtil.getMessage("stock.trade.label.buy") : MessageUtil.getMessage("stock.trade.label.sell")}</span></td>
							<td class="text-right amount-value">${String.format("%,d", trade.quantity())}</td>
							<td class="text-right amount-value ${stockNameById != null ? "hidden sm:table-cell" : ""}">${String.format("%,d", StockFormatUtil.displayWon(trade.price()))}</td>
							<td class="text-right amount-value">${String.format("%,d", StockFormatUtil.displayWon(trade.amount()))}</td>
							<td class="text-right amount-value hidden sm:table-cell opacity-60">${String.format("%,d", fees)}</td>
							<td class="text-right amount-value ${!isBuy && trade.realizedProfit() != null ? StockFormatUtil.amountTone(trade.realizedProfit()) : "text-base-content/60"} tooltip" data-tip="${!isBuy && trade.realizedProfit() != null ? null : MessageUtil.getMessage("stock.trade.realized.none.buy")}" aria-label="${!isBuy && trade.realizedProfit() != null ? null : MessageUtil.getMessage("stock.trade.realized.none.buy")}">${!isBuy && trade.realizedProfit() != null ? StockFormatUtil.signedWon(StockFormatUtil.displayWon(trade.realizedProfit())) : "-"}</td>
						</tr>
					@endfor
		`)
	@endif
</div>
