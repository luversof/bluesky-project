@import net.luversof.web.gate.poe.PoeText

@param boolean reconnecting = false

<%-- 오래 도는 작업(가이드 · 자동 다듬기 · 시뮬레이터)을 보던 중 서버가 다시 뜬 경우(두 게임 공용).
     reconnecting: 아직 응답이 없다 — 폴링은 계속된다. 아니면 서버는 떴지만 작업이 사라졌다. --%>
@if(reconnecting)
	<div class="flex items-center gap-2 text-sm text-base-content/60" data-job-reconnecting>
		<span class="loading loading-spinner loading-xs text-primary"></span>
		<span>${PoeText.isKorean() ? "서버 응답을 기다리는 중입니다. 연결되면 이어서 보여 줍니다." : "Waiting for the server. This resumes once it responds."}</span>
	</div>
@else
	<div data-job-interrupted>
		@template._components.alert(message = PoeText.isKorean() ? "서버가 다시 시작되어 작업이 중단됐습니다. 다시 실행해 주세요." : "The server restarted and the job was lost. Please run it again.", tone = "warning", cssClass = "text-sm")
	</div>
@endif
