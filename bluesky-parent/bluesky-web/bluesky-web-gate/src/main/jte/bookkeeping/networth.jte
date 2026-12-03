@import net.luversof.web.gate.bookkeeping.support.Period
@import java.util.EnumMap
@import net.luversof.web.gate.bookkeeping.constant.AssetKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.NetWorthView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.NetWorthPage
@param NetWorthPage page
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 자산 추이(순자산): 공통 기간의 칸마다 그 칸 마지막 달 끝의 잔액. 자산 종류별 막대(플러스)와 부채 막대(마이너스)를 쌓고 순자산 선.
     아래 표는 자산별 시작(시작 달 바로 앞 달 끝) · 끝 잔액(자산 통화) - Firefly III 기간 리포트처럼. 금액은 기준통화 환산. --%>
!{ var book = page.book(); }
!{ var period = page.period(); }
!{ var r = page.result(); }
!{ String cur = book.baseCurrency(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.networth"); }
!{ String base = "/bookkeeping/" + book.id() + "/networth"; }
!{ String unitLabel = BookkeepingView.msg("bookkeeping.period.unit." + period.unit().name()); }
!{ String chartTitle = BookkeepingView.msg("bookkeeping.networth.chart", unitLabel); }
!{ var kindLabels = new EnumMap<AssetKind, String>(AssetKind.class); }
!{ for (var k : AssetKind.values()) { kindLabels.put(k, BookkeepingView.msg("bookkeeping.assetKind." + k.name())); } }
!{ var change = r.netChange(); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "networth",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = book.name(), description = title + " · " + period.label())

		@template.bookkeeping.fragments.periodBar(period = period, path = base, current = Period.currentMonth(book.monthStartDay()))

		@if(!r.missing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", r.missing()))}</span></p>
		@endif

		<section aria-labelledby="bk-nw-summary" class="mb-6">
			<h2 id="bk-nw-summary" class="sr-only">${BookkeepingView.msg("bookkeeping.summary.title")}</h2>
			@template._components.ui.statStrip(cols = "grid-cols-2 lg:grid-cols-4", content = @`
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.networth.net"), value = BookkeepingView.amount(r.net(), cur), tone = r.net().signum() < 0 ? "text-error" : "")
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.networth.assets"), value = BookkeepingView.amount(r.assets(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.networth.liabilities"), value = BookkeepingView.amount(r.liabilities(), cur), tone = r.liabilities().signum() < 0 ? "text-error" : "")
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.networth.change"), value = (change.signum() > 0 ? "+" : "") + BookkeepingView.amount(change, cur), tone = change.signum() < 0 ? "text-error" : change.signum() > 0 ? "text-success" : "")
			`)
			<p class="mt-2 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.networth.help", cur)}</p>
		</section>

		@if(page.selected() != null)
			!{ var sel = page.selected(); }
			<%-- 자산 하나의 잔액 추이(표에서 이름을 누르면, 2026-12-02 - 개편안의 "자산 하나를 고르면 그 자산의 잔액 선") --%>
			<section aria-labelledby="bk-nw-asset" class="mb-6">
				<div class="flex flex-wrap items-center justify-between gap-2 mb-2">
					<h2 id="bk-nw-asset" class="text-base font-semibold">${BookkeepingView.msg("bookkeeping.networth.assetTrend", sel.name())} (${sel.currency()})</h2>
					<div class="flex gap-2">
						<a class="btn btn-sm" href="${BookkeepingView.href(book.id(), null, "assetId", sel.id().toString())}">${BookkeepingView.msg("bookkeeping.networth.assetEntries")}</a>
						<a class="btn btn-sm btn-ghost" href="${period.href(base)}">${BookkeepingView.msg("bookkeeping.networth.assetClose")}</a>
					</div>
				</div>
				@template._components.ui.card(bodyClass = "p-4", body = @`
					<div class="w-full overflow-x-auto">
						<div class="chart-box min-w-[20rem] h-56">
							<canvas data-bk-chart="bar" data-bk-data="${NetWorthView.lineJson(page.selectedPoints(), sel.name())}" role="img" aria-label="${BookkeepingView.msg("bookkeeping.networth.assetTrend", sel.name())}"></canvas>
						</div>
					</div>
				`)
			</section>
		@endif

		<section aria-labelledby="bk-nw-chart" class="mb-6">
			<h2 id="bk-nw-chart" class="text-base font-semibold mb-2">${chartTitle} (${cur})</h2>
			@template._components.ui.card(bodyClass = "p-4", body = @`
				<div class="w-full overflow-x-auto">
					<div class="chart-box min-w-[20rem] h-72">
						<canvas data-bk-chart="bar" data-bk-data="${NetWorthView.chartJson(r.points(), kindLabels, BookkeepingView.msg("bookkeeping.networth.liabilities"), BookkeepingView.msg("bookkeeping.networth.net"))}" role="img" aria-label="${chartTitle}"></canvas>
					</div>
				</div>
			`)
		</section>

		<section aria-labelledby="bk-nw-table" class="mb-6">
			<h2 id="bk-nw-table" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.networth.table")}</h2>
			@if(r.rows().isEmpty())
				@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.assets.empty"), boxed = true)
			@else
				@template._components.ui.tableCard(body = @`<div class="overflow-x-auto">
					<table class="table data-table" aria-labelledby="bk-nw-table">
						<thead>
							<tr>
								<th scope="col">${BookkeepingView.msg("bookkeeping.field.asset")}</th>
								<th scope="col">${BookkeepingView.msg("bookkeeping.settings.asset.kind")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.networth.start")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.networth.end")}</th>
								<th scope="col" class="text-right">${BookkeepingView.msg("bookkeeping.networth.delta")}</th>
							</tr>
						</thead>
						<tbody>
							@for(var row : r.rows())
								!{ String c = row.asset().currency(); }
								!{ var d = row.change(); }
								<tr class="${row.asset().hidden() ? "text-base-content/60" : ""}">
									<th scope="row" class="font-normal wrap-anywhere"><a class="link tap-target-24" href="${period.href(base, "asset", row.asset().id().toString())}" aria-current="${page.selected() != null && page.selected().id().equals(row.asset().id()) ? "true" : null}">${row.asset().name()}</a></th>
									<td class="whitespace-nowrap">${BookkeepingView.msg("bookkeeping.assetKind." + row.asset().kind().name())}</td>
									<td class="text-right amount-value whitespace-nowrap">${BookkeepingView.amount(row.start(), c)}@if(!c.equals(cur)) <span class="text-xs text-base-content/60">${c}</span>@endif</td>
									<td class="text-right amount-value whitespace-nowrap ${row.end().signum() < 0 ? "text-error" : ""}">${BookkeepingView.amount(row.end(), c)}@if(!c.equals(cur)) <span class="text-xs text-base-content/60">${c}</span>@endif</td>
									<td class="text-right amount-value whitespace-nowrap ${d.signum() < 0 ? "text-error" : d.signum() > 0 ? "text-success" : ""}">${d.signum() > 0 ? "+" : ""}${BookkeepingView.amount(d, c)}</td>
								</tr>
							@endfor
						</tbody>
					</table>
				</div>`)
			@endif
		</section>

		@template.bookkeeping.fragments.charts()
	`
)
