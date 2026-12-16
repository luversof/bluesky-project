<%-- 표 카드: 제목 있는 카드 + 가로 스크롤 래퍼 + 표 + (비었을 때) 빈 상태 행 + (선택) 아래 설명 한 줄.
     화면마다 card · overflow-x-auto · table aria-label · emptyState colspan 을 손으로 맞추던 것을 한곳에 모았다(2026-12-17).
     표 이름(aria-label)은 기본이 카드 제목이라 빠뜨릴 수 없다(TableAccessibleNameTest). 스크롤 래퍼는 넘칠 때만 common.ts syncScrollableFocus 가 tabindex 를 단다.
     head 는 <th> 칸들만, rows 는 <tr> 줄들만 넘긴다. 표에 data-* 표식 · 붙는 머리(table-pin-rows) · 바닥 줄(tfoot)이 필요하면 아직은 card 안에 손으로 쓴다. --%>
@param String title
@param gg.jte.Content head
@param gg.jte.Content rows
<%-- label: 제목과 다른 표 이름이 필요할 때만(제목에 날짜처럼 바뀌는 값이 들어갈 때 등) --%>
@param String label = null
<%-- empty: true 면 rows 대신 빈 상태 한 줄(columns 칸 너비)을 낸다 --%>
@param boolean empty = false
@param String emptyMessage = null
@param String emptyHint = null
@param int columns = 1
<%-- note: 표 아래 흐린 설명 한 줄 --%>
@param String note = null
@param String help = null
@param gg.jte.Content actions = null
@param String cssClass = "mb-4"
@param String bodyClass = "p-4 gap-0"
@param String tableClass = "table data-table"
@param String scrollClass = "overflow-x-auto"
@param String id = null

@template._components.card(title = title, help = help, actions = actions, cssClass = cssClass, bodyClass = bodyClass, id = id, body = @`
	<div class="${scrollClass}">
		<table class="${tableClass}" aria-label="${label != null ? label : title}">
			<thead><tr>${head}</tr></thead>
			<tbody>
				@if(empty)
					@template._components.emptyState(message = emptyMessage, hint = emptyHint, colspan = columns)
				@else
					${rows}
				@endif
			</tbody>
		</table>
	</div>
	@if(note != null)<p class="mt-2 text-xs text-base-content/60">${note}</p>@endif
`)
