@param String id
@param String title
@param String data
@param gg.jte.Content table
@param gg.jte.Content empty = null

<%-- 제목 + 왼쪽 도넛 | 오른쪽 표(가계부 통계 분류별, 2026-12-05 사용자). data: 도넛 JSON {labels, values}(StatsView.doughnutJson), 표 tbody 줄과 같은 순서 -
     줄 앞 색 표시가 범례다(charts.jte 의 data-bk-legend 가 이 상자의 tbody tr 에 단다). 넓은 화면(lg)에서 표가 도넛 칸 높이(h-64)를 넘으면
     표 상자 안에서 스크롤하고 머리 · 합계 줄은 붙어 있다(목록 길이가 표마다 달라도 높이가 튀지 않게). empty 를 주면 도넛 · 표 대신 그것을 그린다. --%>
<section aria-labelledby="${id}" class="mb-6">
	<h2 data-page-section id="${id}" class="text-base font-semibold mb-2">${title}</h2>
	@if(empty != null)
		${empty}
	@else
		<div class="grid gap-4 lg:grid-cols-[16rem_minmax(0,1fr)]">
			<div class="flex items-center justify-center lg:h-64">
				<div class="chart-box chart-box-square w-52 h-52">
					<canvas data-bk-chart="doughnut" data-bk-legend="${id}-table" data-bk-data="${data}" role="img" aria-label="${title}"></canvas>
				</div>
			</div>
			@template._components.ui.tableCard(body = @`<div id="${id}-table" class="overflow-auto lg:max-h-64 [&_thead]:sticky [&_thead]:top-0 [&_thead]:z-10 [&_thead]:bg-base-100 [&_tfoot]:sticky [&_tfoot]:bottom-0 [&_tfoot]:z-10 [&_tfoot]:bg-base-100">${table}</div>`)
		</div>
	@endif
</section>
