@import java.util.List
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.util.CspNonceHolder

@param String game = "poe"
@param boolean isAuthenticated = false
@param boolean available = false
@param boolean running = false
@param boolean watching = false
@param String status = "IDLE"
@param int attempt = 1
@param List<String> logLines = java.util.List.of()
@param String latestPatch = null
@param boolean outdated = false
@param String dataPatch = null
@param String pobVersion = null
@param String cdnBadge = null

!{
	String gameBase = "/" + game;
	// 최신과 다르면 버튼에 목표 버전 표기(원클릭 갱신), 같으면 재추출
	String runLabel = outdated
		? java.text.MessageFormat.format(MessageUtil.getMessage("poe.admin.extract.run.latest"), latestPatch)
		: MessageUtil.getMessage("poe.admin.extract.run");
	String runningLabel = MessageUtil.getMessage("poe.admin.extract.running");
	String descriptionLabel = MessageUtil.getMessage("poe2".equals(game) ? "poe2.admin.desc" : "poe.admin.extract.desc");
	String unavailableLabel = MessageUtil.getMessage("poe.admin.extract.unavailable");
	String loginRequiredLabel = MessageUtil.getMessage("stock.label.login.required");
	String statusSuccessLabel = MessageUtil.getMessage("poe.admin.extract.status.success");
	String statusFailedLabel = MessageUtil.getMessage("poe.admin.extract.status.failed");
}

<%-- 데이터 갱신 상태 — PoE1 · PoE2 관리 화면 공용(game). extractWrap 이 3초마다 다시 부르고, 쉬는 중이면 서버가 286 으로 멈춘다.
     watching: 도는 것을 본 화면 — 배포로 pod 가 바뀌어 잠깐 "안 도는 중" 이어도, 새 pod 가 이어서 돌 때까지 계속 묻는다 --%>
<div>
	@if(watching)<input type="hidden" name="watching" value="true">@endif
	@template._components.card(bodyClass = "gap-3", cssClass = "", body = @`
			<%-- 버전 비교 — 갱신 버튼 바로 옆. 최신이어도 "검사 결과"를 보여야 사용자가 확인 여부를 안다. --%>
			<div class="flex flex-wrap items-center gap-2 text-xs">
				<span class="text-base-content/60">${MessageUtil.getMessage("poe.admin.version.current")}</span>
				<span class="font-mono font-semibold">${dataPatch == null ? "-" : dataPatch}</span>
				<span class="text-base-content/60">→</span>
				<span class="text-base-content/60">${MessageUtil.getMessage("poe.admin.version.latest")}</span>
				<span class="font-mono font-semibold ${outdated ? "text-warning" : ""}">${latestPatch == null ? "?" : latestPatch}</span>
				@if(latestPatch == null)
					<span class="badge badge-ghost badge-sm">${MessageUtil.getMessage("poe.admin.version.unknown")}</span>
				@elseif(outdated)
					<span class="badge badge-warning badge-sm">${java.text.MessageFormat.format(MessageUtil.getMessage("poe.admin.version.outdated"), latestPatch)}</span>
				@else
					<span class="badge badge-success badge-outline badge-sm">${MessageUtil.getMessage("poe.admin.version.uptodate")}</span>
				@endif
				@if(pobVersion != null)
					<span class="badge badge-ghost badge-sm" title="${net.luversof.web.gate.poe.PoeText.isKorean() ? "PoB 계산 엔진 버전(시뮬 트리 기준)" : "PoB calc engine version (sim tree basis)"}">PoB ${pobVersion}</span>
				@endif
				<%-- PoE2 만 — 한국 IP 가 패치를 받는 카카오 CDN 번호 --%>
				@if(cdnBadge != null)
					<span class="badge badge-ghost badge-sm">${cdnBadge}</span>
				@endif
			</div>
			<div class="flex flex-wrap items-center gap-3">
				<div class="text-sm leading-6 text-base-content/60 min-w-0 flex-1">${descriptionLabel}</div>
				@if(!available)
					<span class="badge badge-ghost">${unavailableLabel}</span>
				@elseif(!isAuthenticated)
					<span class="badge badge-ghost">${loginRequiredLabel}</span>
				@elseif(running)
					<button type="button" class="btn btn-primary btn-sm" disabled>
						<span class="loading loading-spinner loading-xs"></span> ${runningLabel}
					</button>
				@else
					<button type="button" class="btn btn-sm ${outdated ? "btn-warning" : "btn-primary"}"
					        hx-post="${gameBase}/htmx/admin/extract"
					        hx-target="#poeExtractStatusWrap"
					        hx-swap="outerHTML">${runLabel}</button>
				@endif
				@if("SUCCESS".equals(status) && !running)
					<span class="badge badge-success badge-outline">${statusSuccessLabel}</span>
				@elseif("PARTIAL".equals(status) && !running)
					<span class="badge badge-warning badge-outline">${MessageUtil.getMessage("poe.admin.extract.status.partial")}</span>
				@elseif("FAILED".equals(status) && !running)
					<span class="badge badge-error badge-outline">${statusFailedLabel}</span>
				@endif
				@if(watching && !running)
					<span class="badge badge-info badge-outline">${MessageUtil.getMessage("poe.admin.extract.waiting")}</span>
				@endif
				<%-- 배포로 끊긴 갱신을 새 pod 가 이어서 돈 실행 — 그 줄은 로그 맨 앞이라 금방 밀려나므로 결과 옆에 남긴다 --%>
				@if(attempt > 1)
					<span class="badge badge-info badge-outline">${java.text.MessageFormat.format(MessageUtil.getMessage("poe.admin.extract.resumed"), attempt)}</span>
				@endif
			</div>
			@if(!logLines.isEmpty())
				<pre id="poeExtractLog" class="max-h-72 overflow-y-auto rounded-box border border-base-300 bg-base-200 text-base-content/80 p-3 text-xs leading-5 whitespace-pre-wrap">@for(String logLine : logLines)${logLine}
@endfor</pre>
				<%-- 폴링 스왑마다 pre 가 새로 생겨 스크롤이 최상단으로 리셋(사용자 지적) — tail 추적:
				     기본은 맨 아래(새 라인)를 따라가고, 사용자가 위로 올려 읽는 중이면 그 위치를 유지, 다시 바닥 근처로 내리면 추적 재개 --%>
				<script nonce="${CspNonceHolder.getNonce()}">
					(function () {
						var el = document.getElementById("poeExtractLog");
						if (!el) return;
						var s = window.__poeExtractLogScroll;
						if (s && !s.atBottom) {
							el.scrollTop = s.top;
						} else {
							el.scrollTop = el.scrollHeight;
						}
						el.addEventListener("scroll", function () {
							window.__poeExtractLogScroll = {
								top: el.scrollTop,
								atBottom: el.scrollHeight - el.scrollTop - el.clientHeight < 24
							};
						});
					})();
				</script>
			@endif
	`)
</div>
