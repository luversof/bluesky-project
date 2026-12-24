@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.time.YearMonth
@import net.luversof.web.gate.stock.dto.request.RetirementPlanForm
@import net.luversof.web.gate.stock.dto.response.HoldingsSnapshotItem
@import net.luversof.web.gate.stock.service.RetirementPlanCalculator
@import net.luversof.web.gate.stock.service.RetirementPlanSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.RetirementPlanLabelUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 은퇴 계획(2026-12-19). 해마다 퇴직한다고 가정해 돈이 몇 살까지 가는지 본다. 입력값은 DB 에 저장하고 셈은 지금 보유 자산으로 한다(RetirementPlanCalculator).
     순서는 위에서 아래로: 입력 - 저장 - 결과. 저장한 뒤에는 입력을 접어 결과가 바로 보인다. --%>
@param RetirementPlanSupport.View view = null
@param String saveResult = ""

!{
	java.util.function.Function<YearMonth, String> ym = v -> StockViewSupport.msg("stock.retirement.month", String.valueOf(v.getYear()), String.valueOf(v.getMonthValue()));
	java.util.function.Function<Number, String> won = v -> StockFormatUtil.fullKrw(v instanceof BigDecimal d ? StockFormatUtil.displayWon(d) : (Long) v);
	java.util.function.Function<Double, String> qty = v -> String.format("%,d", Math.round(v));
}

@template._components.alert(message = "saved".equals(saveResult) ? MessageUtil.getMessage("stock.retirement.saved") : null, tone = "success", cssClass = "", hook = "retirement-saved")
@template._components.alert(message = "save-failed".equals(saveResult) ? MessageUtil.getMessage("stock.retirement.save.failed") : null, tone = "error", cssClass = "", hook = "retirement-save-failed")

@if(view == null || view.plan() == null)
	@template._components.alert(message = MessageUtil.getMessage("stock.retirement.load.failed"), tone = "warning", cssClass = "", hook = "retirement-load-failed")
@else
	!{
		RetirementPlanForm plan = view.plan();
		int blankRows = 3;
		boolean fundingHeld = view.holdings() != null && view.holdings().stream().anyMatch(item -> item.stockItemId().equals(plan.getFundingStockItemId()));
	}
	@template._components.card(title = MessageUtil.getMessage("stock.retirement.input.title"), collapsible = true, open = !view.saved() || "save-failed".equals(saveResult), cssClass = "", body = @`
		<form method="post" action="/stock/simulator/retirement" class="space-y-6" data-retirement-form>
			<div class="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
				<label class="form-control min-w-0">
					<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.retirement.birthDate")}</span> @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.retirement.birthDate.help"), forId = "retirement-birthDate")</div>
					<input id="retirement-birthDate" aria-describedby="retirement-birthDate-tip" name="birthDate" type="date" value="${plan.getBirthDate() != null ? plan.getBirthDate().toString() : ""}" class="input input-bordered w-full min-w-0 input-sm" required />
				</label>
				@template.stock.fragments.retirementNumber(name = "retireMonth", label = MessageUtil.getMessage("stock.retirement.retireMonth"), help = MessageUtil.getMessage("stock.retirement.retireMonth.help"), value = plan.getRetireMonth(), min = "1", max = "12", required = true)
				@template.stock.fragments.retirementNumber(name = "untilAge", label = MessageUtil.getMessage("stock.retirement.untilAge"), help = MessageUtil.getMessage("stock.retirement.untilAge.help"), value = plan.getUntilAge(), min = "60", max = "120", required = true)
				@template.stock.fragments.retirementNumber(name = "annualSpending", label = MessageUtil.getMessage("stock.retirement.annualSpending"), help = MessageUtil.getMessage("stock.retirement.annualSpending.help"), value = plan.getAnnualSpending(), money = true, required = true)
				@template.stock.fragments.retirementNumber(name = "monthlySaving", label = MessageUtil.getMessage("stock.retirement.monthlySaving"), help = MessageUtil.getMessage("stock.retirement.monthlySaving.help"), value = plan.getMonthlySaving(), money = true)
				@template.stock.fragments.retirementNumber(name = "severancePay", label = MessageUtil.getMessage("stock.retirement.severancePay"), help = MessageUtil.getMessage("stock.retirement.severancePay.help"), value = plan.getSeverancePay(), money = true)
				@template.stock.fragments.retirementNumber(name = "severanceYearlyIncrease", label = MessageUtil.getMessage("stock.retirement.severanceYearlyIncrease"), help = MessageUtil.getMessage("stock.retirement.severanceYearlyIncrease.help"), value = plan.getSeveranceYearlyIncrease(), money = true)
				@template.stock.fragments.retirementNumber(name = "pensionMonthly", label = MessageUtil.getMessage("stock.retirement.pensionMonthly"), help = MessageUtil.getMessage("stock.retirement.pensionMonthly.help"), value = plan.getPensionMonthly(), money = true)
				@template.stock.fragments.retirementNumber(name = "pensionStartAge", label = MessageUtil.getMessage("stock.retirement.pensionStartAge"), help = MessageUtil.getMessage("stock.retirement.pensionStartAge.help"), value = plan.getPensionStartAge(), min = "55", max = "75", required = true)
			</div>

			<div class="space-y-2">
				<h3 class="font-semibold">${MessageUtil.getMessage("stock.retirement.event.title")}</h3>
				<p class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.retirement.event.desc")}</p>
				<div class="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
					<label class="form-control min-w-0">
						<div class="label"><span class="label-text font-medium">${MessageUtil.getMessage("stock.retirement.fundingStockItemId")}</span> @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.retirement.fundingStockItemId.help"), forId = "retirement-fundingStockItemId")</div>
						<select id="retirement-fundingStockItemId" aria-describedby="retirement-fundingStockItemId-tip" name="fundingStockItemId" class="select select-bordered w-full min-w-0 select-sm">
							<option value="">${MessageUtil.getMessage("stock.retirement.fundingStockItemId.none")}</option>
							@if(view.holdings() != null)
								@for(HoldingsSnapshotItem item : view.holdings())
									<option value="${item.stockItemId().toString()}" selected="${item.stockItemId().equals(plan.getFundingStockItemId())}">${item.name()}</option>
								@endfor
							@endif
							<%-- 목록에 없어도 저장한 값을 잃지 않게 한 줄 둔다(다 판 종목 · 보유 조회 실패) --%>
							@if(!fundingHeld && plan.getFundingStockItemId() != null)
								<option value="${plan.getFundingStockItemId().toString()}" selected="${true}">${MessageUtil.getMessage("stock.retirement.fundingStockItemId.missing")}</option>
							@endif
						</select>
					</label>
					@template.stock.fragments.retirementNumber(name = "reservedCash", label = MessageUtil.getMessage("stock.retirement.reservedCash"), help = MessageUtil.getMessage("stock.retirement.reservedCash.help"), value = plan.getReservedCash(), money = true)
				</div>
				<div class="overflow-x-auto">
					<table class="table data-table" aria-label="${MessageUtil.getMessage("stock.retirement.event.title")}">
						<thead><tr>
							<th scope="col">${MessageUtil.getMessage("stock.retirement.event.date")}</th>
							<th scope="col">${MessageUtil.getMessage("stock.retirement.event.name")}</th>
							<th scope="col">${MessageUtil.getMessage("stock.retirement.event.kind")}</th>
							<th scope="col">${MessageUtil.getMessage("stock.retirement.event.amount")}</th>
						</tr></thead>
						<tbody>
							@for(int i = 0; i < plan.getEvents().size() + blankRows; i++)
								!{
									RetirementPlanForm.Event event = i < plan.getEvents().size() ? plan.getEvents().get(i) : new RetirementPlanForm.Event();
									String prefix = "events[" + i + "].";
									String rowNo = String.valueOf(i + 1);
								}
								<tr>
									<td><input name="${prefix}eventDate" type="date" value="${event.getEventDate() != null ? event.getEventDate().toString() : ""}" aria-label="${MessageUtil.getMessage("stock.retirement.event.date")} ${rowNo}" class="input input-bordered w-36 input-sm" /></td>
									<td><input name="${prefix}name" type="text" maxlength="100" value="${event.getName() != null ? event.getName() : ""}" aria-label="${MessageUtil.getMessage("stock.retirement.event.name")} ${rowNo}" class="input input-bordered w-full min-w-32 input-sm" /></td>
									<td>
										<select name="${prefix}kind" aria-label="${MessageUtil.getMessage("stock.retirement.event.kind")} ${rowNo}" class="select select-bordered w-full min-w-40 select-sm">
											@for(String kind : RetirementPlanForm.KINDS)
												<option value="${kind}" selected="${kind.equals(event.getKind())}">${RetirementPlanLabelUtil.kind(kind)}</option>
											@endfor
										</select>
									</td>
									<td>@template._components.ui.moneyInput(name = prefix + "amount", value = event.getAmount(), label = MessageUtil.getMessage("stock.retirement.event.amount") + " " + rowNo, min = "1", cssClass = "w-full min-w-36")</td>
								</tr>
							@endfor
						</tbody>
					</table>
				</div>
				<p class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.retirement.event.note")}</p>
			</div>

			<div class="space-y-2">
				<h3 class="font-semibold">${MessageUtil.getMessage("stock.retirement.market.title")}</h3>
				<div class="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
					@template.stock.fragments.retirementNumber(name = "realReturnPct", label = MessageUtil.getMessage("stock.retirement.realReturnPct"), help = MessageUtil.getMessage("stock.retirement.realReturnPct.help"), value = plan.getRealReturnPct(), min = "-50", max = "50", step = "0.1")
					@template.stock.fragments.retirementNumber(name = "stockDropPct", label = MessageUtil.getMessage("stock.retirement.stockDropPct"), help = MessageUtil.getMessage("stock.retirement.stockDropPct.help"), value = plan.getStockDropPct(), max = "100", step = "0.1")
					@template.stock.fragments.retirementNumber(name = "badOtherReturnPct", label = MessageUtil.getMessage("stock.retirement.badOtherReturnPct"), help = MessageUtil.getMessage("stock.retirement.badOtherReturnPct.help"), value = plan.getBadOtherReturnPct(), min = "-90", max = "50", step = "0.1")
				</div>
			</div>

			<button type="submit" class="btn btn-primary btn-sm">${MessageUtil.getMessage("stock.retirement.submit")}</button>
		</form>
	`)

	@if(view.saved() && view.holdings() == null)
		@template._components.alert(message = MessageUtil.getMessage("stock.retirement.holdings.failed"), tone = "warning", cssClass = "", hook = "retirement-holdings-failed")
	@endif
	@if(view.result() != null)
		!{RetirementPlanCalculator.Result result = view.result();}
		@if(result.rows().isEmpty())
			@template._components.alert(message = StockViewSupport.msg("stock.retirement.until.passed", String.valueOf(plan.getUntilAge())), tone = "warning", cssClass = "", hook = "retirement-until-passed")
		@elseif(result.firstSafe() != null)
			@template._components.alert(message = StockViewSupport.msg("stock.retirement.safe.from", ym.apply(result.firstSafe()), String.valueOf(plan.getUntilAge())), tone = "success", cssClass = "", hook = "retirement-safe")
		@else
			@template._components.alert(message = StockViewSupport.msg("stock.retirement.safe.none", String.valueOf(result.rows().size()), String.valueOf(plan.getUntilAge())), tone = "warning", cssClass = "", hook = "retirement-safe")
		@endif
		@if(!result.rows().isEmpty())
		@template._components.ui.tableCard(
			title = MessageUtil.getMessage("stock.retirement.result.title"), tableClass = "table data-table phone-tight",
			cssClass = "",
			intro = @`<p class="mb-2 text-sm text-base-content/60">${MessageUtil.getMessage("stock.retirement.result.assets")} <span class="font-medium text-base-content tabular-nums amount-value">${won.apply(view.totalValue())}</span> · ${MessageUtil.getMessage("stock.retirement.annualSpending")} <span class="font-medium text-base-content tabular-nums amount-value">${won.apply(plan.getAnnualSpending())}</span></p>`,
			head = @`
				<th scope="col">${MessageUtil.getMessage("stock.retirement.result.retire")}</th>
				<%-- 휴대폰에서는 나이를 퇴직 시점 아래에 적고 결과 두 줄을 접히게 한다 - 세 시나리오를 나란히 견주는 표인데 하락 · 나쁨이 잘렸다. --%>
				<th scope="col" class="hidden text-right whitespace-nowrap sm:table-cell">${MessageUtil.getMessage("stock.retirement.result.age")}</th>
				@for(RetirementPlanCalculator.Outcome outcome : result.rows().get(0).outcomes())
					<th scope="col" class="text-right whitespace-nowrap">${RetirementPlanLabelUtil.market(outcome.marketCode())} @template._components.ui.infoTip(desc = RetirementPlanLabelUtil.marketHelp(outcome.marketCode()))</th>
				@endfor
			`,
			rows = @`
				@for(RetirementPlanCalculator.Row row : result.rows())
					<tr data-retirement-year="${row.retireAt().getYear()}">
						<td class="whitespace-nowrap">${ym.apply(row.retireAt())}<div class="text-xs text-base-content/60 sm:hidden">${MessageUtil.getMessage("stock.retirement.result.age")} ${row.age()}</div></td>
						<td class="hidden text-right tabular-nums sm:table-cell">${row.age()}</td>
						@for(RetirementPlanCalculator.Outcome outcome : row.outcomes())
							<td data-keep-line class="text-right sm:whitespace-nowrap">
								<div class="${outcome.depletedAge() == null ? "font-semibold" : "font-semibold text-error"}">${outcome.depletedAge() == null ? StockViewSupport.msg("stock.retirement.lasts", String.valueOf(plan.getUntilAge())) : StockViewSupport.msg(outcome.shortBeforeLastEvent() ? "stock.retirement.short" : "stock.retirement.depleted", String.valueOf(outcome.depletedAge()))}</div>
								<div class="whitespace-nowrap text-xs text-base-content/60">${MessageUtil.getMessage("stock.retirement.max.spending")} <span class="tabular-nums amount-value">${StockFormatUtil.compactKrw(outcome.maxAnnualSpending())}</span></div>
							</td>
						@endfor
					</tr>
				@endfor
			`,
			note = StockViewSupport.msg("stock.retirement.result.note", String.valueOf(plan.getUntilAge())))
		@endif

		@if(result.salePlan() != null)
			!{RetirementPlanCalculator.SalePlan sale = result.salePlan();}
			@if(sale.belowWarning())
				@template._components.alert(message = MessageUtil.getMessage("stock.retirement.sale.warning"), tone = "warning", cssClass = "", hook = "retirement-sale-warning")
			@endif
			@template._components.ui.tableCard(
				title = MessageUtil.getMessage("stock.retirement.sale.title"),
				cssClass = "",
				intro = @`<p class="mb-2 text-sm text-base-content/60">${MessageUtil.getMessage("stock.retirement.sale.total")} <span class="font-medium text-base-content tabular-nums amount-value">${won.apply(sale.total())}</span> · ${MessageUtil.getMessage("stock.retirement.sale.required.price")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.retirement.sale.required.price.help")) <span class="font-medium text-base-content tabular-nums amount-value">${won.apply(sale.requiredPrice())}</span> · ${MessageUtil.getMessage("stock.retirement.sale.warning.price")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.retirement.sale.warning.price.help")) <span class="font-medium text-base-content tabular-nums amount-value">${won.apply(sale.warningPrice())}</span></p>`,
				head = @`
					<th scope="col">${MessageUtil.getMessage("stock.retirement.sale.period")}</th>
					<th scope="col" class="text-right">${MessageUtil.getMessage("stock.retirement.sale.monthly")}</th>
					<th scope="col" class="text-right">${MessageUtil.getMessage("stock.retirement.sale.quantity")}</th>
					<th scope="col" class="text-right">${MessageUtil.getMessage("stock.retirement.sale.left")}</th>
				`,
				rows = @`
					@for(RetirementPlanCalculator.SalePhase phase : sale.phases())
						<tr data-sale-from="${phase.from().toString()}">
							<td class="whitespace-nowrap">${ym.apply(phase.from())}@if(!phase.from().equals(phase.to())) ~ ${ym.apply(phase.to())}@endif</td>
							<td class="text-right tabular-nums amount-value">${won.apply(phase.monthlyAmount())}</td>
							<td class="text-right tabular-nums amount-value">${qty.apply(phase.monthlyQuantity())}</td>
							<td class="text-right tabular-nums amount-value">${qty.apply(phase.quantityLeft())}</td>
						</tr>
					@endfor
				`,
				note = MessageUtil.getMessage("stock.retirement.sale.note"))
		@endif
	@endif
@endif
