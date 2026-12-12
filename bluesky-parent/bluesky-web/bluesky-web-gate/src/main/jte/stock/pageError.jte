@import io.github.luversof.boot.context.support.MessageUtil
@import java.text.MessageFormat

@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
@param String titleKey = "stock.error.fragment.title"
@param String descKey = "stock.error.fragment.desc"
<%-- 형 변환이 실패한 파라미터 이름. 있으면 문구가 그 이름을 받는다(어느 값을 고쳐야 하는지 알려 주려고). --%>
@param String descArg = null
@param String retryUrl = ""

<%-- 페이지 렌더 도중 백엔드 호출이 실패했을 때 쓰는 전체 화면.
	 이게 없으면 공통 예외 처리기가 본문 없는 200 을 만들어 화면이 완전히 백지가 된다
	 (실측: 백엔드 중지 시 매매내역/배당캘린더/월배당/실현손익/관리-월배당이 본문 0자). --%>
@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage(titleKey),
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	contentStock = @`
		<div class="w-full">
			<%-- 오류 화면도 페이지다: h1 이 없으면 axe page-has-heading-one 에 걸린다(실측 2026-09-09, 백엔드 중지 시 4화면). --%>
			@template._components.alert(cssClass = "", content = @`
				<h1 class="font-semibold text-base">${MessageUtil.getMessage(titleKey)}</h1>
				<div class="text-sm opacity-80 whitespace-normal">${descArg == null || descArg.isBlank() ? MessageUtil.getMessage(descKey) : MessageFormat.format(MessageUtil.getMessage(descKey), descArg)}</div>
			`, action = retryUrl == null || retryUrl.isEmpty() ? null : @`<a href="${retryUrl}" class="btn btn-sm btn-outline">${MessageUtil.getMessage("common.button.retry")}</a>`)
		</div>
	`
)
