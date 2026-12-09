@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import net.luversof.web.gate.stock.dto.response.DividendTaxReport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 세금 · 건보료 탭의 건강보험료 구역(사용자 요청 2026-12-09: 종소세만이 아니라 건보료도). 직장가입자 소득월액보험료.
     셈은 api-stock(HealthInsuranceRule)이 한다. 고배당 분리과세분에 부과하는지 정해지지 않아 포함 / 제외 두 열을 둔다. --%>
@param DividendTaxReport report

!{
	DividendTaxReport.HealthInsurance h = report.healthInsurance();
	java.util.function.Function<BigDecimal, String> won = v -> v == null ? "-" : StockFormatUtil.fullKrw(StockFormatUtil.displayWon(v));
	java.util.function.Function<BigDecimal, String> pct = v -> v == null ? "-" : v.movePointRight(2).stripTrailingZeros().toPlainString();
	boolean two = h != null && h.withoutHigh() != null;
}
@if(h != null)
	<section class="mt-5" data-health-insurance>
		<h3 class="text-sm font-semibold">${MessageUtil.getMessage("stock.dividend.health.title")}</h3>
		<p class="mt-1 text-xs text-base-content/60">${StockViewSupport.msg("stock.dividend.health.desc", String.valueOf(report.year()), String.valueOf(h.chargeFromYear()))}</p>
		<p class="mt-1 text-xs text-base-content/60 tabular-nums" data-health-rate>${StockViewSupport.msg("stock.dividend.health.rate", pct.apply(h.rate()), pct.apply(h.longTermCareRatio()))}@if(h.rateEstimated()) ${MessageUtil.getMessage("stock.dividend.health.rate.estimated")}@endif</p>
		<div class="mt-2 overflow-x-auto">
			<table class="table data-table" aria-label="${MessageUtil.getMessage("stock.dividend.health.title")}" data-health-table>
				<thead>
					<tr>
						<th scope="col"><span class="sr-only">${MessageUtil.getMessage("stock.dividend.tax.scenario.item")}</span></th>
						@if(two)
							<th scope="col" class="text-right whitespace-nowrap">${MessageUtil.getMessage("stock.dividend.health.col.with")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.health.help.with"))</th>
							<th scope="col" class="text-right whitespace-nowrap">${MessageUtil.getMessage("stock.dividend.health.col.without")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.health.help.without"))</th>
						@else
							<th scope="col" class="text-right whitespace-nowrap">${MessageUtil.getMessage("stock.dividend.health.col.single")}</th>
						@endif
					</tr>
				</thead>
				<tbody>
					!{ var a = h.withHigh(); var b = h.withoutHigh(); }
					<tr>
						<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.health.row.financial")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.health.help.financial"), placement = "top")</th>
						<td class="text-right tabular-nums amount-value">${won.apply(a.financialIncome())}@if(!a.financialCounted())<div class="text-2xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.health.financial.not.counted")}</div>@endif</td>
						@if(two)<td class="text-right tabular-nums amount-value">${won.apply(b.financialIncome())}@if(!b.financialCounted())<div class="text-2xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.health.financial.not.counted")}</div>@endif</td>@endif
					</tr>
					<tr>
						<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.health.row.other")}</th>
						<td class="text-right tabular-nums amount-value">${report.otherNonWageIncome() == null ? MessageUtil.getMessage("stock.dividend.health.other.empty") : won.apply(a.otherNonWageIncome())}</td>
						@if(two)<td class="text-right tabular-nums amount-value">${report.otherNonWageIncome() == null ? MessageUtil.getMessage("stock.dividend.health.other.empty") : won.apply(b.otherNonWageIncome())}</td>@endif
					</tr>
					<tr>
						<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.health.row.sum")}</th>
						<td class="text-right tabular-nums amount-value">${won.apply(a.nonWageIncome())}</td>
						@if(two)<td class="text-right tabular-nums amount-value">${won.apply(b.nonWageIncome())}</td>@endif
					</tr>
					<tr>
						<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.health.row.excess")}</th>
						<td class="text-right tabular-nums amount-value">${won.apply(a.excess())}</td>
						@if(two)<td class="text-right tabular-nums amount-value">${won.apply(b.excess())}</td>@endif
					</tr>
					<tr>
						<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.health.row.monthly")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.health.help.monthly"), placement = "top")</th>
						<td class="text-right tabular-nums amount-value" data-health-monthly-with>${won.apply(a.monthlyPremium())}</td>
						@if(two)<td class="text-right tabular-nums amount-value" data-health-monthly-without>${won.apply(b.monthlyPremium())}</td>@endif
					</tr>
					<tr>
						<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.health.row.ltc")}</th>
						<td class="text-right tabular-nums amount-value">${won.apply(a.monthlyLongTermCare())}</td>
						@if(two)<td class="text-right tabular-nums amount-value">${won.apply(b.monthlyLongTermCare())}</td>@endif
					</tr>
					<tr>
						<th scope="row" class="font-semibold">${MessageUtil.getMessage("stock.dividend.health.row.annual")}</th>
						<td class="text-right tabular-nums font-semibold amount-value" data-health-annual-with>${won.apply(a.annualTotal())}</td>
						@if(two)<td class="text-right tabular-nums font-semibold amount-value" data-health-annual-without>${won.apply(b.annualTotal())}</td>@endif
					</tr>
				</tbody>
			</table>
		</div>
		<p class="mt-2 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.health.note")}</p>
	</section>
@endif
