@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.KindView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param KindView view

<%-- 통계의 분류별 한 종류(지출 또는 수입 - stats.jte 가 위아래로 둔다): 왼쪽 도넛 | 오른쪽 대분류 표(금액 · 비중 막대, 월별이면 전년 대비 · 예산).
     넓은 화면(lg)에서는 표가 도넛 칸 높이(h-64)를 넘으면 표 안에서 스크롤한다(머리 · 합계 줄은 붙어 있다, 2026-12-05 사용자). 표 줄 앞 색 표시가 도넛 범례다(data-bk-legend).
     기간 합계는 누를 곳이 없다(내역은 한 달씩). --%>
!{ var stats = page.stats(); }
!{ boolean expense = view.kind() == CategoryKind.EXPENSE; }
!{ var total = StatsView.sum(view.slices()); }
!{ String cur = stats.displayCurrency(); }
!{ String title = BookkeepingView.msg("bookkeeping.stats.breakdown", BookkeepingView.msg("bookkeeping.kind." + view.kind().name())); }
!{ String id = "bk-st-kind-" + view.kind().name(); }
<section aria-labelledby="${id}" class="mb-6">
	<h2 data-page-section id="${id}" class="text-base font-semibold mb-2">${title}</h2>
	@if(view.slices().isEmpty())
		@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
	@else
		<div class="grid gap-4 lg:grid-cols-[16rem_minmax(0,1fr)]">
		<div class="flex items-center justify-center lg:h-64">
			<div class="chart-box chart-box-square w-52 h-52">
				<canvas data-bk-chart="doughnut" data-bk-legend="${id}-table" data-bk-data="${StatsView.doughnutJson(view.slices())}" role="img" aria-label="${title}"></canvas>
			</div>
		</div>
		@template._components.ui.tableCard(body = @`<div class="overflow-auto lg:max-h-64">
			<table id="${id}-table" class="table data-table" aria-labelledby="${id}">
				<thead class="sticky top-0 z-10 bg-base-100">
					<tr>
						<th scope="col">${BookkeepingView.msg("bookkeeping.field.category")}</th>
						<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
						<th scope="col" class="w-1/4">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
						@if(!page.year())
							<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.vsPrevYear")}</th>
						@endif
						@if(view.budgets() != null)
							<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.budget.title")}</th>
						@endif
					</tr>
				</thead>
				<tbody>
					@for(var s : view.slices())
						!{ BigDecimal change = StatsView.change(s.amount(), view.prior().get(s.categoryId())); }
						<tr>
							<td class="wrap-anywhere">${s.name()}</td>
							<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), cur)}</td>
							<td>
								<div class="flex items-center gap-2">
									<progress class="w-full h-2" value="${s.percent().toPlainString()}" max="100" aria-hidden="true"></progress>
									<span class="w-12 shrink-0 text-right text-xs">${s.percent().toPlainString()}%</span>
								</div>
							</td>
							@if(!page.year())
								@template.bookkeeping.fragments.changeCell(change = change, upIsBad = expense)
							@endif
							@if(view.budgets() != null)
								!{ var b = view.budgets().of(s.categoryId()); }
								<td class="text-right amount-value">${b == null ? "-" : BookkeepingView.amount(b, cur)}</td>
							@endif
						</tr>
					@endfor
				</tbody>
				<tfoot class="sticky bottom-0 z-10 bg-base-100">
					<tr>
						<th scope="row">${BookkeepingView.msg("bookkeeping.stats.total")}</th>
						<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total, cur)}</td>
						<td></td>
						@if(!page.year())
							@template.bookkeeping.fragments.changeCell(change = StatsView.change(total, view.priorTotal()), upIsBad = expense)
						@endif
						@if(view.budgets() != null)
							<td class="text-right amount-value">${view.budgets().total() == null ? "-" : BookkeepingView.amount(view.budgets().total(), cur)}</td>
						@endif
					</tr>
				</tfoot>
			</table>
		</div>`)
		</div>
	@endif
</section>
