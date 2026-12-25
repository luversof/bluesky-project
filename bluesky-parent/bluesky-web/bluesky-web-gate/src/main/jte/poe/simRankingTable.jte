@import java.util.List
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.poe.PoeText
@import net.luversof.web.gate.poe.dto.PoeGemRank

@param String game
@param List<PoeGemRank> ranking = java.util.List.of()
@param String rankingPatch = ""
@param java.util.List<String> seasons = java.util.List.of()
@param String season = ""
@param String against = ""
@param String againstPatch = ""
@param java.util.Map<String, net.luversof.web.gate.poe.RankCompare.Change> changes = java.util.Map.of()
@param java.util.Map<String, java.util.List<net.luversof.web.gate.poe.dto.PoeJobStatus.SpecChange>> specChanges = java.util.Map.of()

<%-- 젬 DPS 랭킹 표 — PoE1 poe/htmx/simRanking · PoE2 poe2/htmx/ranking 이 같이 쓴다. game 은 URL 앞머리("poe"/"poe2").
     젬 색은 PoE1 red/green/blue, PoE2 str/dex/int 둘 다 받는다. --%>
!{
	String emptyLabel = MessageUtil.getMessage("poe.sim.empty");
	String rankLabel = MessageUtil.getMessage("poe.sim.col.rank");
	String gemLabel = MessageUtil.getMessage("poe.sim.col.gem");
	String weaponLabel = MessageUtil.getMessage("poe.sim.col.weapon");
	String dpsLabel = MessageUtil.getMessage("poe.sim.col.dps");
	String avgLabel = MessageUtil.getMessage("poe.build.stat.averagedamage");
	String speedLabel = MessageUtil.getMessage("poe.build.stat.speed");
	String basisLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.sim.basis"), rankingPatch);
	String gameBase = "/" + game;
}

<div data-ranking-root>
@if(!seasons.isEmpty())
	@template.poe.rankSeasonBar(seasons = seasons, season = season, against = against, url = gameBase + "/htmx/sim/ranking", againstPatch = againstPatch)
@endif
@if(ranking.isEmpty())
	@template._components.emptyState(message = emptyLabel)
@else
	!{ boolean comparing = !against.isBlank(); boolean showSpec = comparing; boolean ko = PoeText.isKorean();
		// 바뀐 젬 = 새로 들어왔거나 DPS · 스펙이 바뀐 젬. 순위만 밀린 젬은 빼야 시즌 차이가 보인다
		java.util.function.Predicate<PoeGemRank> changed = g -> {
			var change = changes.get(g.slug());
			var spec = specChanges.get(g.slug());
			return change == null || change.isChanged() || (spec != null && !spec.isEmpty());
		};
		long changedCount = comparing ? ranking.stream().filter(changed).count() : 0;
	}
	<div class="space-y-2 [&:has([data-changed-only]:checked)_tr[data-unchanged]]:hidden" data-sim-ranking>
		<div class="text-xs text-base-content/60">${basisLabel}</div>
		@if(comparing)
			<label class="inline-flex cursor-pointer items-center gap-1.5 text-xs" title="${MessageUtil.getMessage("poe.ranking.changed.only.title")}">
				<input type="checkbox" class="checkbox checkbox-xs" data-changed-only disabled="${changedCount == 0}">
				${java.text.MessageFormat.format(MessageUtil.getMessage("poe.ranking.changed.only"), changedCount, ranking.size())}
			</label>
		@endif
		@template._components.ui.tableCard(cssClass = "", bodyClass = "p-0 overflow-x-auto block", scrollClass = "", tableClass = "table table-sm", head = @`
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
						@if(showSpec)
							<th class="whitespace-nowrap" title="${MessageUtil.getMessage("poe.ranking.spec.change.title")}">${MessageUtil.getMessage("poe.ranking.spec.change")}</th>
						@endif
		`, rows = @`
					@for(int rankIndex0 = 0; rankIndex0 < ranking.size(); rankIndex0++)
						!{
							PoeGemRank rankEntry = ranking.get(rankIndex0);
							int rankIndex = rankIndex0 + 1;
							String color = rankEntry.color();
							String gemColor = "red".equals(color) || "str".equals(color) ? "#d20000"
									: "green".equals(color) || "dex".equals(color) ? "#00a000"
									: "blue".equals(color) || "int".equals(color) ? "#0064e0" : "#aaaaaa";
						}
						<tr class="hover:bg-base-200/60 transition-colors" data-unchanged="${comparing && !changed.test(rankEntry)}">
							<td class="text-right font-mono text-base-content/60">${rankIndex}</td>
							@template.poe.rankChangeCells(change = changes.get(rankEntry.slug()), comparing = comparing)
							<td>
								<div class="flex gap-1.5 min-w-24">
								<span class="mt-1.5 w-2 h-2 rounded-full shrink-0" style="background:${gemColor}"></span>
								<div class="min-w-0">
								<%-- 이름 호버 → 젬 레이어(#poePreview), 클릭 → 젬 상세 페이지(12-10, 젬 목록 · 최적화 결과와 같은 방식) --%>
								<a class="poe-hover font-semibold link-hover cursor-pointer"
								   href="${gameBase}/gems/${rankEntry.slug()}"
								   hx-get="${gameBase}/htmx/gems/detail?slug=${rankEntry.slug()}"
								   hx-target="#poePreview" hx-trigger="mouseenter delay:100ms" hx-swap="innerHTML">${PoeText.name(rankEntry.nameKo(), rankEntry.name())}</a>
								@if(ko)<span class="block sm:inline text-xs text-base-content/60">${rankEntry.name()}</span>@endif
								@if(rankEntry.part() != null)<span class="block text-xs text-base-content/60" data-rank-part>${MessageUtil.getMessage("poe.sim.ranking.part")}: ${PoeText.name(rankEntry.partKo(), rankEntry.part())}</span>@endif
								</div>
								</div>
							</td>
							<td class="hidden sm:table-cell text-xs text-base-content/60">${rankEntry.weapon() != null ? PoeText.name(rankEntry.weaponKo(), rankEntry.weapon()) : "-"}</td>
							<td class="text-right font-mono font-semibold">${String.format("%,.0f", rankEntry.dps())}</td>
							<td class="text-right font-mono hidden md:table-cell">${String.format("%,.0f", rankEntry.averageDamage())}</td>
							<td class="text-right font-mono hidden md:table-cell">${String.format("%.2f", rankEntry.speed())}</td>
							@if(showSpec)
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
		`)
	</div>
@endif
</div>
