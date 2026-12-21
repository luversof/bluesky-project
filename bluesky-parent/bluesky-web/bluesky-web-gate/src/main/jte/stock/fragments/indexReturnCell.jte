@import java.math.BigDecimal
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@param BigDecimal value = null
@param BigDecimal index = null
<%-- 상장한 해처럼 구간이 짧으면 세기 시작한 날 --%>
@param java.time.LocalDate from = null
<%-- 지수 비교 표의 한 칸: 종목 수익률, 아래에 같은 구간의 지수 --%>
<td class="whitespace-nowrap text-right tabular-nums">
	@if(value == null)
		<span class="text-base-content/60">-</span>
	@else
		<div class="font-semibold ${StockFormatUtil.rateTone(value, 1)}">${StockFormatUtil.signedPct(value.doubleValue(), 1)}</div>
		@if(index != null)<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.cell.index", StockFormatUtil.signedPct(index.doubleValue(), 1))}</div>@endif
		@if(from != null)<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.cell.from", from.toString())}</div>@endif
	@endif
</td>
