@import io.github.luversof.boot.context.support.MessageUtil

@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
@param String patch = ""
@param String latestPatch = null
@param boolean upToDate = false
@param int gemCount = 0
@param int uniqueCount = 0
@param int baseItemCount = 0
@param java.util.List<net.luversof.web.gate.poe.controller.PoeViewController.DataArtifact> artifacts = java.util.List.of()
@param Long dataLoadedAtEpochMs = null
@param boolean dataStaleInApi = false
@param boolean hasTreeData = false
@param boolean hasAtlasData = false
@param String dataDir = ""
@param boolean imageMagickInstalled = false
@param boolean engineAvailable = false

!{
	String pageTitle = MessageUtil.getMessage("poe.admin.title");
}

@template._layout.poeLayout(
	title = pageTitle,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	contentPoe = @`
		<%-- extract: 추출 파이프라인 실행/상태 (고정 래퍼가 interval 폴링, 유휴 시 286 으로 중단) --%>
		@template.poe.adminPanel(pageTitle = pageTitle, patch = patch, latestPatch = latestPatch, upToDate = upToDate, dataDir = dataDir,
			gems = gemCount, uniques = uniqueCount, baseItems = baseItemCount, hasTree = hasTreeData, hasAtlas = hasAtlasData,
			artifacts = artifacts, dataLoadedAtEpochMs = dataLoadedAtEpochMs, dataStaleInApi = dataStaleInApi,
			imageMagickInstalled = imageMagickInstalled, engineAvailable = engineAvailable, engineHintKey = "poe.admin.env.engine.hint",
			extract = @`@template.poe.htmx.extractWrap()`)
	`
)
