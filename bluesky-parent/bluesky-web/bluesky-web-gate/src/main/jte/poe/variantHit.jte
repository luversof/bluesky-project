@import net.luversof.web.gate.poe.PoeText
@import net.luversof.web.gate.poe.PoeVariantHit
@import io.github.luversof.boot.context.support.MessageUtil

<%-- 고유 카드 — 안 보이는 변형의 옵션 때문에 찾혔으면 그 변형 이름과 맞은 줄(두 게임 공용) --%>
@param PoeVariantHit hit = null

@if(hit != null)
	<div class="mt-1 border-t border-base-content/15 pt-1" data-variant-hit>
		<div class="text-2xs text-fuchsia-500">${MessageUtil.getMessage("poe.uniques.variant")}@if(hit.name() != null && !hit.name().isBlank()) · ${hit.name()}@endif@if(hit.others() > 0) ${java.text.MessageFormat.format(MessageUtil.getMessage("poe.uniques.variant.others"), hit.others())}@endif</div>
		@for(String line : hit.lines())
			<div class="text-2xs leading-5 text-[#8888ff] whitespace-pre-line">$unsafe{PoeText.highlightValues(line)}</div>
		@endfor
	</div>
@endif
