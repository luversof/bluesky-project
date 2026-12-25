@import io.github.luversof.boot.context.support.MessageUtil

@param String league = null
@param String snapshot = null
@param String fetchedAt = null
@param boolean stalled = false
<%-- 시뮬레이터 목록 순서 · 미리보기의 근거(두 게임 공용). stalled = poe.ninja 에서 새 스냅샷을 받지 못하는 중 — 자동으로 받는다고 말하지 않는다 --%>
!{
	String fetched = fetchedAt;
	try {
		fetched = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(java.time.Instant.parse(fetchedAt).atZone(java.time.ZoneId.systemDefault()));
	} catch (RuntimeException ignored) {
		// 시각을 못 읽으면 원문 그대로
	}
}
@if(snapshot != null && !snapshot.isBlank())
	<div class="text-xs text-base-content/60" data-sim-snapshot>${java.text.MessageFormat.format(MessageUtil.getMessage("poe.sim.ninja.snapshot"), league == null ? "" : league, snapshot, fetched == null ? "-" : fetched)} · <span class="${stalled ? "text-warning" : ""}">${MessageUtil.getMessage(stalled ? "poe.sim.ninja.stalled" : "poe.sim.ninja.auto")}</span></div>
@endif
