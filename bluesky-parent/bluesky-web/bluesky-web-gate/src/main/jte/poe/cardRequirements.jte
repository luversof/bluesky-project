@import io.github.luversof.boot.context.support.MessageUtil

@param int level = 0
@param Integer str = null
@param Integer dex = null
@param Integer intel = null
<%-- 앞에 요약 수치가 있는가 — 있으면 오른쪽 끝에, 없으면(장신구 · 주얼) 그 자리에 --%>
@param boolean afterSummary = true
<%-- 일반 아이템 목록 카드의 요구 사항(두 게임 공용) — "요구 레벨 65 · 힘 100 · 지능 23". 없는 것은 뺀다(레벨 1 은 요구가 아니다) --%>
!{
	java.util.List<String> parts = new java.util.ArrayList<>();
	if (level > 1) parts.add(MessageUtil.getMessage("poe.gems.detail.required.level") + " " + level);
	if (str != null && str > 0) parts.add(MessageUtil.getMessage("poe.items.detail.str") + " " + str);
	if (dex != null && dex > 0) parts.add(MessageUtil.getMessage("poe.items.detail.dex") + " " + dex);
	if (intel != null && intel > 0) parts.add(MessageUtil.getMessage("poe.items.detail.int") + " " + intel);
}
@if(!parts.isEmpty())<span class="${afterSummary ? "ml-auto" : ""} text-base-content/60" data-card-requirements>${String.join(" · ", parts)}</span>@endif
