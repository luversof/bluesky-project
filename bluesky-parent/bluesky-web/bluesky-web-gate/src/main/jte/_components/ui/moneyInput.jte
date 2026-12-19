@import net.luversof.web.gate.util.MoneyInputUtil
<%-- 금액 · 수량 입력 칸. 세 자리마다 쉼표를 찍어 보이고, 입력하는 동안에도 유지한다(common.ts "금액 입력 칸").
     쉼표째 전송하며 서버가 지운다(GateWebMvcConfig 의 BigDecimal · Integer 변환). 스크립트로 읽고 쓸 때는 moneyNumber · moneyText 를 쓴다.
     금액 · 수량 칸은 직접 <input> 을 쓰지 않고 이 부품을 쓴다(MoneyInputConsistencyTest). --%>
@param String name
@param Object value = null
@param String id = null
@param String label = null
@param String describedBy = null
@param String placeholder = null
<%-- decimal: 소수를 받는다(외화 · 환율 · 평균 단가) --%>
@param boolean decimal = false
<%-- min 을 주지 않으면 음수도 받는다 --%>
@param String min = null
@param String max = null
@param boolean required = false
@param boolean autofocus = false
@param String cssClass = "w-full"

<input id="${id}" aria-describedby="${describedBy}" name="${name}" value="${MoneyInputUtil.format(value)}" required="${required}" autofocus="${autofocus}" type="text" inputmode="${decimal ? "decimal" : "numeric"}" autocomplete="off" data-money-input="${decimal ? "decimal" : "integer"}" data-min="${min}" data-max="${max}" aria-label="${label}" placeholder="${placeholder}" class="input input-bordered input-sm ${cssClass}" />
