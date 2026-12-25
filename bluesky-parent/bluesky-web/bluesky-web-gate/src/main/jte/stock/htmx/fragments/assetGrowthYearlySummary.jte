@import java.util.List
@import net.luversof.web.gate.stock.util.StockMarketReturnUtil
@import java.time.LocalDate
@import java.util.NavigableMap
@import java.text.DecimalFormat
@import net.luversof.web.gate.stock.dto.response.TradeProfitYearlySummary
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import java.math.BigDecimal
@import java.text.MessageFormat
@import net.luversof.web.gate.stock.util.StockPeriodTotalUtil

@param List<TradeProfitYearlySummary> yearlySummaries = List.of()
<%-- 코스피200 총수익 지수. 비어 있으면 시장과 견주지 않는다. --%>
@param NavigableMap<LocalDate, Double> marketIndex = java.util.Collections.emptyNavigableMap()

!{
	DecimalFormat amountFormat = StockFormatUtil.wonFormat();
	String title = MessageUtil.getMessage("stock.asset.growth.yearly.title");
	String description = MessageUtil.getMessage("stock.asset.growth.yearly.desc");
	String yearLabel = MessageUtil.getMessage("stock.asset.growth.yearly.col.year");
	String twrLabel = MessageUtil.getMessage("stock.asset.growth.yearly.col.twr");
	String returnBasisNote = MessageUtil.getMessage("stock.asset.growth.yearly.return.basis");
	String profitLabel = MessageUtil.getMessage("stock.asset.growth.yearly.col.profit");
	String principalLabel = MessageUtil.getMessage("stock.asset.growth.yearly.col.principal");
	String closingLabel = MessageUtil.getMessage("stock.asset.growth.yearly.col.closing");
	String partialLabel = MessageUtil.getMessage("stock.asset.growth.yearly.partial");
	String gapTemplate = MessageUtil.getMessage("stock.asset.growth.yearly.gap");
	String totalLabel = MessageUtil.getMessage("stock.asset.growth.total.row");
	// 빈 칸의 "-" 가 낭독기에 뜻을 전하게 한다 — 이 표는 한 행에 다른 까닭이 없어 그 칸이 말해야 한다.
	String zeroAmountTitle = MessageUtil.getMessage("common.amount.zero.title");
	String noValueTitle = MessageUtil.getMessage("common.value.none");
}

@if(yearlySummaries != null && !yearlySummaries.isEmpty())
	@template._components.card(cssClass = "mb-4", bodyClass = "p-4 gap-3", body = @`
			<div class="space-y-1">
				<h3 class="card-title">${title}</h3>
				<p class="text-xs text-base-content/60">${description}</p>
			</div>
			!{var marketRates = yearlySummaries.stream().map(r -> StockMarketReturnUtil.returnPct(marketIndex, r.fromDate(), r.toDate(), r.summary())).toList();}
			!{Double marketTotal = StockMarketReturnUtil.chain(marketRates);}
			<div class="overflow-x-auto">
				<table class="table data-table phone-tight" aria-label="${title}">
					<%-- 열은 계산 흐름대로 원금 변동 · 손익 · 기말 평가액(= 전년 기말 + 원금 변동 + 손익) · 투자 수익률(2026-10-28 - 예전엔 수익률 · 손익 · 원금 변동 · 기말). --%>
					<thead>
						<tr>
							<th scope="col">${yearLabel}</th>
							@template._components.ui.numberHeader(label = principalLabel, tip = MessageUtil.getMessage("stock.asset.growth.yearly.tip.principal"), cssClass = "hidden sm:table-cell")
							@template._components.ui.numberHeader(label = profitLabel, tip = MessageUtil.getMessage("stock.asset.growth.summary.period.profit.desc"))
							@template._components.ui.numberHeader(label = closingLabel, tip = MessageUtil.getMessage("stock.asset.growth.yearly.tip.closing"), cssClass = "hidden sm:table-cell")
							@template._components.ui.numberHeader(label = twrLabel, tip = MessageUtil.getMessage("stock.asset.growth.summary.twr.desc"))
						</tr>
					</thead>
					<tbody>
						<%-- 표는 보유도 거래도 없던 해를 아예 내지 않는다. 그래서 연도가 건너뛴 자리가 생기는데,
							 그대로 두면 자료가 빠진 것처럼 보인다(실측 2026-08-24: 2010 다음이 2014 이고 기말이
							 0 에서 갑자기 뛴다. 2011~2013 은 거래 0건 · 배당 0건 · 보유 0 으로 실제로 빈 해다).
							 건너뛴 구간을 한 줄로 밝힌다. --%>
						!{Integer previousYear = null;}
						@for(TradeProfitYearlySummary row : yearlySummaries)
							@if(previousYear != null && previousYear - row.year() > 1)
								<tr data-yearly-gap="${(row.year() + 1) + "-" + (previousYear - 1)}">
									<td colspan="5" class="text-center text-2xs text-base-content/60">${MessageFormat.format(gapTemplate, String.valueOf(row.year() + 1), String.valueOf(previousYear - 1))}</td>
								</tr>
							@endif
							!{previousYear = row.year();}
							!{
								var s = row.summary();
								Double twr = s != null ? s.timeWeightedReturnPct() : null;
								BigDecimal profit = s != null ? s.periodProfit() : null;
								BigDecimal principal = s != null ? s.principalDelta() : null;
								BigDecimal closing = s != null ? s.closingValue() : null;
								boolean profitUp = profit != null && profit.signum() >= 0;
								boolean principalUp = principal != null && principal.signum() >= 0;
								// 원금 변동의 "-" 는 두 뜻이다 - 기록이 없거나(null) 그해 움직임이 없거나(0).
								String principalNoneTitle = principal == null ? noValueTitle : zeroAmountTitle;
							}
							<tr>
								<th scope="row" class="min-w-20 break-keep font-medium">
									${String.valueOf(row.year())}
									@if(!row.fullYear() && row.fromDate() != null && row.toDate() != null)
										<%-- 조회 기간에 잘린 해. 구간을 밝히지 않으면 그 해 전체 성과로 오해한다. --%>
										<div class="text-2xs font-normal leading-4 text-base-content/60">
											${partialLabel} <span class="whitespace-nowrap date-whole">${row.fromDate().toString().substring(5)}</span> ~ <span class="whitespace-nowrap date-whole">${row.toDate().toString().substring(5)}</span>
										</div>
									@endif
								</th>
								<td class="text-right tabular-nums hidden sm:table-cell">
									@if(principal != null && principal.signum() != 0)
										<span class="amount-value text-base-content/60">${principal.signum() == 0 ? "" : (principalUp ? "+" : "-")}₩${amountFormat.format(principal.abs())}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${principalNoneTitle}">-</span><span class="sr-only">${principalNoneTitle}</span>
									@endif
								</td>
								<td class="text-right tabular-nums">
									@if(profit != null)
										<span class="amount-value ${StockFormatUtil.amountTone(profit)}">${profit.signum() == 0 ? "" : (profitUp ? "+" : "-")}₩${amountFormat.format(profit.abs())}</span>
										@template.stock.htmx.fragments.components.narrowCellParts(firstLabel = principalLabel, firstText = principal == null ? "-" : StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(principal)), secondLabel = closingLabel, secondText = closing == null ? "-" : StockFormatUtil.compactKrw(StockFormatUtil.displayWon(closing)))
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${noValueTitle}">-</span><span class="sr-only">${noValueTitle}</span>
									@endif
								</td>
								<td class="text-right tabular-nums hidden sm:table-cell">
									@if(closing != null)
										<span class="amount-value text-base-content/70">₩${amountFormat.format(closing)}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${noValueTitle}">-</span><span class="sr-only">${noValueTitle}</span>
									@endif
								</td>
								<td class="text-right tabular-nums">
									@if(twr != null)
										<span class="font-semibold ${StockFormatUtil.rateTone(twr, 2)}">${StockFormatUtil.signedPct(twr, 2)}</span>
										@template.stock.fragments.marketGap(mine = twr, market = StockMarketReturnUtil.returnPct(marketIndex, row.fromDate(), row.toDate(), row.summary()))
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${noValueTitle}">-</span><span class="sr-only">${noValueTitle}</span>
									@endif
								</td>
							</tr>
						@endfor
					</tbody>
					<%-- 줄이 하나뿐이면 합계가 그 줄을 그대로 되풀이할 뿐이라 아무것도 더해 주지 않는다.
						 (실측 2026-09-03: '올해' 를 고르면 연도별 성과가 2026 한 줄인데 합계가 같은 수를 한 번 더 적었다) --%>
					@if(yearlySummaries.size() > 1)
						<%-- 전체 기간 줄. 기말 평가액만은 합계라는 것이 없다 - 가장 최근 줄의 값이 곧
							 전체 기간의 기말이다(표는 최신이 위). 그래서 '합계' 가 아니라 '전체 기간' 이다. --%>
						!{ var totals = StockPeriodTotalUtil.of(
								yearlySummaries.stream().map(TradeProfitYearlySummary::summary).toList());
						   var latest = yearlySummaries.get(0).summary();
						   BigDecimal latestClosing = latest != null ? latest.closingValue() : null;
						   boolean totalProfitUp = totals.profit().signum() >= 0;
						   boolean totalPrincipalUp = totals.principalDelta().signum() >= 0; }
						<tfoot>
							<tr class="border-t-2 border-base-content/20 font-semibold" data-yearly-total>
								<th scope="row">${totalLabel}</th>
								<td class="text-right tabular-nums hidden sm:table-cell">
									@if(totals.principalDelta().signum() != 0)
										<span class="amount-value text-base-content/60">${totals.principalDelta().signum() == 0 ? "" : (totalPrincipalUp ? "+" : "-")}₩${amountFormat.format(totals.principalDelta().abs())}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>
									@endif
								</td>
								<td class="text-right tabular-nums"><span class="amount-value ${StockFormatUtil.amountTone(totals.profit())}">${totals.profit().signum() == 0 ? "" : (totalProfitUp ? "+" : "-")}₩${amountFormat.format(totals.profit().abs())}</span>@template.stock.htmx.fragments.components.narrowCellParts(firstLabel = principalLabel, firstText = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(totals.principalDelta())), secondLabel = closingLabel, secondText = latestClosing == null ? "-" : StockFormatUtil.compactKrw(StockFormatUtil.displayWon(latestClosing)))</td>
								<td class="text-right tabular-nums hidden sm:table-cell">
									@if(latestClosing != null)
										<span class="amount-value text-base-content/70">₩${amountFormat.format(latestClosing)}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${noValueTitle}">-</span><span class="sr-only">${noValueTitle}</span>
									@endif
								</td>
								<td class="text-right tabular-nums">
									@if(totals.chainedReturnPct() != null)
										<span class="${StockFormatUtil.rateTone(totals.chainedReturnPct(), 2)}">${StockFormatUtil.signedPct(totals.chainedReturnPct(), 2)}</span>
									@template.stock.fragments.marketGap(mine = totals.chainedReturnPct(), market = marketTotal)
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${noValueTitle}">-</span><span class="sr-only">${noValueTitle}</span>
									@endif
								</td>
							</tr>
						</tfoot>
					@endif
				</table>
			</div>
			<%-- 손익(금액)과 투자 수익률(시간가중)은 축이 다르다. 원금을 많이 넣은 해에는 부호가 갈려
			     한 줄이 모순처럼 읽힌다 - 실측 2026-09-13: 2021 년 손익 +N 인데 수익률 N%
			     (그 해 원금 변동 +N). 기준은 위 요약 카드에만 적혀 있었다. --%>
			<p class="text-2xs leading-4 text-base-content/60 mt-2" data-yearly-return-basis>${returnBasisNote}@if(marketTotal != null || marketRates.stream().anyMatch(java.util.Objects::nonNull)) <span data-market-gap-basis>${MessageUtil.getMessage("stock.market.gap.basis")}</span>@endif</p>
	`)
@endif
