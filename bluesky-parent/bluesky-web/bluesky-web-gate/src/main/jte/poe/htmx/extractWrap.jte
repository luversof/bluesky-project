@param String game = "poe"
<%-- 방금 갱신을 시작했다 — 첫 조회가 옛 pod 에 닿아 "안 도는 중" 이 와도 계속 묻는다 --%>
@param boolean started = false
!{ String gameBase = "/" + game; }

<%-- 추출 파이프라인 상태 폴링 래퍼(PoE1 · PoE2 공용) — interval 폴링(요청 실패에도 유지), 유휴 시 서버가 286 으로 중단 --%>
<div id="poeExtractStatusWrap" hx-get="${gameBase}/htmx/admin/status" hx-trigger="load, every 3s" hx-include="find input" hx-swap="innerHTML">
	@if(started)<input type="hidden" name="watching" value="true">@endif
	<div class="flex justify-center p-6">
		<span class="loading loading-spinner loading-md text-primary"></span>
	</div>
</div>
