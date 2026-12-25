@import java.time.YearMonth
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.NetWorthView
@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.support.StatsView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.BalanceScreen
@import net.luversof.web.gate.view.PageContext
@param BalanceScreen page
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
<%-- 내역이 들어온 마지막 날. 마지막 칸은 그날의 잔액이다 --%>
@param java.time.LocalDate enteredUntil = null
@param boolean synced = false

<%-- 통계 › 자산 현황(GLOSSARY.md): 칸 끝 시점의 총 자산 · 부채 · 순자산(기준통화 환산). 월말 = 고른 해의 달마다(이번 달까지), 연말 = 해마다(올해는 이번 달 끝).
     요약(마지막 칸) → 총 자산 · 순자산 선 | 칸별 표(전월 · 전년 대비와 기간 합계, 넓은 화면에서 나란히) → 순자산 변화 폭포 | 금액 표 → 종류별 잔액 표.
     순자산 변화(2026-12-06 사용자 - 가공한 시각화): 시작 + 수입 - 지출 + 그 밖의 변화 = 끝(GLOSSARY.md). 수입 · 지출을 못 받으면 뺀다. 자산 필터만 쓴다(검색 · 분류는 숨기되 주소에는 남긴다).
     달 칸은 그 달의 내역, 해 칸은 그 해의 월말 자산 현황, 종류 칸은 그 종류의 자산으로 거른 내역으로 간다. --%>
!{ var book = page.book(); }
!{ var result = page.result(); }
!{ boolean yearUnit = page.yearUnit(); }
!{ String cur = page.base(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.stats"); }
!{ var current = Period.currentMonth(book.monthStartDay()); }
<%-- 해 단추는 내역이 든 마지막 해로 간다. 새 해가 막 열린 가계부의 올해는 0 뿐이다 --%>
!{ var latest = Period.filling(current, enteredUntil, book.monthStartDay()); }
!{ String label = BookkeepingView.msg("bookkeeping.stats.mode.balance") + " · " + (yearUnit ? BookkeepingView.msg("bookkeeping.stats.balance.year") : BookkeepingView.msg("bookkeeping.nav.yearOption", String.valueOf(page.year()))); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title + " " + label,
	bookId = book.id(),
	bookName = book.name(),
	active = "stats",
	ctx = ctx,
	content = @`
		@template.bookkeeping.fragments.statsHeader(bookId = book.id(), label = label, enteredUntil = enteredUntil != null && (yearUnit || Period.monthOf(enteredUntil, book.monthStartDay()).getYear() == page.year()) ? enteredUntil : null, synced = synced)

		<div class="flex flex-wrap items-center gap-3 mb-4 print:hidden">
			@template.bookkeeping.fragments.statsTabs(active = "balance", monthHref = page.flowHref(false), yearHref = page.flowHref(true), balanceHref = page.href(yearUnit, page.year()))
			<nav class="join" aria-label="${BookkeepingView.msg("bookkeeping.stats.balance.unit")}">
				<a class="join-item btn btn-sm ${yearUnit ? "btn-outline" : "btn-primary"}" aria-current="${yearUnit ? null : "page"}" href="${page.href(false, page.year())}">${BookkeepingView.msg("bookkeeping.stats.balance.month")}</a>
				<a class="join-item btn btn-sm ${yearUnit ? "btn-primary" : "btn-outline"}" aria-current="${yearUnit ? "page" : null}" href="${page.href(true, page.year())}">${BookkeepingView.msg("bookkeeping.stats.balance.year")}</a>
			</nav>
			@if(!yearUnit)
				@template.bookkeeping.fragments.monthNav(action = "/bookkeeping/" + book.id() + "/stats", years = page.years(), year = page.year(), prevHref = page.href(false, page.year() - 1), nextHref = page.href(false, page.year() + 1), todayHref = page.year() == latest.getYear() ? null : page.href(false, latest.getYear()), todayLabel = BookkeepingView.msg(latest.getYear() == current.getYear() ? "bookkeeping.nav.thisYear" : "bookkeeping.nav.latest"), keep = page.navKeep(), yearName = "year")
			@endif
		</div>

		@template.bookkeeping.fragments.entrySearch(f = page.filter(), base = book.baseCurrency())

		@if(result == null)
			@template._components.emptyState(message = BookkeepingView.msg(page.kindAssets().isEmpty() ? "bookkeeping.assets.empty" : "bookkeeping.stats.balance.unavailable"), boxed = true)
		@else
			!{ var points = result.points(); }
			!{ var last = points.get(points.size() - 1); }
			@if(!result.missing().isEmpty())
				<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", result.missing()))}</span></p>
			@endif

			<section aria-labelledby="bk-bal-summary" class="mb-6">
				<h2 id="bk-bal-summary" class="sr-only">${label}</h2>
				@template._components.ui.statStrip(inline = true, content = @`
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.stats.balance.assets") + " (" + cur + ")", value = BookkeepingView.amount(last.assets(), cur))
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.assets.liabilities"), value = BookkeepingView.amount(last.liabilities(), cur))
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.assets.net"), value = BookkeepingView.amount(last.net(), cur), tone = last.net().signum() < 0 ? "text-error" : "", subBefore = page.changeLabel() + " ", subAmount = (page.change(points.size() - 1).signum() > 0 ? "+" : "") + BookkeepingView.amount(page.change(points.size() - 1), cur))
				`)
			</section>

			!{ var links = points.stream().map(page::cellHref).toList(); }
			@template._components.ui.chartBesideTable(
				chartId = "bk-bal-trend",
				chartTitle = BookkeepingView.msg("bookkeeping.stats.balance.trend") + " (" + cur + ")",
				chart = @`<canvas data-bk-chart="bar" data-bk-links="${StatsView.linksJson(links)}" data-bk-data="${NetWorthView.linesJson(points, BookkeepingView.msg("bookkeeping.stats.balance.assets"), BookkeepingView.msg("bookkeeping.assets.net"))}" role="img" aria-label="${BookkeepingView.msg("bookkeeping.stats.balance.trend")}"></canvas>`,
				tableId = "bk-bal-table",
				tableTitle = BookkeepingView.msg(yearUnit ? "bookkeeping.stats.balance.table.year" : "bookkeeping.stats.balance.table.month"),
				table = @`
					<table class="table data-table" aria-labelledby="bk-bal-table">
						<thead>
							<tr>
								<th scope="col">${BookkeepingView.msg(yearUnit ? "bookkeeping.period.unit.YEAR" : "bookkeeping.period.unit.MONTH")}</th>
								<%-- 총 자산은 순자산에 부채를 더한 값이고 위 그래프에도 있다 - 좁은 화면에서는 전월 대비가 잘리지 않게 뺀다 --%>
								<th scope="col" class="text-right max-sm:hidden">${BookkeepingView.msg("bookkeeping.stats.balance.assets")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.assets.liabilities")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.assets.net")}</th>
								<th scope="col" class="text-right">${page.changeLabel()}</th>
							</tr>
						</thead>
						<tbody>
							@for(int i = 0; i < points.size(); i++)
								!{ var p = points.get(i); }
								!{ var change = page.change(i); }
								<tr>
									<th scope="row" class="font-normal whitespace-nowrap max-sm:min-w-0"><a class="link link-hover" href="${page.cellHref(p)}">${yearUnit ? BookkeepingView.msg("bookkeeping.nav.yearOption", p.label()) : BookkeepingView.msg("bookkeeping.nav.monthOption", p.month().getMonthValue())}</a></th>
									<td class="text-right amount-value max-sm:hidden">${BookkeepingView.amount(p.assets(), cur)}</td>
									<td class="text-right amount-value">${BookkeepingView.amount(p.liabilities(), cur)}</td>
									<td class="text-right amount-value ${p.net().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(p.net(), cur)}</td>
									<td class="text-right amount-value ${change.signum() < 0 ? "text-error" : ""}">${change.signum() > 0 ? "+" : ""}${BookkeepingView.amount(change, cur)}</td>
								</tr>
							@endfor
						</tbody>
						<%-- 대비 칸의 합 = 기간 동안 순자산이 바뀐 양. 잔액 칸은 더하면 뜻이 없어 비운다(2026-12-06 사용자). --%>
						!{ var periodChange = result.netChange(); }
						<tfoot>
							<tr>
								<th scope="row">${BookkeepingView.msg("bookkeeping.stats.balance.periodTotal")}</th>
								<td class="max-sm:hidden"></td>
								<td></td>
								<td></td>
								<td class="text-right font-semibold amount-value ${periodChange.signum() < 0 ? "text-error" : ""}">${periodChange.signum() > 0 ? "+" : ""}${BookkeepingView.amount(periodChange, cur)}</td>
							</tr>
						</tfoot>
					</table>
				`)

			@if(page.flow() != null)
				!{ var flow = page.flow(); }
				!{ String flowTitle = BookkeepingView.msg("bookkeeping.stats.balance.flow"); }
				!{ var flowLabels = java.util.List.of(BookkeepingView.msg("bookkeeping.stats.balance.flow.start"), BookkeepingView.msg("bookkeeping.summary.income"), BookkeepingView.msg("bookkeeping.summary.expense"), BookkeepingView.msg("bookkeeping.stats.balance.flow.other"), BookkeepingView.msg("bookkeeping.stats.balance.flow.end")); }
				!{ var flowAmounts = java.util.List.of(flow.start(), flow.income(), flow.expense().negate(), flow.other(), flow.end()); }
				@template._components.ui.chartBesideTable(
					chartId = "bk-bal-flow",
					chartTitle = flowTitle + " (" + cur + ")",
					chart = @`<canvas data-bk-chart="bar" data-bk-data="${NetWorthView.flowJson(flow, flowLabels, flowTitle)}" role="img" aria-label="${flowTitle}"></canvas>`,
					tableId = "bk-bal-flow-table",
					tableTitle = BookkeepingView.msg("bookkeeping.stats.balance.flow.table"),
					table = @`
						<table class="table data-table" aria-labelledby="bk-bal-flow-table">
							<tbody>
								@for(int i = 0; i < flowLabels.size(); i++)
									!{ var v = flowAmounts.get(i); }
									!{ boolean step = i > 0 && i < flowLabels.size() - 1; }
									<tr>
										<th scope="row" class="font-normal">${flowLabels.get(i)}</th>
										<td class="text-right amount-value ${v.signum() < 0 ? "text-error" : ""} ${step ? "" : "font-semibold"}">${step && v.signum() > 0 ? "+" : ""}${BookkeepingView.amount(v, cur)}</td>
									</tr>
								@endfor
							</tbody>
						</table>
						<p class="px-4 py-2 text-xs opacity-70">${BookkeepingView.msg("bookkeeping.stats.balance.flow.note")}</p>
					`)
			@endif

			@if(!page.kinds().isEmpty())
				<section aria-labelledby="bk-bal-kind" class="mb-6">
					<h2 data-page-section id="bk-bal-kind" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.stats.balance.byKind")}</h2>
					@template._components.card(bodyClass = "p-0 gap-0", cssClass = "", body = @`<div class="overflow-x-auto" data-scroll-end>
						<table class="table data-table text-xs" aria-labelledby="bk-bal-kind">
							<thead>
								<tr>
									<th scope="col" class="sticky left-0 z-1 bg-base-100">${BookkeepingView.msg("bookkeeping.settings.asset.kind")}</th>
									@for(var p : points)
										<th scope="col" class="text-right whitespace-nowrap">${yearUnit ? BookkeepingView.msg("bookkeeping.nav.yearOption", p.label()) : BookkeepingView.msg("bookkeeping.nav.monthOption", String.valueOf(p.month().getMonthValue()))}</th>
									@endfor
								</tr>
							</thead>
							<tbody>
								@for(var k : page.kinds())
									<tr>
										<th scope="row" class="sticky left-0 z-1 bg-base-100 font-normal whitespace-nowrap">${BookkeepingView.msg("bookkeeping.assetKind." + k.name())}</th>
										@for(var p : points)
											!{ var v = p.kinds().get(k); }
											<td class="text-right whitespace-nowrap amount-value">
												@if(v != null)
													<a class="hover:underline" href="${page.kindHref(p, k)}">${BookkeepingView.amount(v, cur)}</a>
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
