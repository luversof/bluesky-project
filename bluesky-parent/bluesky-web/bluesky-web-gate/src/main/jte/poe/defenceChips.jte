@import java.util.Collection
@import net.luversof.web.gate.poe.PoeText

@param String formId
@param Collection<String> armourClasses

<%-- 방어구 속성 베이스 필터(힘=방어도 · 민첩=회피 · 지능=에너지 보호막) — PoE1 · PoE2 일반 아이템 화면 공용.
     armourClasses 의 부위를 골랐을 때만 보인다. 동작은 js/poe/defenceChips.js, 거르는 건 서버 --%>
!{
	boolean itemsKo = PoeText.isKorean();
	String[][] attrChips = {{"all", "전체", "All"}, {"str", "힘", "STR"}, {"dex", "민첩", "DEX"}, {"int", "지능", "INT"}, {"strdex", "힘·민첩", "STR/DEX"}, {"strint", "힘·지능", "STR/INT"}, {"dexint", "민첩·지능", "DEX/INT"}, {"strdexint", "힘·민첩·지능", "STR/DEX/INT"}};
}
<div class="flex flex-wrap gap-1.5 items-center border-t border-base-200 pt-2" style="display:none" data-defence-chips="${formId}" data-classes="${String.join(",", armourClasses)}">
	<span class="text-xs font-semibold text-base-content/60 mr-1">${itemsKo ? "방어구 속성" : "Defence base"}</span>
	@for(String[] a : attrChips)
		<button type="button" data-attr="${a[0]}" class="btn btn-xs ${"all".equals(a[0]) ? "btn-primary" : "btn-outline"}">${itemsKo ? a[1] : a[2]}</button>
	@endfor
</div>
