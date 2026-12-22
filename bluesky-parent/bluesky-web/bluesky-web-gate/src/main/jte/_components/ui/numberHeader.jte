@param String label
@param String tip = null
@param String cssClass = ""
<%-- 정렬하지 않는 .data-table 표의 숫자 열 제목 + ⓘ 설명. 아이콘이 혼자 다음 줄로 떨어지지 않는다(main.css .th-label). 열마다 뜻과 읽는 법을 그 자리에 둔다(2026-12-22 사용자: 제목만으로는 이해하기 어렵다) --%>
<th scope="col" data-keep-words class="break-keep text-right${cssClass.isEmpty() ? "" : " " + cssClass}">@if(tip == null)${label}@else<span class="th-label">${label}</span>@template._components.ui.infoTip(desc = tip)@endif</th>