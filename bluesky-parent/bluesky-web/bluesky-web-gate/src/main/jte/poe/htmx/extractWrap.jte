@param String game = "poe"
!{ String gameBase = "/" + game; }

<%-- 추출 파이프라인 상태 폴링 래퍼(PoE1 · PoE2 공용) — interval 폴링(요청 실패에도 유지), 유휴 시 서버가 286 으로 중단 --%>
<div id="poeExtractStatusWrap" hx-get="${gameBase}/htmx/admin/status" hx-trigger="load, every 3s" hx-swap="innerHTML">
	<div class="flex justify-center p-6">
		<span class="loading loading-spinner loading-md text-primary"></span>
	</div>
</div>
