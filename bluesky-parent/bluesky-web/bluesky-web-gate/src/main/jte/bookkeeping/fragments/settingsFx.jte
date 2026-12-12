@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@param SettingsPage page

<%-- 환율: 달마다 기준통화로 바꿀 값(통계 · 자산의 환산에 쓴다). 자산 통화 중 기준통화 밖 것만. 빈 칸 = 지우기. --%>
!{ var fx = page.fx(); }
!{ var book = page.book(); }
!{ String base = "/bookkeeping/" + book.id() + "/settings/fx"; }
<section aria-labelledby="bk-set-fx" class="max-w-2xl">
	<h2 id="bk-set-fx" class="sr-only">${BookkeepingView.msg("bookkeeping.settings.tab.fx")}</h2>
	<%-- 외화 자산이 없으면 어느 달이든 같은 안내라 달 이동을 두지 않는다 --%>
	@if(!fx.foreign().isEmpty())
	<div class="mb-3 flex items-center gap-2">
		<a href="${base}?month=${fx.month().minusMonths(1).toString()}" class="btn btn-sm btn-ghost" aria-label="${BookkeepingView.msg("bookkeeping.nav.prevMonth")}">◀</a>
		<span class="text-base font-semibold">${BookkeepingView.monthLabel(fx.month())}</span>
		<a href="${base}?month=${fx.month().plusMonths(1).toString()}" class="btn btn-sm btn-ghost" aria-label="${BookkeepingView.msg("bookkeeping.nav.nextMonth")}">▶</a>
		@template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.fxRate", book.baseCurrency()))
	</div>
	@endif
	@if(fx.foreign().isEmpty())
		@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.fx.none", book.baseCurrency()), boxed = true)
	@elseif(fx.rates() == null)
		<p role="status" class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.fx.unavailable")}</p>
	@else
		@template._components.card(bodyClass = "p-4", cssClass = "", body = @`
			<form method="post" action="${base}" class="flex flex-wrap items-end gap-3">
				<input type="hidden" name="month" value="${fx.month().toString()}" />
				@for(var c : fx.foreign())
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.fx.rate", c, book.baseCurrency())}</span>
						<input type="text" inputmode="decimal" name="rate.${c}" value="${fx.input(c)}" class="input input-sm input-bordered w-32" />
					</label>
				@endfor
				<button type="submit" class="btn btn-sm btn-primary">${BookkeepingView.msg("bookkeeping.fx.save")}</button>
			</form>
		`)
	@endif
</section>
