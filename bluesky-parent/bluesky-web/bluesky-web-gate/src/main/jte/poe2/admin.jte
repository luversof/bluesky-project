@import net.luversof.web.gate.poe2.dto.Poe2
@import io.github.luversof.boot.context.support.MessageUtil

@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
@param Poe2.Meta meta = null
@param String patch = ""
@param String latestPatch = null
@param boolean upToDate = false
@param java.util.List<net.luversof.web.gate.poe.controller.PoeViewController.DataArtifact> artifacts = java.util.List.of()
@param Long dataLoadedAtEpochMs = null
@param boolean dataStaleInApi = false
@param String dataDir = ""
@param boolean imageMagickInstalled = false
@param boolean engineAvailable = false

!{
	String pageTitle = MessageUtil.getMessage("poe2.admin.title");
	int gems = meta == null || meta.gems() == null ? 0 : meta.gems();
	int uniques = meta == null || meta.uniques() == null ? 0 : meta.uniques();
	int baseItems = meta == null || meta.baseItems() == null ? 0 : meta.baseItems();
	int augments = meta == null || meta.augments() == null ? 0 : meta.augments();
	boolean hasTree = meta != null && Boolean.TRUE.equals(meta.tree());
	boolean hasAtlas = artifacts.stream().anyMatch(a -> "atlas-tree.json".equals(a.file()) && a.exists());
}

<%-- PoE2 데이터 관리 — PoE1 관리 화면(poe/admin.jte)과 같은 구성 · 같은 문구(10-12 C261 — 사용자 지적: 현재/최신 버전 · 데이터 카드 ·
     산출물 · 실행 환경이 PoE2 에만 없었고 단추 이름도 "데이터 추출 실행" 으로 달랐다). 실행은 로그인 사용자만. --%>
@template._layout.poeLayout(
	title = pageTitle,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	menu = "poe2",
	contentPoe = @`
		@template.poe.adminPanel(pageTitle = pageTitle, patch = patch, latestPatch = latestPatch, upToDate = upToDate, dataDir = dataDir,
			gems = gems, uniques = uniques, baseItems = baseItems, hasTree = hasTree, hasAtlas = hasAtlas,
			artifacts = artifacts, dataLoadedAtEpochMs = dataLoadedAtEpochMs, dataStaleInApi = dataStaleInApi,
			imageMagickInstalled = imageMagickInstalled, engineAvailable = engineAvailable, engineHintKey = "poe2.admin.env.engine.hint",
			extraCards = @`
				<%-- PoE2 에만 있는 데이터: 룬 · 영혼 핵 --%>
				@template._components.card(bodyClass = "gap-1 py-4", cssClass = "", body = @`
						<div class="text-xs font-semibold text-base-content/60">${MessageUtil.getMessage("poe2.admin.data.augments")}</div>
						<div class="text-xl font-semibold font-mono">${java.text.MessageFormat.format(MessageUtil.getMessage("common.count"), augments)}</div>
				`)
			`,
			extract = @`
				<div id="poe2Extract" hx-get="/poe2/htmx/admin/status" hx-trigger="load" hx-swap="innerHTML">
					<div class="flex justify-center p-6"><span class="loading loading-spinner loading-md text-primary"></span></div>
				</div>
			`)
	`
)
