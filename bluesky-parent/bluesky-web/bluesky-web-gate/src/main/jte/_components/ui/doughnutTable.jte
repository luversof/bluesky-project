@param String id
@param String title
@param String data
@param String links = null
@param boolean pageSection = true
@param gg.jte.Content head = null
@param gg.jte.Content rows = null
@param gg.jte.Content foot = null
@param gg.jte.Content empty = null

<%-- 제목 + 왼쪽 도넛 | 오른쪽 표(가계부 통계 분류별, 2026-12-05 사용자). data: 도넛 JSON {labels, values, colors?, rowColors?}(StatsView.doughnutJson), rows 의 줄과 같은 순서 -
     줄 앞 색 표시가 범례이고(charts.jte 의 data-bk-legend), 큰 조각에는 도넛 위에 이름 · 비중을 적는다.
     head · rows · foot: thead 한 줄 · tbody 줄들 · tfoot 한 줄의 내용. 표 틀은 여기서 짠다 - 나란히 놓일 때 표 상자는 도넛과 같은 높이(20rem · 24rem)이고,
     줄이 모자라면 tbody 끝의 빈 줄(data-filler)이 남는 높이를 받아 합계 줄이 늘 맨 아래에, 넘치면 상자 안에서 스크롤하며 머리 · 합계 줄은 붙어 있다.
     links: 조각마다 누를 주소 JSON(StatsView.linksJson, 조각 순서) - 주면 조각을 눌러 그곳으로 간다.
     pageSection: 제목을 쪽 차례(data-page-section)에 넣을지 - 숨겼다 보였다 하는 여러 벌이면 false(부르는 쪽이 감싼 곳에 단다).
     나란히 둘지는 화면 폭(lg)이 아니라 이 부품의 폭으로 정한다(@container, 50rem = 800px: 지출 · 수입이 반씩인 1920px(각 813px)도 나란히, 64rem 미만이면 도넛을 20rem 으로 줄여 표에 자리를 준다) -
     사이드바가 있는 1024px 에서는 753px 뿐이라 표가 351px 로 눌려 분류 이름이 한 글자씩 꺾였다(2026-12-06).
     empty 를 주면 도넛 · 표 대신 그것을 그린다. --%>
<section aria-labelledby="${id}" class="@container mb-6 min-w-0">
	<h2 data-page-section="${pageSection ? "" : null}" id="${id}" class="mb-2">${title}</h2>
	@if(empty != null)
		${empty}
	@else
		<div class="grid grid-cols-[minmax(0,1fr)] gap-4 @min-[50rem]:grid-cols-[20rem_minmax(0,1fr)] @min-[64rem]:grid-cols-[24rem_minmax(0,1fr)]">
			<div class="flex items-center justify-center">
				<div class="relative size-80 @min-[64rem]:size-96">
					<canvas data-bk-chart="doughnut" data-bk-legend="${id}-table" data-bk-links="${links}" data-bk-data="${data}" role="img" aria-label="${title}"></canvas>
				</div>
			</div>
			@template._components.card(bodyClass = "p-0 gap-0", cssClass = "", body = @`<div id="${id}-table" class="overflow-auto @min-[50rem]:h-80 @min-[64rem]:h-96 [&_thead]:sticky [&_thead]:top-0 [&_thead]:z-10 [&_thead]:bg-base-100 [&_tfoot]:sticky [&_tfoot]:bottom-0 [&_tfoot]:z-10 [&_tfoot]:bg-base-100">
				<table class="table data-table @min-[50rem]:h-full" aria-labelledby="${id}">
					<thead>${head}</thead>
					<tbody>
						${rows}
						<tr data-filler aria-hidden="true" class="h-full"></tr>
					</tbody>
					<tfoot>${foot}</tfoot>
				</table>
			</div>`)
		</div>
	@endif
</section>
