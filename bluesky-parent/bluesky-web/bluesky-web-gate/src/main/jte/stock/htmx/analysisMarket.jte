@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import net.luversof.web.gate.stock.httpexchange.StockAnalysisClient
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

@param StockAnalysisClient.MarketContext market = null


@if(market != null && !market.lines().isEmpty())
	@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.analysis.market.title"), bodyClass = "p-4", cssClass = "", tableClass = "table data-table phone-tight", head = @`
					<th scope="col">${MessageUtil.getMessage("stock.analysis.market.col.indicator")}</th>
					<th scope="col" class="text-right">${MessageUtil.getMessage("stock.analysis.col.close")}</th>
					<th scope="col" class="text-right">D-1</th>
					<th scope="col" class="text-right">D-5</th>
					<th scope="col">${MessageUtil.getMessage("stock.analysis.col.baseDate")}</th>
	`, rows = @`
					@for(var line : market.lines())
						<tr>
							<th scope="row" class="font-medium">${line.name()}</th>
							<td class="text-right">${StockFormatUtil.quote(line.close())}</td>
							<td class="text-right ${StockFormatUtil.rateTone(line.change1dPct(), 2)}">${StockFormatUtil.signedPct(line.change1dPct(), 2)}</td>
							<td class="text-right ${StockFormatUtil.rateTone(line.change5dPct(), 2)}">${StockFormatUtil.signedPct(line.change5dPct(), 2)}</td>
							<td>${line.lastDate() != null ? line.lastDate().toString() : "-"}</td>
						</tr>
					@endfor
	`, after = @`
		@if(!market.unavailable().isEmpty())
			<p class="mt-2 text-xs text-base-content/60">${StockViewSupport.msg("stock.analysis.market.unavailable", market.unavailable().stream().map(key -> key.startsWith("NXT_") ? StockViewSupport.msg("stock.analysis.market.unavailable.premarket", key.substring(4)) : "K200NF".equals(key) ? MessageUtil.getMessage("stock.analysis.market.unavailable.night") : key).collect(java.util.stream.Collectors.joining(", ")))}</p>
		@endif
	`)
@else
	@template._components.alert(message = StockViewSupport.msg("stock.analysis.market.unavailable", MessageUtil.getMessage("stock.analysis.market.title")), cssClass = "", hook = "load-error")
@endif
