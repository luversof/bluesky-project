@import java.util.List
@import java.math.BigDecimal
@import java.text.DecimalFormat
@import net.luversof.web.gate.stock.dto.response.YearlyCostSummary
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockYearlyCostTotalUtil

@param List<YearlyCostSummary> yearlyCosts = List.of()

!{
	DecimalFormat amountFormat = StockFormatUtil.wonFormat();
	String title = MessageUtil.getMessage("stock.asset.growth.cost.title");
	String description = MessageUtil.getMessage("stock.asset.growth.cost.desc");
	String yearLabel = MessageUtil.getMessage("stock.asset.growth.yearly.col.year");
	String feeLabel = MessageUtil.getMessage("stock.asset.growth.cost.col.fee");
	String tradeTaxLabel = MessageUtil.getMessage("stock.asset.growth.cost.col.trade.tax");
	String realizedLabel = MessageUtil.getMessage("stock.profit.realized");
	String grossLabel = MessageUtil.getMessage("stock.asset.growth.cost.col.dividend.gross");
	String taxableLabel = MessageUtil.getMessage("stock.asset.growth.cost.col.dividend.taxable");
	String withholdingLabel = MessageUtil.getMessage("stock.asset.growth.cost.col.dividend.tax");
	String netLabel = MessageUtil.getMessage("stock.asset.growth.cost.col.dividend.net");
	String sumLabel = MessageUtil.getMessage("stock.asset.growth.cost.sum.row");
	// "-" 한 글자로는 0 원인지 그 해엔 판 적이 없는지 알 수 없다(실측 2026-09-12: 14 개 해 중 셋이 이 자리였고
	// 셋 다 매도 0 건이었는데 까닭이 하나도 붙어 있지 않았다). 매도 건수로 갈라 까닭을 적는다.
	String noSaleLabel = MessageUtil.getMessage("stock.asset.growth.cost.realized.none");
	// The total row spans every year, so it cannot say "that year".
	String noSaleTotalLabel = MessageUtil.getMessage("stock.asset.growth.cost.realized.none.total");
	String zeroAmountLabel = MessageUtil.getMessage("common.amount.zero.title");
}

@if(yearlyCosts != null && !yearlyCosts.isEmpty())
	@template._components.card(cssClass = "mb-4", bodyClass = "gap-3", body = @`
			<div class="space-y-1">
				<h3 class="card-title section-title">${title}</h3>
				<p class="text-xs text-base-content/60">${description}</p>
			</div>
			<div class="overflow-x-auto">
				<table class="table data-table" data-yearly-cost aria-label="${title}">
					<thead>
						<tr>
							<th scope="col">${yearLabel}</th>
							@template.stock.htmx.fragments.components.numberHeader(label = realizedLabel, tip = MessageUtil.getMessage("stock.summary.tip.realized"))
							<th scope="col" class="text-right">${feeLabel}</th>
							@template.stock.htmx.fragments.components.numberHeader(label = tradeTaxLabel, tip = MessageUtil.getMessage("stock.asset.growth.cost.tip.trade.tax"))
							<th scope="col" class="text-right">${grossLabel}</th>
							@template.stock.htmx.fragments.components.numberHeader(label = taxableLabel, tip = MessageUtil.getMessage("stock.dividend.yield.term.taxable.amount.desc"))
							@template.stock.htmx.fragments.components.numberHeader(label = withholdingLabel, tip = MessageUtil.getMessage("stock.asset.growth.cost.tip.dividend.tax"))
							<th scope="col" class="text-right">${netLabel}</th>
						</tr>
					</thead>
					<tbody>
						@for(YearlyCostSummary row : yearlyCosts)
							!{
								BigDecimal realized = row.realizedProfit() != null ? row.realizedProfit() : BigDecimal.ZERO;
								boolean realizedUp = realized.signum() >= 0;
							}
							<tr>
								<th scope="row" class="font-medium">${String.valueOf(row.year())}</th>
								!{ String realizedReason = row.sellCount() > 0 ? zeroAmountLabel : noSaleLabel; }
								<td class="text-right tabular-nums">
									@if(realized.signum() != 0)
										<span class="amount-value font-semibold ${realizedUp ? "text-profit" : "text-loss"}">${realized.signum() == 0 ? "" : (realizedUp ? "+" : "-")}&#8361;${amountFormat.format(realized.abs())}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${realizedReason}">-</span><span class="sr-only">${realizedReason}</span>
									@endif
								</td>
								<%-- 수수료·거래세는 나간 돈이라 부호를 붙이지 않고 금액만 적는다. --%>
								@template._components.ui.amountCell(
									value = row.tradeFee(),
									bold = false
								)
								@template._components.ui.amountCell(
									value = row.tradeTax(),
									bold = false
								)
								@template._components.ui.amountCell(
									value = row.dividendGross(),
									bold = false
								)
								<%-- 과세금액은 세전에 세율을 곱한 값이 아니다 - 계좌별 분리과세 혜택 뒤 남은 몫이라
									 세전보다 훨씬 작을 수 있다. 금융소득종합과세 판정은 이 값으로 한다. --%>
								@template._components.ui.amountCell(
									value = row.dividendTaxable(),
									bold = false
								)
								@template._components.ui.amountCell(
									value = row.dividendTax(),
									bold = false
								)
								@template._components.ui.amountCell(
									value = row.dividendNet(),
									cssClass = "text-dividend",
									bold = true
								)
							</tr>
						@endfor
					</tbody>
					<%-- 줄이 하나뿐이면 합계가 그 줄을 그대로 되풀이할 뿐이라 아무것도 더해 주지 않는다.
						 (실측 2026-09-03: '올해' 를 고르면 연도별 세금·비용이 2026 한 줄인데 합계가 같은 수를 한 번 더 적었다) --%>
					@if(yearlyCosts.size() > 1)
						<%-- 합계 줄. 연말정산·금투세 때 필요한 수는 대개 '그 해' 가 아니라 '다 합쳐서 얼마' 인데,
							 표가 해마다 한 줄씩만 적고 있어 눈으로 더해야 했다.
							 성과 표와 달리 여기는 일곱 열이 모두 그냥 더하면 되는 값이다 - 곱해서 이어야 하는
							 수익률도, 합계라는 것이 없는 기말 평가액도 없다. 그래서 '전체 기간' 이 아니라 '합계'. --%>
						!{ var costTotals = StockYearlyCostTotalUtil.of(yearlyCosts);
						   boolean costRealizedUp = costTotals.realizedProfit().signum() >= 0; }
						<tfoot>
							<tr class="border-t-2 border-base-content/20 font-semibold" data-yearly-cost-total>
								<th scope="row">${sumLabel}</th>
								<%-- 줄과 같은 규칙으로 가른다. 금액만 보면 '판 적이 없다' 와 '팔았는데 0 원' 이 같아 보이고,
									 여기만 까닭 없는 '-' 한 글자였다(실측 2026-09-15: 매도 0 건인 종목 둘을 고르면 두 줄은
									 다 까닭을 말하는데 합계 줄만 말이 없었다). --%>
								!{ String totalRealizedReason = costTotals.sellCount() > 0 ? zeroAmountLabel : noSaleTotalLabel; }
								<td class="text-right tabular-nums">
									@if(costTotals.realizedProfit().signum() != 0)
										<span class="amount-value ${costRealizedUp ? "text-profit" : "text-loss"}">${costTotals.realizedProfit().signum() == 0 ? "" : (costRealizedUp ? "+" : "-")}&#8361;${amountFormat.format(costTotals.realizedProfit().abs())}</span>
									@else
										<span class="text-base-content/60 tooltip" aria-hidden="true" data-tip="${totalRealizedReason}">-</span><span class="sr-only">${totalRealizedReason}</span>
									@endif
								</td>
								<%-- 줄과 같은 규칙: 나간 돈에는 부호를 붙이지 않는다. --%>
								@template._components.ui.amountCell(
								value = costTotals.tradeFee(),
								bold = false
							)
								@template._components.ui.amountCell(
								value = costTotals.tradeTax(),
								bold = false
							)
								@template._components.ui.amountCell(
								value = costTotals.dividendGross(),
								bold = false
							)
								@template._components.ui.amountCell(
								value = costTotals.dividendTaxable(),
								bold = false
							)
								@template._components.ui.amountCell(
								value = costTotals.dividendTax(),
								bold = false
							)
								@template._components.ui.amountCell(
								value = costTotals.dividendNet(),
								cssClass = "text-dividend",
								bold = true
							)
							</tr>
						</tfoot>
					@endif
				</table>
			</div>
	`)
@endif
