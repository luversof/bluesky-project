@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.poe.dto.PoeBuild
@import net.luversof.web.gate.poe.dto.EngineResult

@param EngineResult engineResult = null
@param boolean engineError = false
@param boolean withMerc = false
<%-- 코드에 저장된 값(능력치 키 → 값) — 다시 계산한 값과 다르면 함께 보인다(PoE2 재계산 표의 "차이"와 같은 뜻) --%>
@param java.util.Map<String, String> savedStats = java.util.Map.of()

@if(engineError)
	@template._components.alert(message = MessageUtil.getMessage("poe.build.engine.error"), cssClass = "text-sm")
@elseif(engineResult != null)
	<div class="space-y-2 rounded-box border border-primary/25 bg-primary/5 p-3">
		<div class="flex items-center gap-2">
			<span class="text-xs font-semibold text-primary">${MessageUtil.getMessage("poe.build.engine.title")}</span>
			<span class="badge badge-ghost badge-sm font-mono">${java.text.MessageFormat.format(MessageUtil.getMessage("poe.build.engine.duration"), engineResult.durationMs())}</span>
			@if(withMerc)
				<span class="badge badge-outline badge-sm">${MessageUtil.getMessage("poe.build.engine.withmerc")}</span>
			@endif
		</div>
		@template.poe.htmx.engineWarnings(mainSkillCost = engineResult.mainSkillCostWarning(), unappliedSupports = engineResult.unappliedSupportNames(), costSkills = engineResult.costWarningSkills(), manaShort = engineResult.manaShort())
		<div class="grid grid-cols-[repeat(auto-fit,minmax(min(8rem,100%),1fr))] sm:grid-cols-4 lg:grid-cols-7 gap-2">
			@for(PoeBuild.PlayerStat stat : engineResult.stats().stream().filter(x -> !net.luversof.web.gate.poe.PoeText.isEmptyStat(x.key(), x.value()) || net.luversof.web.gate.poe.PoeText.savedIfDifferent(x.key(), savedStats.get(x.key()), x.value()) != null).toList())
				<div class="rounded-box bg-base-100 px-3 py-2">
					!{ String statLabel = MessageUtil.getMessage("poe.build.stat." + stat.key()); }
					<%-- 키가 없으면 MessageUtil 은 "" — 빈 이름표 대신 영어 키(10-25 Q176: 흡혈 · 희귀도 칸이 숫자만 나왔다) --%>
					<div class="text-2xs font-semibold text-base-content/60">${statLabel == null || statLabel.isBlank() ? stat.key() : statLabel}</div>
					<div class="text-sm font-semibold font-mono">${net.luversof.web.gate.poe.PoeText.stat(stat.key(), stat.value())}</div>
					!{ String saved = net.luversof.web.gate.poe.PoeText.savedIfDifferent(stat.key(), savedStats.get(stat.key()), stat.value()); }
					@if(saved != null)
						<div class="text-2xs font-mono text-warning" data-saved-diff>${net.luversof.web.gate.poe.PoeText.isKorean() ? "저장값" : "saved"} ${saved}</div>
					@endif
				</div>
			@endfor
		</div>
	</div>
@endif
