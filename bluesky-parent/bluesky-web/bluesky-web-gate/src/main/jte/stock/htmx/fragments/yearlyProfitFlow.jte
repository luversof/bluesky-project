@import java.util.function.IntFunction
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import net.luversof.web.gate.stock.util.YearlyProfitFlowUtil.Flow
@import net.luversof.web.gate.util.CspNonceHolder
@import tools.jackson.databind.json.JsonMapper

@param Flow accountFlow
@param Flow stockFlow

<%-- 연도별 계좌 · 종목 손익(2026-12-23 사용자 요청: "계좌별, 종목별로 연도별 수익/손해가 어땠는지 흐름"). 본문이 먼저 보이고 뒤이어 부르는 조각이다.
     한 해뿐이면 흐름이 없어 내지 않는다 - 그 한 해는 종목별 기여가 말한다. 계좌가 하나뿐이면 계좌 쪽은 연도별 성과와 같은 말이라 종목만 낸다. --%>
@if(stockFlow.years().size() > 1)
	!{
		String title = MessageUtil.getMessage("stock.asset.growth.flow.title");
		String byAccount = MessageUtil.getMessage("stock.label.by.account");
		String byStock = MessageUtil.getMessage("stock.label.by.stock");
		boolean hasAccounts = accountFlow.rows().size() > 1;
		IntFunction<String> others = count -> StockViewSupport.msg("stock.asset.growth.contribution.others", String.valueOf(count));
	}
	<%-- 구역 표식은 제목이 아니라 바깥 상자에 둔다. 제목은 카드 안쪽 여백만큼 내려가 있어 이동한 뒤에도 앞 구역이 지금 구역으로 남았다. --%>
	<div id="yearly-profit-flow" data-page-section="${title}">
	@template._components.card(bodyClass = "p-4 gap-3", body = @`
		<div class="space-y-1">
			<h3 class="card-title section-title">${title}</h3>
			<p class="text-xs text-base-content/60">${MessageUtil.getMessage("stock.asset.growth.flow.desc")}</p>
		</div>
		<div class="grid grid-cols-[minmax(0,1fr)] gap-4 ${hasAccounts ? "xl:grid-cols-2" : ""}" data-yearly-flow>
			@if(hasAccounts)
				<div>
					<h4 class="mb-2 text-sm font-semibold">${byAccount}</h4>
					<div class="chart-box h-48"><canvas class="amount-chart" data-flow-series="${JsonMapper.shared().writeValueAsString(accountFlow.fold(8, others).chart())}" role="img" aria-label="${title + " - " + byAccount}"></canvas></div>
				</div>
			@endif
			<div>
				<h4 class="mb-2 text-sm font-semibold">${byStock}</h4>
				<div class="chart-box h-48"><canvas class="amount-chart" data-flow-series="${JsonMapper.shared().writeValueAsString(stockFlow.fold(8, others).chart())}" role="img" aria-label="${title + " - " + byStock}"></canvas></div>
			</div>
		</div>
		@if(hasAccounts)
			@template.stock.htmx.fragments.yearlyProfitFlowTable(flow = accountFlow, label = title + " - " + byAccount, nameLabel = MessageUtil.getMessage("common.label.account"), accounts = true)
		@endif
		@template.stock.htmx.fragments.yearlyProfitFlowTable(flow = stockFlow.fold(15, others), label = title + " - " + byStock, nameLabel = MessageUtil.getMessage("common.label.stock"))
	`)
	</div>
	<script nonce="${CspNonceHolder.getNonce()}">
		window.ensureStockCharts(function () {
			document.querySelectorAll("[data-flow-series]").forEach(function (canvas) {
				StockCharts.createSeriesChart(canvas, JSON.parse(canvas.getAttribute("data-flow-series")));
			});
		});
		<%-- 해가 많아 표가 넘치면 최근 해와 합계부터 보이게 오른쪽 끝에서 시작한다(이름 칸은 붙어 있다). --%>
		document.querySelectorAll("[data-flow-table]").forEach(function (table) {
			table.parentElement.scrollLeft = table.parentElement.scrollWidth;
		});
	</script>
@else
	<%-- 빈 응답은 selectionStorage.ts 가 교체를 취소해 자리표시와 이동 단추가 남는다. --%>
	<div hidden>-</div>
@endif
