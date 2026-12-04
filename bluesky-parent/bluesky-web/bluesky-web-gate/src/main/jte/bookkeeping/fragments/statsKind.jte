@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page

<%-- 통계의 분류별: 지출 | 수입 탭, 대분류 표(금액 · 비중 막대 · 전월(전년) 대비 · 예산). 월 보기에서 분류 줄을 누르면 그 달의 내역 + 그 분류 필터.
     연 보기의 1년 합계는 누를 곳이 없다(내역은 한 달씩 - 그 달은 아래 분류 × 월 표의 칸으로 간다). --%>
!{ var stats = page.stats(); }
!{ var view = page.kindView(); }
!{ boolean expense = view.kind() == CategoryKind.EXPENSE; }
!{ var total = StatsView.sum(view.slices()); }
!{ String cur = stats.displayCurrency(); }
!{ String title = BookkeepingView.msg("bookkeeping.stats.breakdown", BookkeepingView.msg("bookkeeping.kind." + view.kind().name())); }
<section aria-labelledby="bk-st-kind" class="mb-6">
	<div class="flex flex-wrap items-center justify-between gap-2 mb-2">
		<h2 data-page-section id="bk-st-kind" class="text-base font-semibold">${title}</h2>
		<nav class="tabs tabs-box" aria-label="${BookkeepingView.msg("bookkeeping.field.category")}">
			@for(var k : new CategoryKind[] {CategoryKind.EXPENSE, CategoryKind.INCOME})
				<a class="tab ${k == view.kind() ? "tab-active" : ""}" aria-current="${k == view.kind() ? "page" : null}" href="${page.href(page.year(), page.month(), k)}">${BookkeepingView.msg("bookkeeping.kind." + k.name())}</a>
			@endfor
		</nav>
	</div>
	@if(view.slices().isEmpty())
		@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
	@else
		@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
			<table class="table data-table" aria-labelledby="bk-st-kind">
				<thead>
					<tr>
						<th scope="col">${BookkeepingView.msg("bookkeeping.field.category")}</th>
						<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
						<th scope="col" class="w-1/4">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
						<th scope="col" class="text-right">${BookkeepingView.msg(page.year() ? "bookkeeping.stats.vsPrevYear" : "bookkeeping.stats.vsPrevMonth")}</th>
						@if(view.budgets() != null)
							<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.budget.title")}</th>
						@endif
					</tr>
				</thead>
				<tbody>
					@for(var s : view.slices())
						!{ BigDecimal change = StatsView.change(s.amount(), view.prior().get(s.categoryId())); }
						<tr>
							<td class="wrap-anywhere">
								@if(!page.year() && !s.ownOfParent())
									<a class="link link-hover" href="${BookkeepingView.href(page.book().id(), page.month(), "categoryId", s.categoryId().toString())}">${s.name()}</a>
								@else
									${s.name()}
								@endif
							</td>
							<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), cur)}</td>
							<td>
								<div class="flex items-center gap-2">
									<progress class="w-full h-2" value="${s.percent().toPlainString()}" max="100" aria-hidden="true"></progress>
									<span class="w-12 shrink-0 text-right text-xs">${s.percent().toPlainString()}%</span>
								</div>
							</td>
							@template.bookkeeping.fragments.changeCell(change = change, upIsBad = expense)
							@if(view.budgets() != null)
								!{ var b = view.budgets().of(s.categoryId()); }
								<td class="text-right amount-value">${b == null ? "-" : BookkeepingView.amount(b, cur)}</td>
							@endif
						</tr>
					@endfor
				</tbody>
				<tfoot>
					<tr>
						<th scope="row">${BookkeepingView.msg("bookkeeping.stats.total")}</th>
						<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total, cur)}</td>
						<td></td>
						@template.bookkeeping.fragments.changeCell(change = StatsView.change(total, view.priorTotal()), upIsBad = expense)
						@if(view.budgets() != null)
							<td class="text-right amount-value">${view.budgets().total() == null ? "-" : BookkeepingView.amount(view.budgets().total(), cur)}</td>
						@endif
					</tr>
				</tfoot>
			</table>
		</div>`)
	@endif
</section>
