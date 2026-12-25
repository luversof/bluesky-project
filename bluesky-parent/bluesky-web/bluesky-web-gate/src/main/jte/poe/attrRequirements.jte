@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.poe.PoeRequirements

@param Integer str = null
@param Integer dex = null
@param Integer intel = null
@param java.util.List<String> implicits = null
@param java.util.List<String> explicits = null
<%-- 고유 아이템 목록 카드의 요구 능력치(두 게임 공용) — 베이스 값에 이 아이템 옵션을 반영한다(상세 툴팁과 같은 값). 0 은 뺀다 --%>
!{ PoeRequirements.Result req = PoeRequirements.apply(str, dex, intel, implicits, explicits); }
@if(req.str().present())
	<span class="poe-gem-red">${MessageUtil.getMessage("poe.gems.attr.red")} ${req.str().text()}</span>
@endif
@if(req.dex().present())
	<span class="poe-gem-green">${MessageUtil.getMessage("poe.gems.attr.green")} ${req.dex().text()}</span>
@endif
@if(req.intel().present())
	<span class="poe-gem-blue">${MessageUtil.getMessage("poe.gems.attr.blue")} ${req.intel().text()}</span>
@endif
