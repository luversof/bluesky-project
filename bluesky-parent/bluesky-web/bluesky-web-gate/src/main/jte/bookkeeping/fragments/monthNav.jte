@import java.util.List
@import net.luversof.web.gate.util.CspNonceHolder
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param String action
@param List<Integer> years
@param int year
<%-- 0 이면 연 이동(월 고르기 없음) --%>
@param int month = 0
@param String prevHref
@param String nextHref
<%-- 지금 기간이 아닐 때만 준다("이번 달" · "올해" 단추). null 이면 단추 없음. --%>
@param String todayHref = null
@param String todayLabel = ""
<%-- 함께 넘길 파라미터(이름 · 값 순서, 같은 이름 여러 번 가능) --%>
@param String[] keep = new String[0]
<%-- 연 · 월 칸 이름(내역은 y · m, 통계 연 보기는 year) --%>
@param String yearName = "y"

<%-- 내역 · 통계 공통 기간 이동: ◀ [연도 ▾] [월 ▾] ▶. 고르면 바로 그 기간으로 간다(스크립트가 없으면 "이동" 단추). 10년 전 달도 두 번 고르면 간다
     (사용자 요청 2026-12-04 - 화살표만으로는 멀리 가기 힘들다). --%>
<div class="flex flex-wrap items-center gap-2">
	<a href="${prevHref}" class="btn btn-sm btn-outline" aria-label="${BookkeepingView.msg(month == 0 ? "bookkeeping.nav.prevYear" : "bookkeeping.month.prev")}">◀</a>
	<form method="get" action="${action}" class="join" data-bk-autosubmit>
		@for(int i = 0; i + 1 < keep.length; i += 2)
			@if(keep[i + 1] != null && !keep[i + 1].isEmpty())
				<input type="hidden" name="${keep[i]}" value="${keep[i + 1]}" />
			@endif
		@endfor
		<select name="${yearName}" class="select select-sm select-bordered join-item" aria-label="${BookkeepingView.msg("bookkeeping.nav.year")}">
			@for(var y : years)
				<option value="${y}" selected="${y == year}">${BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(y))}</option>
			@endfor
		</select>
		@if(month > 0)
			<select name="m" class="select select-sm select-bordered join-item" aria-label="${BookkeepingView.msg("bookkeeping.nav.month")}">
				@for(int m = 1; m <= 12; m++)
					<option value="${m}" selected="${m == month}">${BookkeepingView.msg("bookkeeping.nav.monthOption", String.valueOf(m))}</option>
				@endfor
			</select>
		@endif
		<noscript><button type="submit" class="btn btn-sm join-item">${BookkeepingView.msg("bookkeeping.month.go")}</button></noscript>
	</form>
	<a href="${nextHref}" class="btn btn-sm btn-outline" aria-label="${BookkeepingView.msg(month == 0 ? "bookkeeping.nav.nextYear" : "bookkeeping.month.next")}">▶</a>
	@if(todayHref != null)
		<a href="${todayHref}" class="btn btn-sm btn-ghost">${todayLabel}</a>
	@endif
</div>
<script nonce="${CspNonceHolder.getNonce()}">
	document.querySelectorAll("form[data-bk-autosubmit] select").forEach(function (s) {
		s.addEventListener("change", function () { s.form.submit(); });
	});
</script>
