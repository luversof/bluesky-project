@import net.luversof.web.gate.poe2.dto.Poe2
@import net.luversof.web.gate.poe2.Poe2View

@param java.util.List<Poe2.RefineStep> steps

<%-- 자동 다듬기가 적용한 단계 — 도는 중과 결과가 같이 쓴다(PoE1 refineSteps 와 짝, 단계 이름에 영어 판이 있다). --%>
!{
	java.util.function.Function<Double, String> sgn = v -> v == null ? "-" : (Math.abs(v) < 0.05 ? "0.0%" : String.format("%+.1f%%", v));
}
<ol class="list-decimal space-y-1 pl-5" data-refine-steps>
	@for(Poe2.RefineStep st : steps)
		<li><span>${Poe2View.stepLabel(st)}</span> <span class="font-mono text-xs text-base-content/60">DPS ${sgn.apply(st.dpsPct())} · EHP ${sgn.apply(st.ehpPct())}</span></li>
	@endfor
</ol>
