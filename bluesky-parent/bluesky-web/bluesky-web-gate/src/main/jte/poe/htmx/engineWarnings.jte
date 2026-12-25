@import net.luversof.web.gate.poe.PoeText
@import net.luversof.web.gate.poe.dto.Named

<%-- 엔진 재계산 옆의 "인게임에선 안 되는" 경고(두 게임 공용) — PoB 는 알리기만 하고 수치에는 반영하지 않는다. 목록은 없으면 null · 빈 목록 --%>
@param boolean mainSkillCost = false
@param java.util.List<Named> unappliedSupports = null
@param java.util.List<Named> costSkills = null
<%-- 최대 마나를 넘겨 점유한 양 — 있으면 이것이 원인이라 비용 경고 대신 이 한 줄만 보인다 --%>
@param long manaShort = 0

!{
	boolean ko = PoeText.isKorean();
	java.util.function.Function<java.util.List<Named>, String> names = l -> l.stream().map(n -> PoeText.name(n.nameKo(), n.name())).collect(java.util.stream.Collectors.joining(", "));
}
@if(unappliedSupports != null && !unappliedSupports.isEmpty())
	@template._components.alert(message = (ko ? "주 스킬에 적용되지 않는 보조 젬: " + names.apply(unappliedSupports) + " — 인게임에선 효과 없이 칸만 차지합니다." : "Supports that do not apply to the main skill: " + names.apply(unappliedSupports) + " — they only take up a socket in game."), tone = "warning", cssClass = "py-2 text-sm", hook = "engine-unapplied")
@endif
@if(manaShort > 0)
	@template._components.alert(message = ko ? "켜 둔 오라 · 전령이 최대 마나보다 " + manaShort + " 많이 점유합니다 — 인게임에선 모두 함께 켤 수 없고, 이 계산은 다 켠 것으로 본 값입니다." : "Active auras and heralds reserve " + manaShort + " more mana than you have — they cannot all be active in game; these numbers assume they are.", tone = "warning", cssClass = "py-2 text-sm", hook = "engine-mana-short")
@elseif(mainSkillCost)
	@template._components.alert(message = ko ? "주 스킬 비용을 치를 자원이 모자랍니다 — 인게임에선 쓸 수 없습니다." : "Not enough resource to pay the main skill's cost — it cannot be used in game.", tone = "warning", cssClass = "py-2 text-sm")
@endif
@if(manaShort == 0 && costSkills != null && costSkills.size() > (mainSkillCost ? 1 : 0))
	<div class="text-sm text-warning" data-engine-cost>${ko ? "자원이 모자라 비용을 치르지 못하는 스킬: " : "Skills that cannot pay their cost: "}${names.apply(costSkills)}</div>
@endif
