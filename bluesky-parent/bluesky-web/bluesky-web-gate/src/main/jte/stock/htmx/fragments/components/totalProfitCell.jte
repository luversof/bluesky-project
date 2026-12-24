@import net.luversof.web.gate.stock.util.StockCombinedProfitUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import io.github.luversof.boot.context.support.MessageUtil

<%-- 자산 현황 종목 표의 총손익 칸(종목 줄 · 합계 줄 공용).
     %는 평가 손익 칸처럼 누적이다 - 전에는 연 환산(XIRR)만 있어, 짧게 보유한 종목은 배당을 더했는데도 평가 손익률보다 나빠 보였다(사용자 질문 2026-12-18). 연 환산은 툴팁에 둔다. --%>
@param StockCombinedProfitUtil.Breakdown breakdown
<%-- "연 +20.0%". 비면 툴팁에 연 환산을 적지 않는다. --%>
@param String annualizedText = ""
@param String annualizedNote = ""
@param boolean shortTerm = false
<%-- 평가 손익률("-3.1%"). 평가 손익 열이 숨는 sm 아래에서만 내역에 적는다. --%>
@param String evaluationRate = ""
<%-- 실현 손익 · 누적 배당 열이 따로 없는 표(계좌 표)는 넓은 화면에서도 내역을 적는다. --%>
@param boolean alwaysBreakdown = false

!{
	var pct = breakdown.combinedProfitPct();
	String rateTip = MessageUtil.getMessage("stock.asset.status.cell.combined.rate.tip")
		+ (annualizedText.isEmpty() ? "" : " · " + annualizedText + " - " + annualizedNote);
}
<span class="amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(breakdown.combinedProfit()))}</span>
@if(pct != null)
	<span class="text-xs tooltip min-[1440px]:block" data-combined-rate data-annualized-return="${annualizedText.isEmpty() ? null : annualizedText}" data-short-term="${annualizedText.isEmpty() ? null : String.valueOf(shortTerm)}" data-tip="${rateTip}">(${StockFormatUtil.signedPct(pct.doubleValue(), 1)})<span class="sr-only">, ${rateTip}</span></span>
@endif
<%-- 실현 손익 · 누적 배당 열이 숨는 폭에서만, 무엇을 더한 값인지 적는다. --%>
<div class="text-xs max-sm:text-2xs font-normal text-base-content/60 ${alwaysBreakdown ? "" : "min-[1440px]:hidden"} print:hidden" data-combined-breakdown>
	<span class="block whitespace-nowrap">${MessageUtil.getMessage("stock.asset.status.cell.breakdown.evaluation")} <span class="amount-value">${StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(breakdown.evaluationProfit()))}</span>@if(!evaluationRate.isEmpty())<span class="block sm:hidden">(${evaluationRate})</span>@endif</span>
	<span class="block whitespace-nowrap">${MessageUtil.getMessage("stock.asset.status.cell.breakdown.realized")} <span class="amount-value">${StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(breakdown.realizedProfit()))}</span></span>
	<span class="block whitespace-nowrap">${MessageUtil.getMessage("stock.asset.status.cell.breakdown.dividend")} <span class="amount-value">${StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(breakdown.dividendTotal()))}</span></span>
</div>
