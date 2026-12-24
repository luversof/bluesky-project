@import java.util.List
@import java.math.BigDecimal
@import java.text.DecimalFormat
@import net.luversof.web.gate.stock.util.StockContributionUtil.Contribution
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.math.RoundingMode

@param List<Contribution> stockContributions = List.of()
@param Contribution stockContributionTotal = null
@param Contribution stockContributionOthers = null
@param int stockContributionOthersCount = 0

!{
	// 0 을 "-" 로 적는 자리에는 그 뜻을 달아 둔다(값이 없는 칸의 "-" 와 구분). 공용 규칙은 _components/ui/amountCell 과 같다.
	String zeroAmountTitle = MessageUtil.getMessage("common.amount.zero.title");
	String shareNoneTitle = MessageUtil.getMessage("stock.contribution.share.none");
	// A share needs a total to divide by - a bare dash says nothing about why it is missing.
	DecimalFormat amountFormat = StockFormatUtil.wonFormat();
	String title = MessageUtil.getMessage("stock.asset.growth.contribution.title");
	String description = MessageUtil.getMessage("stock.asset.growth.contribution.desc");
	String stockLabel = MessageUtil.getMessage("common.label.stock");
	String contributionLabel = MessageUtil.getMessage("stock.asset.growth.contribution.col.contribution");
	String shareLabel = MessageUtil.getMessage("stock.analytics.account.holdings.weight");
	String unrealizedDeltaLabel = MessageUtil.getMessage("stock.item.detail.breakdown.col.unrealized.delta");
	String realizedProfitLabel = MessageUtil.getMessage("stock.profit.realized");
	// 이 표는 기간이 걸린다 - 열 이름이 "누적 배당" 이면 안 된다.
	// 실측 2026-09-12: 전체 N / 2025 년 N 로 값이 기간을 따라갔다(2025 년 배당 세후와 일치).
	// 같은 이름을 쓰던 자산 현황(/stock/analytics)은 두 기간에서 값이 같아 그쪽은 진짜 누적이다.
	String dividendLabel = MessageUtil.getMessage("stock.asset.growth.contribution.col.dividend");
	String soldOutLabel = MessageUtil.getMessage("stock.asset.growth.contribution.sold.out");
	String sumLabel = MessageUtil.getMessage("stock.asset.growth.cost.sum.row");
	String othersLabel = stockContributionOthersCount > 0
			? StockViewSupport.msg("stock.asset.growth.contribution.others", String.valueOf(stockContributionOthersCount))
			: "";
	BigDecimal totalContribution = stockContributionTotal != null
			? stockContributionTotal.contribution() : BigDecimal.ZERO;
}

<%-- 종목이 하나뿐이면 표가 위의 기간 손익 카드를 그대로 되풀이할 뿐이다.
	 접힌 줄도 세어야 한다 - 보이는 줄만 세면 접기가 표를 통째로 지운다. --%>
@if(stockContributions != null && stockContributionTotal != null
		&& stockContributions.size() + stockContributionOthersCount > 1)
	@template._components.card(cssClass = "mb-4", bodyClass = "p-4 gap-3", body = @`
			<div class="space-y-1">
				<h3 class="card-title section-title">${title}</h3>
				<p class="text-xs text-base-content/60">${description}</p>
			</div>
			<div class="overflow-x-auto">
				<table class="table data-table phone-tight" data-stock-contribution data-sortable aria-label="${title}">
					<%-- 열은 계산 흐름대로 평가 변동 · 실현 손익 · 기간 배당 · 기여(셋의 합) · 비중(2026-10-28 - 예전엔 합인 기여가 맨 앞이었다). 좁은 화면에서 숨는 칸은 앞 셋이라 보이는 칸(종목 · 기여 · 비중) 차례는 그대로. --%>
					<thead>
						<tr>
							<th scope="col">${stockLabel}</th>
							@template._components.ui.numberHeader(label = unrealizedDeltaLabel, tip = MessageUtil.getMessage("stock.item.detail.breakdown.tip.unrealized.delta"), cssClass = "hidden md:table-cell")
							@template._components.ui.numberHeader(label = realizedProfitLabel, tip = MessageUtil.getMessage("stock.summary.tip.realized"), cssClass = "hidden lg:table-cell print:table-cell")
							@template._components.ui.numberHeader(label = dividendLabel, tip = MessageUtil.getMessage("stock.summary.tip.dividend"), cssClass = "hidden lg:table-cell print:table-cell")
							@template._components.ui.numberHeader(label = contributionLabel, tip = MessageUtil.getMessage("stock.asset.growth.contribution.tip.contribution"))
							@template._components.ui.numberHeader(label = shareLabel, tip = MessageUtil.getMessage("stock.asset.growth.contribution.tip.share"))
						</tr>
					</thead>
					<tbody>
						@for(Contribution row : stockContributions)
							!{
								boolean up = row.contribution().signum() >= 0;
								boolean deltaUp = row.unrealizedDelta().signum() >= 0;
								boolean realizedUp = row.realizedProfit().signum() >= 0;
								// 비중은 기간 손익 대비다. 손익이 0 이면 나눌 수 없다(음수 손익이면
								// 음의 기여가 양의 비중으로 뒤집히므로 그때도 적지 않는다).
								// 화면은 한 자리로 적으므로 여기서 두 자리로 미리 반올림하면 안 된다 - 중간값이 .x5 가 되면
								// 마지막 반올림이 double 이진표현에 끌려간다(실측 2026-09-11: 0.153952% 가 0.15 를 거쳐 0.1% 로,
								// 92.14703% 가 92.15 를 거쳐 92.2% 로 나갔다. 한 번에 반올림하면 각각 0.2% · 92.1% 다).
								// 표시 자릿수보다 넉넉한 자리로 나눠 두고 반올림은 표시할 때 한 번만 한다.
								Double sharePct = totalContribution.signum() > 0
										? row.contribution().multiply(BigDecimal.valueOf(100))
												.divide(totalContribution, 6, RoundingMode.HALF_UP).doubleValue()
										: null;
							}
							<tr>
								<th scope="row" class="font-medium">
									<a href="${StockDetailLinkUtil.item(row.stockItemId() != null ? row.stockItemId().toString() : "")}" class="link link-hover">${row.stockItemName() != null ? row.stockItemName() : "-"}</a>
									<%-- 그 기간에 다 판 종목. 밝히지 않으면 왜 자산 현황에 없는지 알 수 없다. --%>
									@if(!row.heldAtEnd())
										<span class="badge badge-sm ml-1 badge-outline">${soldOutLabel}</span>
									@endif
								</th>
								<td class="text-right tabular-nums hidden md:table-cell">
									@if(row.unrealizedDelta().signum() != 0)
										<span class="amount-value ${StockFormatUtil.amountTone(row.unrealizedDelta())}">${row.unrealizedDelta().signum() == 0 ? "" : (deltaUp ? "+" : "-")}&#8361;${amountFormat.format(row.unrealizedDelta().abs())}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>
									@endif
								</td>
								<td class="text-right tabular-nums hidden lg:table-cell print:table-cell">
									@if(row.realizedProfit().signum() != 0)
										<span class="amount-value ${StockFormatUtil.amountTone(row.realizedProfit())}">${row.realizedProfit().signum() == 0 ? "" : (realizedUp ? "+" : "-")}&#8361;${amountFormat.format(row.realizedProfit().abs())}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>
									@endif
								</td>
								<td class="text-right tabular-nums hidden lg:table-cell print:table-cell">
									@if(row.dividendTotal().signum() != 0)
										<span class="amount-value text-dividend">&#8361;${amountFormat.format(row.dividendTotal())}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>
									@endif
								</td>
								<td class="text-right tabular-nums"><span class="amount-value font-semibold ${StockFormatUtil.amountTone(row.contribution())}">${row.contribution().signum() == 0 ? "" : (up ? "+" : "-")}&#8361;${amountFormat.format(row.contribution().abs())}</span></td>
								<td class="text-right tabular-nums" aria-label="${sharePct == null ? shareNoneTitle : null}">
									@if(sharePct != null)
										<span class="text-base-content/70">${StockFormatUtil.pct(sharePct, 1)}</span>
									@else
										<span class="text-base-content/60 tooltip" data-tip="${shareNoneTitle}">-</span>
									@endif
								</td>
							</tr>
						@endfor
						<%-- 접어 넣은 나머지. 기여가 작은 줄까지 다 내면 전 기간이 44 줄이 된다
							 (실측 2026-09-07: 그중 25 줄이 N 만원 미만). 접어도 합계는 그대로다. --%>
						@if(stockContributionOthers != null && stockContributionOthersCount > 0)
							!{
								boolean othersUp = stockContributionOthers.contribution().signum() >= 0;
								boolean othersDeltaUp = stockContributionOthers.unrealizedDelta().signum() >= 0;
								boolean othersRealizedUp = stockContributionOthers.realizedProfit().signum() >= 0;
								Double othersShare = totalContribution.signum() > 0
										? stockContributionOthers.contribution().multiply(BigDecimal.valueOf(100))
												.divide(totalContribution, 6, RoundingMode.HALF_UP).doubleValue()
										: null;
							}
							<tr class="text-base-content/70" data-stock-contribution-others data-sort-pin="last">
								<th scope="row">${othersLabel}</th>
								<td class="text-right tabular-nums hidden md:table-cell">@if(stockContributionOthers.unrealizedDelta().signum() != 0)<span class="amount-value ${StockFormatUtil.amountTone(stockContributionOthers.unrealizedDelta())}">${othersDeltaUp ? "+" : "-"}&#8361;${amountFormat.format(stockContributionOthers.unrealizedDelta().abs())}</span>@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@endif</td>
								<td class="text-right tabular-nums hidden lg:table-cell print:table-cell">@if(stockContributionOthers.realizedProfit().signum() != 0)<span class="amount-value ${StockFormatUtil.amountTone(stockContributionOthers.realizedProfit())}">${othersRealizedUp ? "+" : "-"}&#8361;${amountFormat.format(stockContributionOthers.realizedProfit().abs())}</span>@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@endif</td>
								<td class="text-right tabular-nums hidden lg:table-cell print:table-cell">@if(stockContributionOthers.dividendTotal().signum() != 0)<span class="amount-value text-dividend">&#8361;${amountFormat.format(stockContributionOthers.dividendTotal())}</span>@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@endif</td>
								<td class="text-right tabular-nums"><span class="amount-value ${StockFormatUtil.amountTone(stockContributionOthers.contribution())}">${stockContributionOthers.contribution().signum() == 0 ? "" : (othersUp ? "+" : "-")}&#8361;${amountFormat.format(stockContributionOthers.contribution().abs())}</span></td>
								<td class="text-right tabular-nums" aria-label="${othersShare == null ? shareNoneTitle : null}">
									@if(othersShare != null)
										<span>${StockFormatUtil.pct(othersShare, 1)}</span>
									@else
										<span class="text-base-content/60 tooltip" data-tip="${shareNoneTitle}">-</span>
									@endif
								</td>
							</tr>
						@endif
					</tbody>
					<%-- 합계는 위 카드의 '기간 손익' 과 같아야 한다 - 같은 값을 종목으로 쪼갠 것이므로
						 두 자리가 어긋나면 어느 쪽이 맞는지 알 수 없다(실측 2026-09-07: 세 기간 모두 차이 0). --%>
					!{ boolean totalUp = stockContributionTotal.contribution().signum() >= 0;
					   boolean totalDeltaUp = stockContributionTotal.unrealizedDelta().signum() >= 0;
					   boolean totalRealizedUp = stockContributionTotal.realizedProfit().signum() >= 0; }
					<tfoot>
						<tr class="border-t-2 border-base-content/20 font-semibold" data-stock-contribution-total>
							<th scope="row">${sumLabel}</th>
							<td class="text-right tabular-nums hidden md:table-cell">@if(stockContributionTotal.unrealizedDelta().signum() != 0)<span class="amount-value ${StockFormatUtil.amountTone(stockContributionTotal.unrealizedDelta())}">${totalDeltaUp ? "+" : "-"}&#8361;${amountFormat.format(stockContributionTotal.unrealizedDelta().abs())}</span>@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@endif</td>
							<td class="text-right tabular-nums hidden lg:table-cell print:table-cell">@if(stockContributionTotal.realizedProfit().signum() != 0)<span class="amount-value ${StockFormatUtil.amountTone(stockContributionTotal.realizedProfit())}">${totalRealizedUp ? "+" : "-"}&#8361;${amountFormat.format(stockContributionTotal.realizedProfit().abs())}</span>@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@endif</td>
							<td class="text-right tabular-nums hidden lg:table-cell print:table-cell">@if(stockContributionTotal.dividendTotal().signum() != 0)<span class="amount-value text-dividend">&#8361;${amountFormat.format(stockContributionTotal.dividendTotal())}</span>@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${zeroAmountTitle}">-</span><span class="sr-only">${zeroAmountTitle}</span>@endif</td>
							<td class="text-right tabular-nums"><span class="amount-value ${StockFormatUtil.amountTone(stockContributionTotal.contribution())}">${stockContributionTotal.contribution().signum() == 0 ? "" : (totalUp ? "+" : "-")}&#8361;${amountFormat.format(stockContributionTotal.contribution().abs())}</span></td>
							<td class="text-right tabular-nums">@if(totalContribution.signum() > 0)<span class="text-base-content/70">100.0%</span>@else<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${shareNoneTitle}">-</span><span class="sr-only">${shareNoneTitle}</span>@endif</td>
						</tr>
					</tfoot>
				</table>
			</div>
	`)
@endif
