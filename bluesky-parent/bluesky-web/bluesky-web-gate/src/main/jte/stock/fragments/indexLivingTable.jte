@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

@param String title
@param String help
@param List<IndexComparisonViewSupport.LivingRow> rows

<%-- 1억 원을 넣고 배당을 모두 썼을 때 종목과 지수에 남는 돈(지수 비교). --%>
@template._components.ui.tableCard(title = title, sortable = true, help = help, bodyClass = "p-4", cssClass = "", head = @`
	<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
	@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.living.spent"), tip = MessageUtil.getMessage("stock.indexComparison.living.spent.tip"))
	@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.living.left"), tip = MessageUtil.getMessage("stock.indexComparison.living.left.tip"))
	@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.living.indexLeft"), tip = MessageUtil.getMessage("stock.indexComparison.living.indexLeft.tip"))
	@template.stock.fragments.indexHeadCell(label = MessageUtil.getMessage("stock.indexComparison.living.gap"), tip = MessageUtil.getMessage("stock.indexComparison.living.gap.tip"))
`, rows = @`
	@for(var row : rows)
			<tr>
				<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-40">
					<div>${row.name()}</div>
					<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.living.since", row.startDate().toString())}</div>
				</th>
				<td class="whitespace-nowrap text-right tabular-nums">
					<div>&#8361;${StockFormatUtil.wonFormat().format(row.spent())}</div>
					<div class="text-xs text-base-content/60">${StockViewSupport.msg("stock.indexComparison.living.monthly", StockFormatUtil.compactKrw(row.monthly()))}</div>
				</td>
				@template._components.ui.amountCell(value = BigDecimal.valueOf(row.left()), tdClass = "whitespace-nowrap text-right tabular-nums", zeroAsDash = false)
				@template._components.ui.amountCell(value = BigDecimal.valueOf(row.indexLeft()), tdClass = "whitespace-nowrap text-right tabular-nums", zeroAsDash = false)
				@template._components.ui.amountCell(value = BigDecimal.valueOf(row.left() - row.indexLeft()), tdClass = "whitespace-nowrap text-right tabular-nums", zeroAsDash = false, signed = true, bold = true)
			</tr>
	@endfor
`)
