@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.Period
@param Period period
@param String path
@param String[] keep = new String[0]

<%-- 분석 화면 공통 기간 줄: 프리셋 · 단위 · 직접(시작 ~ 끝 달). 고른 값은 주소(preset · start · end · unit)에 남아 새로고침 · 공유에도 그대로다.
     keep 은 이름 · 값 순서로 함께 넘길 화면 파라미터(통화 · 종류 등). --%>
<div data-period-bar class="flex flex-wrap items-end gap-3 mb-4" role="group" aria-label="${BookkeepingView.msg("bookkeeping.period.label")}">
	<div class="join flex-wrap">
		@for(var p : Period.PRESETS)
			<a href="${period.presetHref(path, p, keep)}" class="btn btn-sm join-item ${p.equals(period.preset()) ? "btn-primary" : ""}" aria-current="${p.equals(period.preset()) ? "true" : null}">${BookkeepingView.msg("bookkeeping.period." + p)}</a>
		@endfor
	</div>
	<div class="join" role="group" aria-label="${BookkeepingView.msg("bookkeeping.period.unit")}">
		@for(var u : Period.Unit.values())
			<a href="${period.unitHref(path, u, keep)}" class="btn btn-sm join-item ${u == period.unit() ? "btn-primary" : ""}" aria-current="${u == period.unit() ? "true" : null}">${BookkeepingView.msg("bookkeeping.period.unit." + u.name())}</a>
		@endfor
	</div>
	<form method="get" action="${path}" class="flex flex-wrap items-end gap-2">
		<input type="hidden" name="preset" value="${Period.CUSTOM}" />
		<input type="hidden" name="unit" value="${period.unit().name()}" />
		@for(int i = 0; i + 1 < keep.length; i += 2)
			@if(keep[i + 1] != null && !keep[i + 1].isEmpty())
				<input type="hidden" name="${keep[i]}" value="${keep[i + 1]}" />
			@endif
		@endfor
		<label class="form-control">
			<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.period.start")}</span>
			<input type="month" name="start" value="${period.start().toString()}" required class="input input-sm input-bordered" />
		</label>
		<label class="form-control">
			<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.period.end")}</span>
			<input type="month" name="end" value="${period.end().toString()}" required class="input input-sm input-bordered" />
		</label>
		<button type="submit" class="btn btn-sm ${Period.CUSTOM.equals(period.preset()) ? "btn-primary" : ""}">${BookkeepingView.msg("bookkeeping.period.custom")}</button>
	</form>
</div>
