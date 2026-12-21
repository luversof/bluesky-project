@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport.ReturnCell
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@param String name
<%-- 열마다 한 칸. 이력이 없는 열은 null --%>
@param List<ReturnCell> cells
!{java.util.function.Function<BigDecimal, String> pct = v -> v == null ? "-" : StockFormatUtil.signedPct(v.doubleValue(), 1);}
<%-- 지수 비교 수익률 표의 한 종목: 시세 + 배당 + 재투자 = 총수익률, 그 아래 코스피200 과 그 차이.
     손익 색은 마지막 줄에만 쓴다: 수익률 자체를 색칠하면 지수에 진 종목도 빨갛게 보여 이긴 것으로 읽힌다(2026-12-21 사용자) --%>
<tr class="border-b-0" data-row-group data-row-detail>
	<th scope="rowgroup" rowspan="6" class="min-w-32 border-b border-base-300 align-top font-semibold">${name}</th>
	<th scope="row" class="whitespace-nowrap py-1 font-normal">${MessageUtil.getMessage("stock.indexComparison.row.price")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right tabular-nums">${cell == null ? "-" : pct.apply(cell.price())}</td>
	@endfor
</tr>
<tr class="border-b-0" data-row-detail>
	<th scope="row" class="whitespace-nowrap py-1 font-normal">${MessageUtil.getMessage("stock.indexComparison.row.payout")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right tabular-nums">${cell == null ? "-" : pct.apply(cell.payout())}</td>
	@endfor
</tr>
<tr data-row-detail>
	<th scope="row" class="whitespace-nowrap py-1 font-normal">${MessageUtil.getMessage("stock.indexComparison.row.reinvest")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right tabular-nums">${cell == null ? "-" : pct.apply(cell.reinvest())}</td>
	@endfor
</tr>
<tr class="border-b-0">
	<th scope="row" class="whitespace-nowrap py-1 font-semibold">${MessageUtil.getMessage("stock.indexComparison.row.total")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right font-semibold tabular-nums">
			${cell == null ? "-" : pct.apply(cell.total())}
			@if(cell != null && cell.from() != null)<div class="text-2xs font-normal text-base-content/60">${StockViewSupport.msg("stock.indexComparison.cell.from", cell.from().toString())}</div>@endif
		</td>
	@endfor
</tr>
<tr class="border-b-0">
	<th scope="row" class="whitespace-nowrap py-1 font-normal">${MessageUtil.getMessage("stock.indexComparison.index")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right tabular-nums">${cell == null ? "-" : pct.apply(cell.index())}</td>
	@endfor
</tr>
<tr class="border-b border-base-300">
	<th scope="row" class="whitespace-nowrap py-1 font-semibold">${MessageUtil.getMessage("stock.indexComparison.money.gap")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right font-semibold tabular-nums ${cell == null ? "" : StockFormatUtil.rateTone(cell.gap(), 1)}">${cell == null || cell.gap() == null ? "-" : pct.apply(cell.gap()) + "p"}</td>
	@endfor
</tr>
