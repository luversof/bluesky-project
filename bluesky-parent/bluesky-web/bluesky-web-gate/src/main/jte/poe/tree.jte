@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param String patch = ""
@param boolean hasTreeData = false
@param java.util.List<net.luversof.web.gate.poe.dto.PoeGem> activeGems = java.util.List.of()
<%-- 트리 계산에 미리 고를 주 스킬(빌드의 "트리에서 보기" 가 skill= 로 넘긴다) --%>
@param String evalGem = null
@param java.util.List<net.luversof.web.gate.poe.dto.PoeUniqueItem> jewelUniques = java.util.List.of()
@param java.util.List<String> treeVersions = java.util.List.of()
@param String activeVer = ""
@param String activePatch = ""
@param String treeSrc = "/poe-data/poe1/passive-tree.json"
@param String spritesSrc = "/poe-data/poe1/tree-sprites-skill.json"

!{
	String pageTitle = MessageUtil.getMessage("poe.tree.title");
	String patchLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.gems.patch"), patch);
	String legendKeystoneLabel = MessageUtil.getMessage("poe.tree.legend.keystone");
	String legendNotableLabel = MessageUtil.getMessage("poe.tree.legend.notable");
	String legendJewelLabel = MessageUtil.getMessage("poe.tree.legend.jewel");
	String legendMasteryLabel = MessageUtil.getMessage("poe.tree.legend.mastery");
}

@template._layout.poeLayout(
	title = pageTitle,
	ctx = ctx,
	contentPoe = @`
		<div class="space-y-4">
			@template.poe.treeHeader(title = pageTitle, patchLabel = patchLabel, treeVersions = treeVersions, activeVer = activeVer, activePatch = activePatch)


			@if(!hasTreeData)
				@template._components.emptyState(message = MessageUtil.getMessage("poe.gems.no.data"), hint = "tools/poe-extract: node parse-tree.mjs")
			@else
				<div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-base-content/60">
					@template.poe.treeHint()
					<span class="ml-auto flex flex-wrap items-center gap-3">
						<span><span class="inline-block w-2.5 h-2.5 rounded-full align-[-1px]" style="background:#cf6642"></span> ${legendKeystoneLabel}</span>
						<span><span class="inline-block w-2.5 h-2.5 rounded-full align-[-1px]" style="background:#d4a94e"></span> ${legendNotableLabel}</span>
						<span><span class="inline-block w-2.5 h-2.5 rounded-full align-[-1px]" style="background:#4ec9d4"></span> ${legendJewelLabel}</span>
						<span><span class="inline-block w-2.5 h-2.5 rounded-full align-[-1px]" style="background:#9a6ad4"></span> ${legendMasteryLabel}</span>
					</span>
				</div>
				<div id="poeTreeShell" class="bg-base-100">
				<%-- 좁은 화면에서는 이 툴바가 7줄로 쌓여 화면의 2/3 를 먹고 트리가 하단 320px 에 갇혔다
				     (실측 390x820: 캔버스 top=548 · h=320). 모바일에서만 접고 데스크톱은 그대로 편다.
				     포인트 표시는 접힘과 무관하게 항상 보이도록 details 밖에 둔다. --%>
				<%-- 중간 폭에선 포인트를 도구 아래 줄로 — 옆에 두면 글이 길 때 도구가 절반 폭에 쌓인다 --%>
				<div class="flex items-start gap-2 mb-2 sm:max-xl:flex-col">
					<details class="poe-tools min-w-0 flex-1">
						<summary class="btn btn-sm btn-outline sm:hidden">${MessageUtil.getMessage("poe.tree.tool.toggle")}</summary>
						<div class="flex flex-wrap items-center gap-2 pt-2 sm:pt-0">
					<input id="poeTreeSearch" type="text" title="${MessageUtil.getMessage("poe.tree.search.title")}" class="input input-sm input-bordered w-full sm:w-52" placeholder="${MessageUtil.getMessage("poe.tree.search")}" aria-label="${MessageUtil.getMessage("poe.tree.search")}">
					<span id="poeTreeSearchCount" class="empty:hidden text-xs font-mono text-base-content/60" aria-live="polite"></span>
					<span id="poeTreeNotice" class="empty:hidden text-xs font-mono text-warning"></span>
					<select id="poeTreeClass" class="select select-sm select-bordered" title="${MessageUtil.getMessage("poe.tree.class")}">
						<option value="0">${net.luversof.web.gate.poe.PoeText.name("사이온", "Scion")}</option>
						<option value="1">${net.luversof.web.gate.poe.PoeText.name("머라우더", "Marauder")}</option>
						<option value="2">${net.luversof.web.gate.poe.PoeText.name("레인저", "Ranger")}</option>
						<option value="3">${net.luversof.web.gate.poe.PoeText.name("위치", "Witch")}</option>
						<option value="4">${net.luversof.web.gate.poe.PoeText.name("듀얼리스트", "Duelist")}</option>
						<option value="5">${net.luversof.web.gate.poe.PoeText.name("템플러", "Templar")}</option>
						<option value="6">${net.luversof.web.gate.poe.PoeText.name("쉐도우", "Shadow")}</option>
					</select>
					<select id="poeTreeAscend" class="min-w-26 select select-sm select-bordered" title="${MessageUtil.getMessage("poe.tree.ascendancy")}"></select>
					<select id="poeTreeBloodline" class="min-w-33 select select-sm select-bordered" title="${MessageUtil.getMessage("poe.tree.bloodline")}"></select>
					<button id="poeTreeUndo" type="button" class="btn btn-sm btn-ghost" disabled title="Ctrl+Z">${MessageUtil.getMessage("poe.tree.tool.undo")}</button>
					<button id="poeTreeRedo" type="button" class="btn btn-sm btn-ghost" disabled title="Ctrl+Shift+Z">${MessageUtil.getMessage("poe.tree.tool.redo")}</button>
					<button id="poeTreeReset" type="button" class="btn btn-sm btn-ghost">${MessageUtil.getMessage("poe.tree.tool.reset")}</button>
					<button id="poeTreeAnoint" type="button" class="btn btn-sm btn-ghost" title="${MessageUtil.getMessage("poe.tree.anoint.title")}">${MessageUtil.getMessage("poe.tree.anoint")}</button>
					<button id="poeTreeStatsToggle" type="button" class="btn btn-sm btn-ghost">${MessageUtil.getMessage("poe.tree.tool.stats")}</button>
					<input id="poeTreeImport" type="text" class="input input-sm input-bordered w-full sm:w-56" placeholder="${MessageUtil.getMessage("poe.tree.import.placeholder")}" aria-label="${MessageUtil.getMessage("poe.tree.import.placeholder")}">
					<button id="poeTreeImportGo" type="button" class="btn btn-sm btn-ghost">${MessageUtil.getMessage("poe.tree.tool.import")}</button>
					<button id="poeTreeCopy" type="button" class="btn btn-sm btn-ghost">${MessageUtil.getMessage("poe.tree.tool.copy")}</button>
					<button id="poeTreeCopyOfficial" type="button" class="btn btn-sm btn-ghost" title="pathofexile.com">${MessageUtil.getMessage("poe.tree.tool.official")}</button>
					<button id="poeTreeEval" type="button" class="btn btn-sm btn-primary btn-outline">${MessageUtil.getMessage("poe.tree.eval")}</button>
					<button id="poeTreeToSim" type="button" class="btn btn-sm btn-outline">${MessageUtil.getMessage("poe.tree.tosim")}</button>
					<button id="poeTreeFullscreen" type="button" class="btn btn-sm btn-ghost">${MessageUtil.getMessage("poe.tree.tool.fullscreen")}</button>
						</div>
					</details>@template.poe.toolsOpen()
					<span id="poeTreePoints" class="flex flex-wrap min-w-0 sm:min-w-48 min-h-5 items-center gap-2 text-sm text-base-content/70"></span>
				</div>
				<div class="relative">
					<canvas id="poeTreeCanvas" class="w-full h-[72vh] rounded-box shadow-sm cursor-grab" style="background:#0e1116" data-locale="${net.luversof.web.gate.poe.PoeText.isKorean() ? "ko" : "en"}" data-tree-src="${treeSrc}${net.luversof.web.gate.poe.config.PoeDataVersion.q(treeSrc)}" data-sprites-src="${spritesSrc}${net.luversof.web.gate.poe.config.PoeDataVersion.q(spritesSrc)}"></canvas>
					<div id="poeTreeTooltip" class="pointer-events-none absolute hidden z-10 max-w-xs poe-node-popup overflow-hidden"></div>
					<div id="poeTreeEvalPanel" class="hidden absolute left-2 top-2 z-10 w-72 max-h-[70%] flex flex-col rounded shadow-2xl border border-primary/50 bg-base-300/95">
						<div class="border-b border-primary/40 bg-base-200 text-xs px-4 py-1 flex items-center">
							<span class="flex-1 text-center font-semibold">${MessageUtil.getMessage("poe.tree.eval.title")}</span>
							<button id="poeTreeEvalClose" type="button" class="shrink-0 px-1 text-base-content/60 hover:text-base-content" title="${MessageUtil.getMessage("poe.tree.tool.close")}">✕</button>
						</div>
						<div class="border-b border-primary/20 bg-base-200/60 p-2 space-y-1">
							<div class="text-2xs text-base-content/60 leading-4">${MessageUtil.getMessage("poe.tree.eval.gem.help")}</div>
							<div class="flex items-center gap-1.5">
								<div class="min-w-0 flex-1">
									<select id="poeTreeEvalGem" data-poe-multi data-placeholder="${MessageUtil.getMessage("poe.tree.eval.gem")}" class="select select-sm select-bordered w-full" title="${MessageUtil.getMessage("poe.tree.eval.gem")}">
										<option value=""></option>
										@for(net.luversof.web.gate.poe.dto.PoeGem gem : activeGems)
											<option value="${gem.slug()}" data-en="${gem.name()}" selected="${gem.slug().equals(evalGem)}">${net.luversof.web.gate.poe.PoeText.name(gem.nameKo(), gem.name())}</option>
										@endfor
									</select>
								</div>
								<button id="poeTreeEvalRerun" type="button" class="btn btn-xs btn-primary">${MessageUtil.getMessage("poe.tree.eval.rerun")}</button>
							</div>
						</div>
						<!-- 주얼 슬롯 우클릭 메뉴에서 쓰는 유니크 주얼 목록(이름/설명을 data 속성으로 실어 보낸다) -->
						<datalist id="poeTreeJewelList">
							@for(net.luversof.web.gate.poe.dto.PoeUniqueItem jewel : jewelUniques)
								<option data-slug="${jewel.slug()}" data-name-en="${jewel.name()}" data-radius="${jewel.radius() == null ? "" : jewel.radius()}" data-en="${jewel.explicits() == null ? "" : String.join("\n", jewel.explicits())}" data-rem="${net.luversof.web.gate.poe.PoeText.reminderData(jewel.explicitsRemindersKo(), jewel.explicitsReminders())}" data-mods="${String.join(" / ", java.util.Objects.requireNonNullElse(net.luversof.web.gate.poe.PoeText.isKorean() && jewel.explicitsKo() != null && !jewel.explicitsKo().isEmpty() ? jewel.explicitsKo() : jewel.explicits(), java.util.List.<String>of()))}" value="${net.luversof.web.gate.poe.PoeText.name(jewel.nameKo(), jewel.name())}"></option>
							@endfor
						</datalist>
						<%-- 주얼 변형(불가능한 탈출 핵심 · 희망의 실 고리 · 분열된 인격 …) — 주얼 장착 창의 둘째 단계(10-03 C75, PoE2 C74 의 짝) --%>
						<div id="poeTreeJewelVariants" hidden>@for(net.luversof.web.gate.poe.dto.PoeUniqueItem jewel : jewelUniques)@if(jewel.variants() != null && jewel.variants().size() > 1)@for(net.luversof.web.gate.poe.dto.PoeUniqueVariant jv : jewel.variants())<span data-slug="${jewel.slug()}" data-index="${jv.index()}" data-name="${net.luversof.web.gate.poe.PoeText.name(jv.nameKo(), jv.name())}" data-mods="${String.join(" / ", java.util.Objects.requireNonNullElse(net.luversof.web.gate.poe.PoeText.isKorean() && jv.explicitsKo() != null && !jv.explicitsKo().isEmpty() ? jv.explicitsKo() : jv.explicits(), java.util.List.<String>of()))}" data-en="${jv.explicits() == null ? "" : String.join("\n", jv.explicits())}" data-rem="${net.luversof.web.gate.poe.PoeText.reminderData(jv.explicitsRemindersKo(), jv.explicitsReminders())}"></span>@endfor@endif@endfor</div>
						<div id="poeTreeEvalBody" class="p-2 min-h-0 overflow-y-auto"></div>
					</div>
					<div id="poeTreeStats" class="hidden absolute right-2 top-2 z-10 w-72 max-h-[60%] overflow-y-auto poe-node-popup">
						<div class="sticky top-0 poe-popup-head text-xs">${MessageUtil.getMessage("poe.tree.stats.total")}</div>
						<div id="poeTreeStatsBody" class="py-1"></div>
					</div>
				</div>
				</div>
				<script src="/js/poe/multiSelect.js"></script>
				<script src="/js/poe/treeEval.js"></script>
				<script src="/js/poe/tree.js"></script>
			@endif
		</div>
	`
)
