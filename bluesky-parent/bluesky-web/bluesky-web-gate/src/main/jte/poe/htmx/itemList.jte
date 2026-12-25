@import java.util.List
@import net.luversof.web.gate.poe.dto.PoeBaseItem
@import io.github.luversof.boot.context.support.MessageUtil

@param List<PoeBaseItem> items
@param int totalCount = 0
@param int matchedCount = 0
@param String listQ = ""
@param String listItemClass = "all"
@param int nextLimit = 0
@param String attr = "all"

!{
	String countLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.list.count"), items.size(), totalCount);
	String emptyLabel = MessageUtil.getMessage("poe.list.empty");
	boolean capped = matchedCount > items.size();
	String moreLabel = capped ? java.text.MessageFormat.format(MessageUtil.getMessage("poe.items.list.more"), Math.min(nextLimit, matchedCount) - items.size()) : null;
	String moreUrl = "/poe/htmx/items?limit=" + nextLimit
		+ "&q=" + java.net.URLEncoder.encode(listQ, java.nio.charset.StandardCharsets.UTF_8)
		+ "&itemClass=" + java.net.URLEncoder.encode(listItemClass, java.nio.charset.StandardCharsets.UTF_8)
		+ "&attr=" + java.net.URLEncoder.encode(attr == null ? "all" : attr, java.nio.charset.StandardCharsets.UTF_8); // 더 보기가 방어구 속성 필터를 풀던 것(10-13 C306)
	String cappedLabel = capped ? java.text.MessageFormat.format(MessageUtil.getMessage("poe.items.list.capped"), matchedCount, items.size()) : null;
}

@if(totalCount == 0)
	@template._components.emptyState(message = MessageUtil.getMessage("poe.gems.no.data"), action = @`<a href="/poe/admin" class="btn btn-sm btn-outline">${MessageUtil.getMessage("layout.menu.poe.admin")}</a>`)
@else
<div class="text-xs text-base-content/60 mb-2">${capped ? cappedLabel : countLabel}</div>
@if(items.isEmpty())
	@template._components.emptyState(message = emptyLabel)
@else
	<%-- poedb 식 목록 — 인게임 아이템 슬롯(어두운 배경 프레임)에 큰 아이콘 + 이름/스탯. 아이콘을 확대(72px)해 스캔성 강화 --%>
	<div class="grid grid-cols-1 md:grid-cols-2 gap-3">
		@for(PoeBaseItem item : items)
			!{
				String displayName = net.luversof.web.gate.poe.PoeText.name(item.nameKo(), item.name());
				// ⚠ 로케일 무시하고 itemClassKo 를 쓰면 EN 화면에도 "투구"가 그대로 나온다(실측 86건).
				String displayClass = net.luversof.web.gate.poe.PoeClassNames.poe1(item.itemClassKo(), item.itemClass());
				// 카드 요약 수치: 방어구는 방어 스탯, 무기는 피해/공속
				StringBuilder summary = new StringBuilder();
				boolean koSum = net.luversof.web.gate.poe.PoeText.isKorean(); // 한국어면 게임 낱말(Q105)
				if (item.armour() != null) {
					if (item.armour().block() > 0) summary.append(net.luversof.web.gate.poe.PoeText.isKorean() ? "막기 " : "Block ").append(item.armour().block()).append("%  ");
					if (item.armour().armourMax() > 0) summary.append(koSum ? "방어도 " : "AR ").append(item.armour().armourMin()).append("-").append(item.armour().armourMax()).append("  ");
					if (item.armour().evasionMax() > 0) summary.append(koSum ? "회피 " : "EV ").append(item.armour().evasionMin()).append("-").append(item.armour().evasionMax()).append("  ");
					if (item.armour().energyShieldMax() > 0) summary.append(koSum ? "에너지 보호막 " : "ES ").append(item.armour().energyShieldMin()).append("-").append(item.armour().energyShieldMax()).append("  ");
					if (item.armour().wardMax() > 0) summary.append(koSum ? "수호 " : "WD ").append(item.armour().wardMin()).append("-").append(item.armour().wardMax());
				}
				if (item.weapon() != null) {
					// 물리 DPS = 평균 물리피해 × 초당공격(무기 비교 핵심 지표). 피해/공속/치명타 뒤에 붙인다.
					double pdps = (item.weapon().damageMin() + item.weapon().damageMax()) / 2.0 * item.weapon().attacksPerSecond();
					summary.append(item.weapon().damageMin()).append("-").append(item.weapon().damageMax())
						.append(" · ").append(koSum ? "초당 " + String.format("%.2f", item.weapon().attacksPerSecond()) + "회" : String.format("%.2f", item.weapon().attacksPerSecond()) + "/s")
						.append(" · ").append(String.format("%.2f", item.weapon().critChance())).append("%")
						.append(" · ").append(Math.round(pdps)).append(" DPS");
				}
				if (item.flask() != null) {
					if (item.flask().lifePerUse() > 0) summary.append(koSum ? "생명력 " : "Life ").append(item.flask().lifePerUse()).append("  ");
					if (item.flask().manaPerUse() > 0) summary.append(koSum ? "마나 " : "Mana ").append(item.flask().manaPerUse()).append("  ");
					if (item.flask().durationSeconds() > 0) summary.append(String.format(java.util.Locale.ROOT, "%.1f", item.flask().durationSeconds())).append(koSum ? "초" : "s");
				}
			}
			<div class="poe-hover card cursor-pointer transition-colors duration-300 hover:border-primary/40 hover:duration-75"
			     hx-get="/poe/htmx/items/detail?slug=${item.slug()}"
			     hx-target="#poePreview"
			     hx-trigger="mouseenter delay:100ms"
			     hx-swap="innerHTML">
				<div class="card-body p-3 gap-1">
					<div class="flex gap-3 items-start">
						<%-- 인게임 아이템 슬롯 프레임 — 크기를 인벤토리 칸 비율(투구 2x2/갑옷 2x3/양손 2x4 등)로. 파일명 = 베이스 slug --%>
						!{ int[] cells = net.luversof.web.gate.poe.PoeText.invCells(item.itemClass()); int unit = 58; }
						<div class="poe-item-slot shrink-0" style="width:${cells[0] * unit}px;height:${cells[1] * unit}px">
							<img src="/poe-data/poe1/icons/items/${item.slug()}.png?v=${net.luversof.web.gate.poe.config.PoeIconVersion.current()}" class="max-w-full max-h-full object-contain drop-shadow-[0_1px_3px_rgba(0,0,0,0.7)]" alt="" loading="lazy">
						</div>
						<div class="min-w-0 flex-1 space-y-1">
					<div class="flex items-baseline gap-2 flex-wrap">
						<%-- 이름 클릭 → 상세 페이지 --%>
						<a class="font-semibold text-base truncate link-hover" href="/poe/items/${item.slug()}" title="${item.name()}">${displayName}</a>
						@if(net.luversof.web.gate.poe.PoeText.isKorean())
							<span class="text-xs text-base-content/60 shrink-[99999] truncate">${item.name()}</span>
						@endif
						<span class="badge badge-xs badge-ghost ml-auto shrink-0">${displayClass}</span>
					</div>
					<div class="flex items-center flex-wrap gap-x-2 text-sm text-base-content/70">
						@if(!summary.isEmpty())<span class="font-mono min-w-0" data-card-summary>${summary.toString()}</span>@endif
						@template.poe.cardRequirements(level = item.requiredLevel(), str = item.reqStr(), dex = item.reqDex(), intel = item.reqInt(), afterSummary = !summary.isEmpty())
					</div>
					@if(!item.implicits().isEmpty())
						@for(var implicit : item.implicits())
							<p class="text-xs leading-5 text-sky-600/80 dark:text-sky-300/80" data-card-implicit>${net.luversof.web.gate.poe.PoeText.name(implicit.ko(), implicit.en())}</p>
						@endfor
					@endif
						</div>
					</div>
				</div>
			</div>
		@endfor
	</div>
@endif

	@if(capped)
		<%-- 더 보기 — 상한(90)만 두고 더 볼 방법이 없으면 1,268개 중 나머지는 검색어를 정확히 아는
		     사람만 도달할 수 있었다. 한 단계(90개)씩 늘려 같은 목록 자리에 다시 그린다. --%>
		<div class="flex justify-center pt-3">
			<button type="button" class="btn btn-sm btn-outline"
			        hx-get="${moreUrl}"
			        hx-target="#poeItemList"
			        hx-swap="innerHTML"
			        hx-disabled-elt="this">${moreLabel}</button>
		</div>
	@endif
@endif
