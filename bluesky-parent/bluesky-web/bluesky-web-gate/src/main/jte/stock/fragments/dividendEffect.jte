@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.function.BiFunction
@import java.util.function.Function
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport.DividendEffect
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport.DividendEffectTable
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil

<%-- 지수 비교: 배당을 뺄 때와 더할 때 코스피200 과의 차이가 얼마나 다른지(사용자 요청 2026-12-23). 열은 계산 순서다:
     배당 제외 차이 + (받은 배당 - 코스피200 의 배당) = 배당 포함 차이. 배당 포함 | 제외 단추와 상관없이 늘 둘 다 보인다. --%>
@param DividendEffectTable effect
@param BiFunction<BigDecimal, BigDecimal, String> ofPaid

!{Function<BigDecimal, String> compact = v -> StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(v));}
!{Function<BigDecimal, String> full = v -> StockFormatUtil.fullKrw(StockFormatUtil.displayWon(v));}
!{Function<DividendEffect, gg.jte.Content> cells = row -> @`
	@template._components.ui.amountCell(value = row.withoutGap(), signed = true, bold = true, note = ofPaid.apply(row.withoutGap(), row.paid()))
	@template._components.ui.amountCell(value = row.dividends())
	@template._components.ui.amountCell(value = row.indexGain())
	@template._components.ui.amountCell(value = row.change(), signed = true)
	@template._components.ui.amountCell(value = row.withGap(), signed = true, bold = true, note = ofPaid.apply(row.withGap(), row.paid()))
`;}
<div id="indexDividendEffect" data-page-section="${MessageUtil.getMessage("stock.indexComparison.effect.nav")}">
@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.effect.title"), sortable = true, tableClass = "table data-table print-tight phone-tight", help = MessageUtil.getMessage("stock.indexComparison.effect.help"), bodyClass = "p-4 gap-3", cssClass = "", intro = @`
	@template._components.ui.statStrip(inline = true, content = @`
		@template._components.ui.statCard(label = MessageUtil.getMessage("stock.indexComparison.effect.without"), value = compact.apply(effect.total().withoutGap()), valueTitle = full.apply(effect.total().withoutGap()), tone = StockFormatUtil.amountTone(effect.total().withoutGap()))
		@template._components.ui.statCard(label = MessageUtil.getMessage("stock.indexComparison.effect.with"), value = compact.apply(effect.total().withGap()), valueTitle = full.apply(effect.total().withGap()), tone = StockFormatUtil.amountTone(effect.total().withGap()))
		@template._components.ui.statCard(label = MessageUtil.getMessage("stock.indexComparison.effect.change"), value = compact.apply(effect.total().change()), valueTitle = full.apply(effect.total().change()), tone = StockFormatUtil.amountTone(effect.total().change()))
	`)
`, head = @`
	<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
	@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.effect.without"), tip = MessageUtil.getMessage("stock.indexComparison.effect.without.tip"))
	@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.money.dividends"), tip = MessageUtil.getMessage("stock.indexComparison.money.dividends.tip"))
	@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.effect.index"), tip = MessageUtil.getMessage("stock.indexComparison.effect.index.tip"))
	@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.effect.change"), tip = MessageUtil.getMessage("stock.indexComparison.effect.change.tip"))
	@template._components.ui.numberHeader(label = MessageUtil.getMessage("stock.indexComparison.effect.with"), tip = MessageUtil.getMessage("stock.indexComparison.effect.with.tip"))
`, rows = @`
	@for(DividendEffect row : effect.items())
		<tr>
			<th scope="row" class="sticky left-0 z-1 min-w-26 bg-base-100 font-normal sm:min-w-40">@template.stock.fragments.stockItemLink(stockItemId = row.stockItemId(), name = row.label())</th>
			${cells.apply(row)}
		</tr>
	@endfor
`, foot = @`
	@for(DividendEffect row : effect.groups())
		<tr>
			<th scope="row" class="sticky left-0 z-1 bg-base-100">${StockViewSupport.msg("stock.indexComparison.money.total", StockIndexComparisonLabelUtil.kind(row.label()))}</th>
			${cells.apply(row)}
		</tr>
	@endfor
	@if(effect.groups().size() > 1)
		<tr>
			<th scope="row" class="sticky left-0 z-1 bg-base-100">${MessageUtil.getMessage("stock.indexComparison.money.totalAll")}</th>
			${cells.apply(effect.total())}
		</tr>
	@endif
`)
</div>
