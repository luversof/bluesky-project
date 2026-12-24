@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import net.luversof.web.gate.stock.dto.response.DividendTaxReport
@import net.luversof.web.gate.stock.service.DividendTaxReportSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 종소세 신고 자료(2026-11-28). 귀속연도 배당을 일반 · 고배당 · 과세이연으로 나누고, 고배당 분리과세를 신청할 때와 안 할 때를 나란히 본다.
     세액은 api-stock 이 계산한다(DividendTaxReportCalculator) - 여기서는 그리기만 한다. 계산할 수 없는 값은 null 이고 "-" 와 까닭을 적는다. --%>
@param DividendTaxReportSupport.View view = null
@param String inputResult = ""

@if(view != null)
	!{
		DividendTaxReport report = view.report();
		java.util.function.Function<BigDecimal, String> won = v -> v == null ? "-" : StockFormatUtil.fullKrw(StockFormatUtil.displayWon(v));
		boolean showWith = report != null && report.withSeparation() != null;
		String recommendationKey = report == null || report.recommendation() == null ? null : switch (report.recommendation()) {
			case "NONE_NEEDED" -> "stock.dividend.tax.recommend.none";
			case "WITH" -> "stock.dividend.tax.recommend.with";
			case "WITHOUT" -> "stock.dividend.tax.recommend.without";
			default -> null;
		};
		// 얼마나 유리한지(2026-12-25) - 전에는 아래 표에서 두 열을 직접 빼 봐야 했다.
		BigDecimal saving = report == null ? null : report.separationSaving();
		String savingText = saving == null ? "" : " " + StockViewSupport.msg("stock.dividend.tax.recommend.with.saving", won.apply(saving), won.apply(report.withoutSeparation().additionalTotalTax()), won.apply(report.withSeparation().additionalTotalTax()));
		String needOther = MessageUtil.getMessage("stock.dividend.tax.need.other.short");
		boolean isaWarning = report != null && report.chosen() != null && report.chosen().isaRestricted();
	}
	<section id="tax-report" class="surface p-4" data-tax-report>
		<h2 data-page-section>${MessageUtil.getMessage("stock.dividend.tax.title")}</h2>
		<p class="mt-1 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.desc")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.desc.tip"))</p>

		<nav class="mt-3" aria-label="${MessageUtil.getMessage("stock.dividend.tax.year.label")}">
			<div class="tabs tabs-box w-full bg-base-200/70 p-1">
				@for(Integer y : view.years())
					<a href="/stock/dividend/tax?taxYear=${y}" aria-current="${y == view.year() ? "page" : null}" class="${y == view.year() ? "tab flex-1 tab-active !bg-primary !text-primary-content font-semibold" : "tab flex-1 text-base-content/60 hover:text-base-content"}">${y}</a>
				@endfor
			</div>
		</nav>

		@if(report == null)
			@template._components.alert(message = MessageUtil.getMessage("stock.dividend.tax.load.failed"), tone = "warning", cssClass = "mt-3")
		@else
			@if(report.inProgress())
				<p class="mt-2 text-xs text-base-content/60" data-tax-in-progress>${MessageUtil.getMessage("stock.dividend.tax.in.progress")}</p>
			@endif

			@if(recommendationKey != null)
				@template._components.alert(content = @`<span data-amount-scope>${MessageUtil.getMessage(recommendationKey) + savingText}</span>`, tone = "NONE_NEEDED".equals(report.recommendation()) ? "success" : "info", cssClass = "mt-3", hook = "tax-recommendation")
			@endif
			@if(isaWarning)
				@template._components.alert(message = MessageUtil.getMessage("stock.dividend.tax.isa.warning"), tone = "warning", cssClass = "mt-2", hook = "tax-isa-warning")
			@endif
			@if(report.unknownTaxableCount() > 0)
				<p class="mt-2 text-xs" data-tax-unknown><span class="inline-block rounded border border-warning/30 bg-warning/10 px-1.5 py-0.5 text-base-content">${StockViewSupport.msg("stock.dividend.tax.unknown", report.unknownTaxableCount())}</span></p>
			@endif

			<%-- 총 배당(세전)이 일반 · 고배당기업 · 과세이연으로 어떻게 나뉘는지(사용자 요청 2026-11-28). 세전 합은 내역 줄을 더한 값, 과세금액은 api 가 준 값. --%>
			<dl class="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4" data-tax-breakdown>
				<div class="min-w-0 rounded-field border border-primary/30 bg-primary/5 p-3">
					<dt class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.total")}</dt>
					<dd class="mt-1 tabular-nums text-lg font-semibold amount-value" data-tax-total>${won.apply(report.grossOf(null))}</dd>
					<dd class="mt-1 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.withheld")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.withheld")) <span class="tabular-nums amount-value" data-tax-withheld>${won.apply(report.withheldTax())}</span></dd>
				</div>
				<div class="min-w-0 rounded-field bg-base-200/60 p-3">
					<dt class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.general")}</dt>
					<dd class="mt-1 tabular-nums text-lg font-semibold amount-value" data-tax-general-gross>${won.apply(report.grossOf("GENERAL"))}</dd>
					<dd class="mt-1 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.col.taxable")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.taxable")) <span class="tabular-nums amount-value" data-tax-general>${won.apply(report.generalTaxable())}</span></dd>
				</div>
				<div class="min-w-0 rounded-field bg-base-200/60 p-3">
					<dt class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.high")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.high"))</dt>
					<dd class="mt-1 tabular-nums text-lg font-semibold amount-value" data-tax-high-gross>${won.apply(report.grossOf("HIGH_DIVIDEND"))}</dd>
					<dd class="mt-1 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.col.taxable")} <span class="tabular-nums amount-value" data-tax-high>${won.apply(report.highDividendTaxable())}</span></dd>
				</div>
				<div class="min-w-0 rounded-field bg-base-200/60 p-3">
					<dt class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.deferred")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.deferred"))</dt>
					<dd class="mt-1 tabular-nums text-lg font-semibold amount-value" data-tax-deferred>${won.apply(report.deferredGross())}</dd>
					<dd class="mt-1 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.deferred.excluded")}</dd>
				</div>
			</dl>

			<h3 class="mt-4 text-sm font-semibold">${MessageUtil.getMessage("stock.dividend.tax.scenario.title")}</h3>
			<%-- 두 열이 무엇을 뜻하는지 먼저 말로 적는다(사용자 요청 2026-11-28: 표만으로는 차이를 알 수 없었다). --%>
			<ul class="mt-2 grid gap-2 text-xs text-base-content/80 ${showWith ? "sm:grid-cols-2" : ""}" data-tax-scenario-explain>
				<li class="rounded-lg bg-base-200/60 p-2"><span class="font-semibold">${MessageUtil.getMessage("stock.dividend.tax.scenario.without")}</span> - ${MessageUtil.getMessage(showWith ? "stock.dividend.tax.scenario.without.explain" : "stock.dividend.tax.scenario.only.explain")}</li>
				@if(showWith)
					<li class="rounded-lg bg-base-200/60 p-2"><span class="font-semibold">${MessageUtil.getMessage("stock.dividend.tax.scenario.with")}</span> - ${MessageUtil.getMessage("stock.dividend.tax.scenario.with.explain")}</li>
				@endif
			</ul>
			<div class="mt-2 overflow-x-auto">
				<table class="table data-table" aria-label="${MessageUtil.getMessage("stock.dividend.tax.scenario.title")}" data-tax-scenarios>
					<thead>
						<tr>
							<th scope="col"><span class="sr-only">${MessageUtil.getMessage("stock.dividend.tax.scenario.item")}</span></th>
							<th scope="col" class="text-right whitespace-nowrap">${MessageUtil.getMessage("stock.dividend.tax.scenario.without")}</th>
							@if(showWith)
								<th scope="col" class="text-right whitespace-nowrap">${MessageUtil.getMessage("stock.dividend.tax.scenario.with")}</th>
							@endif
						</tr>
					</thead>
					<tbody>
						!{ var a = report.withoutSeparation(); var b = report.withSeparation(); }
						<tr data-tax-filing>
							<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.tax.row.filing")}</th>
							<td class="text-right">${MessageUtil.getMessage(a.comprehensive() ? "stock.dividend.tax.filing.comprehensive" : "stock.dividend.tax.filing.none")}</td>
							@if(showWith)<td class="text-right">${MessageUtil.getMessage(b.comprehensive() ? "stock.dividend.tax.filing.comprehensive.separation" : "stock.dividend.tax.filing.separation")}</td>@endif
						</tr>
						<tr>
							<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.tax.row.financial")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.financial"), placement = "top")</th>
							<td class="text-right tabular-nums amount-value">${won.apply(a.financialIncome())}</td>
							@if(showWith)<td class="text-right tabular-nums amount-value">${won.apply(b.financialIncome())}</td>@endif
						</tr>
						<tr>
							<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.tax.row.comprehensive")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.comprehensive"), placement = "top")</th>
							<td class="text-right">${MessageUtil.getMessage(a.comprehensive() ? "stock.dividend.tax.yes" : "stock.dividend.tax.no")}</td>
							@if(showWith)<td class="text-right">${MessageUtil.getMessage(b.comprehensive() ? "stock.dividend.tax.yes" : "stock.dividend.tax.no")}</td>@endif
						</tr>
						<tr>
							<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.tax.row.excess")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.excess"), placement = "top")</th>
							<td class="text-right tabular-nums amount-value">${won.apply(a.excess())}</td>
							@if(showWith)<td class="text-right tabular-nums amount-value">${won.apply(b.excess())}</td>@endif
						</tr>
						<tr>
							<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.tax.row.grossup")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.grossup"), placement = "top")</th>
							<td class="text-right tabular-nums amount-value">${won.apply(a.grossUp())}</td>
							@if(showWith)<td class="text-right tabular-nums amount-value">${won.apply(b.grossUp())}</td>@endif
						</tr>
						@if(showWith)
							<tr>
								<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.tax.row.separate")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.separate"), placement = "top")</th>
								<td class="text-right">-</td>
								<td class="text-right tabular-nums amount-value">${won.apply(b.highDividendSeparateTax())}</td>
							</tr>
						@endif
						<tr>
							<th scope="row" class="font-normal">${MessageUtil.getMessage("stock.dividend.tax.row.additional")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.additional"), placement = "top")</th>
							<td class="text-right tabular-nums amount-value" data-tax-additional-without>${a.additionalNationalTax() == null && a.comprehensive() ? needOther : won.apply(a.additionalNationalTax())}</td>
							@if(showWith)<td class="text-right tabular-nums amount-value" data-tax-additional-with>${b.additionalNationalTax() == null && b.comprehensive() ? needOther : won.apply(b.additionalNationalTax())}</td>@endif
						</tr>
						<tr>
							<th scope="row" class="font-semibold">${MessageUtil.getMessage("stock.dividend.tax.row.additional.total")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.additional.total"), placement = "top")</th>
							<td class="text-right tabular-nums font-semibold amount-value">${a.additionalTotalTax() == null && a.comprehensive() ? needOther : won.apply(a.additionalTotalTax())}</td>
							@if(showWith)<td class="text-right tabular-nums font-semibold amount-value">${b.additionalTotalTax() == null && b.comprehensive() ? needOther : won.apply(b.additionalTotalTax())}</td>@endif
						</tr>
					</tbody>
				</table>
			</div>
			@if(!report.ruleSupported())
				<p class="mt-2 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.rule.unsupported")}</p>
			@elseif(report.otherIncomeTaxBase() == null)
				<p class="mt-2 text-xs text-base-content/60" data-tax-need-other-income>${MessageUtil.getMessage("stock.dividend.tax.need.other.income")}</p>
			@endif

			<%-- 표의 각 금액이 어떻게 나왔는지(사용자 요청 2026-11-28). 시나리오마다 한 칸. --%>
			<details class="mt-3 rounded-field border border-base-300 p-3" data-tax-calc-section>
				<summary class="cursor-pointer text-sm font-medium">${MessageUtil.getMessage("stock.dividend.tax.calc.title")}</summary>
				<p class="mt-1 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.calc.desc")}</p>
				<%-- 종목별 구성(사용자 요청 2026-11-28: 어떤 종목이 Gross-up 대상이었는지 보고 싶다). 과세 계좌만, 계좌는 합친다. --%>
				!{
					var stocks = report.taxableStocks();
					java.util.function.Function<DividendTaxReport.StockTotal, String> stockCategoryKey = st -> switch (st.category() == null ? "" : st.category()) {
						case "HIGH_DIVIDEND" -> "stock.dividend.tax.category.high";
						default -> "stock.dividend.tax.category.general";
					};
					BigDecimal eligibleSum = stocks.stream().filter(DividendTaxReport.StockTotal::grossUpEligible).map(DividendTaxReport.StockTotal::taxableAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
					BigDecimal ineligibleSum = stocks.stream().filter(st -> !st.grossUpEligible()).map(DividendTaxReport.StockTotal::taxableAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
				}
				@if(!stocks.isEmpty())
					<h4 class="mt-3 text-sm font-semibold">${MessageUtil.getMessage("stock.dividend.tax.calc.stocks.title")}</h4>
					<div class="mt-2 overflow-x-auto">
						<table class="table data-table phone-tight" aria-label="${MessageUtil.getMessage("stock.dividend.tax.calc.stocks.title")}" data-tax-calc-stocks>
							<thead>
								<tr>
									<th scope="col">${MessageUtil.getMessage("stock.dividend.tax.col.stock")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.dividend.tax.col.category")}</th>
									<th scope="col" class="text-right">${MessageUtil.getMessage("stock.dividend.tax.col.taxable")}</th>
									<th scope="col" class="text-center whitespace-nowrap">${MessageUtil.getMessage("stock.dividend.tax.col.grossup")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.dividend.tax.calc.stocks.reason")}</th>
								</tr>
							</thead>
							<tbody>
								@for(DividendTaxReport.StockTotal st : stocks)
									<tr data-tax-calc-stock-grossup="${st.grossUpEligible()}">
										<td class="min-w-24 break-keep wrap-anywhere">${st.stockItemName() != null ? st.stockItemName() : "-"}</td>
										<td class="whitespace-nowrap">${MessageUtil.getMessage(stockCategoryKey.apply(st))}</td>
										<td class="text-right tabular-nums amount-value">${won.apply(st.taxableAmount())}</td>
										<td class="text-center">${MessageUtil.getMessage(st.grossUpEligible() ? "stock.dividend.tax.yes" : "stock.dividend.tax.no")}</td>
										<td class="min-w-48 break-keep text-xs text-base-content/70">${MessageUtil.getMessage(st.grossUpEligible() ? "stock.dividend.tax.calc.stocks.reason.eligible" : "stock.dividend.tax.calc.stocks.reason.ineligible")}</td>
									</tr>
								@endfor
							</tbody>
							<tfoot>
								<tr>
									<th scope="row" colspan="2">${MessageUtil.getMessage("stock.dividend.tax.calc.stocks.eligible.sum")}</th>
									<td class="text-right tabular-nums amount-value" data-tax-calc-eligible-sum>${won.apply(eligibleSum)}</td>
									<td colspan="2"></td>
								</tr>
								<tr>
									<th scope="row" colspan="2">${MessageUtil.getMessage("stock.dividend.tax.calc.stocks.ineligible.sum")}</th>
									<td class="text-right tabular-nums amount-value" data-tax-calc-ineligible-sum>${won.apply(ineligibleSum)}</td>
									<td colspan="2"></td>
								</tr>
							</tfoot>
						</table>
					</div>
				@endif
				<div class="mt-3 grid gap-4 ${showWith ? "lg:grid-cols-2" : ""}">
					<div class="min-w-0 rounded-lg bg-base-200/60 p-3">
						<h4 class="mb-2 text-sm font-semibold">${MessageUtil.getMessage("stock.dividend.tax.scenario.without")}</h4>
						@template.stock.fragments.dividendTaxCalc(report = report, scenario = report.withoutSeparation(), separated = false, hasHigh = showWith)
					</div>
					@if(showWith)
						<div class="min-w-0 rounded-lg bg-base-200/60 p-3">
							<h4 class="mb-2 text-sm font-semibold">${MessageUtil.getMessage("stock.dividend.tax.scenario.with")}</h4>
							@template.stock.fragments.dividendTaxCalc(report = report, scenario = report.withSeparation(), separated = true, hasHigh = true)
						</div>
					@endif
				</div>
			</details>

			<%-- 저장 결과는 입력 칸 가까이에 두고, 저장한 뒤 이 자리(#tax-input)로 돌아온다(2026-12-09: 맨 위로 가면 바뀐 표와 안내가 화면 밖이었다). --%>
			<div id="tax-input">
				@if("saved".equals(inputResult))
					@template._components.alert(message = MessageUtil.getMessage("stock.dividend.tax.input.saved"), tone = "success", cssClass = "mt-3")
				@elseif("save-failed".equals(inputResult))
					@template._components.alert(message = MessageUtil.getMessage("stock.dividend.tax.input.failed"), cssClass = "mt-3")
				@endif
			</div>

			<%-- 건강보험료(2026-12-09) - 아래 입력값을 함께 쓴다. --%>
			@template.stock.fragments.dividendHealthInsurance(report = report)

			<form method="post" action="/stock/dividend/tax-input" class="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4 sm:items-end" data-tax-input-form>
				<input type="hidden" name="year" value="${view.year()}" />
				<label class="form-control min-w-0">
					<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.dividend.tax.input.other.income")}</span> @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.other.income"), forId = "tax-other-income")</div>
					@template._components.ui.moneyInput(name = "otherIncomeTaxBase", value = report.otherIncomeTaxBase(), id = "tax-other-income", describedBy = "tax-other-income-tip", min = "0", cssClass = "w-full min-w-0")
				</label>
				<label class="form-control min-w-0">
					<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.dividend.tax.input.other.financial")}</span> @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.other.financial"), forId = "tax-other-financial")</div>
					@template._components.ui.moneyInput(name = "otherFinancialIncome", value = report.otherFinancialIncome(), id = "tax-other-financial", describedBy = "tax-other-financial-tip", min = "0", cssClass = "w-full min-w-0")
				</label>
				<label class="form-control min-w-0">
					<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.dividend.tax.input.other.nonwage")}</span> @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.other.nonwage"), forId = "tax-other-nonwage")</div>
					@template._components.ui.moneyInput(name = "otherNonWageIncome", value = report.otherNonWageIncome(), id = "tax-other-nonwage", describedBy = "tax-other-nonwage-tip", min = "0", cssClass = "w-full min-w-0")
				</label>
				<button type="submit" class="btn btn-primary btn-sm">${MessageUtil.getMessage("stock.dividend.tax.input.submit")}</button>
			</form>
			@if(report.otherFinancialIncome() == null)
				<p class="mt-1 text-xs text-base-content/60" data-tax-interest-excluded>${MessageUtil.getMessage("stock.dividend.tax.interest.excluded")}</p>
			@endif

			@if(report.rows() != null && !report.rows().isEmpty())
				<details class="mt-4">
					<summary class="cursor-pointer text-sm font-medium">${StockViewSupport.msg("stock.dividend.tax.rows.title", String.valueOf(report.rows().size()))}</summary>
					<div class="mt-2 overflow-x-auto">
						<table class="table data-table phone-tight" aria-label="${MessageUtil.getMessage("stock.dividend.tax.rows.label")}" data-tax-rows>
							<thead>
								<tr>
									<th scope="col">${MessageUtil.getMessage("stock.dividend.tax.col.account")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.dividend.tax.col.stock")}</th>
									<th scope="col">${MessageUtil.getMessage("stock.dividend.tax.col.category")}</th>
									<th scope="col" class="text-right">${MessageUtil.getMessage("stock.dividend.tax.col.count")}</th>
									<th scope="col" class="text-right">${MessageUtil.getMessage("stock.dividend.tax.col.gross")}</th>
									<th scope="col" class="text-right">${MessageUtil.getMessage("stock.dividend.tax.col.taxable")}</th>
									<th scope="col" class="text-right">${MessageUtil.getMessage("stock.dividend.tax.col.tax")}</th>
									<th scope="col" class="text-center whitespace-nowrap">${MessageUtil.getMessage("stock.dividend.tax.col.grossup")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.dividend.tax.help.col.grossup"))</th>
								</tr>
							</thead>
							<tbody>
								@for(DividendTaxReport.Row row : report.rows())
									!{
										String categoryKey = switch (row.category() == null ? "" : row.category()) {
											case "HIGH_DIVIDEND" -> "stock.dividend.tax.category.high";
											case "DEFERRED" -> "stock.dividend.tax.category.deferred";
											default -> "stock.dividend.tax.category.general";
										};
									}
									<tr data-tax-row-category="${row.category()}">
										<td class="min-w-24 break-keep wrap-anywhere">${view.accountNames().getOrDefault(row.accountId(), "-")}</td>
										<td class="min-w-24 break-keep wrap-anywhere">${row.stockItemName() != null ? row.stockItemName() : "-"}</td>
										<td class="whitespace-nowrap">${MessageUtil.getMessage(categoryKey)}</td>
										<td class="text-right tabular-nums">${row.count()}</td>
										<td class="text-right tabular-nums amount-value">${won.apply(row.grossAmount())}</td>
										<td class="text-right tabular-nums amount-value">${won.apply(row.taxableAmount())}</td>
										<td class="text-right tabular-nums amount-value">${won.apply(row.tax())}</td>
										<td class="text-center" data-tax-row-grossup="${row.grossUpEligible()}">${"DEFERRED".equals(row.category()) ? "-" : MessageUtil.getMessage(row.grossUpEligible() ? "stock.dividend.tax.yes" : "stock.dividend.tax.no")}</td>
									</tr>
								@endfor
							</tbody>
						</table>
					</div>
				</details>
			@endif
			<p class="mt-3 text-xs text-base-content/60">${MessageUtil.getMessage("stock.dividend.tax.note")}</p>
		@endif
	</section>
@endif
