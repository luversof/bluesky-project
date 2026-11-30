@import io.github.luversof.boot.context.support.MessageUtil
@param String label
@param gg.jte.Content body
@param boolean active = false
@param gg.jte.Content badge = null
@param boolean open = false

<%-- 상세 조회(검색) 틀: 접는 영역 + 요약줄(필터 아이콘 · 제목 · 적용 배지). 안의 폼은 쓰는 쪽이 넣는다 - 폼은 class="filter-panel",
     칸들은 class="filter-grid" 로 감싼다(main.css). 주식(listSearchForm · 자산 성장)과 가계부(내역 검색)가 같이 쓴다.
     2026-12-01 까지 주식은 같은 마크업을 두 벌 들고 있었고 가계부는 한 줄 폼을 직접 짜 모양이 달랐다.
     data-detail-filter · data-filter-active 는 주식 detailFilterState.js 가 펼침 상태를 기억하는 데 쓴다(주식 화면에서만 읽힌다).
     badge 를 주면 그것을, 아니면 active 일 때 기본 "필터 적용" 배지. open 은 처음부터 펼친다(스크립트가 없는 화면용). --%>
<details class="mb-4" data-detail-filter data-filter-active="${active ? "true" : "false"}" open="${open}">
	<summary class="flex items-center gap-2 cursor-pointer select-none text-sm font-medium text-base-content/60 hover:text-base-content py-1 px-2 rounded hover:bg-base-200 w-fit transition-colors">
		<svg xmlns="http://www.w3.org/2000/svg" class="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M3 4a1 1 0 011-1h16a1 1 0 011 1v2a1 1 0 01-.293.707L13 13.414V19a1 1 0 01-.553.894l-4 2A1 1 0 017 21v-7.586L3.293 6.707A1 1 0 013 6V4z" /></svg>
		${label}
		@if(badge != null)
			${badge}
		@elseif(active)
			<span class="badge badge-primary badge-sm badge-outline">${MessageUtil.getMessage("stock.label.filter.applied")}</span>
		@endif
	</summary>
	${body}
</details>
