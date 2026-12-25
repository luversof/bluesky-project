@import net.luversof.web.gate.poe2.dto.Poe2
@import net.luversof.web.gate.poe.PoeText
@import io.github.luversof.boot.context.support.MessageUtil

@param Poe2.BuildSummary build = null
@param Poe2.NinjaArchetype archetype = null
@param String oobCode = null
@param boolean refined = false
<%-- 시뮬레이터 결과를 불러왔을 때(10-08, PoE1 buildRealStart 와 같은 문구) --%>
@param boolean fromSim = false

<%-- PoE2 빌드 화면 "실빌드에서 출발"(archetype) · 다듬은 빌드 불러오기(refined) — 출처 안내 + 자동 다듬기 버튼 + 코드 칸 채우기(OOB) + 일반 요약.
     코드 칸은 OOB 로 **먼저** 바뀐다(htmx 는 OOB 를 본문보다 먼저 처리) — 요약이 뜨자마자 부르는 재계산·가이드가 그 칸을 보낸다. --%>
!{ boolean ko = PoeText.isKorean(); }
@if(oobCode != null)
	<textarea id="poe2BuildCode" hx-swap-oob="true" name="code" rows="4" class="textarea textarea-bordered w-full font-mono text-xs"
	          placeholder="${MessageUtil.getMessage("poe2.build.placeholder")}" aria-label="${MessageUtil.getMessage("poe2.build.placeholder")}" spellcheck="false">${oobCode}</textarea>
@endif
@if(archetype != null && archetype.start() != null)
	!{
		Poe2.NinjaStart st = archetype.start();
		// 한글 이름은 같은 응답의 빌드 요약에서(PoE1 buildRealStart 와 같다) — poe.ninja 집계에는 영어 이름만 있다
		String skillKo = build == null || build.skills() == null ? null : build.skills().stream()
			.filter(g -> g.gems() != null).flatMap(g -> g.gems().stream())
			.filter(g -> archetype.mainSkill().equalsIgnoreCase(g.name()) && g.nameKo() != null)
			.map(Poe2.BuildGem::nameKo).findFirst().orElse(null);
		String who = PoeText.name(build == null ? null : build.ascendancyKo(), archetype.ascendancy()) + " · " + PoeText.name(skillKo, archetype.mainSkill());
	}
	@template._components.alert(tone = "neutral", cssClass = "mb-3 text-sm", hook = "real-start-note", content = @`
		<div class="flex flex-col items-start gap-2">
			<span>${ko
				? "poe.ninja 실빌드에서 출발" + (st.level() != null ? " (레벨 " + st.level() + ")" : "") + " — " + who + ", 실빌드 " + st.measured() + "명을 PoB-PoE2 엔진으로 다시 계산해 DPS·EHP 중앙값에 가장 가까운 빌드입니다(플레이어 설정 그대로). 아래 가이드를 보거나 자동으로 다듬어 보세요."
				: "Starting from a poe.ninja real build" + (st.level() != null ? " (Lv" + st.level() + ")" : "") + " — " + who + ", closest to the DPS/EHP median of " + st.measured() + " real builds recalculated with the PoB-PoE2 engine (player settings kept). Check the guide below or refine it automatically."}</span>
			@template.poe.realStartDpsNote(engineDps = st.medianDps(), ninjaDps = archetype.medianDps())
			<div class="flex flex-wrap items-center gap-2">
				<button type="button" class="btn btn-primary btn-sm" data-refine-start data-no-success-toast
				        hx-post="/poe2/htmx/build/refine/start" hx-include="#poe2BuildImport [name=code]" hx-target="#poe2RefineArea" hx-swap="innerHTML">
					${MessageUtil.getMessage("poe.refine.start")}
				</button>
				<span class="text-xs text-base-content/60">${ko ? "가이드의 고유 아이템·보조 젬 교체 중 DPS·EHP 합이 가장 많이 오르는 것(어느 쪽도 2% 넘게 깎지 않음)을 하나씩 실제로 적용하고 엔진으로 다시 잽니다(최대 5단계, 로그인 필요)." : "Applies the guide's unique/support swaps with the best combined DPS+EHP gain (neither drops more than 2%), one at a time, re-measured by the engine (up to 5 steps, sign-in required)."}</span>
			</div>
			<div id="poe2RefineArea" class="w-full"></div>
		</div>
	`)
@elseif(fromSim)
	@template._components.alert(message = MessageUtil.getMessage("poe.refine.loaded.sim"), tone = "success", cssClass = "mb-3 text-sm", hook = "sim-note")
@elseif(refined)
	@template._components.alert(message = MessageUtil.getMessage("poe.refine.loaded"), tone = "success", cssClass = "mb-3 text-sm", hook = "refined-note")
@endif
@template.poe2.htmx.buildSummary(build = build, error = null, detail = null)
