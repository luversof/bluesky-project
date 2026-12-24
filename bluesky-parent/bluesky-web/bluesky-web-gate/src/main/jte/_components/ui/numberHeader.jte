@import net.luversof.web.gate.util.TemplateUtil
@param String label
@param String tip = null
@param String cssClass = ""
<%-- 서버가 이 열의 큰 값부터 놓았으면 true. 화살표가 켜지고 첫 클릭이 거꾸로 돈다 --%>
@param boolean sortedDesc = false
<%-- 정렬하지 않는 .data-table 표의 숫자 열 제목 + ⓘ 설명. 아이콘이 혼자 다음 줄로 떨어지지 않는다(main.css .th-label). 열마다 뜻과 읽는 법을 그 자리에 둔다(2026-12-22 사용자: 제목만으로는 이해하기 어렵다) --%>
<%-- 긴 제목은 휴대폰에서 최소 폭을 준다. 값이 짧으면 열이 78px 까지 좁아져 제목이 다섯 줄이 되고, 붙어 다니는 제목 줄이 화면의 1/7 을 덮었다. 표는 어차피 옆으로 민다(2026-12-24) --%>
<th scope="col" data-sort-dir="${sortedDesc ? "desc" : null}" aria-sort="${sortedDesc ? "descending" : null}" data-keep-words class="break-keep text-right ${TemplateUtil.headerWidthClass(label, false)}${cssClass.isEmpty() ? "" : " " + cssClass}">@if(tip == null)${label}@else<span class="th-label">${label}</span>@template._components.ui.infoTip(desc = tip)@endif</th>