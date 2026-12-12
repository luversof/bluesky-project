@import java.util.List

@param boolean isAuthenticated = false
@param boolean available = false
@param boolean running = false
@param String status = "IDLE"
@param int progressDone = 0
@param int progressTotal = 0
@param List<String> logLines = java.util.List.of()

<%-- PoE2 젬 랭킹 배치 상태 — PoE1 과 같은 공용 poe/simStatusPanel. URL·id 만 poe2. --%>
@template.poe.simStatusPanel(isAuthenticated = isAuthenticated, available = available, running = running, status = status,
	progressDone = progressDone, progressTotal = progressTotal, logLines = logLines,
	rankingUrl = "/poe2/htmx/sim/ranking", rankingTarget = "#poe2SimRanking",
	runUrl = "/poe2/htmx/sim/ranking/run", wrapTarget = "#poe2RankingStatusWrap")
