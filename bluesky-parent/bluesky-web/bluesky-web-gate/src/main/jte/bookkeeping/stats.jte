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
!{ String selected = page.selected() == null ? "" : page.selected(); }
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
						@if(page.selected() != null)
							<input type="hidden" name="month" value="${page.selected()}" />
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

		<%-- 막대(수입 · 지출, 저축률, 지출 분류별 추이) · 표 줄을 누르면 아래 분류별이 그 칸으로 바뀌고 그리로 내려간다. 그 달의 내역(월별) · 그 해의 월별(연별)은 표 줄 끝 링크. --%>
		!{ var links = page.rows().stream().map(r -> yearly ? page.href(false, YearMonth.of(Integer.parseInt(r.label()), 1)) : page.entriesHref(YearMonth.parse(r.label()))).toList(); }
		!{ String keysJson = StatsView.linksJson(page.rows().stream().map(r -> r.label()).toList()); }
		@template._components.ui.chartBesideTable(
			chartId = "bk-st-trend",
			chartTitle = BookkeepingView.msg(yearly ? "bookkeeping.stats.yearly" : "bookkeeping.stats.monthly") + " (" + cur + ")",
			chartEmpty = total.income().signum() == 0 && total.expense().signum() == 0 ? @`@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")` : null,
			chart = @`<canvas data-bk-chart="bar" data-bk-select="${keysJson}" data-bk-data="${StatsView.flowJson(page.rows(), null, BookkeepingView.msg("bookkeeping.summary.income"), BookkeepingView.msg("bookkeeping.summary.expense"), BookkeepingView.msg("bookkeeping.summary.net"), "", "")}" role="img" aria-label="${BookkeepingView.msg(yearly ? "bookkeeping.stats.yearly" : "bookkeeping.stats.monthly")}"></canvas>`,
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
							<th scope="col"><span class="sr-only">${BookkeepingView.msg(yearly ? "bookkeeping.stats.column.monthly" : "bookkeeping.stats.column.entries")}</span></th>
						</tr>
					</thead>
					<tbody>
						@for(int i = 0; i < page.rows().size(); i++)
							!{ var r = page.rows().get(i); }
							<tr data-bk-col-row="${r.label()}" class="cursor-pointer ${r.label().equals(selected) ? "bg-primary/10" : ""}">
								!{ String rowLabel = yearly ? BookkeepingView.msg("bookkeeping.nav.yearOption", r.label()) : BookkeepingView.monthLabel(YearMonth.parse(r.label())); }
								<th scope="row" class="font-normal whitespace-nowrap"><button type="button" class="link link-hover" data-bk-col-pick aria-pressed="${r.label().equals(selected) ? "true" : "false"}">${rowLabel}</button></th>
								<td class="text-right amount-value">${BookkeepingView.amount(r.income(), cur)}</td>
								<td class="text-right amount-value">${BookkeepingView.amount(r.expense(), cur)}</td>
								<td class="text-right amount-value ${r.net().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(r.net(), cur)}</td>
								<td class="text-right amount-value ${r.cumulative().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(r.cumulative(), cur)}</td>
								<td class="text-right whitespace-nowrap"><a class="link link-hover text-xs" href="${links.get(i)}">${BookkeepingView.msg(yearly ? "bookkeeping.stats.column.monthly" : "bookkeeping.stats.column.entries")} ›</a></td>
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
				chart = @`<canvas data-bk-chart="bar" data-bk-select="${keysJson}" data-bk-data="${savings}" role="img" aria-label="${BookkeepingView.msg("bookkeeping.stats.savings.trend")}"></canvas>`)
			@template._components.ui.chartCard(
				id = "bk-st-expense-trend",
				title = trendTitle + " (" + cur + ")",
				empty = page.expenseTrend() == null ? @`@template._components.ui.emptyState(message = noData, boxed = true, padding = "py-6")` : null,
				chart = @`<canvas data-bk-chart="bar" data-bk-select="${keysJson}" data-bk-data="${page.expenseTrend()}" role="img" aria-label="${trendTitle}"></canvas>`)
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

		<%-- 지출 · 수입 분류별(2026-12-06 사용자): 기간 전체 한 벌 + 칸(달 · 해)마다 한 벌을 그려 두고 고른 것만 보인다 - 위의 막대 · 표 줄을 누르면
		     다시 불러오지 않고 바뀌며 주소창(&month= · &year=)만 바꾼다. 같은 칸을 다시 누르거나 "연간 보기"를 누르면 기간 전체로.
		     본문 폭이 넉넉하면(96rem, 도넛 24rem + 표) 지출 · 수입을 한 줄에 둘, 아니면 위아래(2026-12-05 사용자). --%>
		!{ String whole = page.columns().get(0).label(); }
		<div id="bk-st-columns" class="scroll-mt-20" data-page-section="${BookkeepingView.msg("bookkeeping.stats.breakdown", BookkeepingView.msg("bookkeeping.kind.EXPENSE") + " · " + BookkeepingView.msg("bookkeeping.kind.INCOME"))}" data-bk-hrefs="${StatsView.linksJson(page.columns().stream().map(c -> page.selectHref(c.key())).toList())}" data-bk-keys="${StatsView.linksJson(page.columns().stream().map(c -> c.key()).toList())}">
			<p class="mb-2 text-sm text-base-content/70">
				<span data-bk-col-hint hidden="${!selected.isEmpty()}">${BookkeepingView.msg("bookkeeping.stats.column.pick")}</span>
				<button type="button" class="btn btn-xs btn-outline" data-bk-col-clear hidden="${selected.isEmpty()}">${BookkeepingView.msg("bookkeeping.stats.column.clear", whole)}</button>
			</p>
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

		@template.bookkeeping.fragments.charts()
		<%-- 칸 고르기: 표 줄 · 막대를 누르면 그 칸의 분류별만 보이고, 막대는 고른 칸 말고 흐리게, 표 줄은 강조. 차트를 만든 뒤에 돈다. --%>
		<script nonce="${CspNonceHolder.getNonce()}">
			(function () {
				var box = document.getElementById("bk-st-columns");
				if (!box) return;
				var keys = JSON.parse(box.getAttribute("data-bk-keys"));
				var hrefs = JSON.parse(box.getAttribute("data-bk-hrefs"));
				var canvases = document.querySelectorAll("canvas[data-bk-select]");
				var current = "";
				function show(key, record) {
					current = key;
					// 숨긴 채 만든 도넛은 크기가 0 이다 - 보이게 한 뒤 다시 잰다
					box.querySelectorAll("[data-bk-col]").forEach(function (c) {
						c.hidden = c.getAttribute("data-bk-col") !== key;
						if (!c.hidden) c.querySelectorAll("canvas").forEach(function (cv) { var ch = Chart.getChart(cv); if (ch) ch.resize(); });
					});
					document.querySelectorAll("[data-bk-col-row]").forEach(function (r) {
						var on = r.getAttribute("data-bk-col-row") === key;
						r.classList.toggle("bg-primary/10", on);
						var b = r.querySelector("button[data-bk-col-pick]");
						if (b) b.setAttribute("aria-pressed", on ? "true" : "false");
					});
					box.querySelector("[data-bk-col-clear]").hidden = key === "";
					box.querySelector("[data-bk-col-hint]").hidden = key !== "";
					canvases.forEach(function (canvas) {
						var chart = Chart.getChart(canvas);
						if (!chart) return;
						var pick = JSON.parse(canvas.getAttribute("data-bk-select")).indexOf(key);
						chart.data.datasets.forEach(function (d) {
							if (d.type === "line") return;
							if (!d.bkBase) d.bkBase = d.backgroundColor;
							d.backgroundColor = pick < 0 ? d.bkBase : chart.data.labels.map(function (_, i) { return i === pick ? d.bkBase : d.bkBase + "40"; });
						});
						chart.update("none");
					});
					if (record) history.replaceState(null, "", hrefs[keys.indexOf(key)]);
				}
				// 분류별은 위의 막대 · 표에서 멀리 아래라 눌러도 바뀐 게 안 보였다(2026-12-06 사용자) - 칸을 고르면 그리로 내려간다
				function toggle(key) {
					var next = current === key ? "" : key;
					show(next, true);
					if (next !== "") box.scrollIntoView({ behavior: "smooth", block: "start" });
				}
				document.querySelectorAll("[data-bk-col-row]").forEach(function (r) {
					r.addEventListener("click", function (e) {
						if (e.target.closest("a")) return;
						toggle(r.getAttribute("data-bk-col-row"));
					});
				});
				canvases.forEach(function (canvas) { canvas.addEventListener("bk-select", function (e) { toggle(JSON.parse(canvas.getAttribute("data-bk-select"))[e.detail]); }); });
				box.querySelector("[data-bk-col-clear]").addEventListener("click", function () { show("", true); });
				show("${selected}", false);
			})();
		</script>
	`
)
