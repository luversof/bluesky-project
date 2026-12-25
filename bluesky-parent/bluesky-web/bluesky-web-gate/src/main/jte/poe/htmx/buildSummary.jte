@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.poe.dto.PoeBuild

@param PoeBuild build = null
@param boolean importError = false
@param boolean importErrorPoe2 = false
@param boolean engineAvailable = false

@if(importError && importErrorPoe2)
	@template._components.alert(cssClass = "text-sm", content = @`<a class="link" href="/poe2/build">${MessageUtil.getMessage("poe.build.error.poe2")}</a>`)
@elseif(importError)
	@template._components.alert(message = MessageUtil.getMessage("poe.build.error"), cssClass = "text-sm")
@elseif(build != null)
	!{
		String classLine = net.luversof.web.gate.poe.PoeText.name(build.classNameKo(), build.className())
			+ (build.ascendClassName().isEmpty() ? "" : " · " + net.luversof.web.gate.poe.PoeText.name(build.ascendClassNameKo(), build.ascendClassName()));
		String levelLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.build.summary.level"), build.level());
		String nodesLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.build.summary.tree.nodes"), build.passiveNodeIds().size());
		String nodesParam = String.join(",", build.passiveNodeIds().stream().map(String::valueOf).toList());
	}
	<div class="space-y-4">
		<%-- 캐릭터 요약 --%>
		@template._components.card(bodyClass = "gap-3", cssClass = "", body = @`
				<div class="flex flex-wrap items-center gap-3">
					<h2 class="text-lg font-semibold">${classLine}</h2>
					<span class="badge badge-primary badge-outline">${levelLabel}</span>
					@if(!build.treeVersion().isEmpty())
						<%-- 무자비 트리(3.27.ruthless — PoB GameVersions)는 게임 낱말 '무자비'(ClientStrings LeagueRuthless, 10-29 R8) --%>
						<span class="badge badge-ghost">${MessageUtil.getMessage("poe.build.summary.tree")} ${net.luversof.web.gate.poe.PoeText.isKorean() ? build.treeVersion().replace(".ruthless", " 무자비").replace(".alternate", " 대체") : build.treeVersion().replace(".ruthless", " Ruthless").replace(".alternate", " alternate")}</span>
					@endif
					@if(!build.passiveNodeIds().isEmpty() && build.treeVersion().contains("ruthless"))
						<%-- 트리 화면은 표준 트리라 무자비 노드 번호로 열면 다른 노드가 찍힌다 — 링크는 뺀다(10-29 R8) --%>
						<span class="badge badge-ghost">${nodesLabel}</span>
					@elseif(!build.passiveNodeIds().isEmpty())
						<span class="badge badge-ghost">${nodesLabel}</span>
						<a class="link link-primary text-sm ml-auto" href="${build.treeLink() != null && !build.treeLink().isBlank() ? build.treeLink() : "/poe/tree?nodes=" + nodesParam}">${MessageUtil.getMessage("poe.build.summary.tree.view")}</a>
					@endif
				</div>
				@if(!build.stats().isEmpty())
					<%-- PoE2 요약과 같은 머리(10-12 C276) — 이 수치는 PoB 가 코드에 저장한 값이다(엔진 재계산과 다를 수 있다) --%>
					<h3 class="text-sm font-semibold">${MessageUtil.getMessage("poe.build.stats.saved")}</h3>
					<div class="grid grid-cols-[repeat(auto-fit,minmax(min(8rem,100%),1fr))] sm:grid-cols-4 lg:grid-cols-7 gap-2">
						@for(PoeBuild.PlayerStat stat : build.stats().stream().filter(x -> !net.luversof.web.gate.poe.PoeText.isEmptyStat(x.key(), x.value())).toList())
							<div class="rounded-box bg-base-200/60 px-3 py-2">
								<div class="text-2xs font-semibold text-base-content/60">${MessageUtil.getMessage("poe.build.stat." + stat.key())}</div>
								<div class="text-sm font-semibold font-mono">${net.luversof.web.gate.poe.PoeText.stat(stat.key(), stat.value())}</div>
							</div>
						@endfor
					</div>
				@endif
				@if(engineAvailable)
					<div class="flex items-center gap-2">
						<button type="button" class="btn btn-sm btn-outline btn-primary shrink-0"
						        hx-post="/poe/htmx/build/recalc"
						        hx-include="#poeBuildImport textarea"
						        hx-target="#poeEngineResult"
						        hx-swap="innerHTML"
						        hx-disabled-elt="this">${MessageUtil.getMessage("poe.build.engine.run")}</button>
						<span class="text-xs text-base-content/60">${MessageUtil.getMessage("poe.build.engine.hint")}</span>
					</div>
					<div id="poeEngineResult"></div>
					<%-- 업그레이드 가이드 — 같은 PoB 코드를 기준선으로 "무엇을 바꾸면 얼마나 좋아지는가"를 측정한다(2~4분). --%>
					<div class="flex items-center gap-2">
						<button type="button" class="btn btn-sm btn-outline shrink-0"
						        hx-post="/poe/htmx/build/guide/start"
						        hx-include="#poeBuildImport textarea"
						        hx-target="#poeUpgradeGuide"
						        hx-swap="innerHTML"
						        hx-disabled-elt="this">${MessageUtil.getMessage("poe.build.guide.run")}</button>
						<span class="text-xs text-base-content/60">${MessageUtil.getMessage("poe.build.guide.hint")}</span>
					</div>
					<div id="poeUpgradeGuide"></div>
				@endif
		`)

		<%-- 스킬 그룹 --%>
		@if(!build.skillGroups().isEmpty())
			@template._components.card(bodyClass = "gap-3", cssClass = "", body = @`
					<h2 class="text-sm font-semibold text-base-content/70">${MessageUtil.getMessage("poe.build.skills")}</h2>
					<div class="space-y-2">
						@for(PoeBuild.SkillGroup skillGroup : build.skillGroups())
							<div class="flex flex-wrap items-center gap-1.5 rounded-box bg-base-200/40 px-3 py-2${skillGroup.enabled() ? "" : " opacity-45"}">
								@if(!skillGroup.slot().isEmpty())
									<span class="badge badge-ghost badge-sm shrink-0">${net.luversof.web.gate.poe.PoeText.name(skillGroup.slotKo(), skillGroup.slot())}</span>
								@endif
								@if(!skillGroup.enabled())
									<span class="badge badge-sm shrink-0">${MessageUtil.getMessage("poe.build.disabled")}</span>
								@endif
								@for(PoeBuild.BuildGem gem : skillGroup.gems())
								<%-- 인게임은 젬을 소켓 색(힘 빨강 / 민첩 초록 / 지능 파랑)으로 구분한다. 여기만 액티브=초록·보조=파랑이라
								     같은 젬이 /poe/gems 목록(속성별 색 그룹)과 빌드 화면에서 다른 색으로 보였다.
								     보조 여부는 색이 아니라 흐린 배경으로 구분한다(인게임도 색은 속성 전용). --%>
								!{
									String gemColor = switch (gem.color() == null ? "" : gem.color()) {
										case "red" -> "poe-gem-red";
										case "green" -> "poe-gem-green";
										case "blue" -> "poe-gem-blue";
										default -> "poe-gem-white";
									};
								}
									@if(gem.slug() != null)
										<button type="button"
										        class="badge badge-sm badge-outline cursor-pointer transition-colors hover:bg-base-content/10 ${gemColor}${gem.isSupport() ? " bg-base-content/5" : ""}${Boolean.FALSE.equals(gem.enabled()) ? " opacity-50" : ""}"
										        title="${Boolean.FALSE.equals(gem.enabled()) ? (net.luversof.web.gate.poe.PoeText.isKorean() ? "꺼진 젬" : "Disabled gem") : null}"
										        hx-get="/poe/htmx/gems/detail?slug=${gem.slug()}&level=${gem.level()}"
										        hx-target="#poeBuildDetail"
										        hx-swap="innerHTML">${net.luversof.web.gate.poe.PoeText.name(gem.nameKo(), gem.name())} <span class="opacity-60 font-mono">${gem.level()}/${gem.quality()}</span></button>
									@else
										<%-- 젬 DB 에 없는 스킬(아이템 · 변형 젬이 주는 것)도 한국어 이름(API 가 ActiveSkills 로 채움, 10-29 R8) · 꺼진 젬은 흐리게 --%>
										<span class="badge badge-sm badge-ghost${Boolean.FALSE.equals(gem.enabled()) ? " opacity-50" : ""}" title="${Boolean.FALSE.equals(gem.enabled()) ? (net.luversof.web.gate.poe.PoeText.isKorean() ? "꺼진 젬" : "Disabled gem") : null}">${net.luversof.web.gate.poe.PoeText.name(gem.nameKo(), gem.name())} <span class="opacity-60 font-mono">${gem.level()}/${gem.quality()}</span></span>
									@endif
								@endfor
							</div>
						@endfor
					</div>
			`)
		@endif

		<%-- 장비 --%>
		@if(!build.items().isEmpty())
			@template._components.card(bodyClass = "gap-3", cssClass = "", body = @`
					<h2 class="text-sm font-semibold text-base-content/70">${MessageUtil.getMessage("poe.build.items")}</h2>
					<div class="grid grid-cols-1 sm:grid-cols-2 gap-1.5">
						@for(PoeBuild.BuildItem item : build.items())
														!{
								boolean isUnique = "UNIQUE".equals(item.rarity()) || "RELIC".equals(item.rarity());
								String itemColor = isUnique ? "poe-name-unique"
									: "RARE".equals(item.rarity()) ? "poe-name-rare"
									: "MAGIC".equals(item.rarity()) ? "poe-name-magic" : "poe-name-normal";
								String tipClass = isUnique ? "poe-rar-unique" : "RARE".equals(item.rarity()) ? "poe-rar-rare"
									: "MAGIC".equals(item.rarity()) ? "poe-rar-magic" : "poe-rar-white";
								String tipColor = isUnique ? "#af6025" : "RARE".equals(item.rarity()) ? "#ffff77"
									: "MAGIC".equals(item.rarity()) ? "#8888ff" : "#c8c8c8";
								String displayName = net.luversof.web.gate.poe.PoeText.name(item.nameKo(), item.name());
								String displayBase = net.luversof.web.gate.poe.PoeText.name(item.baseTypeKo(), item.baseType());
								java.util.List<String> displayMods = net.luversof.web.gate.poe.PoeText.lines(item.modLinesKo(), item.modLines());
								java.util.List<String> displayImplicits = net.luversof.web.gate.poe.PoeText.lines(item.implicitLinesKo(), item.implicitLines());
									// 고유는 옵션이 정해져 있어 이름이면 되지만, 고유 주얼(금단의 살점 · 감시자의 눈 · 불가능한 탈출)은 고른 옵션이 곧 그 아이템이다
									boolean showMods = (!isUnique || item.slot().startsWith("Jewel")) && displayMods != null && !displayMods.isEmpty();
								String itemClassLabel = item.base() != null ? net.luversof.web.gate.poe.PoeClassNames.poe1(item.base().itemClassKo(), item.base().itemClass()) : null;
								// 거래소 링크(10-08) — 시뮬레이터 결과도 이 화면에서 열어 사므로 아이템마다. 고유 = 이름, 레어 · 마법 = 베이스 + 옵션(이 수치의 85% 이상)
								String tradeHref = net.luversof.web.gate.poe.PoeText.tradeUrl(item.tradeQuery());
								// 아이템 그림(10-08 C170, PoE2 빌드 카드 짝) — 고유는 고유 그림, 그 밖엔 베이스 그림. 그림이 없으면 칸만 비운다
								String iconSrc = isUnique && item.uniqueSlug() != null ? "/poe-data/poe1/icons/uniques/" + item.uniqueSlug() + ".png?v=" + net.luversof.web.gate.poe.config.PoeIconVersion.current()
									: item.baseSlug() != null ? "/poe-data/poe1/icons/items/" + item.baseSlug() + ".png?v=" + net.luversof.web.gate.poe.config.PoeIconVersion.current() : null;
							}
							@if(isUnique && item.uniqueSlug() != null)
								<%-- 고유도 실제 굴림 수치의 인게임 툴팁(10-04 C139) — 예전엔 고유 일반 상세(범위 값)를 띄워 이 빌드가 실제로 굴린 값 · 타락 · 변이 옵션이 안 보였다 --%>
								<div class="poe-hover flex items-start gap-2 rounded-box bg-base-200/40 px-3 py-2 text-left cursor-help hover:bg-base-200 transition-colors" data-build-unique="${item.uniqueSlug()}">
									<div class="w-10 h-12 shrink-0 flex items-center justify-center" data-build-icon>
										@if(iconSrc != null)<img src="${iconSrc}" class="max-w-10 max-h-12 object-contain" alt="" loading="lazy" data-onerror="remove">@endif
									</div>
									<%-- 이름 줄 / 베이스 줄 분리 — 인게임 아이템 툴팁이 그렇고, 우리 고유 목록도 그렇다.
								     한 줄에 붙여두면 truncate 가 걸릴 때 베이스가 먼저 잘려 무슨 베이스인지 안 보인다. --%>
								<div class="min-w-0 text-sm">
									@if(!item.slot().isEmpty())<div class="text-xs text-base-content/60">${net.luversof.web.gate.poe.PoeText.name(item.slotKo(), item.slot())}</div>@endif
									<div class="flex items-center gap-1 min-w-0"><span class="truncate font-semibold ${itemColor}">${displayName}</span>@if(tradeHref != null)<a class="badge badge-xs badge-outline badge-info shrink-0" target="_blank" rel="noopener" href="${tradeHref}" data-build-trade title="${net.luversof.web.gate.poe.PoeText.isKorean() ? (isUnique ? "이 고유 아이템을 거래소에서 검색(즉시 구입 · 가격순)" : "베이스 + 옵션(이 수치의 85% 이상)으로 거래소 검색(즉시 구입 · 가격순)") : (isUnique ? "Search trade for this unique" : "Search trade — base + mods at 85%+ of these values")}">${MessageUtil.getMessage("poe.common.trade")}</a>@endif</div>
									@if(!item.baseType().equals(item.name()))
										<div class="truncate text-xs text-base-content/60">${displayBase}</div>
									@endif
									@if(showMods)
										<div class="text-2xs leading-4 text-[#8888ff]/80 line-clamp-3">${net.luversof.web.gate.poe.PoeText.cardMods(displayMods)}</div>
									@endif
								</div>
								<div data-poe-tip class="hidden">
									@template.poe.htmx.itemTooltip(rarityClass = tipClass, nameColor = tipColor, rarityBorder = tipColor, name = displayName, base = displayBase, itemClass = itemClassLabel, baseItem = item.base(), modLines = displayMods, implicitLines = displayImplicits, reqImplicits = item.implicitLines(), reqMods = item.modLines(), levelReq = item.levelReq(), defences = item.defences(), modReminders = net.luversof.web.gate.poe.PoeText.isKorean() && item.modLinesKo() != null && !item.modLinesKo().isEmpty() ? item.modRemindersKo() : item.modReminders(), implicitReminders = net.luversof.web.gate.poe.PoeText.isKorean() && item.implicitLinesKo() != null && !item.implicitLinesKo().isEmpty() ? item.implicitRemindersKo() : item.implicitReminders(), corrupted = item.corrupted(), quality = item.quality(), intangibility = item.intangibility(), influences = item.influences(), implicitKinds = item.implicitKinds(), modKinds = item.modKinds(), flavourLines = net.luversof.web.gate.poe.PoeText.lines(item.flavourKo(), item.flavour()))
								</div>
								</div>
							@else
								<div class="poe-hover flex items-start gap-2 rounded-box bg-base-200/40 px-3 py-2 text-left cursor-help hover:bg-base-200 transition-colors">
									<div class="w-10 h-12 shrink-0 flex items-center justify-center" data-build-icon>
										@if(iconSrc != null)<img src="${iconSrc}" class="max-w-10 max-h-12 object-contain" alt="" loading="lazy" data-onerror="remove">@endif
									</div>
									<div class="min-w-0 text-sm">
										@if(!item.slot().isEmpty())<div class="text-xs text-base-content/60">${net.luversof.web.gate.poe.PoeText.name(item.slotKo(), item.slot())}</div>@endif
										<%-- 유니크 행과 같은 구조(이름 줄 / 베이스 줄). 이름도 displayName 으로 — 여긴 원문만 쓰고 있어
										     한글 이름이 있는 아이템에서 유니크 행과 표기가 달랐다. --%>
										<div class="flex items-center gap-1 min-w-0"><span class="truncate font-semibold ${itemColor}">${displayName}</span>@if(tradeHref != null)<a class="badge badge-xs badge-outline badge-info shrink-0" target="_blank" rel="noopener" href="${tradeHref}" data-build-trade title="${net.luversof.web.gate.poe.PoeText.isKorean() ? (isUnique ? "이 고유 아이템을 거래소에서 검색(즉시 구입 · 가격순)" : "베이스 + 옵션(이 수치의 85% 이상)으로 거래소 검색(즉시 구입 · 가격순)") : (isUnique ? "Search trade for this unique" : "Search trade — base + mods at 85%+ of these values")}">${MessageUtil.getMessage("poe.common.trade")}</a>@endif</div>
										@if(!item.baseType().equals(item.name()))
											<div class="truncate text-xs text-base-content/60">${displayBase}</div>
										@endif
										@if(showMods)
											<div class="text-2xs leading-4 text-[#8888ff]/80 line-clamp-3">${net.luversof.web.gate.poe.PoeText.cardMods(displayMods)}</div>
										@endif
									</div>
									<div data-poe-tip class="hidden">
										@template.poe.htmx.itemTooltip(rarityClass = tipClass, nameColor = tipColor, rarityBorder = tipColor, name = displayName, base = displayBase, itemClass = itemClassLabel, baseItem = item.base(), modLines = displayMods, implicitLines = displayImplicits, reqImplicits = item.implicitLines(), reqMods = item.modLines(), levelReq = item.levelReq(), defences = item.defences(), modReminders = net.luversof.web.gate.poe.PoeText.isKorean() && item.modLinesKo() != null && !item.modLinesKo().isEmpty() ? item.modRemindersKo() : item.modReminders(), implicitReminders = net.luversof.web.gate.poe.PoeText.isKorean() && item.implicitLinesKo() != null && !item.implicitLinesKo().isEmpty() ? item.implicitRemindersKo() : item.implicitReminders(), corrupted = item.corrupted(), quality = item.quality(), intangibility = item.intangibility(), influences = item.influences(), implicitKinds = item.implicitKinds(), modKinds = item.modKinds())
									</div>
								</div>
							@endif
							@endfor
					</div>
			`)
		@endif
	</div>
@endif
