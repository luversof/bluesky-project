@import java.util.List
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.poe.dto.PoeJobStatus.SpecChange

@param List<SpecChange> changes
@param int limit = Integer.MAX_VALUE
@param boolean ko = true

<%-- 젬 스펙 변경 줄 목록(12-10) — 랭킹 칸(앞 몇 줄)과 그 툴팁(전부)이 같이 쓴다. 수치는 "이름: 전 → 후", 문장은 숫자만 바뀌면 "전 → 후", 새 문장 +, 빠진 문장 −(취소선) --%>
<ul class="space-y-0.5">
@for(int i = 0; i < Math.min(limit, changes.size()); i++)
	!{
		SpecChange c = changes.get(i);
		// 두 줄짜리 스탯 문장(예: 투사체 수 + 원형 발사)은 한 줄로
		String before = c.beforeText(ko) == null ? null : c.beforeText(ko).replace("\n", " · ");
		String after = c.afterText(ko) == null ? null : c.afterText(ko).replace("\n", " · ");
		String prefix = "quality".equals(c.kind()) ? MessageUtil.getMessage("poe.ranking.spec.quality") + ": " : "";
	}
	<li class="leading-snug">
	@if("field".equals(c.kind()))
		<span class="opacity-70">${MessageUtil.getMessage("poe.ranking.spec.f." + c.key(), c.key())}:</span> ${before == null ? "-" : before} → <span class="font-semibold">${after == null ? "-" : after}</span>
	@elseif("damage".equals(c.kind()))
		<span class="opacity-70">${MessageUtil.getMessage("poe.ranking.spec.damage")}:</span> <span class="font-semibold ${after.startsWith("-") ? "text-error" : "text-success"}">${after}%</span>
	@elseif(before == null)
		<span class="text-success">+</span> ${prefix}${after}
	@elseif(after == null)
		<span class="text-error">−</span> <span class="line-through opacity-70">${prefix}${before}</span>
	@else
		${prefix}<span class="opacity-70">${before}</span> → <span class="font-semibold">${after}</span>
	@endif
	</li>
@endfor
</ul>
