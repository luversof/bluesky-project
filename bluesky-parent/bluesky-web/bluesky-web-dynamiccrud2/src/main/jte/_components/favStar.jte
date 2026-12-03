<%-- 즐겨찾기 별(상단 프로젝트 목록 · 사용 화면 왼쪽 메뉴, DMT2 12-03). 누르면 그 목록 맨 위 묶음에 한 번 더 보인다(_layout/layout head 의 dc2Fav).
     켜짐 · 이름표는 그리기 직후 스크립트가 이 브라우저 저장값으로 맞춘다 --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@param String name

<button type="button" class="fav-star" data-fav-toggle aria-pressed="false" data-label-add="${t("layout.fav.add", name)}" data-label-remove="${t("layout.fav.remove", name)}"
	aria-label="${t("layout.fav.add", name)}" title="${t("layout.fav.add", name)}"><svg viewBox="0 0 16 16" width="14" height="14" aria-hidden="true"><path d="M8 1.8l1.9 3.9 4.3.6-3.1 3 .7 4.3L8 11.6l-3.8 2 .7-4.3-3.1-3 4.3-.6z" fill="none" stroke="currentColor" stroke-width="1.3" stroke-linejoin="round"/></svg></button>
