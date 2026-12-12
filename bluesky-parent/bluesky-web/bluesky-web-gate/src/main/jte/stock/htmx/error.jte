@import io.github.luversof.boot.context.support.MessageUtil

@param String error
@param String loginUrl = ""
<%-- 세션이 풀렸으면 로그인으로 가는 링크, 없으면 문구만. 백엔드 조회 실패는 이 조각이 아니라 공통 예외 처리기(StockHtmxErrorResolver)의 loadError 조각이
     그리고, GET 조회면 거기에 재시도 버튼이 붙는다(LoadErrorRetryTest). 2026-10-22 까지 여기에도 재시도 버튼이 있었지만 그 값을 채우던
     remoteFailureView 를 부르는 곳이 2026-09-09 부터 없었다. --%>

@template._components.alert(message = error != null ? error : MessageUtil.getMessage("common.message.error"), cssClass = "", hook = "load-error",
	action = loginUrl == null || loginUrl.isEmpty() ? null : @`<a href="${loginUrl}" class="btn btn-sm btn-outline">${MessageUtil.getMessage("layout.navbar.login")}</a>`)