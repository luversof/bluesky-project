@import net.luversof.web.gate.util.Sparkline
@param String points
@param String tone = "text-base-content/60"
@param String tip = null
@param String cssClass = ""
<%-- 표 한 칸의 글자 크기 추세선(GLOSSARY.md 스파크라인). 좌표는 util.Sparkline 이 viewBox(64x18) 기준으로 만든다.
     tip 을 주면 선만으로 못 읽는 값(등락률 · 기간)을 툴팁 · 낭독 이름으로 준다. 없으면 장식이라 낭독하지 않는다. 종이에는 찍지 않는다.
     이 파일에는 빈 줄도, 태그 밖 글자도 두면 안 된다(호출한 자리에 개행이 끼어든다 - infoTip 과 같은 까닭). --%>
<span class="inline-flex align-middle shrink-0 print:hidden ${tip != null ? "tooltip" : ""} ${tone} ${cssClass}" data-tip="${tip}" role="${tip != null ? "img" : null}" aria-label="${tip}" aria-hidden="${tip == null ? "true" : null}" data-sparkline><svg viewBox="0 0 ${Sparkline.WIDTH} ${Sparkline.HEIGHT}" width="${Sparkline.WIDTH}" height="${Sparkline.HEIGHT}" aria-hidden="true" focusable="false"><polyline points="${points}" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" stroke-linecap="round"/></svg></span>
