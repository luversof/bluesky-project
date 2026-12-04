@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 통계(docs/design/bookkeeping-ui-v3.md): 월 | 연 보기, 필터 없음. 누르는 곳(분류 줄 · 표 칸 · 막대 · 큰 지출)은 필터가 걸린 내역으로 간다.
     월: 요약(전월 대비) → 분류별(지출 | 수입, 예산 열) → 일별 지출 → 큰 지출. 연: 요약(전년 대비) → 월별 막대 → 월별 표 → 분류 × 월 표.
     그래프는 흐름만 보는 용도라 낮게 고정한다(2026-12-04 사용자 - 큰 월별 막대가 화면을 많이 차지했다). 이체는 빠진다. --%>
!{ var book = page.book(); }
!{ var stats = page.stats(); }
!{ var period = page.period(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.stats"); }
!{ String base = "/bookkeeping/" + book.id() + "/stats"; }
!{ String cur = stats.displayCurrency(); }
!{ var total = page.total(); }
!{ var prior = page.prior(); }
!{ var rate = total.savingsRate(); }
!{ String priorWord = BookkeepingView.msg(page.year() ? "bookkeeping.stats.vsPrevYear" : "bookkeeping.stats.vsPrevMonth"); }
!{ var current = Period.currentMonth(book.monthStartDay()); }
!{ boolean isCurrent = page.year() ? page.month().getYear() == current.getYear() : page.month().equals(current); }
!{ String label = page.year() ? BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(page.month().getYear())) : BookkeepingView.monthLabel(page.month()); }
!{ String[] heatClass = {"", "bg-primary/10", "bg-primary/20", "bg-primary/30", "bg-primary/45", "bg-primary/60"}; }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title + " " + label,
	bookId = book.id(),
	bookName = book.name(),
	active = "stats",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = title, description = label)

		<div class="flex flex-wrap items-center gap-3 mb-4">
			<nav class="tabs tabs-box" aria-label="${BookkeepingView.msg("bookkeeping.stats.mode")}">
				<a class="tab ${page.year() ? "" : "tab-active"}" aria-current="${page.year() ? null : "page"}" href="${page.href(false, page.year() ? (page.month().getYear() == current.getYear() ? current : page.month()) : page.month(), page.kind())}">${BookkeepingView.msg("bookkeeping.stats.mode.month")}</a>
				<a class="tab ${page.year() ? "tab-active" : ""}" aria-current="${page.year() ? "page" : null}" href="${page.href(true, page.month(), page.kind())}">${BookkeepingView.msg("bookkeeping.stats.mode.year")}</a>
			</nav>
			@if(page.year())
				@template.bookkeeping.fragments.monthNav(action = base, years = page.years(), year = page.month().getYear(), prevHref = page.shiftHref(-1), nextHref = page.shiftHref(1), todayHref = isCurrent ? null : page.href(true, current, page.kind()), todayLabel = BookkeepingView.msg("bookkeeping.nav.thisYear"), keep = new String[] {"mode", "year", "currency", stats.currencies().size() > 1 ? stats.currency() : null, "kind", page.kind() == CategoryKind.INCOME ? "INCOME" : null}, yearName = "year")
			@else
				@template.bookkeeping.fragments.monthNav(action = base, years = page.years(), year = page.month().getYear(), month = page.month().getMonthValue(), prevHref = page.shiftHref(-1), nextHref = page.shiftHref(1), todayHref = isCurrent ? null : page.href(false, current, page.kind()), todayLabel = BookkeepingView.msg("bookkeeping.nav.thisMonth"), keep = new String[] {"currency", stats.currencies().size() > 1 ? stats.currency() : null, "kind", page.kind() == CategoryKind.INCOME ? "INCOME" : null})
			@endif
			@if(stats.currencies().size() > 1)
				<form method="get" action="${base}" class="ms-auto" data-bk-autosubmit>
					@if(page.year())
						<input type="hidden" name="mode" value="year" />
						<input type="hidden" name="year" value="${page.month().getYear()}" />
					@else
						<input type="hidden" name="month" value="${page.month().toString()}" />
					@endif
					<select name="currency" class="select select-sm select-bordered" aria-label="${BookkeepingView.msg("bookkeeping.settings.asset.currency")}">
						@for(var c : stats.currencies())
							<option value="${c}" selected="${c.equals(stats.currency())}">${c}</option>
						@endfor
						<option value="FX" selected="${stats.converted()}">${BookkeepingView.msg("bookkeeping.stats.converted", book.baseCurrency())}</option>
					</select>
				</form>
			@endif
		</div>

		@if(stats.fxMissing() != null && !stats.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", stats.fxMissing()))}</span></p>
		@endif

		<section aria-labelledby="bk-st-summary" class="mb-6">
			<h2 id="bk-st-summary" class="sr-only">${label}</h2>
			@template._components.ui.statStrip(content = @`
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.income"), value = BookkeepingView.amount(total.income(), cur), subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.income(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.expense"), value = BookkeepingView.amount(total.expense(), cur), subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.expense(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.net"), value = BookkeepingView.amount(total.net(), cur), tone = total.net().signum() < 0 ? "text-error" : "", subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.net(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.cashflow.savingsRate"), value = rate == null ? "-" : rate.toPlainString() + "%", amount = false, sub = prior == null || prior.savingsRate() == null ? "" : priorWord + prior.savingsRate().toPlainString() + "%")
			`)
		</section>

		@if(page.year())
			<section aria-labelledby="bk-st-monthly" class="mb-6">
				<h2 data-page-section id="bk-st-monthly" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.stats.monthly")} (${cur})</h2>
				@if(total.income().signum() == 0 && total.expense().signum() == 0)
					@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
				@else
					!{ var links = page.rows().stream().map(r -> BookkeepingView.href(book.id(), java.time.YearMonth.parse(r.label()))).toList(); }
					<%-- 막대를 누르면 그 달의 내역 --%>
					<div class="chart-box h-48">
						<canvas data-bk-chart="bar" data-bk-links="${StatsView.linksJson(links)}" data-bk-data="${StatsView.flowJson(page.rows(), null, BookkeepingView.msg("bookkeeping.summary.income"), BookkeepingView.msg("bookkeeping.summary.expense"), BookkeepingView.msg("bookkeeping.summary.net"), "", "")}" role="img" aria-label="${BookkeepingView.msg("bookkeeping.stats.monthly")}"></canvas>
					</div>
				@endif
			</section>

			<section aria-labelledby="bk-st-table" class="mb-6">
				<h2 data-page-section id="bk-st-table" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.stats.monthlyTable")}</h2>
				@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
					<table class="table data-table" aria-labelledby="bk-st-table">
						<thead>
							<tr>
								<th scope="col">${BookkeepingView.msg("bookkeeping.period.unit.MONTH")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.income")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.expense")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.net")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.cashflow.cumulative")}</th>
							</tr>
						</thead>
						<tbody>
							@for(var r : page.rows())
								!{ var m = java.time.YearMonth.parse(r.label()); }
								<tr>
									<%-- 달 → 그 달의 월 통계 --%>
									<th scope="row" class="font-normal whitespace-nowrap"><a class="link link-hover" href="${page.href(false, m, page.kind())}">${BookkeepingView.monthLabel(m)}</a></th>
									<td class="text-right amount-value">${BookkeepingView.amount(r.income(), cur)}</td>
									<td class="text-right amount-value">${BookkeepingView.amount(r.expense(), cur)}</td>
									<td class="text-right amount-value ${r.net().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(r.net(), cur)}</td>
									<td class="text-right amount-value ${r.cumulative().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(r.cumulative(), cur)}</td>
								</tr>
							@endfor
						</tbody>
						<tfoot>
							<tr>
								<th scope="row">${total.label()}</th>
								<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.income(), cur)}</td>
								<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.expense(), cur)}</td>
								<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.net(), cur)}</td>
								<td></td>
							</tr>
						</tfoot>
					</table>
				</div>`)
			</section>
		@endif

		@template.bookkeeping.fragments.statsKind(page = page)

		@if(!page.year())
			<section aria-labelledby="bk-st-daily" class="mb-6">
				<h2 data-page-section id="bk-st-daily" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.stats.daily")} (${cur})</h2>
				@if(total.expense().signum() == 0)
					@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
				@else
					!{ var labels = page.days().stream().map(d -> String.valueOf(d.date().getDayOfMonth())).toList(); }
					!{ var links = page.days().stream().map(d -> BookkeepingView.href(book.id(), page.month(), "day", d.date().toString())).toList(); }
					<%-- 막대를 누르면 그날의 내역 --%>
					<div class="chart-box h-40">
						<canvas data-bk-chart="bar" data-bk-links="${StatsView.linksJson(links)}" data-bk-data="${StatsView.barJson(labels, BookkeepingView.msg("bookkeeping.summary.expense"), page.days().stream().map(d -> d.amount()).toList())}" role="img" aria-label="${BookkeepingView.msg("bookkeeping.stats.daily")}"></canvas>
					</div>
				@endif
			</section>

			<section aria-labelledby="bk-st-top" class="mb-6">
				<h2 data-page-section id="bk-st-top" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.report.top")}</h2>
				@if(page.topExpenses().isEmpty())
					@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
				@else
					@template._components.ui.tableCard(body = @`<ol class="divide-y divide-base-200">
						@for(var e : page.topExpenses())
							!{ String c = BookkeepingView.assetCurrency(page.assetsById(), e.assetId()); }
							!{ String name = BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById()) + (e.content() != null && !e.content().isBlank() ? " · " + e.content() : ""); }
							<%-- 그 내역이 있는 달의 내역 + 수정 창 --%>
							<li><a href="${BookkeepingView.href(book.id(), Period.monthOf(e.entryDate(), book.monthStartDay()), "edit", e.id().toString())}" class="flex items-center gap-3 px-3 py-2 text-sm hover:bg-base-200">
								<span class="w-20 shrink-0 text-xs text-base-content/60">${e.entryDate().toString()}</span>
								<span class="min-w-0 flex-1 truncate" title="${name}">${name}</span>
								<span class="shrink-0 amount-value font-semibold">${BookkeepingView.amount(e.amount(), c)}@if(!c.equals(book.baseCurrency())) <span class="text-xs font-normal text-base-content/60">${c}</span>@endif</span>
							</a></li>
						@endfor
					</ol>`)
				@endif
			</section>
		@endif

		@if(page.year())
			!{ var view = page.kindView(); }
			@if(view.heat() != null && !view.slices().isEmpty())
				!{ var heat = view.heat(); }
				<section aria-labelledby="bk-st-heat" class="mb-6">
					<h2 data-page-section id="bk-st-heat" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.stats.byMonth", BookkeepingView.msg("bookkeeping.kind." + view.kind().name()))}</h2>
					@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
						<table class="table data-table text-xs" aria-labelledby="bk-st-heat">
							<thead>
								<tr>
									<th scope="col" class="sticky left-0 bg-base-100">${BookkeepingView.msg("bookkeeping.field.category")}</th>
									@for(var c : heat.columns())
										<th scope="col" class="text-right whitespace-nowrap">${BookkeepingView.msg("bookkeeping.nav.monthOption", String.valueOf(java.time.YearMonth.parse(c).getMonthValue()))}</th>
									@endfor
								</tr>
							</thead>
							<tbody>
								@for(var s : view.slices())
									!{ var cells = heat.row(s.categoryId()); }
									<tr>
										<th scope="row" class="sticky left-0 bg-base-100 font-normal whitespace-nowrap">${s.name()}</th>
										@for(int i = 0; i < cells.size(); i++)
											!{ var v = cells.get(i); }
											<td class="text-right whitespace-nowrap amount-value ${heatClass[heat.level(v)]}">
												@if(v.signum() != 0 && !s.ownOfParent())
													<%-- 칸 → 그 달 그 분류의 내역(대분류는 소분류까지) --%>
													<a class="hover:underline" href="${BookkeepingView.href(book.id(), java.time.YearMonth.parse(heat.columns().get(i)), "categoryId", s.categoryId().toString())}">${BookkeepingView.amount(v, cur)}</a>
												@elseif(v.signum() != 0)
													${BookkeepingView.amount(v, cur)}
												@endif
											</td>
										@endfor
									</tr>
								@endfor
							</tbody>
						</table>
					</div>`)
				</section>
			@endif
		@endif

		@template.bookkeeping.fragments.charts()
	`
)
