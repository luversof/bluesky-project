@import gg.jte.Content
@param String desc = null
@param Content detail = null
@param String label = null
@param String cssClass = ""
@param String placement = "bottom"
@param String forId = null
!{
	// 용어 · 값 옆 ⓘ 설명 아이콘. 툴팁은 공용 조각(tooltip.jte)이 그린다 - 아이콘은 공용 helpIcon(도움말 단추와 같은 물음표, 2026-12-13).
	// 짧은 설명은 desc, 여러 줄 내용(계산 내역 등)은 detail 과 그 이름 label.
	// 이 파일에는 빈 줄도, 태그 밖 글자도 두면 안 된다(srExact 와 같은 까닭 - 호출한 자리에 개행이 끼어든다).
}
@template._components.ui.tooltip(text = detail == null ? desc : label, detail = detail, placement = placement, cssClass = cssClass, forId = forId, content = @`@template._components.helpIcon(cssClass = "inline w-4 h-4 opacity-60")`)