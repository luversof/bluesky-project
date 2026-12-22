@param String label
@param String tip = null
@param String cssClass = ""
<%-- 정렬하지 않는 표의 숫자 열 제목 + ⓘ 설명(지수 비교 · 매매 내역 · 자산 성장). 열마다 뜻과 읽는 법을 그 자리에 둔다(2026-12-22 사용자: 제목만으로는 이해하기 어렵다) --%>
<th scope="col" data-keep-words class="break-keep text-right${cssClass.isEmpty() ? "" : " " + cssClass}">@if(tip == null)${label}@else<span class="th-label">${label}</span>@template._components.ui.infoTip(desc = tip)@endif</th>