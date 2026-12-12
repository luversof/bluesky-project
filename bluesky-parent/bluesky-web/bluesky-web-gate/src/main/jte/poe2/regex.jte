@import net.luversof.web.gate.poe2.dto.Poe2
@import net.luversof.web.gate.poe.PoeText
@import io.github.luversof.boot.context.support.MessageUtil

@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
@param Poe2.Meta meta = null

!{
	String pageTitle = MessageUtil.getMessage("poe2.regex.title");
	boolean ko = PoeText.isKorean();
}

<%-- PoE2 경로석 정규식 — PoE1 지도 정규식과 같은 생성기(js/poe/regex.js). 데이터(/poe-data/poe2/waystone-mods.json)가 머리글 문구·임계값 앵커·보상 라벨을 함께 싣는다.
     경로석엔 아이템 수량 머리글이 없어 첫 임계값 칸은 아이템 희귀도, T17 같은 등급 탭도 없다(대신 옵션마다 "N등급+" 배지). --%>
@template._layout.poeLayout(
	title = pageTitle,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	menu = "poe2",
	contentPoe = @`
		@template.poe.regexPanel(isAuthenticated = isAuthenticated, ko = ko, keyPrefix = "poe2", tierTabs = false,
			quantLabelKey = "poe2.regex.rarity.min", quantMax = 999, packMax = 999,
			modsUrl = "/poe-data/poe2/waystone-mods.json", presetsUrl = "/poe2/api/regex/presets", quantShort = MessageUtil.getMessage("poe2.regex.rarity"),
			pickHint = ko ? "옵션 클릭: 선택/해제(선택하면 제외 — 빨강, !로 거름) · \"제외\" 배지 클릭: 포함(초록, 강조)으로 전환 · 배지: 심연 = 심연 옵션, N등급+ = 그 등급 이상 경로석에만 붙음, 보상 = 최대 롤" : "Click a mod: select/clear (selected = exclude, red) · click the \"excl\" badge to switch it to include (green) · badges: Abyss, T6+ = tier 6+ only, reward = max roll",
			header = @`
			@template.poe2.header(title = pageTitle, meta = meta)
			<p class="text-sm text-base-content/60">${MessageUtil.getMessage("poe2.regex.desc")}</p>
		`)
		<script src="/js/poe/regex.js" defer></script>
	`)
