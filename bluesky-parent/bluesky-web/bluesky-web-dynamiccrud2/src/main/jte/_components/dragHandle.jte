<%-- bluesky-web-ui/jte/_components/dragHandle.jte 복사본. 여기서 고치지 말고 원본을 고친 뒤 mvn test -Dtest=SharedUiCopyTest -Dui.sync=true --%>
<%-- 순서 바꾸기 손잡이. [data-reorder-url] 목록의 [data-id] 항목 안에 둔다(js/reorder.js: 끌기 · ↑ ↓ 키, 가로 목록은 ← → 도).
     dynamiccrud2 에서 옮겨 왔다(2026-12-15 사용자: config-admin Bundle 순서도 같은 방식으로) --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@param String name

<button type="button" class="icon-btn drag-handle" aria-label="${t("component.drag", name)}" data-tip="${t("component.drag", name)}">⠿</button>
