<%-- 은퇴 계획의 숫자 입력 칸 하나. --%>
@param String name = ""
@param String label = ""
@param String help = ""
@param Number value = null
@param String min = "0"
@param String max = null
@param String step = "1"
@param boolean required = false
<%-- money: 쉼표 찍은 값을 이름표 오른쪽에 미리 보인다(retirementPlan.ts) --%>
@param boolean money = false

<label class="form-control min-w-0">
	<div class="label flex-wrap justify-between gap-x-3 gap-y-0">
		<span><span class="label-text font-medium">${label}</span> @template._components.ui.infoTip(desc = help, forId = "retirement-" + name)</span>
		@if(money)<span class="label-text-alt text-right font-medium text-base-content/60 tabular-nums amount-value" data-won-preview="retirement-${name}"></span>@endif
	</div>
	<input id="retirement-${name}" aria-describedby="retirement-${name}-tip" name="${name}" type="number" min="${min}" max="${max}" step="${step}" inputmode="${"1".equals(step) ? "numeric" : "text"}" value="${value == null ? "" : value instanceof java.math.BigDecimal d ? d.toPlainString() : value.toString()}" class="input input-bordered w-full min-w-0 input-sm" required="${required}" />
</label>
