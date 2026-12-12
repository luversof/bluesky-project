@import net.luversof.web.gate.poe.PoeText
@import io.github.luversof.boot.context.support.MessageUtil

@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
@param String patch = ""

!{
	String pageTitle = MessageUtil.getMessage("poe.regex.title");
	String patchLabel = java.text.MessageFormat.format(MessageUtil.getMessage("poe.gems.patch"), patch);
	boolean ko = PoeText.isKorean();
}

@template._layout.poeLayout(
	title = pageTitle,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	contentPoe = @`
		@template.poe.regexPanel(isAuthenticated = isAuthenticated, ko = ko, keyPrefix = "poe", tierTabs = true,
			quantLabelKey = "poe.regex.quant", quantMax = 300, packMax = 99,
			pickHint = ko ? "옵션 클릭: 선택/해제(선택하면 제외 — 빨강, !로 거름) · \"제외\" 배지 클릭: 포함(초록, 강조)으로 전환 · 문구가 포함관계인 옵션(일반↔17등급 쌍둥이)은 함께 선택됩니다" : "Click a mod: select/clear (selected = exclude, red) · click the \"excl\" badge to switch it to include (green) · text-subset twins (normal↔T17) are linked",
			header = @`
			@template._components.pageHeader(title = pageTitle, size = "text-2xl", cssClass = "", after = @`
				<span class="badge badge-ghost">${patchLabel}</span>
				<span class="text-sm text-base-content/60">${MessageUtil.getMessage("poe.regex.desc")}</span>
			`)
		`)
		<script src="/js/poe/regex.js" defer></script>
	`)
