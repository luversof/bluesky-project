<%-- 쿼리 실행 레이어(메뉴 관리 쿼리 설정 카드의 [쿼리 실행], UDP-6642). 작업으로 저장하지 않고 메뉴의 연결로 실행해 본다.
     [조회 실행] = 조회만 앞 몇 행(사용자 결정 12-01), [변경 검사] = INSERT · UPDATE · DELETE 여러 문장을 실행 후 롤백 → 결과 조각의 [반영](12-01 추가).
     누른 단추의 mode 가 함께 간다. 파라미터 입력칸 · [반영] 은 결과 조각(#t-result)에 와서 다음 요청 때 같은 폼으로 넘어간다 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@param java.util.UUID menuId
@param String queryText

<form class="card p-4 grid grid-cols-1 gap-4" hx-post="/admin/menu/${menuId.toString()}/query/test" hx-target="#t-result">
	<h2 class="font-semibold">${t("admin.query.testRead")}</h2>
	<ul class="hint list-disc pl-5">
		<li>${t("admin.query.testRead.hint", net.luversof.web.dynamiccrud2.admin.service.QueryService.TEST_ROWS)}</li>
		<li>${t("admin.query.script.hint")}</li>
	</ul>
	<textarea aria-label="${t("admin.query.col.query")}" id="t-queryText" class="textarea textarea-autogrow code w-full" name="queryText" rows="3" spellcheck="false" required>${queryText}</textarea>
	<div id="t-result"></div>
	@template._components.formActions(content = @`
		<button type="button" class="btn btn-ghost" data-modal-close>${t("common.close")}</button>
		<button class="btn" name="mode" value="CHECK">${t("admin.query.script.check")}</button>
		<button class="btn btn-primary" name="mode" value="READ">${t("admin.query.testRead.run")}</button>
	`)
</form>
