@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
@import java.util.function.Function
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport.ReturnCell
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

@param String title
@param String help
@param List<String> columns
<%-- 코스피200 줄. 하나로 적을 수 없는 칸은 null --%>
@param List<BigDecimal> indexCells
@param List<Item> items
<%-- 종목의 열마다 한 칸. 이력이 없는 칸은 null --%>
@param Function<Item, List<ReturnCell>> cellsOf
@param String note = null

!{Function<BigDecimal, String> pct = v -> v == null ? "-" : StockFormatUtil.signedPct(v.doubleValue(), 1);}
!{String detailHead = "sticky left-0 z-1 bg-base-100 whitespace-nowrap py-1 pl-6 text-xs font-normal text-base-content/60";}
!{String detailCell = "whitespace-nowrap py-1 text-right text-xs tabular-nums text-base-content/60";}
<%-- 지수 비교 수익률 표: 종목마다 한 줄(수익률, 그 아래 코스피200 과의 차이). 전에는 종목마다 일곱 줄이라 표 하나가 두 화면이었다(2026-12-22).
     손익 색은 차이에만 쓴다: 수익률 자체를 색칠하면 지수에 진 종목도 빨갛게 보여 이긴 것으로 읽힌다(2026-12-21 사용자) --%>
@template._components.ui.tableCard(title = title, help = help, actions = @`@template.stock.fragments.returnDetailToggle()`, bodyClass = "p-4", cssClass = "", note = note,
	intro = @`<p class="mb-2 text-xs text-base-content/60">${MessageUtil.getMessage("stock.indexComparison.returns.legend")}</p>`,
	head = @`
	<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
	@for(String column : columns)
		<th scope="col" class="whitespace-nowrap text-right">${column}</th>
	@endfor
`, rows = @`
	<tr>
		<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-semibold sm:min-w-40">${MessageUtil.getMessage("stock.indexComparison.index")}</th>
		@for(BigDecimal value : indexCells)
			<td class="whitespace-nowrap text-right font-semibold tabular-nums">${pct.apply(value)}</td>
		@endfor
	</tr>
	@for(Item item : items)
		!{List<ReturnCell> cells = cellsOf.apply(item);}
		<tr>
			<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-40">
				<div>${item.name()}</div>
				<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.living.since", item.startDate().toString())}</div>
			</th>
			@for(ReturnCell cell : cells)
				<td class="whitespace-nowrap text-right tabular-nums">
					@if(cell == null || cell.total() == null)
						-
					@else
						<div>${pct.apply(cell.total())}@if(cell.partial())*@endif</div>
						@if(cell.gap() != null)<div class="text-xs font-semibold ${StockFormatUtil.rateTone(cell.gap(), 1)}">${pct.apply(cell.gap())}p</div>@endif
					@endif
				</td>
			@endfor
		</tr>
		<tr class="border-b-0" data-row-detail hidden>
			<th scope="row" class="${detailHead}">${MessageUtil.getMessage("stock.indexComparison.row.price")}</th>
			@for(ReturnCell cell : cells)
				<td class="${detailCell}">${cell == null ? "-" : pct.apply(cell.price())}</td>
			@endfor
		</tr>
		<tr class="border-b-0" data-row-detail hidden>
			<th scope="row" class="${detailHead}">${MessageUtil.getMessage("stock.indexComparison.row.payout")}</th>
			@for(ReturnCell cell : cells)
				<td class="${detailCell}">${cell == null ? "-" : pct.apply(cell.payout())}</td>
			@endfor
		</tr>
		<tr class="border-b-0" data-row-detail hidden>
			<th scope="row" class="${detailHead}">${MessageUtil.getMessage("stock.indexComparison.row.reinvest")}</th>
			@for(ReturnCell cell : cells)
				<td class="${detailCell}">${cell == null ? "-" : pct.apply(cell.reinvest())}</td>
			@endfor
		</tr>
		<tr data-row-detail hidden>
			<th scope="row" class="${detailHead}">${MessageUtil.getMessage("stock.indexComparison.row.index")}</th>
			@for(ReturnCell cell : cells)
				<td class="${detailCell}">${cell == null || cell.total() == null ? "-" : pct.apply(cell.index())}</td>
			@endfor
		</tr>
	@endfor
`)