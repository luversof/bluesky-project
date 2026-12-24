@import java.math.BigDecimal
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockAnalysisLabelUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 시황 분석 예측 한 칸: 맞음 · 틀림 · 채점 전을 글자와 기호로 먼저(사용자 요청 2026-11-22: 초록 · 빨강 색만으로는 알기 어렵다),
     그 아래 "예상 방향 · 확신도 N → 실제 방향 변화율"(사용자 요청 2026-11-23: 숫자만으로는 확신도인지 몰랐다). 마우스를 올리면 근거. 회차 비교 · 일자별 적중 · 같은 날짜 버전 비교가 같이 쓴다.
     휴대폰에서는 칸이 접히게 두고(부르는 쪽 sm:whitespace-nowrap) 어구 안에서만 줄이 안 바뀌게 한다 - 한 줄로 묶으면 D+5 칸이 화면 밖으로 나갔다. --%>
@param String direction
@param int confidence
@param String rationale = null
@param Boolean hit = null
@param String actualDirection = null
@param BigDecimal actualChangePct = null

@if(hit == null)
	<span class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.analysis.hit.pending")}</span>
@elseif(hit)
	<span class="text-sm font-bold text-success">✓ ${MessageUtil.getMessage("stock.analysis.hit.yes")}</span>
@else
	<span class="text-sm font-bold text-error">✗ ${MessageUtil.getMessage("stock.analysis.hit.no")}</span>
@endif
<div class="text-xs">
	@template._components.ui.tooltip(text = rationale == null ? direction : rationale, placement = "top", content = @`<span><span class="whitespace-nowrap">${MessageUtil.getMessage("stock.analysis.hit.expected")} <b>${StockAnalysisLabelUtil.direction(direction)}</b></span> <span class="whitespace-nowrap opacity-60"><span class="max-sm:hidden">· </span>${StockViewSupport.msg("stock.analysis.hit.confidence", String.valueOf(confidence))}</span></span>`)
	@if(actualDirection != null)
		<span class="opacity-80 max-xl:block"><span class="whitespace-nowrap">→ ${MessageUtil.getMessage("stock.analysis.hit.actual")} <b>${StockAnalysisLabelUtil.direction(actualDirection)}</b></span> ${StockFormatUtil.signedPct(actualChangePct, 2)}</span>
	@endif
</div>
