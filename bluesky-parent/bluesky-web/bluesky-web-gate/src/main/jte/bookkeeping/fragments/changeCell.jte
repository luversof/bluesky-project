@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@param BigDecimal now
@param BigDecimal before
@param String currency
@param boolean upIsBad = true

<%-- 표의 증감 칸: 증감률(+12.3% / -5.0%)과 그 아래 늘고 준 금액. 비율만 보면 작은 분류의 +900% 가 큰 분류의 +5% 보다 커 보인다.
     견줄 것이 없으면 -. 지출은 늘면 나쁜 색, 수입 · 순수입은 늘면 좋은 색. --%>
!{ BigDecimal change = StatsView.change(now, before); }
@if(change == null)
	<td class="text-right text-base-content/60">-</td>
@else
	!{ BigDecimal diff = now.subtract(before); }
	!{ String sign = diff.signum() > 0 ? "+" : ""; }
	!{ String tone = diff.signum() == 0 ? "" : ((diff.signum() > 0) == upIsBad ? "text-error" : "text-success"); }
	<td class="text-right whitespace-nowrap ${tone}">${change.signum() > 0 ? "+" : ""}${change.toPlainString()}%@if(diff.signum() != 0)<span class="block text-xs amount-value">${sign}${BookkeepingView.amount(diff, currency)}</span>@endif</td>
@endif
