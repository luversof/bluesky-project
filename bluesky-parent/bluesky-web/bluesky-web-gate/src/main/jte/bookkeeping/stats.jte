@import java.time.YearMonth
@import net.luversof.web.gate.util.CspNonceHolder
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@param StatsScreen page
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 통계(docs/design/bookkeeping-ui-v3.md): 월별(고른 해의 1~12월, 한 칸 = 한 달) | 연별(해마다 한 칸) | 자산 현황(statsBalance.jte).
     검색 · 분류 · 자산 필터는 내역과 같은 칸(entrySearch)이고, 걸린 조건은 칸 숫자 · 링크 · 탭 이동에 모두 따라간다.
     요약 → 칸별 막대 | 칸별 표 → 지출 분류별 | 수입 분류별(각각 도넛 | 표, 폭이 모자라면 위아래). 월별의 달 칸은 그 달의 내역으로, 연별의 해 칸은 그 해의 월별 통계로 간다.
     지출 · 수입은 탭으로 바꾸지 않고 위아래로 둘 다 보인다(2026-12-05 사용자 - 누를 때마다 새로 읽었다). 넓은 화면(xl)에서는 막대와 칸별 표를 나란히 둔다.
     분류 × 칸 표는 뺐다(2026-12-05 사용자 - 눈에 들어오지 않는다). 대신 칸별 표 아래에 저축률 추이 | 분류별 지출 추이(쌓은 막대, 큰 대분류 5개 + 기타)를 둔다(2026-12-06 사용자 - 가공한 시각화).
     그래프는 흐름만 보는 용도라 낮게 고정한다(2026-12-04 사용자 - 큰 막대가 화면을 많이 차지했다). 이체는 빠진다. --%>
!{ var book = page.book(); }
!{ var stats = page.stats(); }
!{ var period = page.period(); }
!{ boolean yearly = page.year(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.stats"); }
!{ String base = "/bookkeeping/" + book.id() + "/stats"; }
!{ String cur = stats.displayCurrency(); }
!{ var total = page.total(); }
!{ var prior = page.prior(); }
!{ var rate = total.savingsRate(); }
!{ String priorWord = BookkeepingView.msg("bookkeeping.stats.vsPrevYear"); }
!{ var current = Period.currentMonth(book.monthStartDay()); }
!{ String label = yearly ? BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(period.start().getYear())) + " ~ " + BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(period.end().getYear())) : BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(page.month().getYear())); }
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
			@template.bookkeeping.fragments.statsTabs(active = yearly ? "year" : "month", monthHref = page.href(false, page.month()), yearHref = page.href(true, page.month()), balanceHref = page.balanceHref())
			@if(!yearly)
				@template.bookkeeping.fragments.monthNav(action = base, years = page.years(), year = page.month().getYear(), prevHref = page.shiftHref(-1), nextHref = page.shiftHref(1), todayHref = page.month().getYear() == current.getYear() ? null : page.href(false, current), todayLabel = BookkeepingView.msg("bookkeeping.nav.thisYear"), keep = page.navKeep(), yearName = "year")
			@endif
			@if(stats.currencies().size() > 1)
				<form method="get" action="${base}" class="ms-auto" data-bk-autosubmit>
					@if(yearly)
						<input type="hidden" name="mode" value="year" />
					@else
						<input type="hidden" name="year" value="${page.month().getYear()}" />
						@if(page.breakdown() != null)
							<input type="hidden" name="month" value="${page.breakdown().toString()}" />
						@endif
					@endif
					!{ var conditions = page.conditions(); }
					@for(int i = 0; i + 1 < conditions.length; i += 2)
						<input type="hidden" name="${conditions[i]}" value="${conditions[i + 1]}" />
					@endfor
					<select name="currency" class="select select-sm select-bordered" aria-label="${BookkeepingView.msg("bookkeeping.settings.asset.currency")}">
						@for(var c : stats.currencies())
							<option value="${c}" selected="${c.equals(stats.currency())}">${c}</option>
						@endfor
						<option value="FX" selected="${stats.converted()}">${BookkeepingView.msg("bookkeeping.stats.converted", book.baseCurrency())}</option>
					</select>
				</form>
			@endif
		</div>

		@template.bookkeeping.fragments.entrySearch(f = page.filter())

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

		<%-- 막대: 월별은 그 달의 내역, 연별은 그 해의 월별 통계 --%>
		!{ var links = page.rows().stream().map(r -> yearly ? page.href(false, YearMonth.of(Integer.parseInt(r.label()), 1)) : page.entriesHref(YearMonth.parse(r.label()))).toList(); }
		@template._components.ui.chartBesideTable(
			chartId = "bk-st-trend",
			chartTitle = BookkeepingView.msg(yearly ? "bookkeeping.stats.yearly" : "bookkeeping.stats.monthly") + " (" + cur + ")",
			chartEmpty = total.income().signum() == 0 && total.expense().signum() == 0 ? @`@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")` : null,
			chart = @`<canvas data-bk-chart="bar" data-bk-links="${StatsView.linksJson(links)}" data-bk-data="${StatsView.flowJson(page.rows(), null, BookkeepingView.msg("bookkeeping.summary.income"), BookkeepingView.msg("bookkeeping.summary.expense"), BookkeepingView.msg("bookkeeping.summary.net"), "", "")}" role="img" aria-label="${BookkeepingView.msg(yearly ? "bookkeeping.stats.yearly" : "bookkeeping.stats.monthly")}"></canvas>`,
			tableId = "bk-st-table",
			tableTitle = BookkeepingView.msg(yearly ? "bookkeeping.stats.yearlyTable" : "bookkeeping.stats.monthlyTable"),
			table = @`
				<table class="table data-table" aria-labelledby="bk-st-table">
					<thead>
						<tr>
							<th scope="col">${BookkeepingView.msg(yearly ? "bookkeeping.period.unit.YEAR" : "bookkeeping.period.unit.MONTH")}</th>
							<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.income")}</th>
							<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.expense")}</th>
							<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.summary.net")}</th>
							<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.cashflow.cumulative")}</th>
						</tr>
					</thead>
					<tbody>
						@for(var r : page.rows())
							<tr>
								@if(yearly)
									!{ int y = Integer.parseInt(r.label()); }
									<%-- 해 → 그 해의 월별 통계 --%>
									<th scope="row" class="font-normal whitespace-nowrap"><a class="link link-hover" href="${page.href(false, YearMonth.of(y, 1))}">${BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(y))}</a></th>
								@else
									!{ var m = YearMonth.parse(r.label()); }
									<%-- 달 → 그 달의 내역 --%>
									<th scope="row" class="font-normal whitespace-nowrap"><a class="link link-hover" href="${page.entriesHref(m)}">${BookkeepingView.monthLabel(m)}</a></th>
								@endif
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
			`)

		!{ String savings = StatsView.savingsJson(page.rows(), total, BookkeepingView.msg("bookkeeping.cashflow.savingsRate"), BookkeepingView.msg("bookkeeping.stats.savings.average")); }
		!{ String noData = BookkeepingView.msg("bookkeeping.stats.empty"); }
		!{ String trendTitle = BookkeepingView.msg("bookkeeping.stats.kindTrend", BookkeepingView.msg("bookkeeping.kind.EXPENSE")); }
		<div class="grid gap-x-6 xl:grid-cols-2">
			@template._components.ui.chartCard(
				id = "bk-st-savings",
				title = BookkeepingView.msg("bookkeeping.stats.savings.trend"),
				empty = savings == null ? @`@template._components.ui.emptyState(message = noData, boxed = true, padding = "py-6")` : null,
				chart = @`<canvas data-bk-chart="bar" data-bk-data="${savings}" role="img" aria-label="${BookkeepingView.msg("bookkeeping.stats.savings.trend")}"></canvas>`)
			@template._components.ui.chartCard(
				id = "bk-st-expense-trend",
				title = trendTitle + " (" + cur + ")",
				empty = page.expenseTrend() == null ? @`@template._components.ui.emptyState(message = noData, boxed = true, padding = "py-6")` : null,
				chart = @`<canvas data-bk-chart="bar" data-bk-links="${StatsView.linksJson(links)}" data-bk-data="${page.expenseTrend()}" role="img" aria-label="${trendTitle}"></canvas>`)
		</div>

		<%-- 이번 달(올해 · 조건 없을 때만, 2026-12-06 사용자): 누적 지출(이번 달 · 지난달 같은 날 · 월 예산) | 지출 달력 --%>
		@if(page.thisMonth() != null)
			!{ var thisMonth = page.thisMonth(); }
			!{ String burnTitle = BookkeepingView.msg("bookkeeping.stats.thisMonth.burnUp"); }
			<div class="grid gap-x-6 xl:grid-cols-2">
				@template._components.ui.chartCard(
					id = "bk-st-burnup",
					title = burnTitle + " (" + BookkeepingView.rangeLabel(thisMonth.range()) + " · " + cur + ")",
					empty = thisMonth.burnUp() == null ? @`@template._components.ui.emptyState(message = noData, boxed = true, padding = "py-6")` : null,
					chart = @`<canvas data-bk-chart="bar" data-bk-data="${thisMonth.burnUp()}" role="img" aria-label="${burnTitle}"></canvas>`)
				@template.bookkeeping.fragments.spendCalendar(bookId = book.id(), month = thisMonth, currency = cur)
			</div>
		@endif

		<%-- 분류별 기간(월별만, 2026-12-06 사용자): 연간 | 한 달. 한 달이면 비교는 전월 대비, 예산은 월 예산 그대로, 분류를 누르면 그 달 내역.
		     고르면 바로 간다(스크립트가 없으면 이동 단추). 위의 요약 · 막대 · 추이는 연간 그대로다. --%>
		@if(!yearly)
			!{ var keep = page.breakdownKeep(); }
			<form method="get" action="${base}" class="flex items-center gap-2 mb-3" id="bk-st-breakdown-form">
				@for(int i = 0; i + 1 < keep.length; i += 2)
					@if(keep[i + 1] != null && !keep[i + 1].isEmpty())
						<input type="hidden" name="${keep[i]}" value="${keep[i + 1]}" />
					@endif
				@endfor
				<label for="bk-st-breakdown" class="text-sm">${BookkeepingView.msg("bookkeeping.stats.breakdown.period")}</label>
				<select id="bk-st-breakdown" name="month" class="select select-sm select-bordered">
					<option value="" selected="${page.breakdown() == null}">${BookkeepingView.msg("bookkeeping.stats.breakdown.whole")}</option>
					@for(int m = 1; m <= 12; m++)
						!{ var ym = YearMonth.of(page.month().getYear(), m); }
						<option value="${ym.toString()}" selected="${ym.equals(page.breakdown())}">${BookkeepingView.msg("bookkeeping.nav.monthOption", String.valueOf(m))}</option>
					@endfor
				</select>
				<noscript><button type="submit" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.month.go")}</button></noscript>
			</form>
			<script nonce="${CspNonceHolder.getNonce()}">
				document.getElementById("bk-st-breakdown").addEventListener("change", function () { this.form.submit(); });
			</script>
		@endif
		<%-- 지출 · 수입 분류별: 본문 폭이 넉넉하면(96rem, 도넛 24rem + 표) 한 줄에 둘, 아니면 위아래(2026-12-05 사용자) --%>
		<div class="@container">
			<div class="grid gap-x-6 @min-[96rem]:grid-cols-2">
				@for(var view : stats.kinds())
					@template.bookkeeping.fragments.statsKind(page = page, view = view)
				@endfor
			</div>
		</div>

		@template.bookkeeping.fragments.charts()
	`
)
