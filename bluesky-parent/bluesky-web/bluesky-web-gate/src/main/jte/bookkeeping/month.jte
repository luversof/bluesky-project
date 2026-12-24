@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.Period
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage
@import net.luversof.web.gate.view.PageContext
@param MonthPage page
@param String error = null
@param boolean recurringOpen = false
@param boolean synced = false
@param String recurringCycle = null
@param String recurringEnd = null
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

<%-- 내역(가계부 첫 화면, docs/design/bookkeeping-ui-v3.md): 한 칸 세로 배치 - 월 이동 → 수입 · 지출 · 합계 → 빠른 입력 줄 → 검색 · 필터 →
     날짜별 목록(최근 날짜 위, 반복 회차는 그 날에 "예정" 줄). 목록 | 달력 보기 전환. 검색어가 있으면 전체 기간이라 월 이동 · 빠른 입력이 숨는다.
     통계의 분류 → 내역은 여러 달(month ~ until)일 수 있다 - 그때도 월 이동 · 달력 · 빠른 입력 대신 월별 내역으로 가는 단추.
     오른쪽 칸(요약 · 환율 · 예산 · 반복)은 없앴다(2026-12-04 사용자 - 모바일처럼 작은 구역에 몰려 있었다): 환율은 설정, 예산은 통계. --%>
!{ var book = page.book(); }
!{ var month = page.range().month(); }
!{ String monthLabel = page.spanned() && page.span().month().isAfter(month) ? BookkeepingView.monthLabel(month) + " ~ " + BookkeepingView.monthLabel(page.span().month()) : BookkeepingView.monthLabel(month); }
!{ String base = "/bookkeeping/" + book.id(); }
!{ var current = Period.currentMonth(book.monthStartDay()); }
!{ String[] keepNav = Period.with(page.keepFilters(), "view", page.calendar() ? "calendar" : null); }
!{ String title = BookkeepingView.msg("bookkeeping.nav.month"); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + (page.search() ? BookkeepingView.msg("bookkeeping.search.result", BookkeepingView.searchWord(page.q())) : monthLabel),
	bookId = book.id(),
	bookName = book.name(),
	active = "month",
	ctx = ctx,
	content = @`
		@template._components.pageHeader(title = title, description = page.search() ? BookkeepingView.msg("bookkeeping.search.result", BookkeepingView.searchWord(page.q())) : monthLabel + " (" + (page.spanned() ? BookkeepingView.spanLabel(page.span()) : BookkeepingView.rangeLabel(page.range())) + ")")
		<%-- 입력 모달이 다시 열렸으면 오류는 모달 안에 - 본문은 모달에 가린다 --%>
		@if(error != null && !page.form().open())
			@template._components.alert(message = error)
		@endif

		<div class="flex flex-wrap items-center justify-between gap-3 mb-3 print:hidden">
			@if(page.search())
				<a href="${page.without("q", null)}" class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.search.backToMonth")}</a>
			@elseif(page.spanned())
				<div class="flex flex-wrap gap-2">
				<a href="${BookkeepingView.href(book.id(), page.span().month(), page.keepFilters())}" class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.search.backToMonth")}</a>
				@if(page.q() != null && !page.q().isBlank())
					<%-- 기간 안 검색(통계의 가게 → 내역)을 전체 기간으로 --%>
					<a href="${BookkeepingView.href(book.id(), null, page.keep())}" class="btn btn-sm btn-outline">${BookkeepingView.msg("bookkeeping.search.allTime")}</a>
				@endif
				</div>
			@else
				@template.bookkeeping.fragments.monthNav(action = base, years = page.years(), year = month.getYear(), month = month.getMonthValue(), prevHref = BookkeepingView.href(book.id(), month.minusMonths(1), keepNav), nextHref = BookkeepingView.href(book.id(), month.plusMonths(1), keepNav), todayHref = month.equals(current) ? null : BookkeepingView.href(book.id(), current, keepNav), todayLabel = BookkeepingView.msg("bookkeeping.nav.thisMonth"), keep = keepNav)
				<nav class="tabs tabs-box" aria-label="${BookkeepingView.msg("bookkeeping.view.label")}">
					<a class="tab ${page.calendar() ? "" : "tab-active"}" aria-current="${page.calendar() ? null : "page"}" href="${BookkeepingView.href(book.id(), month, page.keepFilters())}">${BookkeepingView.msg("bookkeeping.view.list")}</a>
					<a class="tab ${page.calendar() ? "tab-active" : ""}" aria-current="${page.calendar() ? "page" : null}" href="${BookkeepingView.href(book.id(), month, Period.with(page.keepFilters(), "view", "calendar"))}">${BookkeepingView.msg("bookkeeping.view.calendar")}</a>
				</nav>
			@endif
		</div>

		@if(page.truncated())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm h-auto">${BookkeepingView.msg("bookkeeping.search.truncated", net.luversof.web.gate.bookkeeping.httpexchange.EntryClient.SEARCH_LIMIT)}</span></p>
		@endif
		@if(!page.fxMissing().isEmpty())
			<p role="status" class="mb-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", page.fxMissing()))}</span></p>
		@endif
		<section aria-labelledby="bk-summary-title" class="mb-4">
			<h2 id="bk-summary-title" class="sr-only">${BookkeepingView.msg(page.search() || page.spanned() ? "bookkeeping.summary.titleShown" : "bookkeeping.summary.title")}</h2>
			@if(page.totals().isEmpty())
				@template._components.ui.statStrip(inline = true, content = @`
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.income"), value = BookkeepingView.amount(java.math.BigDecimal.ZERO, book.baseCurrency()))
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.expense"), value = BookkeepingView.amount(java.math.BigDecimal.ZERO, book.baseCurrency()))
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.net"), value = BookkeepingView.amount(java.math.BigDecimal.ZERO, book.baseCurrency()))
				`)
			@else
				<div class="grid gap-2">
					@for(var t : page.totals())
						!{ String suffix = page.totals().size() > 1 || !t.currency().equals(book.baseCurrency()) ? " (" + t.currency() + ")" : ""; }
						@template._components.ui.statStrip(inline = true, content = @`
							@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.income") + suffix, value = BookkeepingView.amount(t.income(), t.currency()))
							@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.expense") + suffix, value = BookkeepingView.amount(t.expense(), t.currency()))
							@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.summary.net") + suffix, value = BookkeepingView.amount(t.net(), t.currency()), tone = t.net().signum() < 0 ? "text-error" : "")
						`)
					@endfor
				</div>
			@endif
			<%-- 자산을 골라 볼 때: 합계에 안 드는 이체와, 그래서 남은 잔액. --%>
			@if(page.ledger() != null)
				!{ var ledger = page.ledger(); }
				<div class="mt-2">
					@template._components.ui.statStrip(inline = true, content = @`
						@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.ledger.opening"), value = BookkeepingView.amount(ledger.opening(), ledger.currency(), book.baseCurrency()), tone = ledger.opening().signum() < 0 ? "text-error" : "")
						@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.ledger.transfers"), value = ledger.transfersText(book.baseCurrency()))
						@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.ledger.closing"), value = BookkeepingView.amount(ledger.closing(), ledger.currency(), book.baseCurrency()), tone = ledger.closing().signum() < 0 ? "text-error" : "")
					`)
				</div>
			@endif
		</section>

		@if(!page.search() && !page.spanned())
			@template.bookkeeping.fragments.quickEntry(page = page)
		@endif

		<%-- 통계에서 고른 통화(그 통화 자산의 내역만, 또는 기준통화 환산 합계 - 통계 숫자와 합계를 맞춘다)는 다른 조건 칩과 같은 줄에, ✕ 로 푼다. --%>
		@template.bookkeeping.fragments.entrySearch(
			f = page.filter(),
			base = book.baseCurrency(),
			extraChip = page.currency() == null ? null : @`<a href="${page.withoutCurrency()}" class="badge badge-outline gap-1" aria-label="${BookkeepingView.msg("bookkeeping.filter.remove", page.currencyLabel())}">${page.currencyLabel()} ✕</a>`,
			clearHref = page.currency() == null ? null : page.cleared())

		@if(page.calendar())
			@template.bookkeeping.fragments.calendar(page = page)
		@endif
		@template.bookkeeping.fragments.entries(page = page, synced = synced)

		@if(page.form().open())
			@template.bookkeeping.fragments.entryModal(page = page, synced = synced, error = error, recurringOpen = recurringOpen, recurringCycle = recurringCycle, recurringEnd = recurringEnd)
		@endif
		@template.bookkeeping.fragments.entryCarry()
		@template.bookkeeping.fragments.categoryFill(bookId = book.id())
	`
)
