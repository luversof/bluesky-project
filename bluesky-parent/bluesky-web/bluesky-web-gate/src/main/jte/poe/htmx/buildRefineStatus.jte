@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.poe.dto.PoeUpgradeGuide

@param PoeUpgradeGuide.RefineStatus status = null
@param boolean loginRequired = false
@param boolean notStarted = false
<%-- 폴링 응답인지 — 시작 응답과 달리, 못 읽으면 기다리고 비어 있으면 재시작으로 끊긴 것이다 --%>
@param boolean polling = false

<%-- 자동 다듬기 진행/결과 — 단계마다 적용한 교체와 그 단계의 증감, 전후 DPS·EHP, 다듬은 빌드 불러오기. --%>
!{
	boolean ko = net.luversof.web.gate.poe.PoeText.isKorean();
}
<div class="rounded-box bg-base-100 px-3 py-2 text-sm text-base-content" data-refine-status>
@if(loginRequired)
	<div class="text-base-content/60">${MessageUtil.getMessage("poe.build.guide.login")}</div>
@elseif(status == null && polling)
	@template.poe.htmx.jobInterrupted(reconnecting = true)
@elseif(status == null)
	<div class="text-error">${MessageUtil.getMessage("poe.build.guide.unavailable")}</div>
@elseif(Boolean.TRUE.equals(status.running()) && notStarted)
	<div class="text-warning">${MessageUtil.getMessage("poe.refine.busy")}</div>
@elseif(Boolean.TRUE.equals(status.running()))
	<div class="flex flex-wrap items-center gap-2">
		<span class="loading loading-spinner loading-xs text-primary"></span>
		<span class="font-semibold">${MessageUtil.getMessage("poe.refine.running")} ${status.round()}/${status.rounds()}</span>
		<span class="text-base-content/60">${status.phase()}</span>
		@if(status.total() != null && status.total() > 0)
			<span class="font-mono text-base-content/60">${status.done()}/${status.total()}</span>
		@endif
	</div>
	<div class="text-xs text-base-content/60">${ko ? "한 단계에 2~4분 걸립니다. 더 나은 교체가 없으면 일찍 끝납니다." : "Each step takes 2-4 minutes. It ends early when no better swap is left."}</div>
	@if(status.steps() != null && !status.steps().isEmpty())
		<div class="mt-2">
			@template.poe.htmx.refineSteps(steps = status.steps())
		</div>
	@endif
@elseif(status.error() != null)
	<div class="text-error">${status.error()}</div>
@elseif(status.result() != null)
	!{ PoeUpgradeGuide.RefineResult r = status.result(); }
	<div class="space-y-2" data-refine-result>
		<div class="font-semibold">${MessageUtil.getMessage("poe.refine.result")}</div>
		<table class="table table-xs w-auto">
			<thead><tr><th></th><th class="text-right">${MessageUtil.getMessage("poe.refine.before")}</th><th class="text-right">${MessageUtil.getMessage("poe.refine.after")}</th><th class="text-right">${MessageUtil.getMessage("poe.refine.change")}</th></tr></thead>
			<tbody>
				<tr><td>DPS</td><td class="text-right font-mono">${String.format("%,.0f", r.before().dps())}</td><td class="text-right font-mono">${String.format("%,.0f", r.after().dps())}</td><td class="text-right font-mono ${net.luversof.web.gate.poe.PoeText.changeTone(r.before().dps(), r.after().dps())}">${net.luversof.web.gate.poe.PoeText.pctChange(r.before().dps(), r.after().dps())}</td></tr>
				<tr><td>EHP</td><td class="text-right font-mono">${String.format("%,.0f", r.before().ehp())}</td><td class="text-right font-mono">${String.format("%,.0f", r.after().ehp())}</td><td class="text-right font-mono ${net.luversof.web.gate.poe.PoeText.changeTone(r.before().ehp(), r.after().ehp())}">${net.luversof.web.gate.poe.PoeText.pctChange(r.before().ehp(), r.after().ehp())}</td></tr>
			</tbody>
		</table>
		@if(r.steps() == null || r.steps().isEmpty())
			<div class="text-base-content/60">${ko ? "DPS·EHP 합을 올리는 교체를 찾지 못했습니다 — 이 빌드는 가이드가 보는 범위(보조 젬·고유·레어 목표)에서 이미 잘 맞춰져 있습니다." : "No swap raised DPS and EHP combined — the build is already well tuned within the guide's scope."}</div>
		@else
			@template.poe.htmx.refineSteps(steps = r.steps())
			<form hx-post="/poe/htmx/build/import-replace" hx-target="#poeBuildSummary" hx-swap="innerHTML" data-no-success-toast>
				<input type="hidden" name="code" value="${r.code()}">
				<button type="submit" class="btn btn-primary btn-sm" data-refine-load>${MessageUtil.getMessage("poe.refine.load")}</button>
			</form>
		@endif
		<div class="text-2xs text-base-content/60">${ko ? "각 단계의 증감은 직전 빌드 대비이며, 적용 후 PoB 엔진으로 다시 계산한 값입니다. 보스 단일 대상(최종 보스) 기준이라, 효과 범위·투사체 수 보조를 바꾸는 단계는 사냥 속도를 줄일 수 있습니다." : "Each step's change is vs. the previous build, re-measured with the PoB engine after applying. Measured against a single pinnacle boss — steps that swap out area or projectile-count supports can slow down clearing."}</div>
	</div>
@elseif(polling)
	@template.poe.htmx.jobInterrupted()
@endif
</div>
