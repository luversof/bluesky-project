<%-- 폼 아래 단추 줄(저장 · 취소 · 삭제). 오른쪽 정렬로 화면마다 같은 자리에 둔다.
     순서는 늘 [취소 · 닫기(btn-ghost)] → [주 단추(맨 오른쪽)] - 화면마다 달랐던 것(메인 메뉴 추가 [추가][취소], DMT2 2d31a68) --%>
@param gg.jte.Content content
@param String cssClass = ""

<div class="flex flex-wrap items-center justify-end gap-2 ${cssClass}">${content}</div>
