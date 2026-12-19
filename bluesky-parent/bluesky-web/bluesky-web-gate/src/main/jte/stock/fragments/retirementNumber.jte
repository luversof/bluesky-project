<%-- 은퇴 계획의 숫자 입력 칸 하나. --%>
@param String name = ""
@param String label = ""
@param String help = ""
@param Number value = null
@param String min = "0"
@param String max = null
@param String step = "1"
@param boolean required = false
@param boolean money = false

<label class="form-control min-w-0">
	<div class="label"><span class="label-text font-medium">${label}</span> @template._components.ui.infoTip(desc = help, forId = "retirement-" + name)</div>
	@if(money)
		@template._components.ui.moneyInput(name = name, value = value, id = "retirement-" + name, describedBy = "retirement-" + name + "-tip", min = min, max = max, required = required, cssClass = "w-full min-w-0")
	@else
	<input id="retirement-${name}" aria-describedby="retirement-${name}-tip" name="${name}" type="number" min="${min}" max="${max}" step="${step}" inputmode="${"1".equals(step) ? "numeric" : "text"}" value="${value == null ? "" : value instanceof java.math.BigDecimal d ? d.toPlainString() : value.toString()}" class="input input-bordered w-full min-w-0 input-sm" required="${required}" />
	@endif
</label>
