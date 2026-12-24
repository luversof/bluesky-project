@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Cell
@import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Flow
@import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Row
@import java.util.function.Function

@param Flow flow
@param String label
@param String nameLabel
@param boolean accounts = false

<%-- 줄 = 계좌 | 종목, 칸 = 해(왼쪽이 오래된 해 - 위 차트와 같은 방향). 칸은 짧은 금액이고 올리면 원 단위와 쪼갬이 나온다. --%>
!{
	String zeroTitle = MessageUtil.getMessage("common.amount.zero.title");
	Function<Cell, String> tip = cell -> StockViewSupport.msg("stock.asset.growth.flow.cell",
			StockFormatUtil.signedWon(StockFormatUtil.displayWon(cell.total())),
			StockFormatUtil.signedWon(StockFormatUtil.displayWon(cell.unrealizedDelta())),
			StockFormatUtil.signedWon(StockFormatUtil.displayWon(cell.realizedProfit())),
			StockFormatUtil.signedWon(StockFormatUtil.displayWon(cell.dividend())));
	Function<Cell, gg.jte.Content> amount = cell -> @`
		@if(cell.total().signum() != 0)
			<span class="amount-value tooltip ${StockFormatUtil.amountTone(cell.total())}" data-tip="${tip.apply(cell)}">${StockFormatUtil.shortSignedKrw(cell.total())}</span>
		@else
			<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroTitle}">-</span><span class="sr-only">${zeroTitle}</span>
		@endif
	`;
	Row totals = flow.total();
	// 종이는 가로로 밀 수 없어 해가 많으면 최근 해가 잘려 나간다(15 해 832px > A4 667px) - 인쇄에서는 최근 10 해만 남긴다
	int older = Math.max(0, flow.years().size() - 10);
}
<div class="overflow-x-auto">
	<table class="table data-table print-tight" data-flow-table data-sortable aria-label="${label}">
		<thead>
			<tr>
				<%-- 폭을 정해 두어야 위아래로 놓인 계좌 표와 종목 표의 연도가 같은 줄에 선다. --%>
				<th scope="col" class="sticky left-0 z-20 lg:w-56">${nameLabel}</th>
				@for(int i = 0; i < flow.years().size(); i++)
					<th scope="col" class="text-right ${i < older ? "print:hidden" : ""}">${String.valueOf(flow.years().get(i))}</th>
				@endfor
				<th scope="col" class="text-right">${MessageUtil.getMessage("stock.asset.growth.cost.sum.row")}</th>
			</tr>
		</thead>
		<tbody>
			@for(Row row : flow.rows())
				<tr data-sort-pin="${row.id() == null ? "last" : null}">
					<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-medium">
						@if(row.id() == null)
							<span class="text-base-content/70">${row.name()}</span>
						@else
							<a href="${accounts ? StockDetailLinkUtil.account(row.id()) : StockDetailLinkUtil.item(row.id())}" class="link link-hover">${row.name()}</a>
						@endif
					</th>
					@for(int i = 0; i < row.cells().size(); i++)
						<td class="whitespace-nowrap text-right tabular-nums ${i < older ? "print:hidden" : ""}" data-sort-value="${row.cells().get(i).total().toPlainString()}">${amount.apply(row.cells().get(i))}</td>
					@endfor
					<td class="whitespace-nowrap text-right font-semibold tabular-nums" data-sort-value="${row.sum().total().toPlainString()}">${amount.apply(row.sum())}</td>
				</tr>
			@endfor
		</tbody>
		<%-- 해마다의 합계는 연도별 성과의 손익과 같다. 줄이 하나면 그 줄이 합계다. --%>
		@if(flow.rows().size() > 1)
		<tfoot>
			<tr class="border-t-2 border-base-content/20 font-semibold" data-flow-total>
				<th scope="row" class="sticky left-0 z-1 bg-base-100">${MessageUtil.getMessage("stock.asset.growth.cost.sum.row")}</th>
				@for(int i = 0; i < totals.cells().size(); i++)
					<td class="whitespace-nowrap text-right tabular-nums ${i < older ? "print:hidden" : ""}">${amount.apply(totals.cells().get(i))}</td>
				@endfor
				<td class="whitespace-nowrap text-right tabular-nums">${amount.apply(totals.sum())}</td>
			</tr>
		</tfoot>
		@endif
	</table>
	@if(older > 0)
		<p class="mt-1 hidden text-2xs text-base-content/60 print:block">${MessageUtil.getMessage("stock.asset.growth.flow.print")}</p>
	@endif
</div>
