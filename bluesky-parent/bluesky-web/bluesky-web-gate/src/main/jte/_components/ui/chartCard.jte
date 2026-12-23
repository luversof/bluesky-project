@param String id
@param String title
@param gg.jte.Content chart = null
@param gg.jte.Content empty = null
@param boolean section = true
@param String nav = ""
@param String tip = null
@param gg.jte.Content controls = null
@param gg.jte.Content actions = null
@param String boxClass = "h-48"

<%-- 제목 + 그래프 하나(가계부 통계의 저축률 추이 · 분류별 지출 추이 · 순자산 변화, 2026-12-06 사용자). 높이는 폭을 따른다(main.css chart-box).
     둘을 나란히 두려면 부르는 쪽이 grid 로 감싼다 - 쌓일 때 min-w-0 이 없으면 그래프 폭이 칸을 민다.
     chart: canvas 하나. empty 를 주면 그래프 틀 대신 그것을 그린다(데이터 없음).
     section=false: 구역 막대에 올리지 않는다(숨겨 두고 바꿔 보이는 여러 벌 - 감싸는 쪽이 한 번 올린다).
     nav: 제목이 길 때 구역 막대에 쓸 짧은 이름. 비우면 제목 그대로다.
     tip: 제목 옆 ⓘ 설명. 제목(h2) 밖에 둬 구역 이름 · 낭독기 제목이 길어지지 않게.
     actions: 제목 줄 오른쪽 단추(tableCard 의 actions 와 같은 자리).
     controls: 그래프를 바꾸는 단추(기간 등). 제목과 그래프 사이라 구역 막대로 건너뛰어도 같이 보인다.
     boxClass: 줄 수가 많은 가로 막대처럼 높이가 폭을 따르면 안 되는 그래프만 "chart-box-full h-96" 으로 바꾼다. --%>
<section aria-labelledby="${id}" class="mb-6 min-w-0">
	@if(tip == null && actions == null)
		<h2 data-page-section="${section ? nav : null}" id="${id}" class="mb-2">${title}</h2>
	@else
		<div class="mb-2 flex flex-wrap items-center gap-1">
			<h2 data-page-section="${section ? nav : null}" id="${id}">${title}</h2>
			@if(tip != null)
				@template._components.ui.infoTip(desc = tip)
			@endif
			@if(actions != null)
				<div class="ml-auto">${actions}</div>
			@endif
		</div>
	@endif
	@if(controls != null)
		<div class="mb-3">${controls}</div>
	@endif
	@if(empty != null)
		${empty}
	@else
		<div class="chart-box ${boxClass}">
			${chart}
		</div>
	@endif
</section>
