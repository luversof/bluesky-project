@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.poe.dto.PoeBuild
@import net.luversof.web.gate.poe.dto.PoeTreeEvaluation

@param PoeTreeEvaluation treeEval = null
@param boolean treeEvalError = false
@param String ascendancyLabel = null

@if(treeEvalError)
	<div class="rounded border border-error/40 bg-error/10 px-3 py-2 text-xs text-error">${MessageUtil.getMessage("poe.tree.eval.error")}</div>
@elseif(treeEval != null)
	!{
		String gemLabel = net.luversof.web.gate.poe.PoeText.name(treeEval.gemNameKo(), treeEval.gemName());
		String classLabel = net.luversof.web.gate.poe.PoeText.name(treeEval.classNameKo(), treeEval.className());
		String meta = java.text.MessageFormat.format(
			MessageUtil.getMessage("poe.tree.eval.meta"), treeEval.nodeCount(), treeEval.durationMs() / 1000.0);
	}
	<div class="space-y-2">
		<div class="flex flex-wrap items-center gap-1.5 text-xs">
			<span class="badge badge-primary badge-outline badge-sm">${classLabel}${treeEval.ascendancy() != null ? " · " + (ascendancyLabel != null && !ascendancyLabel.isBlank() ? ascendancyLabel : treeEval.ascendancy()) : ""}</span>
			<span class="badge badge-accent badge-outline badge-sm" data-tree-eval-gem>${gemLabel}@if(treeEval.part() != null) (${net.luversof.web.gate.poe.PoeText.name(treeEval.partKo(), treeEval.part())})@endif</span>
			<span class="text-base-content/60 font-mono">${meta}</span>
		</div>
		<!-- 계산 가정 — "장비 없음"이라고만 하면 공격 스킬에 들어간 표준 무기가 숨는다 -->
		@if(treeEval.assumedWeapon() != null)
			<div class="text-2xs text-warning/80 font-mono">${MessageUtil.getMessage("poe.tree.eval.assumedweapon")}: ${net.luversof.web.gate.poe.PoeText.name(treeEval.assumedWeaponKo(), treeEval.assumedWeapon())}</div>
		@endif
		@if(treeEval.jewels() != null && !treeEval.jewels().isEmpty())
			<div class="flex flex-wrap items-center gap-1">
				@for(PoeTreeEvaluation.TreeJewel jewel : treeEval.jewels())
					<span class="badge badge-warning badge-outline badge-sm">◈ ${net.luversof.web.gate.poe.PoeText.name(jewel.nameKo(), jewel.name())}</span>
				@endfor
			</div>
		@endif
		<div class="grid grid-cols-2 gap-1.5">
			@for(PoeBuild.PlayerStat stat : treeEval.stats().stream().filter(x -> !net.luversof.web.gate.poe.PoeText.isEmptyStat(x.key(), x.value())).toList())
				<div class="rounded bg-base-100/60 px-2 py-1">
					<div class="text-2xs text-base-content/60">${MessageUtil.getMessage("poe.build.stat." + stat.key())}</div>
					<div class="text-xs font-semibold font-mono">${net.luversof.web.gate.poe.PoeText.stat(stat.key(), stat.value())}</div>
				</div>
			@endfor
		</div>
		<div class="text-2xs text-base-content/60 leading-4">${MessageUtil.getMessage("poe.tree.eval.hint")}</div>
	</div>
@endif
