@import static net.luversof.web.dynamiccrud2.config.Msg.t

<%-- 사용 화면 "JSON API" 레이어(htmx 조각, MenuPageController.apiDoc). 조회와 이 사용자가 실행할 수 있는 작업만(DMT2 0c5a3d4).
     안내는 사용자용 menu.page.api.help - 메뉴 관리 쪽 "쿼리 · 검색 설정을 바꾸면 …" 문장은 뺀다(DMT2 8292427) --%>
@param String apiBase
@param java.util.List<net.luversof.web.dynamiccrud2.menu.service.MenuPageService.ApiCall> apiCalls

@template._components.card(title = t("admin.menu.api"), cssClass = "", bodyClass = "p-4 gap-3", body = @`
	<p class="hint">${t("menu.page.api.help")}</p>
	@template._components.apiDoc(apiBase = apiBase, apiCalls = apiCalls)
	<div class="flex gap-2 justify-end">
		<button type="button" class="btn btn-ghost" data-modal-close>${t("common.close")}</button>
	</div>
`)
