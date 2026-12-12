@import java.util.List

@param boolean isAuthenticated = false
@param boolean available = false
@param boolean running = false
@param String status = "IDLE"
@param int progressDone = 0
@param int progressTotal = 0
@param List<String> logLines = java.util.List.of()

@template.poe.simStatusPanel(isAuthenticated = isAuthenticated, available = available, running = running, status = status,
	progressDone = progressDone, progressTotal = progressTotal, logLines = logLines,
	rankingUrl = "/poe/htmx/sim/ranking", rankingTarget = "#poeSimRanking",
	runUrl = "/poe/htmx/sim/run", wrapTarget = "#poeSimStatusWrap")
