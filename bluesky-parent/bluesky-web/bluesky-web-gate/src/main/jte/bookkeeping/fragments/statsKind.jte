@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.KindView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param KindView view

<%-- 통계의 분류별 한 종류(지출 또는 수입 - stats.jte 가 위아래로 둔다): 도넛 | 대분류 표(금액 · 비중, 월별이면 전년 대비 · 예산 - 한 달을 고르면 전월 대비 · 월 예산).
     배치(도넛 · 스크롤 · 범례)는 공통 컴포넌트 doughnutTable 이 맡는다.
     분류 이름 · 조각을 누르면 그 분류의 내역(page.categoryHref, 2026-12-06 사용자). 기간 합계는 누를 곳이 없다(내역은 한 달씩). --%>
!{ var stats = page.stats(); }
!{ boolean expense = view.kind() == CategoryKind.EXPENSE; }
!{ var total = StatsView.sum(view.slices()); }
!{ String cur = stats.displayCurrency(); }
!{ String title = BookkeepingView.msg("bookkeeping.stats.breakdown", BookkeepingView.msg("bookkeeping.kind." + view.kind().name())) + (page.breakdown() == null ? "" : " (" + BookkeepingView.monthLabel(page.breakdown()) + ")"); }
!{ String id = "bk-st-kind-" + view.kind().name(); }
@template._components.ui.doughnutTable(
	id = id,
	title = title,
	data = StatsView.doughnutJson(view.slices()),
	links = StatsView.linksJson(view.slices().stream().map(s -> page.categoryHref(s.categoryId())).toList()),
	empty = view.slices().isEmpty() ? @`@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")` : null,
	head = @`
		<tr>
			<th scope="col">${BookkeepingView.msg("bookkeeping.field.category")}</th>
			<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
			<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
			@if(!page.year())
				<th scope="col" class="text-right">${BookkeepingView.msg(page.breakdown() == null ? "bookkeeping.stats.vsPrevYear" : "bookkeeping.stats.vsPrevMonth")}</th>
			@endif
			@if(view.budgets() != null)
				<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.budget.title")}</th>
			@endif
		</tr>
	`,
	rows = @`
		@for(var s : view.slices())
			!{ BigDecimal change = StatsView.change(s.amount(), view.prior().get(s.categoryId())); }
			<tr>
				!{ String href = page.categoryHref(s.categoryId()); }
				<td class="wrap-anywhere">@if(href != null)<a href="${href}" class="link link-hover">${s.name()}</a>@else${s.name()}@endif</td>
				<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), cur)}</td>
				<td class="text-right text-xs">${s.percent().toPlainString()}%</td>
				@if(!page.year())
					@template.bookkeeping.fragments.changeCell(change = change, upIsBad = expense)
				@endif
				@if(view.budgets() != null)
					!{ var b = view.budgets().of(s.categoryId()); }
					<td class="text-right amount-value">${b == null ? "-" : BookkeepingView.amount(b, cur)}</td>
				@endif
			</tr>
		@endfor
	`,
	foot = @`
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
	`)
