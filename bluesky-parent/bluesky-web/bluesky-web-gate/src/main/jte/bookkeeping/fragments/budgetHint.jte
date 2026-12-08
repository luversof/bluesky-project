@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param BigDecimal value
@param String currency

<%-- 예산 칸 아래 참고값 한 줄(settingsBudgets): 지난 3달 평균 지출. 없거나 0 이면 그리지 않는다. --%>
@if(value != null && value.signum() > 0)
	<span class="text-xs text-base-content/60 mt-1 tabular-nums">${BookkeepingView.msg("bookkeeping.budget.recentAverage", BookkeepingView.amount(value, currency))}</span>
@endif
