@import gg.jte.support.ForSupport
@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
@import java.util.function.Function
@import java.util.stream.Stream
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport.ReturnCell
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil

<%-- 배당 단추의 이름. 기간별 · 연도별 표가 한 화면에 함께 있어 서로 달라야 한다 --%>
@param String key
@param String title
@param String help
@param List<String> columns
<%-- 코스피200 줄. 하나로 적을 수 없는 칸은 null --%>
@param List<BigDecimal> indexCells
@param List<Item> items
<%-- 보유하지 않은 종목. 표 위 스위치를 켜야 보인다 --%>
@param List<Item> others = List.of()
<%-- 시장 · 업종 · 해외 · 채권 ETF 와 개별 주식(kind STOCK, 가진 것은 money 가 있다). 표 위 스위치로 끈다. 시세 · 배당으로 나눈 값이 없어 그 줄도 없다 --%>
@param List<Item> markets = List.of()
<%-- 종목의 열마다 한 칸. 이력이 없는 칸은 null --%>
@param Function<Item, List<ReturnCell>> cellsOf
@param String note = null
<%-- 처음에 세울 열(columns 의 순번). 어느 것이 더 나은지 정렬하지 않아도 보이게 높은 것부터 놓는다(2026-12-24). --%>
@param int sortColumn = 0
<%-- 1년 최대 하락 열. 없으면 열을 만들지 않는다. 세로 인쇄는 폭이 모자라 뺀다 --%>
@param Function<Item, BigDecimal> drawdownOf = null
@param BigDecimal indexDrawdown = null
<%-- 배당 제외면 시세만의 수익률이라 나눌 것이 없다 - 시세 · 배당 줄과 그 단추를 뺀다 --%>
@param boolean dividends = true

!{Function<BigDecimal, String> pct = v -> v == null ? "-" : StockFormatUtil.signedPct(v.doubleValue(), 1);}
!{String detailHead = "sticky left-0 z-1 bg-base-100 whitespace-nowrap py-1 pl-6 text-xs font-normal text-base-content/60";}
!{String detailCell = "whitespace-nowrap py-1 text-right text-xs tabular-nums text-base-content/60";}
!{List<Item> stocks = markets.stream().filter(item -> IndexComparisonViewSupport.KIND_STOCK.equals(item.kind())).toList();}
!{List<Item> heldStocks = stocks.stream().filter(item -> item.money() != null).toList();}
!{List<Item> allItems = IndexComparisonViewSupport.bestFirst(Stream.of(items, heldStocks, others, stocks, markets).flatMap(List::stream).distinct().toList(), cellsOf, sortColumn);}
<%-- 지수 비교 수익률 표: 종목마다 한 줄(수익률, 그 아래 코스피200 과의 차이). 전에는 종목마다 일곱 줄이라 표 하나가 두 화면이었다(2026-12-22).
     손익 색은 차이에만 쓴다: 수익률 자체를 색칠하면 지수에 진 종목도 빨갛게 보여 이긴 것으로 읽힌다(2026-12-21 사용자) --%>
@template._components.ui.tableCard(title = title, sortable = true, tableClass = "table data-table print-tight phone-tight", help = help, actions = @`@if(!others.isEmpty())<label class="label cursor-pointer gap-2 text-xs text-base-content/70"><input type="checkbox" class="toggle toggle-xs" data-persist-checked="indexReturnOthers" data-other-rows-toggle>${MessageUtil.getMessage("stock.indexComparison.returns.others")}</label>@endif
	@if(stocks.size() > heldStocks.size())<label class="label cursor-pointer gap-2 text-xs text-base-content/70"><input type="checkbox" class="toggle toggle-xs" checked data-persist-checked="indexReturnStocks" data-stock-rows-toggle>${MessageUtil.getMessage("stock.indexComparison.returns.stocks")}</label>@endif
	@if(markets.size() > stocks.size())<label class="label cursor-pointer gap-2 text-xs text-base-content/70"><input type="checkbox" class="toggle toggle-xs" checked data-persist-checked="indexReturnMarkets" data-market-rows-toggle>${MessageUtil.getMessage("stock.indexComparison.returns.markets")}</label>@endif
	@if(dividends)@template.stock.fragments.returnDetailToggle()@endif
	@template.stock.fragments.dividendSwitch(dividends = dividends, key = key)`, bodyClass = "p-4", cssClass = "", note = note,
	intro = @`<p class="mb-2 text-xs text-base-content/60">${MessageUtil.getMessage("stock.indexComparison.returns.legend")}@if(dividends && !stocks.isEmpty()) ${MessageUtil.getMessage("stock.indexComparison.stocks.note")}@endif</p>`,
	head = @`
	<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
	@for(int i = 0; i < columns.size(); i++)
		<th scope="col" class="whitespace-nowrap text-right" data-sort-dir="${i == sortColumn ? "desc" : null}" aria-sort="${i == sortColumn ? "descending" : "none"}">${columns.get(i)}</th>
		@if(i == 0 && drawdownOf != null)@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.drawdown"), tip = MessageUtil.getMessage("stock.indexComparison.drawdown.tip"), cssClass = "print:portrait:hidden")@endif
	@endfor
`, rows = @`
	<tr data-sort-pin>
		<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-semibold sm:min-w-50">${MessageUtil.getMessage("stock.indexComparison.index")}</th>
		@for(var value : ForSupport.of(indexCells))
			<td class="whitespace-nowrap text-right font-semibold tabular-nums">${pct.apply(value.get())}</td>
			@if(value.isFirst() && drawdownOf != null)<td class="whitespace-nowrap text-right font-semibold tabular-nums print:portrait:hidden">${pct.apply(indexDrawdown)}</td>@endif
		@endfor
	</tr>
	@for(Item item : allItems)
		!{List<ReturnCell> cells = cellsOf.apply(item);}
		!{boolean held = item.money() != null;}
		!{boolean market = markets.contains(item);}
		!{boolean stock = stocks.contains(item);}
		<tr data-other-row="${held || market ? null : ""}" data-market-row="${market && !stock ? "" : null}" data-stock-row="${stock && !held ? "" : null}">
			<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-50">
				<div>@template.stock.fragments.stockItemLink(stockItemId = item.stockItemId(), name = item.name())</div>
				<div class="text-xs text-base-content/60">@if(held)<span class="font-semibold text-base-content" data-held>${MessageUtil.getMessage("stock.monthly.etf.filter.holding.held")}</span> · @endif@if(market)${StockIndexComparisonLabelUtil.kind(item.kind())} · @elseif(!held)${MessageUtil.getMessage("stock.monthly.etf.filter.holding.not.held")} · @endif<span class="whitespace-nowrap">${StockViewSupport.msg("stock.indexComparison.since", item.startDate().toString())}</span></div>
			</th>
			@for(var column : ForSupport.of(cells))
				!{ReturnCell cell = column.get();}
				<td class="whitespace-nowrap text-right tabular-nums">
					@if(cell == null || cell.total() == null)
						-
					@else
						<div>${pct.apply(cell.total())}@if(cell.partial())*@endif</div>
						@if(cell.gap() != null)<div class="text-xs font-semibold ${StockFormatUtil.rateTone(cell.gap(), 1)}">${pct.apply(cell.gap())}p</div>@endif
					@endif
				</td>
				@if(column.isFirst() && drawdownOf != null)<td class="whitespace-nowrap text-right tabular-nums print:portrait:hidden" data-year-drawdown>${pct.apply(drawdownOf.apply(item))}</td>@endif
			@endfor
		</tr>
		@if(dividends && !market)
		<tr class="border-b-0" data-other-row="${held ? null : ""}" data-row-detail hidden>
			<th scope="row" class="${detailHead}">${MessageUtil.getMessage("stock.indexComparison.row.price")}</th>
			@for(var column : ForSupport.of(cells))
				!{ReturnCell cell = column.get();}
				<td class="${detailCell}">${cell == null ? "-" : pct.apply(cell.price())}</td>
				@if(column.isFirst() && drawdownOf != null)<td class="print:portrait:hidden"></td>@endif
			@endfor
		</tr>
		<tr class="border-b-0" data-other-row="${held ? null : ""}" data-row-detail hidden>
			<th scope="row" class="${detailHead}">${MessageUtil.getMessage("stock.indexComparison.row.payout")}</th>
			@for(var column : ForSupport.of(cells))
				!{ReturnCell cell = column.get();}
				<td class="${detailCell}">${cell == null ? "-" : pct.apply(cell.payout())}</td>
				@if(column.isFirst() && drawdownOf != null)<td class="print:portrait:hidden"></td>@endif
			@endfor
		</tr>
		<tr class="border-b-0" data-other-row="${held ? null : ""}" data-row-detail hidden>
			<th scope="row" class="${detailHead}">${MessageUtil.getMessage("stock.indexComparison.row.reinvest")}</th>
			@for(var column : ForSupport.of(cells))
				!{ReturnCell cell = column.get();}
				<td class="${detailCell}">${cell == null ? "-" : pct.apply(cell.reinvest())}</td>
				@if(column.isFirst() && drawdownOf != null)<td class="print:portrait:hidden"></td>@endif
			@endfor
		</tr>
		<tr data-other-row="${held ? null : ""}" data-row-detail hidden>
			<th scope="row" class="${detailHead}">${MessageUtil.getMessage("stock.indexComparison.row.index")}</th>
			@for(var column : ForSupport.of(cells))
				!{ReturnCell cell = column.get();}
				<td class="${detailCell}">${cell == null || cell.total() == null ? "-" : pct.apply(cell.index())}</td>
				@if(column.isFirst() && drawdownOf != null)<td class="print:portrait:hidden"></td>@endif
			@endfor
		</tr>
		@endif
	@endfor
`)