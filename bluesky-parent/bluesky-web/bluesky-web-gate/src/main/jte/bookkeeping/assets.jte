@import net.luversof.web.gate.util.Sparkline
@import net.luversof.web.gate.bookkeeping.constant.AssetKind
@import net.luversof.web.gate.bookkeeping.support.AssetGroups
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.CardBillView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book
@param java.util.Map<java.util.UUID, java.util.List<java.math.BigDecimal>> sparks = java.util.Map.of()
@param Book book
@param AssetGroups.Page page
@param CardBillView cardBills = null
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 자산 화면: 종류별 자산과 잔액. 금액은 색 없이 부호로(음수 = 카드 · 대출 잔액). 자산을 누르면 월 화면에서 그 자산의 내역만 본다. --%>
!{ String title = BookkeepingView.msg("bookkeeping.title.assets"); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "assets",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = book.name(), description = title)

		@if(page.groups().isEmpty())
			@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.assets.empty"), boxed = true)
		@else
			<section aria-labelledby="bk-assets-total-title" class="mb-4">
				<div class="flex items-center justify-between gap-2 mb-1">
					<h2 id="bk-assets-total-title" class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.assets.total")}</h2>
					<a href="/bookkeeping/${book.id().toString()}/networth" class="link text-sm tap-target-24">${BookkeepingView.msg("bookkeeping.nav.networth")}</a>
				</div>
				<div class="flex flex-wrap gap-x-6 gap-y-1">
					@for(var t : page.totals())
						<p class="text-xl font-semibold amount-value">${BookkeepingView.amount(t.amount(), t.currency())} <span class="text-sm font-normal text-base-content/60">${t.currency()}</span></p>
					@endfor
				</div>
				<%-- 체크카드는 목록에서 잔액 대신 이번 달 사용액을 보인다. 사용 누적(음수)은 연결 계좌에서 빠지지 않은 돈이라 총액에 그대로 들어 있다 - 여기 밝힌다(2026-12-03). --%>
				@for(var d : page.debitUsage())
					<p class="text-xs text-base-content/60 mt-1">${BookkeepingView.msg("bookkeeping.assets.debitUsage")} <span class="amount-value">${BookkeepingView.amount(d.amount(), d.currency())} ${d.currency()}</span> · ${BookkeepingView.msg("bookkeeping.assets.debitUsageNote")}</p>
				@endfor
			</section>

			<%-- 종류별 묶음: lg 2단 · 2xl 3단(PC 화면 폭을 쓴다). 격자(grid)로 두면 줄 높이가 가장 긴 묶음을 따라
			     짧은 묶음 아래에 빈 칸이 크게 남았다(2026-12-01 현금 2줄 · 투자 8줄 → 기타가 투자 끝 아래로 밀림). 단(columns)으로 위에서부터 채운다. --%>
			<div class="lg:columns-2 2xl:columns-3 gap-x-6">
				@for(var g : page.groups())
					!{ String groupTitle = BookkeepingView.msg("bookkeeping.assetKind." + g.kind().name()); }
					<section aria-labelledby="bk-kind-${g.kind().name()}" class="mb-4 break-inside-avoid">
						<div class="flex flex-wrap items-baseline justify-between gap-2 mb-1">
							<h2 id="bk-kind-${g.kind().name()}" class="text-base font-semibold">${groupTitle}</h2>
							<p class="text-sm text-base-content/60">
								@for(var s : g.kind() == AssetKind.DEBIT_CARD ? java.util.List.<AssetGroups.CurrencyAmount>of() : g.subtotals())
									<span class="amount-value ml-3">${BookkeepingView.amount(s.amount(), s.currency())} ${s.currency()}</span>
								@endfor
							</p>
						</div>
						@template._components.ui.tableCard(body = @`<ul class="divide-y divide-base-200">
							@for(var a : g.assets())
								<li>
									<a href="${BookkeepingView.href(book.id(), null, "assetId", a.asset().id().toString())}" class="flex items-center gap-3 px-3 py-2 hover:bg-base-200">
										<span class="min-w-0 flex-1">
											<span class="block truncate text-sm" title="${a.asset().name()}">${a.asset().name()}</span>
											@if(a.asset().kind() == AssetKind.CREDIT_CARD && a.asset().paymentDay() != null)
												<span class="block text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.assets.paymentDay", a.asset().paymentDay())}</span>
											@endif
											@if(a.asset().kind() == AssetKind.DEBIT_CARD && page.name(a.asset().linkedAssetId()) != null)
												<span class="block text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.assets.debitLinked", page.name(a.asset().linkedAssetId()))}</span>
											@endif
											@if(a.asset().kind() == AssetKind.CREDIT_CARD && cardBills != null && cardBills.has(a.asset().id()))
												<span class="block text-xs text-base-content/60 amount-value">${BookkeepingView.msg("bookkeeping.assets.cardBill", BookkeepingView.amount(cardBills.thisMonth(a.asset().id()), a.asset().currency()), BookkeepingView.amount(cardBills.nextMonth(a.asset().id()), a.asset().currency()))}</span>
											@endif
										</span>
										!{ var spark = sparks.get(a.asset().id()); }
										@if(a.asset().kind() == AssetKind.DEBIT_CARD)
											<%-- 체크카드: 잔액(사용 누적 음수) 대신 이번 달 사용액. 누적은 늘 내려가기만 해 추이선도 그리지 않는다(2026-12-03) --%>
											!{ var used = AssetGroups.monthUsage(spark); }
											<span class="shrink-0 text-right text-sm amount-value">${BookkeepingView.msg("bookkeeping.assets.debitMonth", used == null ? "-" : BookkeepingView.amount(used, a.asset().currency()))} <span class="text-xs text-base-content/60">${a.asset().currency()}</span></span>
										@else
											!{ String points = spark == null ? null : Sparkline.points(spark); }
											@if(points != null)
												!{ int dir = Sparkline.direction(spark); }
												<%-- 최근 12개월 월말 잔액 추이(2026-12-02). 장식 - 정확한 값은 자산 추이 화면 --%>
												@template._components.ui.sparkline(points = points, tone = dir > 0 ? "text-success" : dir < 0 ? "text-error" : "text-base-content/40", cssClass = "amount-chart")
											@endif
											<span class="shrink-0 text-right text-sm font-semibold amount-value">${BookkeepingView.amount(a.balance(), a.asset().currency())} <span class="text-xs font-normal text-base-content/60">${a.asset().currency()}</span></span>
										@endif
									</a>
								</li>
							@endfor
						</ul>`)
					</section>
				@endfor
			</div>
		@endif

		@if(cardBills != null && cardBills.failed())
			<p role="status" class="mt-2 text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.assets.cardBill.unavailable")}</p>
		@endif

		@if(!page.hidden().isEmpty())
			<details class="mt-6">
				<summary class="tap-target-24 cursor-pointer text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.assets.hidden", page.hidden().size())}</summary>
				@template._components.ui.tableCard(cssClass = "mt-2", body = @`<ul class="divide-y divide-base-200">
					@for(var a : page.hidden())
						<li>
							<a href="${BookkeepingView.href(book.id(), null, "assetId", a.asset().id().toString())}" class="flex items-center gap-3 px-3 py-2 hover:bg-base-200 text-base-content/70">
								<span class="min-w-0 flex-1 truncate text-sm" title="${a.asset().name()}">${a.asset().name()}</span>
								<span class="shrink-0 text-sm amount-value">${BookkeepingView.amount(a.balance(), a.asset().currency())} ${a.asset().currency()}</span>
							</a>
						</li>
					@endfor
				</ul>`)
			</details>
		@endif
	`
)
