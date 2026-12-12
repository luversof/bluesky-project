@import net.luversof.web.gate.poe.dto.PoeUniqueItem
@import net.luversof.web.gate.poe.dto.PoeBaseItem
@import net.luversof.web.gate.poe.PoeText
@import io.github.luversof.boot.context.support.MessageUtil

@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
@param String patch = ""
@param PoeUniqueItem item
@param PoeBaseItem base = null
@param Integer variant = null
@param java.util.List<net.luversof.web.gate.poe.dto.PoeFoulbornGroup> foulborn = null

!{
	String displayName = PoeText.name(item.nameKo(), item.name());
	String patchLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.gems.patch"), patch);
	boolean ko = PoeText.isKorean();
}

@template._layout.poeLayout(
	title = displayName,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	contentPoe = @`
		<div class="space-y-4">
			@template._components.pageHeader(title = displayName, size = "text-2xl", cssClass = "", before = @`
				<a href="/poe/uniques" class="link link-hover text-sm text-base-content/60">← ${MessageUtil.getMessage("poe.uniques.title")}</a>
			`, after = @`
				@if(ko)<span class="text-base-content/60 text-sm">${item.name()}</span>@endif
				<span class="badge badge-ghost">${patchLabel}</span>
				<%-- 거래소에서 찾기(10-08 C173 — 빌드 화면 거래소 링크와 같은 쿼리: 이름 · 즉시 구입 · 가격순) + 최적화 단추. 주얼처럼 최적화 단추가 없는 고유도 거래소는 보인다 --%>
					<a class="btn btn-sm btn-outline" target="_blank" rel="noopener" data-unique-trade href="${net.luversof.web.gate.poe.PoeText.tradeUrl(net.luversof.web.gate.poe.PoeText.uniqueTradeQuery(item.nameKo(), item.name()))}" title="${MessageUtil.getMessage("poe.uniques.trade.title")}">${MessageUtil.getMessage("poe.common.trade.find")}</a>
					@template.poe.htmx.optimizeUniqueLink(item = item, variant = variant)
				</div>
			`, actions = @`
				<div class="flex flex-wrap items-center gap-2">
			`)

			<div class="flex flex-wrap gap-6 items-start">
				<%-- 아이템 그림 — PoE2 고유 상세와 같은 자리(10-01: PoE2 에만 있었다). 고유 그림이 없으면 베이스 그림(목록과 같은 폴백) --%>
				<img src="/poe-data/poe1/icons/uniques/${item.slug()}.png?v=${net.luversof.web.gate.poe.config.PoeIconVersion.current()}"
				     data-fallback-src="/poe-data/poe1/icons/items/${item.iconKey()}.png?v=${net.luversof.web.gate.poe.config.PoeIconVersion.current()}"
				     class="max-h-64 max-w-40 object-contain drop-shadow-[0_2px_6px_rgba(0,0,0,0.5)]" alt="${item.name()}" data-unique-art>
				<%-- 호버 레이어(툴팁)를 그대로 바닥에 --%>
				@template.poe.htmx.uniqueVariants(item = item, base = base, variant = variant, oob = false)

				<div class="flex-1 min-w-0 sm:min-w-[20rem] space-y-4">
					@template._components.card(cssClass = "", bodyClass = "p-4 block", body = @`
						<h2 class="font-semibold mb-2">${MessageUtil.getMessage("poe.uniques.info")}</h2>
						<table class="table table-xs [overflow-wrap:anywhere]">
							<tbody>
								<tr><td class="text-base-content/60">${MessageUtil.getMessage("poe.uniques.info.name")}</td><td>${item.name()}</td></tr>
								<tr><td class="text-base-content/60">${MessageUtil.getMessage("poe.uniques.info.base")}</td><td>
									@if(base != null)
										<a class="link link-hover" href="/poe/items/${base.slug()}">${PoeText.name(item.baseTypeKo(), item.baseType())}</a>
									@else
										${PoeText.name(item.baseTypeKo(), item.baseType())}
									@endif
								</td></tr>
								@if(base != null)
									<tr><td class="text-base-content/60">${MessageUtil.getMessage("poe.uniques.info.class")}</td><td>${net.luversof.web.gate.poe.PoeClassNames.poe1(base.itemClassKo(), base.itemClass())}</td></tr>
								@endif
								@if(item.category() != null)
									<%-- 분류는 목록 칩과 같은 문구로(예전엔 "boots" 원문이 그대로 나왔다 — 10-01) --%>
									<tr><td class="text-base-content/60">${ko ? "분류" : "Category"}</td><td>${MessageUtil.getMessage("poe.uniques.category." + item.category(), item.category())}</td></tr>
								@endif
								<%-- 요구 레벨 — PoE2 고유 상세 정보 표와 같은 행(10-12 C282) --%>
								@if(item.requiredLevel() != null && item.requiredLevel() > 1)
									<tr><td class="text-base-content/60">${MessageUtil.getMessage("poe.gems.detail.required.level")}</td><td>${item.requiredLevel()}</td></tr>
								@endif
								<%-- 리그 출처 — 이 아이템을 얻으려면 해당 리그 기제를 돌려야 한다(목록 배지와 같은 정보) --%>
								@if(item.league() != null && !item.league().isBlank())
									<tr><td class="text-base-content/60">${MessageUtil.getMessage("poe.uniques.info.league")}</td><td>${item.league()}</td></tr>
								@endif
								<%-- 획득 가능 여부 — 지금 리그에서 못 얻는 고유는 그 사실이 스펙만큼 중요하다(시뮬 후보에서도 빠진다) --%>
								@if(item.legacy())
									<tr><td class="text-base-content/60">${ko ? "획득" : "Obtainable"}</td><td class="text-warning">${ko ? "현재 리그 획득 불가 (스탠다드 보관분만)" : "Not obtainable in the current league"}</td></tr>
								@endif
							</tbody>
						</table>
					`)

					<%-- 영문 원문도 **지금 보고 있는 변형** 기준이어야 한다 — 툴팁은 화염인데 원문만 카오스면 같은 화면이 서로 다른 말을 한다 --%>
					!{
						java.util.List<String> engModsPick = item.explicits();
						if (variant != null && item.variants() != null) {
							for (var v : item.variants()) {
								if (v.index() == variant.intValue()) engModsPick = v.explicits();
							}
						}
						// 카드 본문(람다) 안에서 쓰므로 다시 대입하지 않는 변수로 넘긴다
						java.util.List<String> engMods = engModsPick;
					}
					<%-- 인게임 "삿된 XXX" — 이 유니크의 기존 모드를 대체하는 옵션 풀.
					     아이템마다 붙을 수 있는 옵션이 정해져 있어서, 아이템 화면에 함께 있어야 쓸모가 있다. --%>
					@if(foulborn != null && !foulborn.isEmpty())
						@template._components.card(cssClass = "", bodyClass = "p-4 block", body = @`
							<div class="mb-2 flex flex-wrap items-baseline gap-2">
								<h2 class="font-semibold text-fuchsia-500">${ko ? "삿된 고유 속성" : "Foulborn Unique Modifiers"}</h2>
								<span class="text-xs font-mono text-base-content/60">${foulborn.stream().mapToInt(g -> g.mods().size()).sum()}</span>
								<span class="text-xs text-base-content/60">${ko ? "삿된 고유 아이템은 원래 속성 하나가 아래 중 하나로 바뀌어 있습니다" : "A Foulborn version has one original modifier replaced by one of these"}</span>
								<a class="ml-auto link link-hover text-xs text-base-content/60" href="/poe/foulborn?q=${item.name()}">${ko ? "삿된 사전에서 보기 →" : "Open in Foulborn list →"}</a>
							</div>
							<%-- 원본 → 삿된 대비. 인게임 색(삿된 #CD2285)과 취소선으로 "무엇이 밀려나는지" 를 그대로 보여준다 --%>
							!{ java.util.List<net.luversof.web.gate.poe.dto.PoeFoulbornGroup.FoulbornMod> foulMods = foulborn.stream().flatMap(g -> g.mods().stream()).toList(); }
							@template.poe.htmx.foulbornOptions(mods = foulMods)
						`)
					@endif

					@if(ko && engMods != null && !engMods.isEmpty())
						@template._components.card(cssClass = "", bodyClass = "p-4 block", body = @`
							<h2 class="font-semibold mb-2">옵션 원문 (영문)</h2>
							@for(String line : engMods)
								<div class="text-xs text-base-content/60 whitespace-pre-line">${line}</div>
							@endfor
						`)
					@endif
				</div>
			</div>
		</div>
	`
)
