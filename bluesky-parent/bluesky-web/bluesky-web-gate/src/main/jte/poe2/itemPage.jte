@import net.luversof.web.gate.poe2.dto.Poe2
@import net.luversof.web.gate.poe.PoeText
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param Poe2.Meta meta = null
@param Poe2.BaseItem base
@param Poe2.ModPool pool = null
@param java.util.List<Poe2.Unique> baseUniques = java.util.List.of()

!{ String title = PoeText.name(base.nameKo(), base.name()); }

<%-- PoE2 베이스 상세 — 툴팁 + 이 베이스에 붙을 수 있는 옵션(접두 · 접미 등급 표). --%>
@template._layout.poeLayout(
	title = title,
	ctx = ctx,
	menu = "poe2",
	contentPoe = @`
		<div class="space-y-4">
			<%-- 거래소에서 찾기(10-08 C174, PoE1 베이스 상세 짝 · 고유 상세 C173 과 같은 자리) — 리그가 주소 경로에 들어간다. 거래소 사전에 없는 베이스(룬벼림 · 고유 전용 · 미출시)는 숨긴다 --%>
			@template.poe2.header(title = title, meta = meta, backHref = "/poe2/items", backLabel = MessageUtil.getMessage("poe2.items.title"),
				subtitle = PoeText.isKorean() ? base.name() : null, actions = @`
				@if(pool != null)
				<a class="btn btn-sm btn-outline" data-base-craft href="/poe2/craft?pool=${java.net.URLEncoder.encode(pool.key(), java.nio.charset.StandardCharsets.UTF_8)}&base=${java.net.URLEncoder.encode(base.name(), java.nio.charset.StandardCharsets.UTF_8)}">${MessageUtil.getMessage("poe.items.open.craft")}</a>
				@endif
				@if(!Boolean.FALSE.equals(base.tradable()))
				<a class="btn btn-sm btn-outline" target="_blank" rel="noopener" data-base-trade href="${PoeText.trade2Url(meta == null ? null : meta.tradeLeague(), PoeText.baseTradeQuery(base.nameKo(), base.name()))}" title="${MessageUtil.getMessage("poe.items.trade.title")}">${MessageUtil.getMessage("poe.common.trade.find")}</a>
				@endif
			`)
			<div class="flex flex-wrap items-start gap-6">
				@if(base.image() != null)
					<img src="/poe-data/poe2/icons/${base.image()}" class="max-h-64 max-w-40 object-contain drop-shadow-[0_2px_6px_rgba(0,0,0,0.5)]" alt="${base.name()}">
				@endif
				<div class="max-w-md w-full sm:w-auto">
					@template.poe2.htmx.itemTooltip(base = base)
				</div>
			</div>
			<%-- poedb 식 — 이 베이스를 쓰는 고유 아이템(호버 툴팁 + 상세 링크). PoE1 베이스 상세와 같은 구획·마크업(10-01) --%>
			@if(baseUniques != null && !baseUniques.isEmpty())
				<div class="surface p-4" data-base-uniques>
					<div class="mb-2 flex flex-wrap items-baseline gap-2">
						<h2 class="font-semibold text-orange-500">${MessageUtil.getMessage("poe.items.base.uniques")}</h2>
						<span class="text-xs font-mono text-base-content/60">${baseUniques.size()}</span>
					</div>
					<div class="flex flex-wrap gap-x-4 gap-y-1">
						@for(Poe2.Unique u : baseUniques)
							<a class="poe-hover font-semibold poe-name-unique link-hover cursor-pointer text-sm"
							   href="/poe2/uniques/${u.slug()}"
							   hx-get="/poe2/htmx/uniques/detail?slug=${u.slug()}"
							   hx-target="#poePreview"
							   hx-trigger="mouseenter delay:100ms"
							   hx-swap="innerHTML">${PoeText.name(u.nameKo(), u.name())}</a>
						@endfor
					</div>
				</div>
			@endif
			@if(pool != null)
				<div class="flex flex-wrap items-baseline gap-2 pt-2">
					<h2 class="text-lg font-semibold">${MessageUtil.getMessage("poe2.items.pool")}</h2>
					<%-- PoE1 베이스 상세와 같은 바로가기 + 검색·레벨 막대(10-01) --%>
					<a class="link link-hover text-sm text-primary ml-auto" href="/poe2/mods?key=${java.net.URLEncoder.encode(pool.key(), java.nio.charset.StandardCharsets.UTF_8)}">${MessageUtil.getMessage("poe.items.open.mods")}</a>
				</div>
				@template.poe.modFilterBar(scope = "#poe2ItemModBody", idPrefix = "poe2ItemMod")
				<div id="poe2ItemModBody">
					@template.poe2.htmx.modPool(pool = pool, nested = true)
				</div>
			@endif
		</div>
	`
)
