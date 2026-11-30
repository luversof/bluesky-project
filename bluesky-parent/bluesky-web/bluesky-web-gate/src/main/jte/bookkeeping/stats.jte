@import java.math.BigDecimal
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsPage
@param StatsPage page
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 분류별: 공통 기간의 분류별 비중(표가 기본 경로 - 줄을 누르면 소분류로, 차트는 같은 수치를 그림으로), 바로 앞 같은 길이 기간 대비,
     여러 달이면 분류 × 칸 표(어느 분류가 언제 늘었나). 한 통화씩 또는 기준통화 환산. 수입 · 지출 추이는 수입 · 지출 화면으로 옮겼다. --%>
!{ var book = page.book(); }
!{ var period = page.period(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.stats"); }
!{ String base = "/bookkeeping/" + book.id() + "/stats"; }
!{ String parentId = page.parent() == null ? null : page.parent().id().toString(); }
!{ String kindLabel = BookkeepingView.msg("bookkeeping.kind." + page.kind().name()); }
!{ String breakdownTitle = BookkeepingView.msg("bookkeeping.stats.breakdown", kindLabel) + (page.parent() == null ? "" : " · " + page.parent().name()); }
!{ String unitLabel = BookkeepingView.msg("bookkeeping.period.unit." + period.unit().name()); }
!{ String heatTitle = BookkeepingView.msg("bookkeeping.stats.heat", unitLabel) + " · " + breakdownTitle; }
!{ var total = StatsView.sum(page.slices()); }
!{ var previous = period.previous(); }
!{ boolean expense = page.kind() == CategoryKind.EXPENSE; }
!{ String[] heatClass = {"", "bg-primary/10", "bg-primary/20", "bg-primary/30", "bg-primary/45", "bg-primary/60"}; }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "stats",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = book.name(), description = title + " · " + period.label())

		@template.bookkeeping.fragments.periodBar(period = period, path = base, keep = new String[] {"kind", page.kind().name(), "currency", page.currency()})

		<div class="flex flex-wrap items-end gap-3 mb-4">
			<div class="join" role="group" aria-label="${BookkeepingView.msg("bookkeeping.field.type")}">
				@for(var k : CategoryKind.values())
					<a href="${period.href(base, "kind", k.name(), "currency", page.currency())}" class="btn btn-sm join-item ${k == page.kind() ? "btn-primary" : ""}" aria-current="${k == page.kind() ? "true" : null}">${BookkeepingView.msg("bookkeeping.kind." + k.name())}</a>
				@endfor
			</div>
			@if(page.currencies().size() > 1)
				<form method="get" action="${base}" class="flex items-end gap-2">
					<input type="hidden" name="preset" value="${period.preset()}" />
					<input type="hidden" name="start" value="${period.start().toString()}" />
					<input type="hidden" name="end" value="${period.end().toString()}" />
					<input type="hidden" name="unit" value="${period.unit().name()}" />
					<input type="hidden" name="kind" value="${page.kind().name()}" />
					<label class="form-control">
						<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.currency")}</span>
						<select name="currency" class="select select-sm select-bordered">
							@for(var c : page.currencies())
								<option value="${c}" selected="${c.equals(page.currency())}">${c}</option>
							@endfor
							<option value="FX" selected="${page.converted()}">${BookkeepingView.msg("bookkeeping.stats.converted", page.book().baseCurrency())}</option>
						</select>
					</label>
					<button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.stats.apply")}</button>
				</form>
			@endif
		</div>

		@if(page.fxMissing() != null && !page.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", page.fxMissing()))}</span></p>
		@endif

		<section aria-labelledby="bk-stats-breakdown" class="mb-6">
			<h2 id="bk-stats-breakdown" class="text-base font-semibold mb-2">${breakdownTitle}</h2>
			@if(page.parent() != null)
				<a href="${period.href(base, "kind", page.kind().name(), "currency", page.currency())}" class="btn btn-xs btn-ghost mb-2">${BookkeepingView.msg("bookkeeping.stats.back")}</a>
			@endif
			@if(page.slices().isEmpty())
				@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true)
			@else
				<div class="grid gap-4 md:grid-cols-[minmax(0,20rem)_minmax(0,1fr)] items-start">
					<div class="mx-auto w-full max-w-xs">
						<canvas data-bk-chart="doughnut" data-bk-data="${StatsView.breakdownJson(page.slices())}" role="img" aria-label="${breakdownTitle}"></canvas>
					</div>
					<div class="overflow-x-auto">
						<table class="table data-table" aria-label="${breakdownTitle}">
							<thead>
								<tr>
									<th scope="col">${BookkeepingView.msg("bookkeeping.field.category")}</th>
									<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.field.amount")}</th>
									<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.share")}</th>
									<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.stats.change")}</th>
									@if(page.budgets() != null)
										<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.budget.title")}</th>
									@endif
								</tr>
							</thead>
							<tbody>
								@for(var s : page.slices())
									!{ BigDecimal change = StatsView.change(s.amount(), page.prior().get(s.categoryId())); }
									<tr>
										<td class="wrap-anywhere">
											@if(s.drillParentId() != null)
												<a class="link" href="${period.href(base, "kind", page.kind().name(), "currency", page.currency(), "parent", s.drillParentId().toString())}">${s.name()}</a>
											@else
												${s.name()}
											@endif
										</td>
										<td class="text-right amount-value">${BookkeepingView.amount(s.amount(), page.displayCurrency())}</td>
										<td class="text-right">${s.percent().toPlainString()}%</td>
										@template.bookkeeping.fragments.changeCell(change = change, upIsBad = expense)
										@if(page.budgets() != null)
											!{ var b = page.budgets().of(s.categoryId()); }
											<td class="text-right amount-value">${b == null ? "-" : BookkeepingView.amount(b, page.displayCurrency())}</td>
										@endif
									</tr>
								@endfor
							</tbody>
							<tfoot>
								<tr>
									<th scope="row">${BookkeepingView.msg("bookkeeping.stats.total")}</th>
									<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total, page.displayCurrency())}</td>
									<td></td>
									@template.bookkeeping.fragments.changeCell(change = StatsView.change(total, page.priorTotal()), upIsBad = expense)
									@if(page.budgets() != null)
										<td class="text-right amount-value">${page.budgets().total() == null ? "-" : BookkeepingView.amount(page.budgets().total(), page.displayCurrency())}</td>
									@endif
								</tr>
							</tfoot>
						</table>
						<p class="mt-1 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.stats.changeHelp", previous.label())}</p>
					</div>
				</div>
			@endif
		</section>

		@if(page.heat() != null && !page.slices().isEmpty())
			!{ var heat = page.heat(); }
			<section aria-labelledby="bk-stats-heat" class="mb-6">
				<h2 id="bk-stats-heat" class="text-base font-semibold mb-2">${heatTitle}</h2>
				@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
					<table class="table data-table text-xs" aria-labelledby="bk-stats-heat">
						<thead>
							<tr>
								<th scope="col" class="sticky left-0 bg-base-100">${BookkeepingView.msg("bookkeeping.field.category")}</th>
								@for(var c : heat.columns())
									<th scope="col" class="text-right whitespace-nowrap">${c}</th>
								@endfor
							</tr>
						</thead>
						<tbody>
							@for(var s : page.slices())
								<tr>
									<th scope="row" class="sticky left-0 bg-base-100 font-normal whitespace-nowrap">${s.name()}</th>
									@for(var v : heat.row(s.categoryId()))
										<td class="text-right whitespace-nowrap amount-value ${heatClass[heat.level(v)]}">${v.signum() == 0 ? "" : BookkeepingView.amount(v, page.displayCurrency())}</td>
									@endfor
								</tr>
							@endfor
						</tbody>
					</table>
				</div>`)
			</section>
		@endif

		@template.bookkeeping.fragments.charts()
	`
)
