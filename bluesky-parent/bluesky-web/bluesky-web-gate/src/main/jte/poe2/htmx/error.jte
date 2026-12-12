@import io.github.luversof.boot.context.support.MessageUtil

@param String message = null
@param boolean notFound = false

<%-- PoE2 조각 요청 실패 — 자리에 안내만(화면 전체가 깨지지 않게). 원인은 게이트 로그에. --%>
@if(notFound)
	@template._components.alert(message = MessageUtil.getMessage("poe.api.notfound"), tone = "warning", cssClass = "text-sm", hook = "api-notfound")
@else
	@template._components.alert(message = MessageUtil.getMessage("poe.api.error"), cssClass = "text-sm", hook = "api-error")
@endif
