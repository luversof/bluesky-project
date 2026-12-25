@import java.util.List
@import net.luversof.web.gate.stock.util.StockMarketReturnUtil
@import java.time.LocalDate
@import java.util.NavigableMap
@import java.math.BigDecimal
@import java.text.DecimalFormat
@import net.luversof.web.gate.stock.dto.response.TradeProfitPeriodSummary
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockPeriodTotalUtil

@param List<TradeProfitPeriodSummary> periodBreakdown = List.of()
@param String periodBreakdownNote = ""
<%-- 코스피200 총수익 지수. 비어 있으면 시장과 견주지 않는다. --%>
@param NavigableMap<LocalDate, Double> marketIndex = java.util.Collections.emptyNavigableMap()
<%-- 탭 안(자산 성장)은 막대 없이, 구역이 나란한 상세 화면은 옆 구역과 같은 section-title 로. --%>
@param String titleClass = "card-title"

!{
	DecimalFormat amountFormat = StockFormatUtil.wonFormat();
	String unit = periodBreakdown != null && !periodBreakdown.isEmpty()
			? periodBreakdown.get(0).unit() : "MONTH";
	// 아래 '연도별 성과' 와 같은 키를 쓴다 - 두 표의 이름이 갈라지지 않는다.
	// 키를 삼항 안에 두면 메시지 키 검사기가 "YEAR" 를 키로 읽는다. 호출을 둘로 나눠 둔다.
	String title = "YEAR".equals(unit)
			? MessageUtil.getMessage("stock.asset.growth.yearly.title")
			: MessageUtil.getMessage("stock.asset.growth.monthly.title");
	String totalLabel = MessageUtil.getMessage("stock.asset.growth.total.row");
	String description = MessageUtil.getMessage("stock.item.detail.breakdown.desc");
	String periodLabel = MessageUtil.getMessage("stock.item.detail.breakdown.col.period");
	String profitLabel = MessageUtil.getMessage("stock.item.detail.breakdown.col.profit");
	String unrealizedDeltaLabel = MessageUtil.getMessage("stock.item.detail.breakdown.col.unrealized.delta");
	String evaluationShortLabel = MessageUtil.getMessage("stock.asset.status.cell.breakdown.evaluation");
	String realizedDividendLabel = MessageUtil.getMessage("stock.item.detail.breakdown.col.realized.dividend");
	String returnLabel = MessageUtil.getMessage("stock.item.detail.breakdown.col.return");
	String returnBasisNote = MessageUtil.getMessage("stock.item.detail.breakdown.return.basis");
	String partialLabel = MessageUtil.getMessage("stock.item.detail.breakdown.partial");
	String rateNoneTitle = MessageUtil.getMessage("stock.breakdown.return.none");
	String zeroAmountTitle = MessageUtil.getMessage("common.amount.zero.title");
	// a value that exists and is zero says "0"; a rate that cannot be computed says so instead.
	// A bare "-" reaches neither a mouse nor a screen reader. Same rule as _components/ui/amountCell:
}

<%-- 종목 상세와 자산 성장이 함께 쓴다 - 같은 계산이라 두 화면이 같은 뜻을 말한다.
	 구간이 하나뿐이면 표가 위의 합계를 되풀이할 뿐이라 아무것도 더해 주지 않는다.
	 ('이번달' 을 고르면 달 단위 쪼갬이 한 줄이 된다 - 그때는 그리지 않는다) --%>
@if(periodBreakdown != null && periodBreakdown.size() > 1)
	@template._components.card(cssClass = "mb-4", bodyClass = "p-4 gap-3", body = @`
			<div class="space-y-1">
				<h2 class="${titleClass}" data-page-section="${titleClass.contains("section-title") ? "" : null}">${title}</h2>
				<p class="text-xs text-base-content/60">${description}</p>
			</div>
			!{var marketRates = periodBreakdown.stream().map(r -> StockMarketReturnUtil.returnPct(marketIndex, r.fromDate(), r.toDate(), r.summary())).toList();}
			!{Double marketTotal = StockMarketReturnUtil.chain(marketRates);}
			<div class="overflow-x-auto">
				<table class="table data-table phone-tight" data-period-breakdown="${periodBreakdown.get(0).unit()}" aria-label="${title}">
					<thead>
						<tr>
							<th scope="col">${periodLabel}</th>
							@template._components.ui.numberHeader(label = unrealizedDeltaLabel, tip = MessageUtil.getMessage("stock.item.detail.breakdown.tip.unrealized.delta"), cssClass = "hidden sm:table-cell")
							@template._components.ui.numberHeader(label = realizedDividendLabel, tip = MessageUtil.getMessage("stock.item.detail.breakdown.tip.realized.dividend"), cssClass = "hidden sm:table-cell")
							@template._components.ui.numberHeader(label = profitLabel, tip = MessageUtil.getMessage("stock.item.detail.breakdown.tip.profit"))
							@template._components.ui.numberHeader(label = returnLabel, tip = MessageUtil.getMessage("stock.asset.growth.summary.twr.desc"))
						</tr>
					</thead>
					<tbody>
						@for(TradeProfitPeriodSummary row : periodBreakdown)
							!{
								var s = row.summary();
								BigDecimal profit = s != null && s.periodProfit() != null ? s.periodProfit() : BigDecimal.ZERO;
								// 열은 계산 흐름대로 평가 변동 · 실현+배당 · 손익(둘의 합) 순(2026-10-28 - 예전엔 손익이 맨 앞이었다).
								// 손익 = 평가손익 변동 + (실현 + 배당). 위의 '합산 손익' 카드와 같은 쪼갬이라
								// 두 자리가 같은 뜻을 말한다. 실현·배당은 따로 오지 않으므로 잔차로 구한다.
								BigDecimal unrealizedStart = s != null && s.unrealizedStart() != null ? s.unrealizedStart() : BigDecimal.ZERO;
								BigDecimal unrealizedEnd = s != null && s.unrealizedEnd() != null ? s.unrealizedEnd() : BigDecimal.ZERO;
								BigDecimal unrealizedDelta = unrealizedEnd.subtract(unrealizedStart);
								BigDecimal realizedAndDividend = profit.subtract(unrealizedDelta);
								Double rate = s != null ? s.timeWeightedReturnPct() : null;
								boolean profitUp = profit.signum() >= 0;
								boolean deltaUp = unrealizedDelta.signum() >= 0;
								boolean incomeUp = realizedAndDividend.signum() >= 0;
							}
							<tr>
								<th scope="row" class="min-w-24 break-keep font-medium">
									${row.label()}
									@if(!row.complete() && row.fromDate() != null && row.toDate() != null)
										<%-- 조회 기간에 잘린 구간. 밝히지 않으면 그 달/해 전체 성과로 오해한다. 넓은 화면에서는 기간 옆에 붙여 한 줄로 둔다. --%>
										<div class="text-2xs font-normal leading-4 text-base-content/60 lg:ml-1.5 lg:inline">
											${partialLabel} <span class="whitespace-nowrap date-whole">${row.fromDate().toString().substring(5)}</span> ~ <span class="whitespace-nowrap date-whole">${row.toDate().toString().substring(5)}</span>
										</div>
									@endif
								</th>
								<td class="text-right tabular-nums hidden sm:table-cell" aria-label="${unrealizedDelta.signum() == 0 ? zeroAmountTitle : null}">
									@if(unrealizedDelta.signum() != 0)
										<span class="amount-value ${StockFormatUtil.amountTone(unrealizedDelta)}">${unrealizedDelta.signum() == 0 ? "" : (deltaUp ? "+" : "-")}&#8361;${amountFormat.format(unrealizedDelta.abs())}</span>
									@else
										<span class="text-base-content/60 tooltip" data-tip="${zeroAmountTitle}">-</span>
									@endif
								</td>
								<td class="text-right tabular-nums hidden sm:table-cell" aria-label="${realizedAndDividend.signum() == 0 ? zeroAmountTitle : null}">
									@if(realizedAndDividend.signum() != 0)
										<span class="amount-value ${StockFormatUtil.amountTone(realizedAndDividend)}">${realizedAndDividend.signum() == 0 ? "" : (incomeUp ? "+" : "-")}&#8361;${amountFormat.format(realizedAndDividend.abs())}</span>
									@else
										<span class="text-base-content/60 tooltip" data-tip="${zeroAmountTitle}">-</span>
									@endif
								</td>
								<td class="text-right tabular-nums">
									<span class="amount-value font-semibold ${StockFormatUtil.amountTone(profit)}">${profit.signum() == 0 ? "" : (profitUp ? "+" : "-")}&#8361;${amountFormat.format(profit.abs())}</span>
									@template.stock.htmx.fragments.components.narrowCellParts(firstLabel = evaluationShortLabel, firstText = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(unrealizedDelta)), secondLabel = realizedDividendLabel, secondText = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(realizedAndDividend)))
								</td>
								<td class="text-right tabular-nums" aria-label="${rate == null ? rateNoneTitle : null}">
									@if(rate != null)
										<span class="font-semibold ${StockFormatUtil.rateTone(rate, 2)}">${StockFormatUtil.signedPct(rate, 2)}</span>
										@template.stock.fragments.marketGap(mine = rate, market = StockMarketReturnUtil.returnPct(marketIndex, row.fromDate(), row.toDate(), row.summary()))
									@else
										<span class="text-base-content/60 tooltip" data-tip="${rateNoneTitle}">-</span>
									@endif
								</td>
							</tr>
						@endfor
					</tbody>
					<%-- 전체 기간 줄. 표는 줄마다의 성과만 적고 '다 합치면 얼마인지' 가 없었다.
						 수익률은 더하면 틀린다 - 곱해서 잇는다(실측 2026-09-03: 연쇄곱이 위 요약
						 카드의 투자 수익률과 소수점 넷째 자리까지 같다). --%>
					!{ var totals = StockPeriodTotalUtil.of(
							periodBreakdown.stream().map(TradeProfitPeriodSummary::summary).toList());
					   boolean totalProfitUp = totals.profit().signum() >= 0;
					   boolean totalDeltaUp = totals.unrealizedDelta().signum() >= 0;
					   boolean totalIncomeUp = totals.realizedAndDividend().signum() >= 0;
					    }
					<tfoot>
						<tr class="border-t-2 border-base-content/20 font-semibold" data-period-breakdown-total>
							<th scope="row">${totalLabel}</th>
							<td class="text-right tabular-nums hidden sm:table-cell"><span class="amount-value ${StockFormatUtil.amountTone(totals.unrealizedDelta())}">${totals.unrealizedDelta().signum() == 0 ? "" : (totalDeltaUp ? "+" : "-")}&#8361;${amountFormat.format(totals.unrealizedDelta().abs())}</span></td>
							<td class="text-right tabular-nums hidden sm:table-cell"><span class="amount-value ${StockFormatUtil.amountTone(totals.realizedAndDividend())}">${totals.realizedAndDividend().signum() == 0 ? "" : (totalIncomeUp ? "+" : "-")}&#8361;${amountFormat.format(totals.realizedAndDividend().abs())}</span></td>
							<td class="text-right tabular-nums"><span class="amount-value ${StockFormatUtil.amountTone(totals.profit())}">${totals.profit().signum() == 0 ? "" : (totalProfitUp ? "+" : "-")}&#8361;${amountFormat.format(totals.profit().abs())}</span>@template.stock.htmx.fragments.components.narrowCellParts(firstLabel = evaluationShortLabel, firstText = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(totals.unrealizedDelta())), secondLabel = realizedDividendLabel, secondText = StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(totals.realizedAndDividend())))</td>
							<td class="text-right tabular-nums" aria-label="${totals.chainedReturnPct() == null ? rateNoneTitle : null}">
								@if(totals.chainedReturnPct() != null)
									<span class="${StockFormatUtil.rateTone(totals.chainedReturnPct(), 2)}">${StockFormatUtil.signedPct(totals.chainedReturnPct(), 2)}</span>
									@template.stock.fragments.marketGap(mine = totals.chainedReturnPct(), market = marketTotal)
								@else
									<span class="text-base-content/60 tooltip" data-tip="${rateNoneTitle}">-</span>
								@endif
							</td>
						</tr>
					</tfoot>
				</table>
			</div>
			<%-- 손익(금액)과 수익률(시간가중)은 축이 다르다. 실현·배당이 큰 해에는 부호가 갈려
			     한 줄이 모순처럼 읽힌다 - 실측 2026-09-13: 한 종목 2021 년 손익 +N 인데 수익률 N%.
			     값은 둘 다 맞으므로 기준을 밝힌다. --%>
			<p class="text-2xs leading-4 text-base-content/60 mt-2" data-breakdown-return-basis>${returnBasisNote}@if(marketTotal != null || marketRates.stream().anyMatch(java.util.Objects::nonNull)) <span data-market-gap-basis>${MessageUtil.getMessage("stock.market.gap.basis")}</span>@endif</p>
	`)
@elseif(periodBreakdownNote != null && !periodBreakdownNote.isEmpty())
	<%-- 표를 낼 수 없는 구간이면 자리를 비우지 않고 까닭을 적는다. 말없이 사라지면
		 기능이 있는지조차 알 수 없다(실측: 기본 화면 '전체' 에서 표가 통째로 없었다). --%>
	@template._components.card(cssClass = "mb-4", bodyClass = "p-4 gap-2", body = @`
			<h2 class="${titleClass}" data-page-section="${titleClass.contains("section-title") ? "" : null}">${title}</h2>
			<p class="text-xs text-base-content/60" data-period-breakdown-note>${periodBreakdownNote}</p>
	`)
@endif
