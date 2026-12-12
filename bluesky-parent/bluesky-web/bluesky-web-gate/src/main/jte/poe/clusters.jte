@import java.util.List
@import net.luversof.web.gate.poe.dto.PoeClusterNotable
@import net.luversof.web.gate.poe.PoeText
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.util.CspNonceHolder

@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
@param String patch = ""
@param List<PoeClusterNotable> notables = java.util.List.of()

!{
	String pageTitle = MessageUtil.getMessage("poe.clusters.title");
	String patchLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.gems.patch"), patch);
	boolean ko = PoeText.isKorean();
	// 한국어 화면은 가나다순(10-29 C6 — 영어 이름 순이라 '아드레날린, 선발대, …' 로 섞여 보였다)
	List<PoeClusterNotable> shown = ko
		? notables.stream().sorted(java.util.Comparator.comparing((PoeClusterNotable n) -> n.nameKo() != null ? n.nameKo() : n.name(), java.text.Collator.getInstance(java.util.Locale.KOREAN))).toList()
		: notables;
}

@template._layout.poeLayout(
	title = pageTitle,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	contentPoe = @`
		<div class="space-y-4">
			@template._components.pageHeader(title = pageTitle, size = "text-2xl", cssClass = "", after = @`
				<span class="badge badge-ghost">${patchLabel}</span>
				<span class="text-sm text-base-content/60">${ko ? "스킬 군 주얼 주요 스킬 사전 — " : "Cluster jewel notables — "}<a class="link link-hover text-primary" href="/poe/tree">${ko ? "트리 에디터의 스킬 군 주얼 홈에서 구성 →" : "configure in tree editor →"}</a></span>
				<span class="text-xs font-mono text-base-content/60">${notables.size()}</span>
			`)

			@template._components.card(cssClass = "", bodyClass = "p-3 flex flex-row flex-wrap items-center gap-1.5", body = @`
				<input id="poeClusterSearch" type="search" class="input input-sm input-bordered w-full sm:w-72"
				       placeholder="${ko ? "주요 스킬 검색 (예: 생명력, 투사체)" : "Search notables"}" autocomplete="off" aria-label="${ko ? "주요 스킬 검색" : "Search notables"}">
				<span id="poeClusterCount" class="text-xs font-mono text-base-content/60"></span>
			`)

			<div class="grid gap-2 md:grid-cols-2 [&>*]:min-w-0" id="poeClusterList">
				@for(PoeClusterNotable n : shown)
					!{
						String clusterIcon = n.icon() != null && n.icon().contains("SkillIcons/")
							? "tree/" + n.icon().substring(n.icon().indexOf("SkillIcons/") + 11).toLowerCase().replace("/", "_")
							: null;
					}
					<div class="rounded-lg border border-base-200 bg-base-100 px-3 py-2" data-cluster-notable>
						<%-- 표시(핵심노드 · 고유 주얼 전용 · 생성 안 됨)는 좁은 폭 + 큰 글꼴에서 다음 줄로(10-29 — 320px+글꼴200% 에서 +152px 넘침) --%>
						<div class="flex flex-wrap items-center gap-x-2 gap-y-1">
							@if(clusterIcon != null)
								<img src="/poe-data/poe1/icons/${clusterIcon}" class="w-12 h-12 object-contain shrink-0" alt="" loading="lazy" data-onerror="hide">
							@endif
							<%-- 인게임 색 관례: 주요 스킬 **이름**은 툴팁 제목색(흰색), **스탯 줄**이 모드 파랑(#8888ff).
							     여기만 반대로 이름이 파랑·스탯이 본문색이라 트리 노드 팝업(.poe-popup-title/.poe-popup-stat)과 어긋났다. --%>
							<span class="poe-entry-name font-semibold min-w-0 [overflow-wrap:anywhere]">${PoeText.name(n.nameKo(), n.name())}</span>
							<span class="hidden">${n.name()}</span>
							<%-- 핵심노드 8개(10-23 Q75 — 주요 스킬 선택지에 없는 핵심노드가 주요 스킬과 구분 없이 섞여 있었다, 게임 PassiveSkillSearchKeystone '핵심노드') --%>
							@if(Boolean.TRUE.equals(n.keystone()))<span class="badge badge-ghost badge-xs shrink-0" data-cluster-keystone>${ko ? "핵심노드" : "Keystone"}</span>@endif
							<%-- 핵심노드는 일반 스킬 군 주얼에 안 붙고 고유 소형 스킬 군 주얼(The Siege 등 — PoB Uniques/jewel.lua 'Adds <이름>')에서만 얻는다(10-29 C5) --%>
							@if(Boolean.TRUE.equals(n.keystone()))<span class="badge badge-ghost badge-xs shrink-0">${ko ? "고유 주얼 전용" : "Unique jewels only"}</span>@endif
							<%-- 모드 가중치 0 — 새로 나오지 않지만 옛 주얼엔 남아 있어 지우지 않고 알린다(10-29 C2) --%>
							@if(Boolean.TRUE.equals(n.retired()))<span class="badge badge-ghost badge-xs shrink-0" data-cluster-retired>${ko ? "더 이상 생성되지 않음" : "No longer drops"}</span>@endif
						</div>
						!{List<String> clusterLines = ko && n.statsKo() != null && !n.statsKo().isEmpty() ? n.statsKo() : n.stats();}
						@for(String line : clusterLines)
							<div class="poe-entry-stat text-xs whitespace-pre-line">$unsafe{PoeText.highlightValues(line)}</div>
						@endfor
					</div>
				@endfor
			</div>
			<script nonce="${CspNonceHolder.getNonce()}">
				(function () {
					var search = document.getElementById("poeClusterSearch");
					var count = document.getElementById("poeClusterCount");
					function apply() {
						var q = (search.value || "").trim().toLowerCase().replace(/[ \t\u00a0]+/g, ""); // 띄어쓰기 무시(10-02 C25)
						var rows = document.querySelectorAll("#poeClusterList [data-cluster-notable]");
						var shown = 0;
						rows.forEach(function (r) {
							var hit = !q || r.textContent.toLowerCase().replace(/[ \t\u00a0]+/g, "").indexOf(q) !== -1;
							r.style.display = hit ? "" : "none";
							if (hit) shown++;
						});
						count.textContent = q ? shown + " / " + rows.length : "";
					}
					// URL q= 동기화(#133 관례)
					function syncUrl() {
						var url = new URL(location.href);
						var q = (search.value || "").trim();
						if (q) url.searchParams.set("q", q); else url.searchParams.delete("q");
						history.replaceState(history.state, "", url);
					}
					search.addEventListener("input", function () { apply(); syncUrl(); });
					var initParams = new URLSearchParams(location.search);
					if (initParams.get("q")) { search.value = initParams.get("q"); apply(); }
				})();
			</script>
		</div>
	`)
