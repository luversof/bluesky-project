@import net.luversof.web.gate.poe.dto.PoeBaseItem
@import net.luversof.web.gate.poe.PoeText
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param String patch = ""
@param PoeBaseItem item
@param net.luversof.web.gate.poe.dto.PoeModClass fullMods = null
@param net.luversof.web.gate.poe.dto.PoeEldritch eldritch = null
@param String slug = ""
<%-- 이 베이스를 고른 제작 화면(제작 대상이 아니면 null) --%>
@param String craftUrl = null
@param java.util.List<net.luversof.web.gate.poe.dto.PoeAnointEntry> anoints = null
@param java.util.List<net.luversof.web.gate.poe.dto.PoeEssenceEntry> essences = null
@param java.util.List<net.luversof.web.gate.poe.dto.PoeBenchEntry> bench = null
@param java.util.List<net.luversof.web.gate.poe.dto.PoeUniqueItem> baseUniques = null

!{
	String displayName = PoeText.name(item.nameKo(), item.name());
	String patchLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.gems.patch"), patch);
	boolean ko = PoeText.isKorean();
}

@template._layout.poeLayout(
	title = displayName,
	ctx = ctx,
	contentPoe = @`
		<div class="space-y-4">
			@template._components.pageHeader(title = displayName, size = "text-2xl", cssClass = "", before = @`
				<a href="/poe/items" class="link link-hover text-sm text-base-content/60">← ${MessageUtil.getMessage("poe.items.title")}</a>
			`, after = @`
				@if(ko)<span class="text-base-content/60 text-sm">${item.name()}</span>@endif
				<span class="badge badge-ghost">${patchLabel}</span>
				<%-- 거래소에서 찾기(10-08 C174, 고유 상세 C173 의 짝) — 이 베이스의 고유 아닌 아이템 · 즉시 구입 · 가격순. 거래소 사전에 없는 베이스(tradable=false, 더는 안 떨어지는 옛 베이스 등)는 숨긴다 --%>
			`, actions = @`
				@if(craftUrl != null)
				<a class="btn btn-sm btn-outline" data-base-craft href="${craftUrl}">${MessageUtil.getMessage("poe.items.open.craft")}</a>
				@endif
				@if(!Boolean.FALSE.equals(item.tradable()))
				<a class="btn btn-sm btn-outline" target="_blank" rel="noopener" data-base-trade href="${PoeText.tradeUrl(PoeText.baseTradeQuery(item.nameKo(), item.name()))}" title="${MessageUtil.getMessage("poe.items.trade.title")}">${MessageUtil.getMessage("poe.common.trade.find")}</a>
				@endif
			`)

			<%-- 아이템 그림 + 상세 레이어(게임 툴팁) — 그림은 PoE2 베이스 상세와 같은 자리(10-01: PoE2 에만 있었다). 모드 등급표는 아래 "전체 제작 모드". --%>
			<div class="flex flex-wrap items-start gap-6">
				<img src="/poe-data/poe1/icons/items/${item.slug()}.png?v=${net.luversof.web.gate.poe.config.PoeIconVersion.current()}"
				     class="max-h-64 max-w-40 object-contain drop-shadow-[0_2px_6px_rgba(0,0,0,0.5)]" alt="${item.name()}" data-base-art
				     data-onerror="remove">
				<div>
					@template.poe.htmx.itemDetail(item = item)
				</div>
			</div>

			<%-- poedb 식 — 이 베이스를 쓰는 고유 아이템(호버 툴팁 + 상세 링크) --%>
			@if(baseUniques != null && !baseUniques.isEmpty())
				@template._components.card(cssClass = "", bodyClass = "p-4 block", body = @`
					<div class="mb-2 flex flex-wrap items-baseline gap-2">
						<h2 class="font-semibold text-orange-500">${MessageUtil.getMessage("poe.items.base.uniques")}</h2>
						<span class="text-xs font-mono text-base-content/60">${baseUniques.size()}</span>
					</div>
					<div class="flex flex-wrap gap-x-4 gap-y-1">
						@for(var u : baseUniques)
							<a class="poe-hover font-semibold poe-name-unique link-hover cursor-pointer text-sm"
							   href="/poe/uniques/${u.slug()}"
							   hx-get="/poe/htmx/uniques/detail?slug=${u.slug()}"
							   hx-target="#poePreview"
							   hx-trigger="mouseenter delay:100ms"
							   hx-swap="innerHTML">${PoeText.name(u.nameKo(), u.name())}</a>
						@endfor
					</div>
				`)
			@endif

			<%-- 전체 제작 모드 풀(poedb식) — 장비 클래스만. 큐레이션(위 툴팁)보다 훨씬 많아 별도 섹션으로 --%>
			@if(fullMods != null)
				@template._components.card(cssClass = "", bodyClass = "p-4 block", body = @`
					<div class="mb-2 flex flex-wrap items-baseline gap-2">
						<h2 class="font-semibold">${ko ? "전체 제작 옵션" : "All craftable modifiers"}</h2>
						!{
							// 이 베이스의 속성 변형(힘/민첩/지능…) — 변형마다 붙는 모드가 다르므로 무엇 기준인지 밝힌다
							String variantLabel = "";
							for (var v : fullMods.variants()) {
								if (v.key().equals(fullMods.variant())) variantLabel = ko ? v.nameKo() : v.name();
							}
						}
						<span class="text-sm text-base-content/60">${ko ? PoeText.name(fullMods.nameKo(), fullMods.name()) + (variantLabel.isEmpty() ? "" : " · " + variantLabel + " 변형") + " · 접두 " + fullMods.prefixes().size() + " · 접미 " + fullMods.suffixes().size() : fullMods.name() + (variantLabel.isEmpty() ? "" : " · " + variantLabel) + " · " + fullMods.prefixes().size() + " prefixes · " + fullMods.suffixes().size() + " suffixes"}</span>
						<a class="link link-hover text-sm text-primary ml-auto" href="/poe/mods?itemClass=${java.net.URLEncoder.encode(fullMods.itemClass(), java.nio.charset.StandardCharsets.UTF_8)}">${MessageUtil.getMessage("poe.items.open.mods")}</a>
					</div>
					@template.poe.modFilterBar(scope = "#poeItemModBody", idPrefix = "poeItemMod")
					<div id="poeItemModBody" class="mt-2">
						@template.poe.htmx.modClass(mods = fullMods, showVariants = false, influenceHref = "/poe/items/" + slug + "?", anoints = anoints, essences = essences, bench = bench)
					</div>
				`)
			@endif

			<%-- 섬뜩한 고정 속성(총주교/포식자) — 부여 가능한 슬롯만(방어구·목걸이). 화폐로 붙이는 고정 속성이라 제작 모드와 별도 --%>
			@if(eldritch != null)
				@template._components.card(cssClass = "", bodyClass = "p-4 block", body = @`
					<div class="mb-2 flex flex-wrap items-baseline gap-2">
						<h2 class="font-semibold">${ko ? "섬뜩한 고정 속성" : "Eldritch implicits"}</h2>
						<span class="text-sm text-base-content/60">${ko ? "총주교·포식자 화폐로 부여 — 팩션당 1개씩 최대 2개" : "Exarch + Eater — up to one each"}</span>
					</div>
					@template.poe.htmx.eldritchPools(eldritch = eldritch, ko = ko)
				`)
			@endif
		</div>
	`
)
