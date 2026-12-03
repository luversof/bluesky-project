@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.util.Sparkline
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsPage
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.KindView
@param StatsPage page
@param KindView view
@param String base
<%-- 기간 주소에 지켜 둘 파라미터(이름 · 값 순서, 분류 빼고). 분류 줄을 누르면 categoryId 를 더해 화면 전체를 그 분류로 거른다. --%>
@param String[] keep = new String[0]

<%-- 분류별 한 종류(지출 또는 수입): 원 그래프 + 표(줄을 누르면 소분류로 펼친다). 화면이 지출 · 수입을 나란히 둔다. --%>
!{ var period = page.period(); }
!{ String kindName = view.kind().name(); }
!{ String kindLabel = BookkeepingView.msg("bookkeeping.kind." + kindName); }
!{ String title = BookkeepingView.msg("bookkeeping.stats.breakdown", kindLabel) + (view.parent() == null ? "" : " · " + view.parent().name()); }
!{ boolean expense = view.kind() == CategoryKind.EXPENSE; }
!{ var total = StatsView.sum(view.slices()); }
!{ String cur = page.displayCurrency(); }
<section aria-labelledby="bk-stats-${kindName}" class="min-w-0">
	<div class="flex flex-wrap items-center justify-between gap-2 mb-2">
		<h2 data-page-section id="bk-stats-${kindName}" class="text-base font-semibold">${title}</h2>
		@if(view.parent() != null)
			<a href="${period.href(base, keep)}" class="btn btn-xs btn-ghost">${BookkeepingView.msg("bookkeeping.stats.back")}</a>
		@endif
	</div>
	@if(view.slices().isEmpty())
		@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true)
	@else
		@template._components.ui.card(bodyClass = "p-4", body = @`
			<div class="grid gap-4 2xl:grid-cols-[minmax(0,14rem)_minmax(0,1fr)] items-start">
				<div class="chart-box chart-box-square mx-auto w-full max-w-[14rem]">
					<%-- 범례는 표가 맡는다(줄마다 같은 색 표시) - 차트 범례가 분류 9개면 원을 몇십 px 로 눌렀다(2026-12-02) --%>
					<canvas data-bk-chart="doughnut" data-bk-legend="bk-stats-table-${kindName}" data-bk-data="${StatsView.breakdownJson(view.slices())}" role="img" aria-label="${title}"></canvas>
				</div>
				<div class="overflow-x-auto">
					<table id="bk-stats-table-${kindName}" class="table data-table" aria-label="${title}">
						<thead>
							<tr>
								<th scope="col">${BookkeepingView.msg("bookkeeping.field.category")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
								@if(view.heat() != null)
									<%-- 여러 달이면 칸별 금액 흐름(스파크라인, docs/design/gate-density.md). 정확한 값은 아래 분류 × 칸 표 --%>
									<th scope="col">${BookkeepingView.msg("bookkeeping.stats.trendCol")}</th>
								@endif
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.change")}</th>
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
										@if(s.drillParentId() != null)
											<a class="link" href="${period.href(base, net.luversof.web.gate.bookkeeping.support.Period.with(keep, "categoryId", s.drillParentId().toString()))}">${s.name()}</a>
										@else
											${s.name()}
										@endif
									</td>
									<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), cur)}</td>
									@if(view.heat() != null)
										!{ var series = view.heat().row(s.categoryId()); }
										!{ String points = Sparkline.points(series); }
										!{ int dir = Sparkline.direction(series); }
										<td>@if(points != null)@template._components.ui.sparkline(points = points, tone = dir == 0 ? "text-base-content/60" : (dir > 0) == expense ? "text-error" : "text-success", cssClass = "amount-chart")@endif</td>
									@endif
									<td class="text-right">${s.percent().toPlainString()}%</td>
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
								@if(view.heat() != null)
									<td></td>
								@endif
								<td></td>
								@template.bookkeeping.fragments.changeCell(change = StatsView.change(total, view.priorTotal()), upIsBad = expense)
								@if(view.budgets() != null)
									<td class="text-right amount-value">${view.budgets().total() == null ? "-" : BookkeepingView.amount(view.budgets().total(), cur)}</td>
								@endif
							</tr>
						</tfoot>
					</table>
				</div>
			</div>
		`)
	@endif
</section>
