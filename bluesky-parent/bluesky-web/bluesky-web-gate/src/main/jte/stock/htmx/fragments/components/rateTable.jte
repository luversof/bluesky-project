@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.util.List
@import java.util.function.Function
@import net.luversof.web.gate.stock.httpexchange.StockAnalysisClient
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil

<%-- 시황 분석 적중률 표(묶음 · 기간 · 적중률 · 우위 · 채점 수 · 기준선). 분석 화면의 적중률 카드들과 종목별 예측 카드가 같이 쓴다. --%>
@param List<StockAnalysisClient.RateRow> rows
@param String label
@param Function<BigDecimal, String> rate
@param boolean folded = false

!{
	// 채점이 몇 건뿐인 줄이 많으면(버전별 표는 24 줄 중 18 줄) 견줄 줄이 묻힌다 - 아래에 접어 둔다.
	List<StockAnalysisClient.RateRow> few = rows == null || folded ? List.of() : rows.stream().filter(r -> r.graded() < 20).toList();
	boolean fold = few.size() >= 3 && few.size() < rows.size();
	List<StockAnalysisClient.RateRow> shown = fold ? rows.stream().filter(r -> r.graded() >= 20).toList() : rows;
}

@if(rows == null || rows.isEmpty())
	<p class="text-sm opacity-70">${MessageUtil.getMessage("stock.analysis.empty")}</p>
@else
	<div class="overflow-x-auto">
		<table class="table data-table phone-tight w-full" aria-label="${label}">
			<thead><tr>
				<th scope="col">${MessageUtil.getMessage("stock.analysis.col.group")}</th>
				<th scope="col">${MessageUtil.getMessage("stock.analysis.col.horizon")}</th>
				<%-- 우위가 결론이라 적중률 바로 옆에 둔다 - 맨 끝이면 좁은 창에서 화면 밖이었다. 채점 수도 그 뒤다(휴대폰 360px 에서 우위가 잘렸다). --%>
				<th scope="col" class="text-right">${MessageUtil.getMessage("stock.analysis.col.hitRate")}</th>
				<th scope="col" class="text-right">${MessageUtil.getMessage("stock.analysis.col.edge")}</th>
				<th scope="col" class="text-right">${MessageUtil.getMessage("stock.analysis.col.graded")}</th>
				<th scope="col" class="text-right">${MessageUtil.getMessage("stock.analysis.col.alwaysUp")}</th>
				<th scope="col" class="text-right">${MessageUtil.getMessage("stock.analysis.col.trend")}</th>
				<th scope="col" class="text-right">${MessageUtil.getMessage("stock.analysis.col.majority")}</th>
			</tr></thead>
			<tbody>
				@for(var r : shown)
					<%-- 표본이 적으면 흐리게: 적중률이 우연에 크게 흔들린다. --%>
					<tr class="${r.graded() < 20 ? "text-base-content/60" : null}">
						<td class="${r.group().contains(" ") ? null : "whitespace-nowrap"}">${r.group().replace("@am", " " + MessageUtil.getMessage("stock.analysis.rate.morning"))}</td>
						<td>D+${r.horizonDays()}</td>
						<td class="text-right font-semibold">${rate.apply(r.hitRatePct())}</td>
						<td class="text-right font-semibold ${r.graded() < 20 ? "" : StockFormatUtil.rateTone(r.edgePct(), 1)}">${r.edgePct() == null ? "-" : (r.edgePct().signum() > 0 ? "+" : "") + r.edgePct().toPlainString() + "%p"}</td>
						<td class="text-right whitespace-nowrap">${r.graded()}
							@if(r.reanalysisGraded() != null && r.reanalysisGraded() > 0)
								<span class="text-xs text-base-content/60 max-sm:block">${StockViewSupport.msg("stock.analysis.rate.reanalysis", String.valueOf(r.reanalysisGraded()))}</span>
							@endif
						</td>
						<td class="text-right">${rate.apply(r.alwaysUpRatePct())}</td>
						<td class="text-right">${rate.apply(r.trendRatePct())}</td>
						<td class="text-right">${rate.apply(r.majorityRatePct())}</td>
					</tr>
				@endfor
			</tbody>
		</table>
	</div>
	@if(fold)
		<details class="mt-2" data-rate-few>
			<summary class="cursor-pointer py-1 text-sm text-base-content/70">${StockViewSupport.msg("stock.analysis.rate.few", few.size())}</summary>
			@template.stock.htmx.fragments.components.rateTable(rows = few, label = label, rate = rate, folded = true)
		</details>
	@endif
	@if(!folded)
		<p class="mt-2 text-xs text-base-content/60">${MessageUtil.getMessage("stock.analysis.rate.note")}</p>
	@endif
@endif
