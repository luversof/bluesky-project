@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param BigDecimal value
@param String currency

<%-- 예산 칸 아래 참고값 한 줄(settingsBudgets): 지난 3달 평균 지출. 없거나 0 이면 그리지 않는다. 금액은 금액 숨김(amount-value)에 가린다. --%>
@if(value != null && value.signum() > 0)
	<span class="text-xs text-base-content/60 mt-1">${BookkeepingView.msg("bookkeeping.budget.recentAverage")} <span data-bk-average class="amount-value tabular-nums">${BookkeepingView.amount(value, currency)}</span></span>
@endif
