@param String label
@param boolean active = false
<%-- 링크면 주소(가계부 기간 줄 - 서버가 기간을 정한다). 없으면 단추(주식 날짜 줄 - date-range-picker.js 가 data-picker-* 로 움직인다). --%>
@param String href = null
<%-- 툴팁 · 낭독 이름. 없으면 글자가 이름이다. --%>
@param String tip = null
@param boolean disabled = false
@param String cssClass = ""
<%-- 글자가 화살표 기호뿐이면 true - 기호는 낭독하지 않고 tip 이 이름이 된다. --%>
@param boolean glyph = false
@param String pickerName = null
@param String pickerAction = null
@param String pickerArg = null
<%-- 기간 줄 단추 하나(주식 날짜 줄 · 가계부 기간 줄 공용, 2026-12-03). 고른 것은 btn-primary, 나머지는 btn-ghost. 고르기 단추(picker set)는 눌림 상태를
     aria-pressed 로, 링크는 aria-current 로 알린다. 이 파일에는 빈 줄도, 태그 밖 글자도 두면 안 된다(호출한 자리에 개행이 끼어든다). --%>
!{ String cls = "btn btn-xs " + (active ? "btn-primary" : "btn-ghost") + (cssClass == null || cssClass.isEmpty() ? "" : " " + cssClass) + (disabled ? " btn-disabled opacity-40" : ""); }
@if(href != null && !disabled)<a href="${href}" class="${cls}${tip != null ? " tooltip" : ""}" aria-current="${active ? "true" : null}" data-tip="${tip}" aria-label="${tip}">@if(glyph)<span aria-hidden="true">${label}</span>@else${label}@endif</a>@else<button type="button" class="${cls}${tip != null ? " tooltip" : ""}" disabled="${disabled}" aria-pressed="${"set".equals(pickerAction) ? (active ? "true" : "false") : null}" data-tip="${tip}" aria-label="${tip}" data-picker="${pickerName}" data-picker-action="${pickerAction}" data-picker-arg="${pickerArg}">@if(glyph)<span aria-hidden="true">${label}</span>@else${label}@endif</button>@endif
