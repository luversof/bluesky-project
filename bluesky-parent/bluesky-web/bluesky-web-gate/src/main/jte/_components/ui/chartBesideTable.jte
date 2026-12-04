@param String chartId
@param String chartTitle
@param gg.jte.Content chart
@param String tableId
@param String tableTitle
@param gg.jte.Content table
@param gg.jte.Content chartEmpty = null

<%-- 그래프 | 표 한 줄(가계부 통계 · 자산 현황, 2026-12-05 사용자 - 넓은 화면에 빈 표가 많았다). 좁으면 위아래, xl 부터 나란히.
     나란할 때 그래프는 표 높이만큼 늘어난다(main.css chart-box-fill). 쌓일 때 min-w-0 이 없으면 표 폭이 칸을 밀어 화면이 옆으로 밀린다.
     chart: canvas 하나. chartEmpty 를 주면 그래프 틀 대신 그것을 그린다(데이터 없음). table: <table> - 가로 스크롤 상자 · 카드는 여기서 씌운다. --%>
<div class="grid gap-x-6 xl:grid-cols-2">
	<section aria-labelledby="${chartId}" class="mb-6 flex flex-col min-w-0">
		<h2 data-page-section id="${chartId}" class="text-base font-semibold mb-2">${chartTitle}</h2>
		@if(chartEmpty != null)
			${chartEmpty}
		@else
			<div class="chart-box chart-box-fill h-48">
				${chart}
			</div>
		@endif
	</section>
	<section aria-labelledby="${tableId}" class="mb-6 min-w-0">
		<h2 data-page-section id="${tableId}" class="text-base font-semibold mb-2">${tableTitle}</h2>
		@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">${table}</div>`)
	</section>
</div>
