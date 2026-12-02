@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingStatsViewController.ReportPage
@param ReportPage page
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 월간 리포트: 한 달을 한 장으로(뱅크샐러드 머니리포트 · Monarch 월간 리뷰). 핵심 숫자(지난달과 함께) · 순자산 변화 ·
     지출 · 수입 분류별(전월 대비, 지출은 예산 열) · 가장 큰 지출. 분류별 조각은 분류별 화면과 같은 것을 쓴다(링크도 그 화면으로). --%>
!{ var book = page.book(); }
!{ var month = page.range().month(); }
!{ String cur = book.baseCurrency(); }
!{ String title = BookkeepingView.msg("bookkeeping.title.report"); }
!{ String base = "/bookkeeping/" + book.id(); }
!{ var now = page.now(); }
!{ var before = page.before(); }
!{ var rate = now.savingsRate(); }
!{ var worthChange = page.netWorth().subtract(page.netWorthBefore()); }
!{ String lastWord = BookkeepingView.msg("bookkeeping.report.vsLast", ""); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "report",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(
			title = book.name(),
			description = title + " · " + BookkeepingView.monthLabel(month) + " (" + BookkeepingView.rangeLabel(page.range()) + ")",
			actions = @`
				<div class="flex flex-wrap items-center gap-2">
					<a href="${base}/report?month=${month.minusMonths(1).toString()}" class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.month.prev")}</a>
					<a href="${base}/report?month=${month.plusMonths(1).toString()}" class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.month.next")}</a>
					@template.bookkeeping.fragments.monthPicker(action = base + "/report", month = month)
					<a href="${BookkeepingView.href(book.id(), month)}" class="btn btn-sm">${BookkeepingView.msg("bookkeeping.report.entries")}</a>
				</div>
			`
		)

		@if(!page.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", page.fxMissing()))}</span></p>
		@endif

		<section aria-labelledby="bk-rp-kpi" class="mb-6">
			<h2 id="bk-rp-kpi" class="sr-only">${BookkeepingView.msg("bookkeeping.summary.title")}</h2>
			@template._components.ui.statStrip(cols = "grid-cols-2 xl:grid-cols-5", content = @`
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.income"), value = BookkeepingView.amount(now.income(), cur), subBefore = lastWord, subAmount = BookkeepingView.amount(before.income(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.expense"), value = BookkeepingView.amount(now.expense(), cur), subBefore = lastWord, subAmount = BookkeepingView.amount(before.expense(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.net"), value = BookkeepingView.amount(now.net(), cur), tone = now.net().signum() < 0 ? "text-error" : "", subBefore = lastWord, subAmount = BookkeepingView.amount(before.net(), cur))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.cashflow.savingsRate"), value = rate == null ? "-" : rate.toPlainString() + "%", amount = false, sub = before.savingsRate() == null ? "" : BookkeepingView.msg("bookkeeping.report.vsLast", before.savingsRate().toPlainString() + "%"))
				@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.report.netWorthChange"), value = (worthChange.signum() > 0 ? "+" : "") + BookkeepingView.amount(worthChange, cur), tone = worthChange.signum() < 0 ? "text-error" : worthChange.signum() > 0 ? "text-success" : "", subBefore = BookkeepingView.msg("bookkeeping.networth.net") + " ", subAmount = BookkeepingView.amount(page.netWorth(), cur), href = base + "/networth")
			`)
		</section>

		<div class="grid gap-6 xl:grid-cols-2 items-start mb-2">
			@for(var view : page.stats().kinds())
				@template.bookkeeping.fragments.statsKind(page = page.stats(), view = view, base = base + "/stats")
			@endfor
		</div>
		<p class="mb-6 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.stats.changeHelp", BookkeepingView.monthLabel(month.minusMonths(1)))}</p>

		<section aria-labelledby="bk-rp-top" class="mb-6">
			<h2 data-page-section id="bk-rp-top" class="text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.report.top")}</h2>
			@if(page.topExpenses().isEmpty())
				@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.stats.empty"), boxed = true, padding = "py-6")
			@else
				@template._components.ui.tableCard(body = @`<ol class="divide-y divide-base-200">
					@for(var e : page.topExpenses())
						!{ String c = BookkeepingView.assetCurrency(page.assetsById(), e.assetId()); }
						!{ String name = BookkeepingView.entryTitle(e, page.assetsById(), page.categoriesById()) + (e.content() != null && !e.content().isBlank() ? " · " + e.content() : ""); }
						<li><a href="${BookkeepingView.href(book.id(), net.luversof.web.gate.bookkeeping.support.Period.monthOf(e.entryDate(), book.monthStartDay()), "edit", e.id().toString())}" class="flex items-center gap-3 px-3 py-2 text-sm hover:bg-base-200">
							<span class="w-12 shrink-0 text-xs text-base-content/60">${e.entryDate().getMonthValue()}.${e.entryDate().getDayOfMonth()}</span>
							<span class="min-w-0 flex-1 truncate" title="${name}">${name}</span>
							<span class="shrink-0 amount-value font-semibold">${BookkeepingView.amount(e.amount(), c)}@if(!c.equals(cur)) <span class="text-xs font-normal text-base-content/60">${c}</span>@endif</span>
						</a></li>
					@endfor
				</ol>`)
			@endif
		</section>

		@template.bookkeeping.fragments.charts()
	`
)
