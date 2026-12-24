@import io.github.luversof.boot.context.support.MessageUtil

@param int level = 0
@param Integer str = null
@param Integer dex = null
@param Integer intel = null
<%-- 일반 아이템 목록 카드의 요구 사항(두 게임 공용) — "요구 레벨 65 · 힘 100 · 지능 23". 없는 능력치는 뺀다 --%>
<span class="ml-auto text-base-content/60" data-card-requirements>${MessageUtil.getMessage("poe.gems.detail.required.level")} ${level}@if(str != null && str > 0) · ${MessageUtil.getMessage("poe.items.detail.str")} ${str}@endif@if(dex != null && dex > 0) · ${MessageUtil.getMessage("poe.items.detail.dex")} ${dex}@endif@if(intel != null && intel > 0) · ${MessageUtil.getMessage("poe.items.detail.int")} ${intel}@endif</span>
