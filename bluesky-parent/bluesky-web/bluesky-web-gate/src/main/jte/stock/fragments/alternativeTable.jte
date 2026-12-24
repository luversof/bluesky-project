@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.ArrayList
@import java.util.List
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Comparison
@import net.luversof.web.gate.stock.httpexchange.IndexComparisonClient.Item
@import net.luversof.web.gate.stock.service.IndexComparisonViewSupport
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockIndexComparisonLabelUtil

<%-- 지수 비교: 산 돈을 코스피200 말고 다른 시장 ETF 와도 견준다(2026-12-24). 열은 전체와 갈래마다.
     첫 매수가 오래된 갈래가 있으면 그 뒤에 상장한 ETF 는 전체를 셀 수 없어 갈래 열만 채운다.
     손익 색은 내 종목과의 차이에만 쓴다(위 수익률 표와 같다) --%>
@param Comparison comparison
@param List<Item> items
@param List<IndexComparisonViewSupport.Group> groups
@param boolean dividends = true

!{List<String> labels = new ArrayList<>(groups.stream().map(group -> StockIndexComparisonLabelUtil.kind(group.kind())).toList());}
!{List<List<Item>> columns = new ArrayList<>(groups.stream().map(IndexComparisonViewSupport.Group::items).toList());}
@if(groups.size() > 1)
	!{labels.add(0, MessageUtil.getMessage("stock.indexComparison.money.totalAll"));}
	!{columns.add(0, items);}
@endif
!{List<BigDecimal> mine = columns.stream().map(column -> IndexComparisonViewSupport.total(column).profit()).toList();}
!{var alternatives = IndexComparisonViewSupport.alternatives(comparison, columns, MessageUtil.getMessage("stock.indexComparison.index"));}
@if(!alternatives.isEmpty())
	<div id="indexAlternatives" data-page-section="${MessageUtil.getMessage("stock.indexComparison.alternatives.nav")}">
	@template._components.ui.tableCard(title = MessageUtil.getMessage("stock.indexComparison.alternatives.title"), sortable = true, tableClass = "table data-table print-tight phone-tight", help = MessageUtil.getMessage("stock.indexComparison.alternatives.help"), actions = @`@template.stock.fragments.dividendSwitch(dividends = dividends, key = "indexAlternatives")`, bodyClass = "p-4", cssClass = "", intro = @`<p class="mb-2 text-xs text-base-content/60">${MessageUtil.getMessage("stock.indexComparison.alternatives.legend")}</p>`, head = @`
		<th scope="col" class="sticky left-0 z-20">${MessageUtil.getMessage("stock.indexComparison.item")}</th>
		@for(int i = 0; i < labels.size(); i++)
			<th scope="col" class="whitespace-nowrap text-right" data-sort-dir="${i == 0 ? "desc" : null}" aria-sort="${i == 0 ? "descending" : "none"}">${labels.get(i)}</th>
		@endfor
	`, rows = @`
		<tr data-sort-pin>
			<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-semibold sm:min-w-50">${MessageUtil.getMessage("stock.indexComparison.alternatives.mine")}</th>
			@for(BigDecimal profit : mine)
				<td class="whitespace-nowrap text-right font-semibold tabular-nums amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(profit))}</td>
			@endfor
		</tr>
		@for(var row : alternatives)
			<tr>
				<th scope="row" class="sticky left-0 z-1 min-w-32 bg-base-100 font-normal sm:min-w-50">
					<div>${row.name()}</div>
					@if(row.kind() != null)<div class="text-xs text-base-content/60">${StockIndexComparisonLabelUtil.kind(row.kind())}</div>@endif
				</th>
				@for(int i = 0; i < mine.size(); i++)
					!{BigDecimal profit = row.profits().get(i);}
					<td class="whitespace-nowrap text-right tabular-nums">
						@if(profit == null)
							-
						@else
							!{BigDecimal gap = profit.subtract(mine.get(i));}
							<div class="amount-value">${StockFormatUtil.signedWon(StockFormatUtil.displayWon(profit))}</div>
							<div class="text-xs font-semibold amount-value ${StockFormatUtil.amountTone(gap)}">${StockFormatUtil.signedCompactKrw(StockFormatUtil.displayWon(gap))}</div>
						@endif
					</td>
				@endfor
			</tr>
		@endfor
	`)
	</div>
@endif
