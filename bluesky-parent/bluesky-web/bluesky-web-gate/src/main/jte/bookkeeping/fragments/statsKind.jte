@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.KindView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.Column
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param KindView view
@param Column column

<%-- 통계의 분류별 한 종류(지출 또는 수입 - stats.jte 가 위아래로 둔다): 도넛 | 대분류 표(금액 · 비중, column.compareLabel 이 있으면 비교 열, 예산).
     column 은 기간 전체 또는 칸(달 · 해) 한 벌 - stats.jte 가 칸마다 하나씩 그려 두고 고른 칸만 보인다. 그래서 구역 제목은 쪽 차례(data-page-section)에 넣지 않는다.
     배치(도넛 · 스크롤 · 범례)는 공통 컴포넌트 doughnutTable 이 맡는다.
     분류 이름 · 조각을 누르면 그 분류의 그 칸 기간 내역(page.categoryHref - 해 · 기간 전체면 여러 달, 합계가 이 표와 같다, 2026-12-06 사용자). --%>
!{ var stats = page.stats(); }
!{ boolean expense = view.kind() == CategoryKind.EXPENSE; }
!{ var total = StatsView.sum(view.slices()); }
!{ String cur = stats.displayCurrency(); }
!{ String title = BookkeepingView.msg("bookkeeping.stats.breakdown", BookkeepingView.msg("bookkeeping.kind." + view.kind().name())) + " (" + column.label() + ")"; }
!{ String id = "bk-st-kind-" + view.kind().name() + (column.key().isEmpty() ? "" : "-" + column.key()); }
<%-- 좁은 화면에서는 비율(도넛에 있다)을 빼야 견주는 칸이 잘리지 않는다 --%>
!{ String share = column.compareLabel() != null ? "max-sm:hidden" : ""; }
@template._components.ui.doughnutTable(
	id = id,
	title = title,
	data = StatsView.doughnutJson(view.slices(), page.columns().get(0).kinds().stream().filter(k -> k.kind() == view.kind()).findFirst().orElse(view).slices()),
	links = StatsView.linksJson(view.slices().stream().limit(StatsView.donutShown(view.slices())).map(s -> page.categoryHref(s.categoryId(), column.key())).toList()),
	pageSection = false,
	empty = view.slices().isEmpty() ? @`@template._components.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")` : null,
	head = @`
		<tr>
			<th scope="col">${BookkeepingView.msg("bookkeeping.field.category")}</th>
			<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
			<th scope="col" class="text-right ${share}">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
			@if(column.compareLabel() != null)
				<th scope="col" class="text-right">${column.compareLabel()}</th>
			@endif
			@if(view.budgets() != null)
				<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.budget.title")}</th>
			@endif
		</tr>
	`,
	rows = @`
		@for(var s : view.slices())
			<tr>
				!{ String href = page.categoryHref(s.categoryId(), column.key()); }
				<td class="min-w-24 break-keep wrap-anywhere">@if(href != null)<a href="${href}" class="link link-hover">${s.name()}</a>@else${s.name()}@endif</td>
				<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), cur)}</td>
				<td class="text-right text-xs ${share}">${s.percentText()}</td>
				@if(column.compareLabel() != null)
					@template.bookkeeping.fragments.changeCell(now = s.amount(), before = view.prior().get(s.categoryId()), currency = cur, upIsBad = expense, fresh = view.priorTotal().signum() != 0)
				@endif
				@if(view.budgets() != null)
					!{ var b = view.budgets().of(s.categoryId()); }
					<td class="text-right amount-value">${b == null ? "-" : BookkeepingView.amount(b, cur)}</td>
				@endif
			</tr>
		@endfor
		@if(column.compareLabel() != null && !view.gone().isEmpty())
			<tr>
				<td class="min-w-24 break-keep wrap-anywhere text-base-content/70">${BookkeepingView.msg("bookkeeping.stats.gone", String.join(" · ", view.gone()))}</td>
				<td class="text-right amount-value">${BookkeepingView.amount(BigDecimal.ZERO, cur)}</td>
				<td class="${share}"></td>
				@template.bookkeeping.fragments.changeCell(now = BigDecimal.ZERO, before = view.goneTotal(), currency = cur, upIsBad = expense)
				@if(view.budgets() != null)
					<td></td>
				@endif
			</tr>
		@endif
	`,
	foot = @`
		<tr>
			<th scope="row">${BookkeepingView.msg("bookkeeping.stats.total")}</th>
			<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total, cur)}</td>
			<td class="${share}"></td>
			@if(column.compareLabel() != null)
				@template.bookkeeping.fragments.changeCell(now = total, before = view.priorTotal(), currency = cur, upIsBad = expense)
			@endif
			@if(view.budgets() != null)
				<td class="text-right amount-value">${view.budgets().total() == null ? "-" : BookkeepingView.amount(view.budgets().total(), cur)}</td>
			@endif
		</tr>
	`)
