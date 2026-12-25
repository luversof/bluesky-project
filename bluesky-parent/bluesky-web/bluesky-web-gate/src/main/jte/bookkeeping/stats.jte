@import java.time.YearMonth
@import net.luversof.web.gate.util.CspNonceHolder
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.StatsScreen
@import net.luversof.web.gate.view.PageContext
@param StatsScreen page
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
<%-- 내역이 들어온 마지막 날. 그날이 이 기간에 들면 제목 아래에 적는다 --%>
@param java.time.LocalDate enteredUntil = null
@param boolean synced = false

<%-- 통계(docs/design/bookkeeping-ui-v3.md): 월별(고른 해의 1~12월, 한 칸 = 한 달) | 연별(해마다 한 칸) | 자산 현황(statsBalance.jte).
     검색 · 분류 · 자산 필터는 내역과 같은 칸(entrySearch)이고, 걸린 조건은 칸 숫자 · 링크 · 탭 이동에 모두 따라간다.
     요약 → 칸별 막대 | 칸별 표 → 지출 분류별 | 수입 분류별(각각 도넛 | 표, 폭이 모자라면 위아래). 월별의 달 칸은 그 달의 내역으로, 연별의 해 칸은 그 해의 월별 통계로 간다.
     지출 · 수입은 탭으로 바꾸지 않고 위아래로 둘 다 보인다(2026-12-05 사용자 - 누를 때마다 새로 읽었다). 넓은 화면(xl)에서는 막대와 칸별 표를 나란히 둔다.
     분류 × 칸 표는 뺐다(2026-12-05 사용자 - 눈에 들어오지 않는다). 대신 칸별 표 아래에 저축률 추이 | 분류별 지출 추이(쌓은 막대, 큰 대분류 8개 + 그 외 N개)를 둔다(2026-12-06 사용자 - 가공한 시각화).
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
<%-- 검색어 · 분류로 좁히면 수입과 지출의 일부만 남아 저축률이 뜻을 잃는다(지출 분류 하나만 고르면 아주 큰 음수가 나왔다, 2026-12-17) --%>
!{ boolean partial = page.filter().searching() || !page.filter().categoryIds().isEmpty(); }
!{ var rate = partial ? null : total.savingsRate(); }
!{ var current = Period.currentMonth(book.monthStartDay()); }
<%-- 해 단추는 내역이 든 마지막 해로 간다. 새 해가 막 열린 가계부의 올해는 0 뿐이다 --%>
!{ var latest = Period.filling(current, enteredUntil, book.monthStartDay()); }
<%-- 표의 평균 줄: 채우는 중인 달 · 해는 빼고 나눈다 --%>
!{ var average = StatsView.average(page.rows(), period.bucket(Period.firstOpen(current, enteredUntil, book.monthStartDay()))); }
<%-- 견주는 전년: 진행 중인 해면 "전년 1~3월"처럼 같은 달까지(첫 칸 = 기간 전체의 비교 이름) --%>
!{ String priorWord = yearly ? "" : page.columns().get(0).compareLabel(); }
!{ String selected = page.selected() == null ? "" : page.selected(); }
!{ String label = yearly ? BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(period.start().getYear())) + " ~ " + BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(period.end().getYear())) : BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(page.month().getYear())); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title + " " + label,
	bookId = book.id(),
	bookName = book.name(),
	active = "stats",
	ctx = ctx,
	content = @`
		@template.bookkeeping.fragments.statsHeader(bookId = book.id(), label = label, enteredUntil = enteredUntil != null && period.contains(Period.monthOf(enteredUntil, book.monthStartDay())) ? enteredUntil : null, synced = synced)

		<div class="flex flex-wrap items-center gap-3 mb-4 print:hidden">
			@template.bookkeeping.fragments.statsTabs(active = yearly ? "year" : "month", monthHref = page.href(false, page.month()), yearHref = page.href(true, page.month()), balanceHref = page.balanceHref())
			@if(!yearly)
				@template.bookkeeping.fragments.monthNav(action = base, years = page.years(), year = page.month().getYear(), prevHref = page.shiftHref(-1), nextHref = page.shiftHref(1), todayHref = page.month().getYear() == latest.getYear() ? null : page.href(false, latest), todayLabel = BookkeepingView.msg(latest.getYear() == current.getYear() ? "bookkeeping.nav.thisYear" : "bookkeeping.nav.latest"), keep = page.navKeep(), yearName = "year")
			@endif
			@if(stats.currencies().size() > 1)
				<form method="get" action="${base}" class="ms-auto" data-bk-autosubmit>
					@if(yearly)
						<input type="hidden" name="mode" value="year" />
					@else
						<input type="hidden" name="year" value="${page.month().getYear()}" />
					@endif
					<%-- 분류별에서 고른 칸(아래 칸 고르기가 값을 바꾼다). 없으면 보내지 않는다. --%>
					<input type="hidden" name="${yearly ? "year" : "month"}" value="${selected}" disabled="${selected.isEmpty()}" data-bk-col-keep />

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
					@template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.currency", book.baseCurrency()), cssClass = "ms-1")
				</form>
			@endif
		</div>

		@template.bookkeeping.fragments.entrySearch(f = page.filter(), base = book.baseCurrency())

		@if(stats.fxMissing() != null && !stats.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", stats.fxMissing()))}</span></p>
		@endif

		<section aria-labelledby="bk-st-summary" class="mb-6">
			<h2 id="bk-st-summary" class="sr-only">${label}</h2>
			@template._components.ui.statStrip(inline = true, content = @`
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.income"), value = BookkeepingView.amount(total.income(), cur), subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.income(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.expense"), value = BookkeepingView.amount(total.expense(), cur), subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.expense(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.net"), value = BookkeepingView.amount(total.net(), cur), tone = total.net().signum() < 0 ? "text-error" : "", subBefore = prior == null ? "" : priorWord, subAmount = prior == null ? "" : BookkeepingView.amount(prior.net(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.cashflow.savingsRate"), tip = BookkeepingView.msg("bookkeeping.help.savingsRate"), value = rate == null ? "-" : rate.toPlainString() + "%", amount = false, sub = partial || prior == null || prior.savingsRate() == null ? "" : priorWord + prior.savingsRate().toPlainString() + "%")
			`)
			<%-- 통화가 여럿이면 통화마다 수입 · 지출 · 합계를 나란히(같은 조건). 누르면 그 통화로 본다 - 고른 통화 하나만 보면 다른 통화가 있는지조차 몰랐다. --%>
			@if(!page.currencyTotals().isEmpty())
				<ul class="mt-2 flex flex-wrap gap-x-6 gap-y-1 text-xs text-base-content/70" aria-label="${BookkeepingView.msg("bookkeeping.stats.byCurrency")}">
					@for(var o : page.currencyTotals())
						!{ boolean shown = !stats.converted() && o.currency().equals(stats.currency()); }
						!{ var line = @`<span class="font-semibold">${o.currency()}</span> ${BookkeepingView.msg("bookkeeping.summary.income")} <span class="amount-value">${BookkeepingView.amount(o.income(), o.currency())}</span> · ${BookkeepingView.msg("bookkeeping.summary.expense")} <span class="amount-value">${BookkeepingView.amount(o.expense(), o.currency())}</span> · ${BookkeepingView.msg("bookkeeping.summary.net")} <span class="amount-value ${o.net().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(o.net(), o.currency())}</span>`; }
						<li>@if(shown)<span class="text-base-content" aria-current="true">${line}</span>@else<a class="link link-hover" href="${page.currencyHref(o.currency())}">${line}</a>@endif</li>
					@endfor
				</ul>
			@endif
		</section>

		<%-- 검색 · 필터에 맞는 내역이 이 기간에 없으면 0 뿐인 표와 빈 그래프 대신 한 번만 말하고 넓혀 찾게 한다 --%>
		@if((page.filter().searching() || page.filter().filtered()) && page.rows().stream().allMatch(r -> r.income().signum() == 0 && r.expense().signum() == 0))
			@template._components.emptyState(message = BookkeepingView.msg("bookkeeping.search.empty"), boxed = true, action = yearly ? null : @`<a href="${page.href(true, page.month())}" class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.stats.searchAllYears")}</a>`)
		@else
		<%-- 달 막대 · 표 줄 끝 링크는 그 달의 내역(월별) · 그 해의 월별(연별)로 간다. 칸 고르기는 아래 기간 줄에서. --%>
		!{ var links = page.rows().stream().map(r -> yearly ? page.href(false, YearMonth.of(Integer.parseInt(r.label()), 1)) : page.entriesHref(YearMonth.parse(r.label()))).toList(); }
		@template._components.ui.chartBesideTable(
			chartId = "bk-st-trend",
			chartTitle = BookkeepingView.msg(yearly ? "bookkeeping.stats.yearly" : "bookkeeping.stats.monthly") + " (" + cur + ")",
			chartEmpty = total.income().signum() == 0 && total.expense().signum() == 0 ? @`@template._components.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")` : null,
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
							<th scope="col" class="text-right max-sm:hidden">${BookkeepingView.msg("bookkeeping.cashflow.cumulative")} @template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.cumulative"))</th>
							<th scope="col" class="max-sm:hidden"><span class="sr-only">${BookkeepingView.msg(yearly ? "bookkeeping.stats.column.monthly" : "bookkeeping.stats.column.entries")}</span></th>
						</tr>
					</thead>
					<tbody>
						@for(int i = 0; i < page.rows().size(); i++)
							!{ var r = page.rows().get(i); }
							<tr>
								!{ String rowLabel = yearly ? BookkeepingView.msg("bookkeeping.nav.yearOption", r.label()) : BookkeepingView.msg("bookkeeping.nav.monthOption", YearMonth.parse(r.label()).getMonthValue()); }
								<th scope="row" class="font-normal whitespace-nowrap max-sm:min-w-0"><a class="link link-hover" href="${links.get(i)}">${rowLabel}</a></th>
								<td class="text-right amount-value">${BookkeepingView.amount(r.income(), cur)}</td>
								<td class="text-right amount-value">${BookkeepingView.amount(r.expense(), cur)}</td>
								<td class="text-right amount-value ${r.net().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(r.net(), cur)}</td>
								<td class="text-right max-sm:hidden amount-value ${r.cumulative().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(r.cumulative(), cur)}</td>
								<td class="text-right whitespace-nowrap max-sm:hidden"><a class="link link-hover text-xs" href="${links.get(i)}">${BookkeepingView.msg(yearly ? "bookkeeping.stats.column.monthly" : "bookkeeping.stats.column.entries")} ›</a></td>
							</tr>
						@endfor
					</tbody>
					<tfoot>
						<tr>
							<th scope="row">${total.label()}</th>
							<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.income(), cur)}</td>
							<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.expense(), cur)}</td>
							<td class="text-right font-semibold amount-value">${BookkeepingView.amount(total.net(), cur)}</td>
							<td class="max-sm:hidden"></td>
							<td class="max-sm:hidden"></td>
						</tr>
						@if(average != null)
							<tr>
								<th scope="row" class="whitespace-nowrap">${BookkeepingView.msg(yearly ? "bookkeeping.stats.average.YEAR" : "bookkeeping.stats.average.MONTH", String.valueOf(average.count()))}</th>
								<td class="text-right amount-value">${BookkeepingView.amount(average.income(), cur)}</td>
								<td class="text-right amount-value">${BookkeepingView.amount(average.expense(), cur)}</td>
								<td class="text-right amount-value">${BookkeepingView.amount(average.net(), cur)}</td>
								<td class="max-sm:hidden"></td>
								<td class="max-sm:hidden"></td>
							</tr>
						@endif
					</tfoot>
				</table>
			`)

		!{ String savings = partial ? null : StatsView.savingsJson(page.rows(), total, BookkeepingView.msg("bookkeeping.cashflow.savingsRate"), BookkeepingView.msg("bookkeeping.stats.savings.average")); }
		!{ String noData = BookkeepingView.msg("bookkeeping.stats.empty"); }
		!{ String trendTitle = BookkeepingView.msg("bookkeeping.stats.kindTrend", BookkeepingView.msg("bookkeeping.kind.EXPENSE")); }
		<div class="grid gap-x-6 xl:grid-cols-2">
			@template._components.ui.chartCard(
				id = "bk-st-savings",
				title = BookkeepingView.msg("bookkeeping.stats.savings.trend"),
				tip = BookkeepingView.msg("bookkeeping.help.savingsTrend"),
				empty = savings == null ? @`@template._components.emptyState(message = partial ? BookkeepingView.msg("bookkeeping.stats.savings.partial") : noData, boxed = true, padding = "py-6")` : null,
				chart = @`<canvas data-bk-chart="bar" data-bk-data="${savings}" role="img" aria-label="${BookkeepingView.msg("bookkeeping.stats.savings.trend")}"></canvas>`)
			@template._components.ui.chartCard(
				id = "bk-st-expense-trend",
				title = trendTitle + " (" + cur + ")",
				empty = page.expenseTrend() == null ? @`@template._components.emptyState(message = noData, boxed = true, padding = "py-6")` : null,
				chart = @`<canvas data-bk-chart="bar" data-bk-links="${StatsView.linksJson(links)}" data-bk-data="${page.expenseTrend()}" role="img" aria-label="${trendTitle}"></canvas>`)
		</div>

		<%-- 기간 줄 아래 구역(2026-12-06 사용자): 누적 지출 | 지출 달력(월별 · 조건 없을 때만) → 지출 · 수입 분류별. 모두 기간 줄에서 고른 칸을 따른다.
		     칸마다(연간 + 달 · 해) 한 벌씩 그려 두고 고른 것만 보인다 - 달은 한꺼번에 받아 두어 바꿀 때 다시 읽지 않는다. 연간은 달마다 누적 선 | 열두 달 칸,
		     달은 그 달의 날마다 누적 선(전달과 겹침) | 그 달 달력. 오지 않은 달은 누적 · 달력이 없다.
		     고르는 줄(연간 | 1월 … 12월, 연별은 전체 | 해마다)은 이 구역 안에서 화면 위(상단바 · 구역 막대 아래)에 붙어 따라온다(2026-12-06 사용자 -
		     위의 표를 누르면 멀리 아래만 바뀌어 배치가 어색했다). 한 줄이고 넘치면 줄 안에서 가로로 민다(375px 연별에서 접으면 3줄 96px 를 덮었다).
		     단추에 툴팁은 두지 않는다(가로로 미는 줄이 툴팁을 잘라 검은 띠로 보였고, 아래 제목이 기간을 말한다). 단추는 링크라 새 탭으로도 열리고, 그냥 누르면 다시 불러오지 않고 바꾸며 주소창(&month= · &year=)만 바꾼다.
		     여러 벌 안의 제목은 구역 막대에 올리지 않고 감싸개가 한 번씩 올린다(숨은 벌을 가리키지 않게).
		     본문 폭이 넉넉하면(96rem, 도넛 24rem + 표) 지출 · 수입을 한 줄에 둘, 아니면 위아래(2026-12-05 사용자). --%>
		!{ String burnTitle = BookkeepingView.msg("bookkeeping.stats.thisMonth.burnUp"); }
		!{ String calendarTitle = BookkeepingView.msg("bookkeeping.stats.thisMonth.calendar"); }
		<%-- 연별은 최근 해부터: 옛 해부터면 자주 볼 해가 줄 밖으로 밀렸다 --%>
		!{ var pickColumns = yearly ? java.util.stream.Stream.concat(page.columns().stream().limit(1), page.columns().reversed().stream().limit(page.columns().size() - 1)).toList() : page.columns(); }
		<div id="bk-st-columns" data-bk-keys="${StatsView.linksJson(pickColumns.stream().map(c -> c.key()).toList())}">
			<div class="sticky-below-nav -mx-1 mb-3 flex gap-1 overflow-x-auto px-1 py-2 [&>a]:shrink-0" role="group" aria-label="${BookkeepingView.msg("bookkeeping.stats.column.pick")}" data-bk-col-picker>
				@for(var column : pickColumns)
					!{ String pickLabel = column.key().isEmpty() ? column.label() : yearly ? column.key() : BookkeepingView.msg("bookkeeping.nav.monthOption", YearMonth.parse(column.key()).getMonthValue()); }
					@template._components.ui.rangeButton(label = pickLabel, href = page.selectHref(column.key()), active = column.key().equals(selected))
				@endfor
			</div>
			@if(page.spending() != null)
				!{ var spending = page.spending(); }
				<div data-page-section="${burnTitle + " · " + calendarTitle}">
					@for(var column : page.columns())
						!{ var month = column.key().isEmpty() ? null : spending.month(column.key()); }
						<div data-bk-col="${column.key()}" hidden="${!column.key().equals(selected)}">
							@if(column.key().isEmpty())
								<div class="grid gap-x-6 xl:grid-cols-2">
									@template._components.ui.chartCard(
										id = "bk-st-burnup",
										section = false,
										title = burnTitle + " (" + BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(page.month().getYear())) + " · " + cur + ")",
										tip = BookkeepingView.msg("bookkeeping.help.burnUp"),
										empty = spending.yearBurnUp() == null ? @`@template._components.emptyState(message = noData, boxed = true, padding = "py-6")` : null,
										chart = @`<canvas data-bk-chart="bar" data-bk-data="${spending.yearBurnUp()}" role="img" aria-label="${burnTitle}"></canvas>`)
									@template.bookkeeping.fragments.spendYear(page = page, currency = cur)
								</div>
							@elseif(month != null)
								<div class="grid gap-x-6 xl:grid-cols-2">
									@template._components.ui.chartCard(
										id = "bk-st-burnup-" + column.key(),
										section = false,
										title = burnTitle + " (" + BookkeepingView.rangeLabel(month.range()) + " · " + cur + ")",
										tip = BookkeepingView.msg("bookkeeping.help.burnUp"),
										empty = month.burnUp() == null ? @`@template._components.emptyState(message = noData, boxed = true, padding = "py-6")` : null,
										chart = @`<canvas data-bk-chart="bar" data-bk-data="${month.burnUp()}" role="img" aria-label="${burnTitle}"></canvas>`)
									@template.bookkeeping.fragments.spendCalendar(page = page, month = month, currency = cur, id = "bk-st-calendar-" + column.key())
								</div>
							@endif
						</div>
					@endfor
				</div>
			@endif
			<div data-page-section="${BookkeepingView.msg("bookkeeping.stats.breakdown", BookkeepingView.msg("bookkeeping.kind.EXPENSE") + " · " + BookkeepingView.msg("bookkeeping.kind.INCOME"))}">
				@for(var column : page.columns())
					<div class="@container" data-bk-col="${column.key()}" hidden="${!column.key().equals(selected)}">
						<div class="grid gap-x-6 @min-[96rem]:grid-cols-2">
							@for(var view : column.kinds())
								@template.bookkeeping.fragments.statsKind(page = page, view = view, column = column)
							@endfor
						</div>
					</div>
				@endfor
			</div>
			@if(page.largest().values().stream().anyMatch(l -> !l.isEmpty()))
				<div data-page-section="${BookkeepingView.msg("bookkeeping.stats.largest")}">
					@for(var column : page.columns())
						<div data-bk-col="${column.key()}" hidden="${!column.key().equals(selected)}">
							@template.bookkeeping.fragments.statsLargest(page = page, rows = page.largest().get(column.key()), column = column)
						</div>
					@endfor
				</div>
			@endif
			@if(!page.contents().isEmpty())
				<div data-page-section="${BookkeepingView.msg("bookkeeping.stats.contents")}">
					@for(var column : page.columns())
						<div data-bk-col="${column.key()}" hidden="${!column.key().equals(selected)}">
							@template.bookkeeping.fragments.statsContents(page = page, view = page.contents().get(column.key()), column = column)
						</div>
					@endfor
				</div>
			@endif
		</div>

		@template.bookkeeping.fragments.charts()
		<%-- 칸 고르기: 고르는 줄의 단추(링크)나 연간 달력의 달 칸을 누르면 그 칸의 누적 지출 · 달력 · 분류별만 보이고 단추를 강조한다. 화면은 움직이지 않는다. 차트를 만든 뒤에 돈다. --%>
		<script nonce="${CspNonceHolder.getNonce()}">
			(function () {
				var box = document.getElementById("bk-st-columns");
				if (!box) return;
				var keys = JSON.parse(box.getAttribute("data-bk-keys"));
				var bar = box.querySelector("[data-bk-col-picker]");
				var picks = bar.querySelectorAll("a");
				// 넘치는 줄이면 고른 단추가 보이게 줄만 민다(쪽은 움직이지 않는다)
				var on = bar.querySelector("a[aria-current]");
				if (on && on.offsetLeft + on.offsetWidth > bar.clientWidth) bar.scrollLeft = on.offsetLeft - bar.clientWidth / 2 + on.offsetWidth / 2;
				function select(i) {
					var key = keys[i];
					// 숨긴 채 만든 차트는 크기가 0 이다 - 보이게 한 뒤 다시 재고, 첫 로딩과 같은 그리기 애니메이션을 다시 돌린다
					// (resize 만 하면 처음엔 0 에서 커지는 다른 모습, 그다음엔 아무 움직임이 없었다 - 2026-12-06 사용자)
					box.querySelectorAll("[data-bk-col]").forEach(function (c) {
						c.hidden = c.getAttribute("data-bk-col") !== key;
						if (c.hidden) return;
						c.querySelectorAll("canvas").forEach(function (cv) { var ch = Chart.getChart(cv); if (ch) { ch.resize(); ch.reset(); ch.update(); } });
						// 처음 여는 칸의 차트는 지금 만든다(charts.jte)
						window.bkDrawPending(c);
					});
					picks.forEach(function (b, j) {
						var on = j === i;
						b.classList.toggle("btn-primary", on);
						b.classList.toggle("btn-ghost", !on);
						if (on) b.setAttribute("aria-current", "true"); else b.removeAttribute("aria-current");
					});
					document.querySelectorAll("[data-bk-col-keep]").forEach(function (k) { k.value = key; k.disabled = key === ""; });
					history.replaceState(null, "", picks[i].getAttribute("href"));
				}
				function plain(e) { return !(e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0); }
				picks.forEach(function (a, i) {
					a.addEventListener("click", function (e) { if (plain(e)) { e.preventDefault(); select(i); } });
				});
				// 연간 달력의 달 칸 = 기간 줄에서 그 달 고르기
				box.querySelectorAll("[data-bk-pick]").forEach(function (cell) {
					cell.addEventListener("click", function (e) {
						var i = keys.indexOf(cell.getAttribute("data-bk-pick"));
						if (i >= 0 && plain(e)) { e.preventDefault(); select(i); }
					});
				});
			})();
		</script>
		@endif
	`
)
