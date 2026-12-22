@param String label
@param String tip = null
<%-- 지수 비교 표의 숫자 열 제목 + ⓘ 설명. 열마다 뜻과 읽는 법을 그 자리에 둔다(2026-12-22 사용자: 제목만으로는 이해하기 어렵다) --%>
<th scope="col" class="break-keep text-right">${label}@if(tip != null) @template._components.ui.infoTip(desc = tip)@endif</th>