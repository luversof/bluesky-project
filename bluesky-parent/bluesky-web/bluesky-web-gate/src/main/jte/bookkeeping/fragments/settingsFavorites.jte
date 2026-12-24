@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@param SettingsPage page

<%-- 즐겨찾기: 만들기는 입력 모달의 "즐겨찾기로 저장", 여기서는 보기 · 지우기만. --%>
!{ String base = "/bookkeeping/" + page.book().id() + "/settings"; }
<section aria-labelledby="bk-set-favorites" class="mb-6">
	<h2 data-page-section id="bk-set-favorites" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.favorite.title")}</h2>
	@if(page.favorites() == null)
		<p role="status" class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.favorite.unavailable")}</p>
	@elseif(page.favorites().isEmpty())
		<p class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.favorite.empty")}</p>
	@else
		@template._components.card(bodyClass = "p-0 gap-0", cssClass = "", body = @`<ul class="divide-y divide-base-200">
			@for(var fav : page.favorites())
				<li class="flex flex-wrap items-center justify-between gap-2 px-3 py-2">
					<span class="text-sm"><span class="badge badge-sm mr-2">${BookkeepingView.msg("bookkeeping.type." + fav.type().name())}</span>${fav.name()}</span>
					<form method="post" action="${base}/favorites/${fav.id().toString()}/delete" data-confirm="${BookkeepingView.msg("bookkeeping.settings.delete.confirm", fav.name())}">
						<button type="submit" class="btn btn-xs btn-ghost">${BookkeepingView.msg("bookkeeping.favorite.delete")}</button>
					</form>
				</li>
			@endfor
		</ul>`)
	@endif
</section>
