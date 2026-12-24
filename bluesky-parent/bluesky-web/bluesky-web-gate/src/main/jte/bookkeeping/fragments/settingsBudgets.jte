@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.BudgetView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@import net.luversof.web.gate.util.CspNonceHolder
@param SettingsPage page
@param java.util.Map<String, java.math.BigDecimal> hints = null

<%-- 월 예산: 전체 + 보이는 지출 대분류(숨긴 분류는 예산이 남아 있을 때만 - 안 보이면 지울 수 없는데 예산 합에는 든다). 한 폼으로 저장하고 바뀐 칸만 보낸다. 빈 칸 = 예산 없음.
     hints: 칸 아래 참고값(지난 3달 평균 지출, BudgetView.recentAverages) - 얼마로 정할지 감을 준다. 없으면(못 불러옴 · 내역 없음) 줄을 두지 않는다. --%>
!{ String base = "/bookkeeping/" + page.book().id() + "/settings"; }
!{ String currency = page.book().baseCurrency(); }
<section aria-labelledby="bk-set-budgets" class="mb-6">
	<h2 data-page-section id="bk-set-budgets" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.settings.budgets")}</h2>
	@if(page.budgets() == null)
		<p role="status" class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.budget.unavailable")}</p>
	@else
		@template._components.card(bodyClass = "p-4", cssClass = "", body = @`<form method="post" action="${base}/budgets">
			<p class="text-xs text-base-content/60 mb-3">${BookkeepingView.msg("bookkeeping.settings.budget.help", currency)}</p>
			<div class="grid gap-3 sm:grid-cols-2">
				<label class="form-control w-full">
					<span class="label-text text-sm mb-1 font-medium">${BookkeepingView.msg("bookkeeping.budget.total")}</span>
					@template._components.ui.moneyInput(name = "budget.total", value = BudgetView.input(page.budgets(), null), decimal = true)
					@template.bookkeeping.fragments.budgetHint(value = hints == null ? null : hints.get(BudgetView.TOTAL), currency = currency)
				</label>
				@for(var c : page.categories())
					@if(c.kind() == CategoryKind.EXPENSE && c.parentId() == null && (!c.hidden() || !BudgetView.input(page.budgets(), c.id()).isEmpty()))
						<label class="form-control w-full">
							<span class="label-text text-sm mb-1">${c.name()}</span>
							@template._components.ui.moneyInput(name = "budget." + c.id(), value = BudgetView.input(page.budgets(), c.id()), decimal = true)
							@template.bookkeeping.fragments.budgetHint(value = hints == null ? null : hints.get(c.id().toString()), currency = currency)
						</label>
					@endif
				@endfor
			</div>
			<div class="mt-3 flex flex-wrap items-center gap-2">
				@if(hints != null && hints.values().stream().anyMatch(v -> v.signum() > 0))
					<button type="button" data-bk-fill-average class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.settings.budget.fillAverage")}</button>
				@endif
				<button type="submit" class="btn btn-sm btn-primary">${BookkeepingView.msg("bookkeeping.settings.budget.save")}</button>
			</div>
		</form>`)
		<%-- 평균으로 채우기: 빈 칸에만 적어 넣는다. 저장을 눌러야 예산이 된다. --%>
		<script nonce="${CspNonceHolder.getNonce()}">
			document.querySelectorAll("[data-bk-fill-average]").forEach(function (button) {
				button.addEventListener("click", function () {
					button.form.querySelectorAll("[data-bk-average]").forEach(function (average) {
						var input = average.closest("label").querySelector("input");
						if (input.value.trim() !== "") return;
						input.value = average.textContent;
						input.dispatchEvent(new Event("input", { bubbles: true }));
					});
				});
			});
		</script>
	@endif
</section>
