<%-- 표 카드: 카드 + 가로 스크롤 래퍼 + 표 + (비었을 때) 빈 상태 행 + (선택) 표 위 · 아래 내용.
     화면마다 card · overflow-x-auto · table aria-label · emptyState colspan 을 손으로 맞추던 것을 한곳에 모았다(2026-12-17).
     표 이름(aria-label)은 label, 없으면 카드 제목이다(TableAccessibleNameTest). 스크롤 래퍼는 넘칠 때만 common.ts syncScrollableFocus 가 tabindex 를 단다.
     head 는 <th> 칸들만, rows 는 <tr> 줄들만, foot 은 합계 <tr> 줄들만 넘긴다.
     제목 없이 표만 꽉 채우는 카드는 title 을 빼고 bodyClass = "p-0 gap-0", cssClass = "overflow-x-auto"(모서리 자르기), scrollClass = "".
     제목까지 붙이려면 stickyHead = true. 자기 상자 안에서 구르는 표의 머리는 tableClass 에 table-pin-rows 를 넣는다. 표에 data-sortable 밖의 data-* 표식이 필요하거나 표가 둘 이상이면 아직은 card 안에 손으로 쓴다. --%>
@param gg.jte.Content head
@param gg.jte.Content rows
@param String title = null
<%-- label: 제목과 다른 표 이름이 필요할 때(제목에 날짜처럼 바뀌는 값이 들어갈 때, 제목 없는 카드) --%>
@param String label = null
<%-- intro: 표 위(설명 · 요약 줄 · 고르는 폼), after: 표 아래(조건부 안내 · 쪽 번호). note 는 표 아래 흐린 설명 한 줄의 줄임 --%>
@param gg.jte.Content intro = null
@param gg.jte.Content after = null
@param String note = null
@param gg.jte.Content foot = null
<%-- empty: true 면 rows 대신 빈 상태 한 줄(columns 칸 너비)을 낸다 --%>
@param boolean empty = false
@param String emptyMessage = null
@param String emptyHint = null
@param int columns = 1
@param String help = null
@param gg.jte.Content actions = null
@param String cssClass = "mb-4"
@param String bodyClass = "p-4 gap-0"
@param String tableClass = "table data-table"
@param String scrollClass = "overflow-x-auto"
@param String id = null
<%-- sortable: 표에 data-sortable 을 달아 tableSort.ts 의 머리 눌러 정렬을 켠다 --%>
@param boolean sortable = false
<%-- stickyHead: 긴 표에서 카드 제목과 열 이름이 화면 위에 함께 붙는다. title 이 있어야 하고, 표가 넘치는 좁은 화면에서도 된다 --%>
@param boolean stickyHead = false

@template._components.card(title = title, help = help, actions = actions, cssClass = cssClass, bodyClass = bodyClass, id = id, body = @`
	@if(intro != null)${intro}@endif
	<div class="${scrollClass}${stickyHead ? " table-title-sticky" : ""}">
		<table class="${tableClass}" data-sortable="${sortable ? "" : null}" aria-label="${label != null ? label : title}">
			<thead><tr>${head}</tr></thead>
			<tbody>
				@if(empty)
					@template._components.emptyState(message = emptyMessage, hint = emptyHint, colspan = columns)
				@else
					${rows}
				@endif
			</tbody>
			@if(foot != null)<tfoot>${foot}</tfoot>@endif
		</table>
	</div>
	@if(after != null)${after}@endif
	@if(note != null)<p class="mt-2 text-xs text-base-content/60">${note}</p>@endif
`)
