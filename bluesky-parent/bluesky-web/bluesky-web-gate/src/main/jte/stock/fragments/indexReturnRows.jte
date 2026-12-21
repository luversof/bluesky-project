@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport.ReturnCell
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@param String name
<%-- 비교를 시작한 날(상장일). 그 앞의 해 · 기간은 견주지 않는다 --%>
@param java.time.LocalDate from = null
<%-- 열마다 한 칸. 이력이 없는 열은 null --%>
@param List<ReturnCell> cells
!{java.util.function.Function<BigDecimal, String> pct = v -> v == null ? "-" : StockFormatUtil.signedPct(v.doubleValue(), 1);}
<%-- 지수 비교 수익률 표의 한 종목: 시세 + 배당 + 재투자 = 총수익률, 그 아래 코스피200 과 그 차이.
     손익 색은 마지막 줄에만 쓴다: 수익률 자체를 색칠하면 지수에 진 종목도 빨갛게 보여 이긴 것으로 읽힌다(2026-12-21 사용자) --%>
<%-- 종목 이름은 묶음 머리 줄이다: 칸으로 두면 휴대폰에서 이름과 줄 이름이 화면을 다 차지하고, 옆으로 밀면 둘 다 사라졌다(2026-12-21) --%>
<tr class="border-b-0">
	<th scope="rowgroup" colspan="${String.valueOf(cells.size() + 1)}" class="pt-3 pb-1">
		<span class="sticky left-2 inline-block"><span class="font-semibold">${name}</span>@if(from != null) <span class="text-xs font-normal text-base-content/60">${StockViewSupport.msg("stock.indexComparison.row.from", from.toString())}</span>@endif</span>
	</th>
</tr>
<tr class="border-b-0" data-row-detail>
	<th scope="row" class="sticky left-0 z-1 bg-base-100 whitespace-nowrap py-1 font-normal">${MessageUtil.getMessage("stock.indexComparison.row.price")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right tabular-nums">${cell == null ? "-" : pct.apply(cell.price())}</td>
	@endfor
</tr>
<tr class="border-b-0" data-row-detail>
	<th scope="row" class="sticky left-0 z-1 bg-base-100 whitespace-nowrap py-1 font-normal">${MessageUtil.getMessage("stock.indexComparison.row.payout")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right tabular-nums">${cell == null ? "-" : pct.apply(cell.payout())}</td>
	@endfor
</tr>
<tr data-row-detail>
	<th scope="row" class="sticky left-0 z-1 bg-base-100 whitespace-nowrap py-1 font-normal">${MessageUtil.getMessage("stock.indexComparison.row.reinvest")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right tabular-nums">${cell == null ? "-" : pct.apply(cell.reinvest())}</td>
	@endfor
</tr>
<tr class="border-b-0">
	<th scope="row" class="sticky left-0 z-1 bg-base-100 whitespace-nowrap py-1 font-semibold">${MessageUtil.getMessage("stock.indexComparison.row.total")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right font-semibold tabular-nums">${cell == null ? "-" : pct.apply(cell.total())}</td>
	@endfor
</tr>
<tr class="border-b-0">
	<th scope="row" class="sticky left-0 z-1 bg-base-100 whitespace-nowrap py-1 font-normal">${MessageUtil.getMessage("stock.indexComparison.index")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right tabular-nums">${cell == null ? "-" : pct.apply(cell.index())}</td>
	@endfor
</tr>
<tr class="border-b border-base-300">
	<th scope="row" class="sticky left-0 z-1 bg-base-100 whitespace-nowrap py-1 font-semibold">${MessageUtil.getMessage("stock.indexComparison.money.gap")}</th>
	@for(ReturnCell cell : cells)
		<td class="whitespace-nowrap py-1 text-right font-semibold tabular-nums ${cell == null ? "" : StockFormatUtil.rateTone(cell.gap(), 1)}">${cell == null || cell.gap() == null ? "-" : pct.apply(cell.gap()) + "p"}</td>
	@endfor
</tr>
