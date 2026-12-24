@import net.luversof.web.gate.bookkeeping.constant.AssetKind
@import net.luversof.web.gate.bookkeeping.support.AssetGroups
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.support.CardBillView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book
@import net.luversof.web.gate.view.PageContext
@param java.util.Map<java.util.UUID, java.util.List<java.math.BigDecimal>> monthEnds = java.util.Map.of()
@param Book book
@param AssetGroups.Page page
@param CardBillView cardBills = null
@param java.util.List<net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance> assets = java.util.List.of()
@param java.util.UUID editAsset = null
@param boolean manage = false
@param boolean synced = false
@param java.util.List<String> currencies = java.util.List.of()
@param net.luversof.web.gate.bookkeeping.controller.BookkeepingAssetViewController.Worth worth = null
@param String error = null
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

<%-- 자산 화면: 지금의 순자산 · 자산 · 부채(기준통화 환산), 종류별 자산과 잔액, 아래에 자산 관리(추가 · 수정). 시간에 따른 변화(그래프 · 추이선)는
     통계의 자산 현황이 맡는다(2026-12-05). 금액은 색 없이 부호로(음수 = 카드 · 대출 잔액). 자산을 누르면 내역에서 그 자산의 내역만 본다. --%>
!{ String title = BookkeepingView.msg("bookkeeping.title.assets"); }
<%-- 잔액 옆 통화는 기준통화가 아닐 때만 - 다른 화면의 금액 규칙과 같다(모두 기준통화면 줄마다 "KRW" 가 붙어 군더더기였다, 2026-12-08). --%>
!{ String base = book.baseCurrency(); }
@template._layout.bookkeepingLayout(
	title = book.name() + " " + title,
	bookId = book.id(),
	bookName = book.name(),
	active = "assets",
	ctx = ctx,
	content = @`
		@template._components.pageHeader(title = title)
		@if(error != null)
			@template._components.alert(message = error)
		@endif
		@if(worth != null)
			!{ var w = worth.result(); }
			<section aria-labelledby="bk-worth-title" class="mb-6">
				<h2 id="bk-worth-title" class="sr-only">${BookkeepingView.msg("bookkeeping.assets.net")}</h2>
				@template._components.ui.statStrip(inline = true, content = @`
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.assets.net") + " (" + worth.base() + ")", tip = BookkeepingView.msg("bookkeeping.help.netWorth"), value = BookkeepingView.amount(w.net(), worth.base()), tone = w.net().signum() < 0 ? "text-error" : "")
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.assets.positive"), value = BookkeepingView.amount(w.assets(), worth.base()))
					@template._components.ui.statCard(label = BookkeepingView.msg("bookkeeping.assets.liabilities"), value = BookkeepingView.amount(w.liabilities(), worth.base()))
				`)
				@if(!w.missing().isEmpty())
					<p role="status" class="mt-2 text-xs"><span class="badge badge-warning badge-sm">${BookkeepingView.msg("bookkeeping.stats.fxMissing", String.join(", ", w.missing()))}</span></p>
				@endif
			</section>
		@endif

		@if(page.groups().isEmpty())
			@template._components.emptyState(message = BookkeepingView.msg("bookkeeping.assets.empty"), boxed = true)
		@else
			<%-- 총액이 순자산 요약의 "자산"과 같은 통화 · 같은 금액이면 같은 숫자를 세 번 크게 보이게 되어 뺀다(2026-12-08).
			     숨긴 자산 · 외화가 있어 값이 다를 때만 보인다. --%>
			!{ boolean totalShown = worth == null || page.totals().size() != 1 || !page.totals().get(0).currency().equals(worth.base()) || page.totals().get(0).amount().compareTo(worth.result().assets()) != 0; }
			@if(totalShown)
			<section aria-labelledby="bk-assets-total-title" class="mb-4">
				<div class="flex items-center justify-between gap-2 mb-1">
					<div class="flex items-center gap-1">
						<h2 id="bk-assets-total-title" class="text-sm text-base-content/60">${BookkeepingView.msg("bookkeeping.assets.total")}</h2>
						@template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.assetsTotal"))
					</div>
				</div>
				<div class="flex flex-wrap gap-x-6 gap-y-1">
					@for(var t : page.totals())
						<p class="text-xl font-semibold amount-value">${BookkeepingView.amount(t.amount(), t.currency())} <span class="text-sm font-normal text-base-content/60">${t.currency()}</span></p>
					@endfor
				</div>
			</section>
			@endif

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
									<span class="amount-value ml-3">${BookkeepingView.amount(s.amount(), s.currency(), base)}</span>
								@endfor
							</p>
						</div>
						@template._components.card(bodyClass = "p-0 gap-0", cssClass = "", body = @`<ul class="divide-y divide-base-200">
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
										@if(a.asset().kind() == AssetKind.DEBIT_CARD)
											<%-- 체크카드: 잔액(사용 누적 음수) 대신 이번 달 사용액(2026-12-03) --%>
											!{ var used = AssetGroups.monthUsage(monthEnds.get(a.asset().id())); }
											<span class="shrink-0 text-right text-sm amount-value">${BookkeepingView.msg("bookkeeping.assets.debitMonth", used == null ? "-" : BookkeepingView.amount(used, a.asset().currency()))}@if(!a.asset().currency().equals(base)) <span class="text-xs text-base-content/60">${a.asset().currency()}</span>@endif</span>
										@else
											<span class="shrink-0 text-right text-sm font-semibold amount-value">${BookkeepingView.amount(a.balance(), a.asset().currency())}@if(!a.asset().currency().equals(base)) <span class="text-xs font-normal text-base-content/60">${a.asset().currency()}</span>@endif</span>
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
				@template._components.card(cssClass = "mt-2", bodyClass = "p-0 gap-0", body = @`<ul class="divide-y divide-base-200">
					@for(var a : page.hidden())
						<li>
							<a href="${BookkeepingView.href(book.id(), null, "assetId", a.asset().id().toString())}" class="flex items-center gap-3 px-3 py-2 hover:bg-base-200 text-base-content/70">
								<span class="min-w-0 flex-1 truncate text-sm" title="${a.asset().name()}">${a.asset().name()}</span>
								<span class="shrink-0 text-sm amount-value">${BookkeepingView.amount(a.balance(), a.asset().currency(), base)}</span>
							</a>
						</li>
					@endfor
				</ul>`)
			</details>
		@endif

		@template.bookkeeping.fragments.assetEditor(book = book, assets = assets, editAsset = editAsset, manage = manage, synced = synced, currencies = currencies)
	`
)
