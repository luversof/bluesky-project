@import java.time.YearMonth
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.Period
@param Period period
@param String path
@param String[] keep = new String[0]
<%-- 오늘이 속한 가계부 월 - 기간 끝이 이 달이면 "다음" 을 막는다. 없으면 막지 않는다. --%>
@param YearMonth current = null

<%-- 분석 화면 공통 기간 줄: 이전 · 프리셋(전체 포함) · 다음, 단위, 직접(시작 ~ 끝 달). 고른 값은 주소(preset · start · end · unit)에 남아 새로고침 · 공유에도 그대로다.
     단추는 주식 날짜 줄과 같은 공용 ui/rangeButton(2026-12-03 - 크기 · 고른 표시가 화면마다 달랐다). 동작은 서버 링크(가계부 월 · 월 시작일)라 주식의 날짜 JS 와 다르다.
     keep 은 이름 · 값 순서로 함께 넘길 화면 파라미터(통화 · 종류 등). --%>
<div data-period-bar class="flex flex-wrap items-center gap-2 mb-4" role="group" aria-label="${BookkeepingView.msg("bookkeeping.period.label")}">
	<span class="text-xs text-base-content/60 mr-1">${BookkeepingView.msg("bookkeeping.period.label")}</span>
	@if(!period.isAll())
		@template._components.ui.rangeButton(label = "‹ " + BookkeepingView.msg("bookkeeping.period.prev"), href = period.shiftHref(path, -1, keep))
	@endif
	@for(var p : Period.PRESETS)
		@template._components.ui.rangeButton(label = BookkeepingView.msg("bookkeeping.period." + p), href = period.presetHref(path, p, keep), active = p.equals(period.preset()))
	@endfor
	@if(!period.isAll())
		@template._components.ui.rangeButton(label = BookkeepingView.msg("bookkeeping.period.next") + " ›", href = period.shiftHref(path, 1, keep), disabled = current != null && !period.end().isBefore(current))
	@endif
	<span class="mx-1 h-4 border-l border-base-300" aria-hidden="true"></span>
	<span role="group" class="contents" aria-label="${BookkeepingView.msg("bookkeeping.period.unit")}">
		@for(var u : Period.Unit.values())
			@template._components.ui.rangeButton(label = BookkeepingView.msg("bookkeeping.period.unit." + u.name()), href = period.unitHref(path, u, keep), active = u == period.unit())
		@endfor
	</span>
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
