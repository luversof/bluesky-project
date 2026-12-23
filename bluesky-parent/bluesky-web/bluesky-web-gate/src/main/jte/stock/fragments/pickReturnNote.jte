@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.service.MonthlyContributionPickSupport.ContributionCandidate
@import net.luversof.web.gate.stock.service.MonthlyContributionPickSupport.ReturnCheck
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 추천 종목의 1년 총수익 한 줄(2026-12-23). 연배당만 보고 고르면 분배금을 더해도 잃은 종목을 못 알아본다. --%>
@param ContributionCandidate candidate
<%-- 같은 자리에서 총수익이 크게 앞서는 종목 --%>
@param ContributionCandidate better = null

!{boolean warn = candidate.returnCheck() != ReturnCheck.PASS || better != null;}
<p class="mt-1 text-xs break-keep ${warn ? "text-warning" : "text-base-content/60"}" data-return-note="${candidate.returnCheck().name()}">
	@if(candidate.returnCheck() == ReturnCheck.UNKNOWN)
		${MessageUtil.getMessage("stock.pick.return.unknown")}
	@else
		${StockViewSupport.msg(candidate.returnCheck() == ReturnCheck.LOSS ? "stock.pick.return.loss" : "stock.pick.return.value", StockFormatUtil.signedPct(candidate.yearReturnPct().doubleValue(), 1))}
	@endif
	@if(better != null)
		<span data-return-better="${better.symbol()}">${StockViewSupport.msg("stock.pick.return.better", better.name() != null && !better.name().isBlank() ? better.name() : better.symbol(), StockFormatUtil.signedPct(better.yearReturnPct().doubleValue(), 1))}</span>
	@endif
</p>
