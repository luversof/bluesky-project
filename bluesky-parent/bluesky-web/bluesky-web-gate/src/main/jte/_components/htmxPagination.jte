@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.common.menu.domain.Pagination

@param Pagination pagination
@param String url
@param String includeSelector
@param String targetSelector
<%-- show:대상:top - 쪽을 넘기면 바뀐 목록의 위쪽을 화면에 보인다. 아래 쪽 단추를 누르면 화면이 맨 아래에 머물러 새 목록 머리가 화면 밖이었다(게시판, 2026-12-12). --%>
<%-- 쪽 번호를 실어 보낼 요청 매개변수 이름. 한 화면에 쪽 나눈 목록이 여럿이면 목록마다 다르게 준다. --%>
@param String pageParam = "page"

<%-- 페이지 수가 많으면 버튼 줄이 화면보다 넓어진다. 가운데 정렬만 걸어두면 그 줄이
     문서를 좌우로 밀어 페이지 전체에 가로 스크롤이 생긴다(실측: 375px 에서 41px).
     안쪽 줄에 min-w-max 를 두면, 들어갈 때는 폭을 다 써서 가운데 정렬되고
     넘칠 때는 내용 폭이 되어 이 줄 안에서만 가로로 스크롤된다.
     (nav.join 은 inline-flex 라 mx-auto 로는 가운데 정렬이 되지 않는다.) --%>
<div class="overflow-x-auto border-t border-base-200 bg-base-100">
	<div class="flex justify-center min-w-max p-2">
		<%-- The four arrows carried no name at all - their whole accessible name was the glyph
		     ("«", "‹", "›", "»"), so a screen reader could not say what they do
		     (measured 2026-09-12: 4 of 14 buttons had no letter or digit in their name). They move by
		     page block, not by one page, so the names say block. --%>
		<nav class="join" aria-label="${MessageUtil.getMessage("common.pagination.nav")}">
		<button class="join-item btn btn-sm ${!pagination.getFirstNav().isActive() ? "btn-disabled" : ""}"
				disabled="${!pagination.getFirstNav().isActive()}"
				hx-get="${url}" hx-include="${includeSelector}"
				hx-vals='{"${pageParam}": ${pagination.getFirstNav().isActive() ? pagination.getFirstNav().page() : pagination.getCurrentPage() + 1}}'
				hx-target="${targetSelector}" hx-select="${targetSelector}" hx-swap="outerHTML show:${targetSelector}:top" aria-label="${MessageUtil.getMessage("common.pagination.first")}"><span aria-hidden="true">&laquo;</span></button>
		<button class="join-item btn btn-sm ${!pagination.getPrevNav().isActive() ? "btn-disabled" : ""}"
				disabled="${!pagination.getPrevNav().isActive()}"
				hx-get="${url}" hx-include="${includeSelector}"
				hx-vals='{"${pageParam}": ${pagination.getPrevNav().isActive() ? pagination.getPrevNav().page() : pagination.getCurrentPage() + 1}}'
				hx-target="${targetSelector}" hx-select="${targetSelector}" hx-swap="outerHTML show:${targetSelector}:top" aria-label="${MessageUtil.getMessage("common.pagination.prev.block")}"><span aria-hidden="true">&lsaquo;</span></button>
		@for(Pagination.Nav nav : pagination.getNavList())
		<button class="join-item btn btn-sm ${nav.isActive() ? "btn-active" : ""}"
				aria-current="${nav.isActive() ? "page" : "false"}"
				hx-get="${url}" hx-include="${includeSelector}"
				hx-vals='{"${pageParam}": ${nav.page()}}'
				hx-target="${targetSelector}" hx-select="${targetSelector}" hx-swap="outerHTML show:${targetSelector}:top">${nav.page()}</button>
		@endfor
		<button class="join-item btn btn-sm ${!pagination.getNextNav().isActive() ? "btn-disabled" : ""}"
				disabled="${!pagination.getNextNav().isActive()}"
				hx-get="${url}" hx-include="${includeSelector}"
				hx-vals='{"${pageParam}": ${pagination.getNextNav().isActive() ? pagination.getNextNav().page() : pagination.getCurrentPage() + 1}}'
				hx-target="${targetSelector}" hx-select="${targetSelector}" hx-swap="outerHTML show:${targetSelector}:top" aria-label="${MessageUtil.getMessage("common.pagination.next.block")}"><span aria-hidden="true">&rsaquo;</span></button>
		<button class="join-item btn btn-sm ${!pagination.getLastNav().isActive() ? "btn-disabled" : ""}"
				disabled="${!pagination.getLastNav().isActive()}"
				hx-get="${url}" hx-include="${includeSelector}"
				hx-vals='{"${pageParam}": ${pagination.getLastNav().isActive() ? pagination.getLastNav().page() : pagination.getCurrentPage() + 1}}'
				hx-target="${targetSelector}" hx-select="${targetSelector}" hx-swap="outerHTML show:${targetSelector}:top" aria-label="${MessageUtil.getMessage("common.pagination.last")}"><span aria-hidden="true">&raquo;</span></button>
	</nav>
	</div>
</div>
