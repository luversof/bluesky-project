<%-- 이력 찾기의 사용자 칸: 이력에 있는 사람 중에서 치면서 여러 명 고른다(_components/multiPick, DMT2 12-03). 비우면 전체.
     작은 크기: 옆의 셀렉트 · 단추(seasoning 30px)와 높이를 맞춘다 - 기본 .input 은 38px(사용자 지적 12-01) --%>
@import static net.luversof.web.dynamiccrud2.config.Msg.t
@param String id
@param java.util.List<String> usernames
@param java.util.List<String> selected

@template._components.multiPick(id = id, name = "user", keys = usernames, labelOf = name -> name, selected = selected,
	placeholder = t("admin.history.userPlaceholder"))
