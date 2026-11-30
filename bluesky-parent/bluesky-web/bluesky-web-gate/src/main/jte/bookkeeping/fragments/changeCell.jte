@import java.math.BigDecimal
@param BigDecimal change
@param boolean upIsBad = true

<%-- 표의 증감률 칸(+12.3% / -5.0%, 비교할 것이 없으면 -). 지출은 늘면 나쁜 색, 수입 · 순수입은 늘면 좋은 색. --%>
@if(change == null)
	<td class="text-right text-base-content/50">-</td>
@else
	!{ boolean up = change.signum() > 0; }
	!{ String tone = change.signum() == 0 ? "" : (up == upIsBad ? "text-error" : "text-success"); }
	<td class="text-right whitespace-nowrap ${tone}">${up ? "+" : ""}${change.toPlainString()}%</td>
@endif
