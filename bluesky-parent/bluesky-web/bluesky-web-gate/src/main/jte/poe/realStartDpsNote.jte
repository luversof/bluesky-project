@import net.luversof.web.gate.poe.PoeText

@param Double engineDps = null
@param Double ninjaDps = null

<%-- 실빌드 출발 안내의 덧붙임 — 우리 엔진 중앙값이 poe.ninja 중앙값의 1/4 도 안 되면 두 값과 까닭을 적는다(PoE1 · PoE2 공용).
     오라 지원 캐릭터의 강타, 치명타 시 시전으로 싸우는 혜성 같은 빌드는 낮은 DPS 가 고장으로 보였다. --%>
@if(engineDps != null && ninjaDps != null && engineDps < ninjaDps / 4)
	<span class="text-warning" data-real-start-low-dps>${PoeText.isKorean()
		? "엔진이 잰 DPS 중앙값(" + PoeText.roughNumber(engineDps) + ")이 poe.ninja 중앙값(" + PoeText.roughNumber(ninjaDps) + ")보다 훨씬 낮습니다. 파티 지원용 빌드이거나, 치명타 시 시전 · 조건 버프처럼 엔진이 다 재지 못하는 연계로 싸우는 빌드입니다. DPS 는 값보다 증감을 보세요."
		: "The engine's median DPS (" + PoeText.roughNumber(engineDps) + ") is far below poe.ninja's (" + PoeText.roughNumber(ninjaDps) + "). It is a party support build, or it fights with combos the engine can't fully measure, such as cast on critical or conditional buffs. Read DPS as a change, not as a value."}</span>
@endif
