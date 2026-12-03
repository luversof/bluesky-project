@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.support.NetWorthView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.OverviewPage
@param MonthPage page
@param OverviewPage overview
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 개요(가계부 첫 화면): 이번 달 핵심 숫자(카드 4장) · 최근 12개월 수입 · 지출 · 지출 많은 분류(지난달 대비) · 예산 · 다가오는 반복 · 최근 내역.
     예산 · 반복은 월 화면 조각을 그대로 쓴다(page = 이번 달 월 화면). 외화가 섞이면 기준통화로 환산해 한 줄로 본다. --%>
!{ var book = page.book(); }
!{ var month = page.range().month(); }
!{ String base = "/bookkeeping/" + book.id(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.overview"); }
!{ String cur = overview.currency(); }
!{ var now = overview.now(); }
!{ var before = overview.before(); }
!{ var rate = now.savingsRate(); }
!{ String trendTitle = BookkeepingView.msg("bookkeeping.overview.trend"); }
!{ String topTitle = BookkeepingView.msg(overview.topLastMonth() ? "bookkeeping.overview.topLast" : "bookkeeping.overview.top"); }
!{ var topTotal = StatsView.sum(overview.top()); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	dashboard = true,
	bookId = book.id(),
	bookName = book.name(),
	active = "overview",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(
			title = book.name(),
			description = BookkeepingView.msg("bookkeeping.overview.thisMonth", BookkeepingView.monthLabel(month)) + " (" + BookkeepingView.rangeLabel(page.range()) + ")",
			actions = @`<a href="${BookkeepingView.href(book.id(), month, "new", "1")}" class="btn btn-sm btn-primary">${BookkeepingView.msg("bookkeeping.entry.add")}</a>`
		)

		@if(!overview.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", overview.fxMissing()))}</span></p>
		@endif

		<section aria-labelledby="bk-ov-kpi" class="mb-6">
			<h2 id="bk-ov-kpi" class="sr-only">${BookkeepingView.msg("bookkeeping.summary.title")}</h2>
			<div class="grid stat-card-grid gap-3 grid-cols-2 xl:grid-cols-5">
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.networth.net"), value = BookkeepingView.amount(overview.netWorth(), book.baseCurrency()), tone = overview.netWorth().signum() < 0 ? "text-error" : "", subBefore = BookkeepingView.msg("bookkeeping.overview.lastMonth", ""), subAmount = BookkeepingView.amount(overview.netWorthBefore(), book.baseCurrency()), href = base + "/networth")
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.income"), value = BookkeepingView.amount(now.income(), cur), subBefore = BookkeepingView.msg("bookkeeping.overview.lastMonth", ""), subAmount = BookkeepingView.amount(before.income(), cur), href = base + "/cashflow")
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.expense"), value = BookkeepingView.amount(now.expense(), cur), subBefore = BookkeepingView.msg("bookkeeping.overview.lastMonth", ""), subAmount = BookkeepingView.amount(before.expense(), cur), href = base + "/stats")
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.net"), value = BookkeepingView.amount(now.net(), cur), tone = now.net().signum() < 0 ? "text-error" : "", subBefore = BookkeepingView.msg("bookkeeping.overview.lastMonth", ""), subAmount = BookkeepingView.amount(before.net(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.cashflow.savingsRate"), value = rate == null ? "-" : rate.toPlainString() + "%", amount = false, sub = before.savingsRate() == null ? "" : BookkeepingView.msg("bookkeeping.overview.lastMonth", before.savingsRate().toPlainString() + "%"))
			</div>
		</section>

		<div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_22.5rem] items-start">
			<div class="min-w-0">
				<%-- 자산 상태가 먼저(2026-12-02) - 처음 요청이 "내 자산 상태와 기간별 자산 변화 추이" 였다 --%>
				<section aria-labelledby="bk-ov-worth" class="mb-6">
					<div class="flex items-center justify-between mb-2">
						<h2 id="bk-ov-worth" class="text-base font-semibold">${BookkeepingView.msg("bookkeeping.overview.worthTrend")} (${book.baseCurrency()})</h2>
						<a href="${base}/networth" class="link text-sm tap-target-24">${BookkeepingView.msg("bookkeeping.overview.more")}</a>
					</div>
					@template._components.ui.card(bodyClass = "p-2", body = @`<div class="w-full overflow-x-auto">
						<div class="chart-box min-w-[20rem] h-48">
							<canvas data-bk-chart="bar" data-bk-data="${NetWorthView.lineJson(overview.worthTrend(), BookkeepingView.msg("bookkeeping.networth.net"))}" role="img" aria-label="${BookkeepingView.msg("bookkeeping.overview.worthTrend")}"></canvas>
						</div>
					</div>`)
				</section>

				<section aria-labelledby="bk-ov-trend" class="mb-6">
					<div class="flex items-center justify-between mb-2">
						<h2 id="bk-ov-trend" class="text-base font-semibold">${trendTitle} (${cur})</h2>
						<a href="${base}/analysis?preset=last12" class="link text-sm tap-target-24">${BookkeepingView.msg("bookkeeping.overview.more")}</a>
					</div>
					@template._components.ui.card(bodyClass = "p-2", body = @`<div class="w-full overflow-x-auto">
						<div class="chart-box min-w-[20rem] h-64">
							<canvas data-bk-chart="bar" data-bk-data="${StatsView.flowJson(overview.trend(), null, BookkeepingView.msg("bookkeeping.summary.income"), BookkeepingView.msg("bookkeeping.summary.expense"), BookkeepingView.msg("bookkeeping.summary.net"), "", "")}" role="img" aria-label="${trendTitle}"></canvas>
						</div>
					</div>`)
				</section>

				<section aria-labelledby="bk-ov-top" class="mb-6">
					<div class="flex items-center justify-between mb-2">
						<h2 id="bk-ov-top" class="text-base font-semibold">${topTitle}</h2>
						<a href="${base}/analysis" class="link text-sm tap-target-24">${BookkeepingView.msg("bookkeeping.overview.more")}</a>
					</div>
					@if(overview.top().isEmpty())
						@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
					@else
						@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
							<table class="table data-table" aria-labelledby="bk-ov-top">
								<thead>
									<tr>
										<th scope="col">${BookkeepingView.msg("bookkeeping.field.category")}</th>
										<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
										<th scope="col" class="w-1/3">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
										<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.change")}</th>
									</tr>
								</thead>
								<tbody>
									@for(var s : overview.top())
										<tr>
											<td class="wrap-anywhere"><a class="link" href="${BookkeepingView.href(book.id(), overview.topLastMonth() ? month.minusMonths(1) : month, "categoryId", s.categoryId().toString())}">${s.name()}</a></td>
											<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), overview.topCurrency())}</td>
											<td><progress class="w-full h-2" value="${s.percent().toPlainString()}" max="100" aria-label="${s.name()} ${s.percent().toPlainString()}%"></progress></td>
											@template.bookkeeping.fragments.changeCell(change = StatsView.change(s.amount(), overview.topBefore().get(s.categoryId())), upIsBad = true)
										</tr>
									@endfor
								</tbody>
							</table>
						</div>`)
					@endif
				</section>
			</div>

			<aside class="min-w-0">
				@template.bookkeeping.fragments.monthBudget(page = page)
				@if(!page.budget().failed() && page.budget().lines().isEmpty())
					<%-- 예산이 없으면 이 구역이 통째로 없어 기능이 있는지조차 몰랐다(2026-12-02) --%>
					@template._components.ui.card(cssClass = "mb-4", bodyClass = "p-4", body = @`
						<h2 class="text-sm font-semibold mb-1">${BookkeepingView.msg("bookkeeping.budget.title")}</h2>
						<p class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.overview.budgetHint")} <a class="link tap-target-24" href="${base}/settings#bk-set-budgets">${BookkeepingView.msg("bookkeeping.overview.budgetLink")}</a></p>
					`)
				@endif
				@template.bookkeeping.fragments.monthRecurring(page = page)

				<section aria-labelledby="bk-ov-recent" class="mb-4">
					<div class="flex items-center justify-between mb-2">
						<h2 id="bk-ov-recent" class="text-base font-semibold">${BookkeepingView.msg("bookkeeping.overview.recent")}</h2>
						<a href="${base}" class="link text-sm tap-target-24">${BookkeepingView.msg("bookkeeping.overview.more")}</a>
					</div>
					@if(overview.recent().isEmpty())
						@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.summary.empty"), boxed = true, padding = "py-6")
					@else
						@template._components.ui.tableCard(body = @`<ul class="divide-y divide-base-200">
							@for(var e : overview.recent())
								!{ String currency = BookkeepingView.assetCurrency(page.assetsById(), e.assetId()); }
								!{ String tone = e.type() == EntryType.INCOME ? "text-success" : e.type() == EntryType.EXPENSE ? "" : "text-base-content/60"; }
								<li><a href="${BookkeepingView.href(book.id(), net.luversof.web.gate.bookkeeping.support.Period.monthOf(e.entryDate(), book.monthStartDay()), "edit", e.id().toString())}" class="flex items-center gap-3 px-3 py-2 text-sm hover:bg-base-200">
									<span class="w-12 shrink-0 text-xs text-base-content/60">${e.entryDate().getMonthValue()}.${e.entryDate().getDayOfMonth()}</span>
									!{ String entryTitle = BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById()) + (e.content() != null && !e.content().isBlank() ? " · " + e.content() : ""); }
									<span class="min-w-0 flex-1 truncate" title="${entryTitle}">${BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById())}@if(e.content() != null && !e.content().isBlank())<span class="text-base-content/60"> · ${e.content()}</span>@endif</span>
									<span class="shrink-0 amount-value ${tone}">${BookkeepingView.amount(e.amount(), currency)}</span>
								</a></li>
							@endfor
						</ul>`)
					@endif
				</section>
			</aside>
		</div>

		@template.bookkeeping.fragments.charts()
	`
)
