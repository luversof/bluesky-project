@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.view.PageContext

@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param String notFoundSlug = ""
@param String notFoundMessageKey = "poe.notfound.item"
@param String notFoundListUrl = "/poe"
@param String notFoundListLabelKey = "layout.menu.poe.gems"

<%-- 상세 slug 를 못 찾았을 때 — 이전엔 200 + 빈 본문이라 사용자가 백지를 봤다(젬·고유·일반 3종 공통). --%>
@template._layout.poeLayout(
	title = MessageUtil.getMessage(notFoundMessageKey),
	ctx = ctx,
	contentPoe = @`
		<div class="space-y-4">
			@template._components.pageHeader(title = MessageUtil.getMessage(notFoundMessageKey), size = "text-2xl", cssClass = "")
			@template._components.emptyState(message = MessageUtil.getMessage(notFoundMessageKey), hint = notFoundSlug + " — " + MessageUtil.getMessage("poe.notfound.hint"), boxed = true, action = @`<a href="${notFoundListUrl}" class="btn btn-sm btn-outline">${"← " + MessageUtil.getMessage(notFoundListLabelKey)}</a>`)
		</div>
	`)
