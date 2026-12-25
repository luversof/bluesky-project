@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@param BigDecimal now
@param BigDecimal before
@param String currency
@param boolean upIsBad = true
<%-- 견주는 기간에 없던 줄은 "신규"와 늘어난 금액을 적는다. 견주는 기간이 통째로 비었으면 false(모든 줄이 신규라 뜻이 없다) --%>
@param boolean fresh = false

<%-- 표의 증감 칸: 증감률(+12.3% / -5.0%)과 그 아래 늘고 준 금액. 비율만 보면 작은 분류의 +900% 가 큰 분류의 +5% 보다 커 보인다.
     +1000% 부터는 "N배"로 적는다. 견줄 것이 없으면 -. 지출은 늘면 나쁜 색, 수입 · 순수입은 늘면 좋은 색. --%>
!{ BigDecimal change = StatsView.change(now, before); }
@if(change == null && fresh && now.signum() != 0)
	<td class="text-right whitespace-nowrap ${upIsBad ? "text-error" : "text-success"}">${BookkeepingView.msg("bookkeeping.stats.fresh")}<span class="block text-xs amount-value">${now.signum() > 0 ? "+" : ""}${BookkeepingView.amount(now, currency)}</span></td>
@elseif(change == null)
	<td class="text-right text-base-content/60">-</td>
@else
	!{ BigDecimal diff = now.subtract(before); }
	!{ String sign = diff.signum() > 0 ? "+" : ""; }
	!{ String tone = diff.signum() == 0 ? "" : ((diff.signum() > 0) == upIsBad ? "text-error" : "text-success"); }
	<td class="text-right whitespace-nowrap ${tone}">@if(change.compareTo(BigDecimal.valueOf(1000)) >= 0)${BookkeepingView.msg("bookkeeping.stats.times", now.divide(before, 0, java.math.RoundingMode.HALF_UP).toPlainString())}@else${change.signum() > 0 ? "+" : ""}${change.toPlainString()}%@endif@if(diff.signum() != 0)<span class="block text-xs amount-value">${sign}${BookkeepingView.amount(diff, currency)}</span>@endif</td>
@endif
