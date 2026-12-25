@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 투자 수익률 아래의 "시장보다 +N%p"(2026-12-25). 같은 기간의 코스피200 총수익과 견준다 - 견줄 수 없으면(null) 아무것도 적지 않는다. --%>
@param Double mine = null
@param Double market = null
@if(mine != null && market != null)
	<div class="break-keep sm:whitespace-nowrap text-2xs font-normal leading-4 ${StockFormatUtil.rateTone(mine - market, 1)}" data-market-gap>${StockViewSupport.msg("stock.etf.check.gap", StockFormatUtil.signedPct(mine - market, 1))}</div>
@endif
