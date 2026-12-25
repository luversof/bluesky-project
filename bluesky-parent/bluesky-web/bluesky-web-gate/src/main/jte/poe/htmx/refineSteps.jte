@import net.luversof.web.gate.poe.dto.PoeUpgradeGuide

@param java.util.List<PoeUpgradeGuide.RefineStep> steps

<%-- 자동 다듬기가 적용한 단계 — 도는 중과 결과가 같이 쓴다. --%>
!{ java.util.function.Function<Double, String> sgn = v -> v == null ? "-" : (Math.abs(v) < 0.05 ? "0.0%" : String.format("%+.1f%%", v)); }
<ol class="list-decimal space-y-1 pl-5" data-refine-steps>
	@for(PoeUpgradeGuide.RefineStep st : steps)
		<li><span>${st.label()}</span> <span class="font-mono text-xs text-base-content/60">DPS ${sgn.apply(st.dpsPct())} · EHP ${sgn.apply(st.ehpPct())}</span></li>
	@endfor
</ol>
