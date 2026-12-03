@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.AnalysisPage
@param AnalysisPage page
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 분석(2026-12-03 - 수입 · 지출, 분류별, 월간 리포트를 하나로): 기간 + 조건(자산 · 분류 · 검색어) → 요약 줄, 추이(여러 칸일 때), 분류별
     (줄을 누르면 그 분류로 화면 전체를 거른다), 분류 × 칸 표, 칸별 표, 큰 지출. 한 달 · 조건 없음이면 순자산 변화도 보인다(옛 월간 리포트).
     이체는 빠진다(자산 사이 이동이라). --%>
!{ var book = page.book(); }
!{ var period = page.period(); }
!{ var stats = page.stats(); }
!{ var filter = page.filter(); }
!{ String title = BookkeepingView.msg("bookkeeping.nav.analysis"); }
!{ String base = "/bookkeeping/" + book.id() + "/analysis"; }
!{ String cur = stats.displayCurrency(); }
!{ String unitLabel = BookkeepingView.msg("bookkeeping.period.unit." + period.unit().name()); }
!{ String chartTitle = BookkeepingView.msg("bookkeeping.cashflow.chart", unitLabel); }
!{ String priorWord = page.compare() ? BookkeepingView.msg("bookkeeping.cashflow.prior", "") : BookkeepingView.msg("bookkeeping.analysis.previous", ""); }
!{ var total = page.total(); }
!{ var prior = page.prior(); }
!{ var rate = total.savingsRate(); }
!{ var worthChange = page.netWorth() == null ? null : page.netWorth().subtract(page.netWorthBefore()); }
!{ String[] heatClass = {"", "bg-primary/10", "bg-primary/20", "bg-primary/30", "bg-primary/45", "bg-primary/60"}; }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "analysis",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = book.name(), description = title + " · " + period.label())

		@template.bookkeeping.fragments.periodBar(period = period, path = base, keep = page.keepAll(), current = Period.currentMonth(book.monthStartDay()))

		<form method="get" action="${base}" class="flex flex-wrap items-end gap-2 mb-4" aria-label="${BookkeepingView.msg("bookkeeping.search.title")}">
			<input type="hidden" name="preset" value="${period.preset()}" />
			<input type="hidden" name="start" value="${period.start().toString()}" />
			<input type="hidden" name="end" value="${period.end().toString()}" />
			<input type="hidden" name="unit" value="${period.unit().name()}" />
			@if(page.compare())
				<input type="hidden" name="compare" value="true" />
			@endif
			<label class="form-control">
				<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.field.asset")}</span>
				<select name="assetId" class="select select-sm select-bordered">
					<option value="">${BookkeepingView.msg("bookkeeping.search.all")}</option>
					@for(var a : page.assets())
						<option value="${a.id().toString()}" selected="${a.id().equals(filter.assetId())}">${a.name()}</option>
					@endfor
				</select>
			</label>
			<label class="form-control">
				<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.field.category")}</span>
				<select name="categoryId" class="select select-sm select-bordered">
					<option value="">${BookkeepingView.msg("bookkeeping.search.all")}</option>
					@for(var c : page.categories())
						@if(c.parentId() == null)
							<option value="${c.id().toString()}" selected="${c.id().equals(filter.categoryId())}">${BookkeepingView.msg("bookkeeping.kind." + c.kind().name())} · ${c.name()}</option>
							@for(var child : page.categories())
								@if(c.id().equals(child.parentId()))
									<option value="${child.id().toString()}" selected="${child.id().equals(filter.categoryId())}">&nbsp;&nbsp;${child.name()}</option>
								@endif
							@endfor
						@endif
					@endfor
				</select>
			</label>
			<label class="form-control">
				<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.search.q")}</span>
				<input type="search" name="q" value="${filter.q()}" class="input input-sm input-bordered w-40" />
			</label>
			@if(stats.currencies().size() > 1)
				<label class="form-control">
					<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.currency")}</span>
					<select name="currency" class="select select-sm select-bordered">
						@for(var c : stats.currencies())
							<option value="${c}" selected="${c.equals(stats.currency())}">${c}</option>
						@endfor
						<option value="FX" selected="${stats.converted()}">${BookkeepingView.msg("bookkeeping.stats.converted", book.baseCurrency())}</option>
					</select>
				</label>
			@endif
			<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.stats.apply")}</button>
			@if(filter.any())
				<a href="${period.href(base, "currency", stats.currency(), "compare", page.compare() ? "true" : null)}" class="btn btn-sm btn-ghost">${BookkeepingView.msg("bookkeeping.search.clear")}</a>
			@endif
			<a href="${period.href(base, page.toggledCompare())}" class="btn btn-sm ${page.compare() ? "btn-primary" : "btn-outline"} ms-auto" aria-pressed="${page.compare() ? "true" : "false"}">${BookkeepingView.msg("bookkeeping.cashflow.compare")}</a>
		</form>

		@if(stats.fxMissing() != null && !stats.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", stats.fxMissing()))}</span></p>
		@endif

		<section aria-labelledby="bk-an-summary" class="mb-6">
			<h2 id="bk-an-summary" class="sr-only">${period.label()}</h2>
			@template._components.ui.statStrip(cols = worthChange == null ? "grid-cols-2 lg:grid-cols-4" : "grid-cols-2 xl:grid-cols-5", content = @`
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.income"), value = BookkeepingView.amount(total.income(), cur), subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.income(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.expense"), value = BookkeepingView.amount(total.expense(), cur), subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.expense(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.net"), value = BookkeepingView.amount(total.net(), cur), tone = total.net().signum() < 0 ? "text-error" : "", subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.net(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.cashflow.savingsRate"), value = rate == null ? "-" : rate.toPlainString() + "%", amount = false, sub = prior == null || prior.savingsRate() == null ? "" : priorWord + prior.savingsRate().toPlainString() + "%")
				@if(worthChange != null)
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.report.netWorthChange"), value = (worthChange.signum() > 0 ? "+" : "") + BookkeepingView.amount(worthChange, book.baseCurrency()), tone = worthChange.signum() < 0 ? "text-error" : worthChange.signum() > 0 ? "text-success" : "", subBefore = BookkeepingView.msg("bookkeeping.networth.net") + " ", subAmount = BookkeepingView.amount(page.netWorth(), book.baseCurrency()), href = "/bookkeeping/" + book.id() + "/networth")
				@endif
			`)
		</section>

		@if(page.rows().size() > 1)
			<section aria-labelledby="bk-an-chart" class="mb-6">
				<h2 data-page-section id="bk-an-chart" class="text-base font-semibold mb-2">${chartTitle} (${stats.converted() ? BookkeepingView.msg("bookkeeping.stats.converted", book.baseCurrency()) : cur})</h2>
				@if(total.income().signum() == 0 && total.expense().signum() == 0)
					@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true)
				@else
					<div class="w-full overflow-x-auto">
						<div class="chart-box min-w-[20rem] h-72">
							<canvas data-bk-chart="bar" data-bk-data="${StatsView.flowJson(page.rows(), page.priorRows(), BookkeepingView.msg("bookkeeping.summary.income"), BookkeepingView.msg("bookkeeping.summary.expense"), BookkeepingView.msg("bookkeeping.summary.net"), BookkeepingView.msg("bookkeeping.cashflow.priorIncome"), BookkeepingView.msg("bookkeeping.cashflow.priorExpense"))}" role="img" aria-label="${chartTitle}"></canvas>
						</div>
					</div>
				@endif
			</section>
		@endif

		<%-- 지출 · 수입을 함께: PC(xl)는 나란히, 좁으면 위아래(사용자 요청 2026-12-01). --%>
		<div class="grid gap-6 xl:grid-cols-2 items-start mb-2">
			@for(var view : stats.kinds())
				@template.bookkeeping.fragments.statsKind(page = stats, view = view, base = base, keep = page.keep())
			@endfor
		</div>
		<p class="mb-6 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.stats.changeHelp", period.previous().label())}</p>

		@for(var view : stats.kinds())
			@if(view.heat() != null && !view.slices().isEmpty())
				!{ var heat = view.heat(); }
				!{ String kindName = view.kind().name(); }
				!{ String heatTitle = BookkeepingView.msg("bookkeeping.stats.heat", unitLabel) + " · " + BookkeepingView.msg("bookkeeping.stats.breakdown", BookkeepingView.msg("bookkeeping.kind." + kindName)) + (view.parent() == null ? "" : " · " + view.parent().name()); }
				<section aria-labelledby="bk-an-heat-${kindName}" class="mb-6">
					<h2 data-page-section id="bk-an-heat-${kindName}" class="text-base font-semibold mb-2">${heatTitle}</h2>
					@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
						<table class="table data-table text-xs" aria-labelledby="bk-an-heat-${kindName}">
							<thead>
								<tr>
									<th scope="col" class="sticky left-0 bg-base-100">${BookkeepingView.msg("bookkeeping.field.category")}</th>
									@for(var c : heat.columns())
										<th scope="col" class="text-right whitespace-nowrap">${c}</th>
									@endfor
								</tr>
							</thead>
							<tbody>
								@for(var s : view.slices())
									<tr>
										<th scope="row" class="sticky left-0 bg-base-100 font-normal whitespace-nowrap">${s.name()}</th>
										!{ var cells = heat.row(s.categoryId()); }
										!{ boolean linkable = period.unit() == Period.Unit.MONTH && !s.ownOfParent(); }
										@for(int i = 0; i < cells.size(); i++)
											!{ var v = cells.get(i); }
											<td class="text-right whitespace-nowrap amount-value ${heatClass[heat.level(v)]}">
												@if(v.signum() == 0)
												@elseif(linkable)
													<%-- 월 칸 → 그 달 그 분류의 내역(대분류는 소분류까지 거른다) --%>
													<a class="hover:underline" href="${BookkeepingView.href(book.id(), java.time.YearMonth.parse(heat.columns().get(i)), "categoryId", s.categoryId().toString(), "assetId", filter.assetId() == null ? null : filter.assetId().toString(), "q", filter.q())}">${BookkeepingView.amount(v, cur)}</a>
												@else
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
		@endfor

		@if(page.rows().size() > 1)
			<section aria-labelledby="bk-an-table" class="mb-6">
				<h2 data-page-section id="bk-an-table" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.cashflow.table", unitLabel)}</h2>
				@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
					<table class="table data-table" aria-labelledby="bk-an-table">
						<thead>
							<tr>
								<th scope="col">${unitLabel}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.income")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.expense")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.net")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.cashflow.savingsRate")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.cashflow.cumulative")}</th>
								@if(page.priorRows() != null)
									<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.cashflow.priorIncome")}</th>
									<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.cashflow.priorExpense")}</th>
								@endif
							</tr>
						</thead>
						<tbody>
							@for(int i = 0; i < page.rows().size(); i++)
								!{ var r = page.rows().get(i); }
								!{ var rr = r.savingsRate(); }
								<tr>
									<th scope="row" class="font-normal whitespace-nowrap">
										@if(period.unit() == Period.Unit.MONTH)
											<%-- 월 칸 → 같은 조건으로 그 달 하나 --%>
											!{ var m = java.time.YearMonth.parse(r.label()); }
											<a class="link" href="${new Period(Period.CUSTOM, m, m, Period.Unit.MONTH).href(base, page.keepAll())}">${r.label()}</a>
										@else
											${r.label()}
										@endif
									</th>
									<td class="text-right amount-value">${BookkeepingView.amount(r.income(), cur)}</td>
									<td class="text-right amount-value">${BookkeepingView.amount(r.expense(), cur)}</td>
									<td class="text-right amount-value ${r.net().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(r.net(), cur)}</td>
									<td class="text-right">${rr == null ? "-" : rr.toPlainString() + "%"}</td>
									<td class="text-right amount-value ${r.cumulative().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(r.cumulative(), cur)}</td>
									@if(page.priorRows() != null)
										!{ var p = page.priorRows().get(i); }
										<td class="text-right amount-value text-base-content/70">${BookkeepingView.amount(p.income(), cur)}</td>
										<td class="text-right amount-value text-base-content/70">${BookkeepingView.amount(p.expense(), cur)}</td>
									@endif
								</tr>
							@endfor
						</tbody>
						<tfoot>
							<tr>
								<th scope="row">${total.label()}</th>
								<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.income(), cur)}</td>
								<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.expense(), cur)}</td>
								<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.net(), cur)}</td>
								<td class="text-right">${rate == null ? "-" : rate.toPlainString() + "%"}</td>
								<td></td>
								@if(page.priorRows() != null)
									<td class="text-right amount-value">${BookkeepingView.amount(prior.income(), cur)}</td>
									<td class="text-right amount-value">${BookkeepingView.amount(prior.expense(), cur)}</td>
								@endif
							</tr>
						</tfoot>
					</table>
				</div>`)
			</section>
		@endif

		<section aria-labelledby="bk-an-top" class="mb-6">
			<div class="flex flex-wrap items-center justify-between gap-2 mb-2">
				<h2 data-page-section id="bk-an-top" class="text-base font-semibold">${BookkeepingView.msg("bookkeeping.report.top")}</h2>
				<a href="${BookkeepingView.href(book.id(), period.end(), "categoryId", filter.categoryId() == null ? null : filter.categoryId().toString(), "assetId", filter.assetId() == null ? null : filter.assetId().toString(), "q", filter.q())}" class="btn btn-xs btn-ghost">${BookkeepingView.msg("bookkeeping.analysis.entries")}</a>
			</div>
			@if(page.topExpenses().isEmpty())
				@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
			@else
				@template._components.ui.tableCard(body = @`<ol class="divide-y divide-base-200">
					@for(var e : page.topExpenses())
						!{ String c = BookkeepingView.assetCurrency(page.assetsById(), e.assetId()); }
						!{ String name = BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById()) + (e.content() != null && !e.content().isBlank() ? " · " + e.content() : ""); }
						<li><a href="${BookkeepingView.href(book.id(), Period.monthOf(e.entryDate(), book.monthStartDay()), "edit", e.id().toString())}" class="flex items-center gap-3 px-3 py-2 text-sm hover:bg-base-200">
							<span class="w-20 shrink-0 text-xs text-base-content/60">${e.entryDate().toString()}</span>
							<span class="min-w-0 flex-1 truncate" title="${name}">${name}</span>
							<span class="shrink-0 amount-value font-semibold">${BookkeepingView.amount(e.amount(), c)}@if(!c.equals(book.baseCurrency())) <span class="text-xs font-normal text-base-content/60">${c}</span>@endif</span>
						</a></li>
					@endfor
				</ol>`)
			@endif
		</section>

		@template.bookkeeping.fragments.charts()
	`
)
