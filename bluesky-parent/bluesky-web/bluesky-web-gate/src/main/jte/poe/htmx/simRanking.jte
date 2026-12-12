@import java.util.List
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.poe.dto.PoeGemRank

@param List<PoeGemRank> ranking = java.util.List.of()
@param String rankingPatch = ""
@param java.util.List<String> seasons = java.util.List.of()
@param String season = ""
@param String against = ""
@param String againstPatch = ""
@param java.util.Map<String, net.luversof.web.gate.poe.RankCompare.Change> changes = java.util.Map.of()
@param java.util.Map<String, java.util.List<net.luversof.web.gate.poe.dto.PoeJobStatus.SpecChange>> specChanges = java.util.Map.of()

!{
	String emptyLabel = MessageUtil.getMessage("poe.sim.empty");
	String rankLabel = MessageUtil.getMessage("poe.sim.col.rank");
	String gemLabel = MessageUtil.getMessage("poe.sim.col.gem");
	String weaponLabel = MessageUtil.getMessage("poe.sim.col.weapon");
	String dpsLabel = MessageUtil.getMessage("poe.sim.col.dps");
	String avgLabel = MessageUtil.getMessage("poe.build.stat.averagedamage");
	String speedLabel = MessageUtil.getMessage("poe.build.stat.speed");
	String basisLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.sim.basis"), rankingPatch);
}

<div data-ranking-root>
@if(!seasons.isEmpty())
	@template.poe.rankSeasonBar(seasons = seasons, season = season, against = against, url = "/poe/htmx/sim/ranking", againstPatch = againstPatch)
@endif
@if(ranking.isEmpty())
	@template._components.emptyState(message = emptyLabel)
@else
	!{ boolean comparing = !against.isBlank(); boolean ko = net.luversof.web.gate.poe.PoeText.isKorean(); }
	<div class="space-y-2">
		<div class="text-xs text-base-content/60">${basisLabel}</div>
		@template._components.card(cssClass = "", bodyClass = "p-0 overflow-x-auto block", body = @`
			<table class="table table-sm">
				<thead>
					<tr>
						<th class="w-14 text-right">${rankLabel}</th>
						@if(comparing)
							<th class="w-14 text-center whitespace-nowrap" title="${MessageUtil.getMessage("poe.ranking.change.title")}">${MessageUtil.getMessage("poe.ranking.change")}</th>
							<th class="w-20 text-right whitespace-nowrap">${MessageUtil.getMessage("poe.ranking.dps.change")}</th>
						@endif
						<th>${gemLabel}</th>
						<th class="hidden sm:table-cell">${weaponLabel}</th>
						<th class="text-right">${dpsLabel}</th>
						<th class="text-right hidden md:table-cell">${avgLabel}</th>
						<th class="text-right hidden md:table-cell">${speedLabel}</th>
						@if(comparing)
							<th class="whitespace-nowrap" title="${MessageUtil.getMessage("poe.ranking.spec.change.title")}">${MessageUtil.getMessage("poe.ranking.spec.change")}</th>
						@endif
					</tr>
				</thead>
				<tbody>
					@for(int rankIndex0 = 0; rankIndex0 < ranking.size(); rankIndex0++)
						!{
							PoeGemRank rankEntry = ranking.get(rankIndex0);
							int rankIndex = rankIndex0 + 1;
							String gemColor = "red".equals(rankEntry.color()) ? "#d20000" : "green".equals(rankEntry.color()) ? "#00a000" : "blue".equals(rankEntry.color()) ? "#0064e0" : "#aaaaaa";
						}
						<tr class="hover:bg-base-200/60 transition-colors">
							<td class="text-right font-mono text-base-content/60">${rankIndex}</td>
							@template.poe.rankChangeCells(change = changes.get(rankEntry.slug()), comparing = comparing)
							<td>
								<span class="inline-block w-2 h-2 rounded-full align-middle mr-1.5" style="background:${gemColor}"></span>
								<%-- 이름 호버 → 젬 레이어(#poePreview), 클릭 → 젬 상세 페이지(12-10, 젬 목록 · 최적화 결과와 같은 방식) --%>
								<a class="poe-hover font-semibold link-hover cursor-pointer"
								   href="/poe/gems/${rankEntry.slug()}"
								   hx-get="/poe/htmx/gems/detail?slug=${rankEntry.slug()}"
								   hx-target="#poePreview" hx-trigger="mouseenter delay:100ms" hx-swap="innerHTML">${net.luversof.web.gate.poe.PoeText.name(rankEntry.nameKo(), rankEntry.name())}</a>
								@if(ko)<span class="text-xs text-base-content/60 ml-1">${rankEntry.name()}</span>@endif
							</td>
							<td class="hidden sm:table-cell text-xs text-base-content/60">${rankEntry.weapon() != null ? rankEntry.weapon() : "-"}</td>
							<td class="text-right font-mono font-semibold">${String.format("%,.0f", rankEntry.dps())}</td>
							<td class="text-right font-mono hidden md:table-cell">${String.format("%,.0f", rankEntry.averageDamage())}</td>
							<td class="text-right font-mono hidden md:table-cell">${String.format("%.2f", rankEntry.speed())}</td>
							@if(comparing)
								!{ java.util.List<net.luversof.web.gate.poe.dto.PoeJobStatus.SpecChange> spec = specChanges.get(rankEntry.slug()); }
								<td class="text-xs min-w-48 max-w-80" data-spec-change>
									@if(spec == null || spec.isEmpty())
										<span class="text-base-content/60">-</span>
									@elseif(spec.size() <= 2)
										@template.poe.specChangeList(changes = spec, ko = ko)
									@else
										@template._components.ui.tooltip(text = MessageUtil.getMessage("poe.ranking.spec.change"), placement = "top", detail = @`@template.poe.specChangeList(changes = spec, ko = ko)`, content = @`@template.poe.specChangeList(changes = spec, limit = 2, ko = ko)<span class="opacity-70 underline decoration-dotted">${java.text.MessageFormat.format(MessageUtil.getMessage("poe.ranking.spec.more"), spec.size() - 2)}</span>`)
									@endif
								</td>
							@endif
						</tr>
					@endfor
				</tbody>
			</table>
		`)
	</div>
@endif
</div>
