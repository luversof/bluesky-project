@param String id
@param String title
@param gg.jte.Content chart = null
@param gg.jte.Content empty = null
@param boolean section = true

<%-- 제목 + 그래프 하나(가계부 통계의 저축률 추이 · 분류별 지출 추이 · 순자산 변화, 2026-12-06 사용자). 높이는 폭을 따른다(main.css chart-box).
     둘을 나란히 두려면 부르는 쪽이 grid 로 감싼다 - 쌓일 때 min-w-0 이 없으면 그래프 폭이 칸을 민다.
     chart: canvas 하나. empty 를 주면 그래프 틀 대신 그것을 그린다(데이터 없음).
     section=false: 구역 막대에 올리지 않는다(숨겨 두고 바꿔 보이는 여러 벌 - 감싸는 쪽이 한 번 올린다). --%>
<section aria-labelledby="${id}" class="mb-6 min-w-0">
	<h2 data-page-section="${section ? "" : null}" id="${id}" class="mb-2">${title}</h2>
	@if(empty != null)
		${empty}
	@else
		<div class="chart-box h-48">
			${chart}
		</div>
	@endif
</section>
