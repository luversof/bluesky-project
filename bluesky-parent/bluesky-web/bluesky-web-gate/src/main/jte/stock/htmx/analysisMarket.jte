@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import net.luversof.web.gate.stock.httpexchange.StockAnalysisClient
@import net.luversof.web.gate.stock.support.StockViewSupport

@param StockAnalysisClient.MarketContext market = null

!{java.util.function.Function<BigDecimal, String> pct = v -> v == null ? "-" : (v.signum() > 0 ? "+" : "") + v.stripTrailingZeros().toPlainString() + "%";}
!{java.util.function.Function<BigDecimal, String> num = v -> v == null ? "-" : v.stripTrailingZeros().toPlainString();}

@if(market != null && !market.lines().isEmpty())
	@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.analysis.market.title"), bodyClass = "p-4", cssClass = "", head = @`
					<th scope="col">${MessageUtil.getMessage("stock.analysis.market.col.indicator")}</th>
					<th scope="col">${MessageUtil.getMessage("stock.analysis.col.baseDate")}</th>
					<th scope="col" class="text-right">${MessageUtil.getMessage("stock.analysis.col.close")}</th>
					<th scope="col" class="text-right">D-1</th>
					<th scope="col" class="text-right">D-5</th>
	`, rows = @`
					@for(var line : market.lines())
						<tr>
							<th scope="row" class="font-medium">${line.name()}</th>
							<td>${line.lastDate() != null ? line.lastDate().toString() : "-"}</td>
							<td class="text-right">${num.apply(line.close())}</td>
							<td class="text-right ${line.change1dPct() == null ? "" : (line.change1dPct().signum() > 0 ? "text-profit" : (line.change1dPct().signum() < 0 ? "text-loss" : ""))}">${pct.apply(line.change1dPct())}</td>
							<td class="text-right ${line.change5dPct() == null ? "" : (line.change5dPct().signum() > 0 ? "text-profit" : (line.change5dPct().signum() < 0 ? "text-loss" : ""))}">${pct.apply(line.change5dPct())}</td>
						</tr>
					@endfor
	`, after = @`
		@if(!market.unavailable().isEmpty())
			<p class="mt-2 text-xs text-base-content/60">${StockViewSupport.msg("stock.analysis.market.unavailable", String.join(", ", market.unavailable()))}</p>
		@endif
	`)
@else
	@template._components.alert(message = StockViewSupport.msg("stock.analysis.market.unavailable", MessageUtil.getMessage("stock.analysis.market.title")), cssClass = "", hook = "load-error")
@endif
