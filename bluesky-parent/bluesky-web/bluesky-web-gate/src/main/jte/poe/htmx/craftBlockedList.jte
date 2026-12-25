@import net.luversof.web.gate.poe.PoeText
@import java.util.List
@param List<String> reasons
@param boolean means = false
<%-- 꺼진 단추 이유(PoE1 · PoE2 제작 화면 공용) — title 은 마우스를 올려야 보여 터치 · 좁은 폭에서는 볼 방법이 없다. means = 화폐가 아니라 제작 수단 묶음 --%>
!{ boolean ko = PoeText.isKorean(); }
@if(!reasons.isEmpty())
	<details class="text-xs text-base-content/70" data-craft-blocked-list="${means ? "means" : "currency"}">
		<summary class="cursor-pointer select-none">${ko ? "꺼진 " + (means ? "제작 수단 " : "화폐 ") + reasons.size() + "개 — 이유 보기" : reasons.size() + (means ? " methods" : " currencies") + " disabled — why?"}</summary>
		<ul class="mt-1 space-y-0.5 list-disc pl-5">
			@for(String reason : reasons)
				<li class="wrap-anywhere">${reason}</li>
			@endfor
		</ul>
	</details>
@endif
