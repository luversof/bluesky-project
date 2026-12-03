@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.CashflowPage
@param CashflowPage page
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 수입 · 지출(현금흐름): 공통 기간의 합계 카드, 단위별 막대(수입 · 지출) + 순수입 선, 단위별 표(누적 순수입).
     compare 면 전년 같은 기간을 점선 · 표 열 · 카드 보조줄로 더한다. 이체는 빠진다(자산 사이 이동이라). --%>
!{ var book = page.book(); }
!{ var period = page.period(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.cashflow"); }
!{ String base = "/bookkeeping/" + book.id() + "/cashflow"; }
!{ String cur = page.displayCurrency(); }
!{ String compareValue = page.compare() ? "true" : null; }
!{ String unitLabel = BookkeepingView.msg("bookkeeping.period.unit." + period.unit().name()); }
!{ String chartTitle = BookkeepingView.msg("bookkeeping.cashflow.chart", unitLabel); }
!{ String priorWord = BookkeepingView.msg("bookkeeping.cashflow.prior", ""); }
!{ var total = page.total(); }
!{ var prior = page.priorTotal(); }
!{ var rate = total.savingsRate(); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "cashflow",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = book.name(), description = title + " · " + period.label())

		@template.bookkeeping.fragments.periodBar(period = period, path = base, keep = new String[] {"currency", page.currency(), "compare", compareValue}, current = Period.currentMonth(book.monthStartDay()))

		<div class="flex flex-wrap items-end gap-3 mb-4">
			<a href="${period.href(base, "currency", page.currency(), "compare", page.compare() ? null : "true")}" class="btn btn-sm ${page.compare() ? "btn-primary" : "btn-outline"}" aria-pressed="${page.compare() ? "true" : "false"}">${BookkeepingView.msg("bookkeeping.cashflow.compare")}</a>
			@if(page.currencies().size() > 1)
				<form method="get" action="${base}" class="flex items-end gap-2">
					<input type="hidden" name="preset" value="${period.preset()}" />
					<input type="hidden" name="start" value="${period.start().toString()}" />
					<input type="hidden" name="end" value="${period.end().toString()}" />
					<input type="hidden" name="unit" value="${period.unit().name()}" />
					@if(page.compare())
						<input type="hidden" name="compare" value="true" />
					@endif
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.currency")}</span>
						<select name="currency" class="select select-sm select-bordered">
							@for(var c : page.currencies())
								<option value="${c}" selected="${c.equals(page.currency())}">${c}</option>
							@endfor
							<option value="FX" selected="${page.converted()}">${BookkeepingView.msg("bookkeeping.stats.converted", book.baseCurrency())}</option>
						</select>
					</label>
					<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.stats.apply")}</button>
				</form>
			@endif
		</div>

		@if(page.fxMissing() != null && !page.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", page.fxMissing()))}</span></p>
		@endif

		<section aria-labelledby="bk-cf-summary" class="mb-6">
			<h2 id="bk-cf-summary" class="sr-only">${BookkeepingView.msg("bookkeeping.summary.title")}</h2>
			@template._components.ui.statStrip(cols = "grid-cols-2 lg:grid-cols-4", content = @`
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.income"), value = BookkeepingView.amount(total.income(), cur), subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.income(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.expense"), value = BookkeepingView.amount(total.expense(), cur), subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.expense(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.net"), value = BookkeepingView.amount(total.net(), cur), tone = total.net().signum() < 0 ? "text-error" : "", subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.net(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.cashflow.savingsRate"), value = rate == null ? "-" : rate.toPlainString() + "%", amount = false, sub = prior == null || prior.savingsRate() == null ? "" : priorWord + prior.savingsRate().toPlainString() + "%")
			`)
		</section>

		<section aria-labelledby="bk-cf-chart" class="mb-6">
			<h2 id="bk-cf-chart" class="text-base font-semibold mb-2">${chartTitle} (${page.converted() ? BookkeepingView.msg("bookkeeping.stats.converted", book.baseCurrency()) : cur})</h2>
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

		<section aria-labelledby="bk-cf-table" class="mb-6">
			<h2 id="bk-cf-table" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.cashflow.table", unitLabel)}</h2>
			@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
				<table class="table data-table" aria-labelledby="bk-cf-table">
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
									@if(period.unit() == net.luversof.web.gate.bookkeeping.support.Period.Unit.MONTH)
										<%-- 월 칸은 그 달 월간 리포트로 --%>
										<a class="link" href="/bookkeeping/${book.id().toString()}/report?month=${r.label()}">${r.label()}</a>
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
							@if(prior != null)
								<td class="text-right amount-value">${BookkeepingView.amount(prior.income(), cur)}</td>
								<td class="text-right amount-value">${BookkeepingView.amount(prior.expense(), cur)}</td>
							@endif
						</tr>
					</tfoot>
				</table>
			</div>`)
		</section>

		@template.bookkeeping.fragments.charts()
	`
)
