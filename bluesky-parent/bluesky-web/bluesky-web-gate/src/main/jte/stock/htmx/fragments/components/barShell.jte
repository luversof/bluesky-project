@import io.github.luversof.boot.context.support.MessageUtil

@param String title = null
@param String canvasId = "tradeMonthlyChart"

!{
	String resolvedTitle = title != null ? title : MessageUtil.getMessage("stock.trade.chart.title.monthly.trade.amount");
}

@template._components.card(cssClass = "flex-[3] min-w-[280px] overflow-visible", bodyClass = "p-4", body = @`
		<h2 class="mb-3" data-page-section>${resolvedTitle}</h2>
		<%-- 실현손익이 아래 칸으로 들어가면서 220px 로는 그 칸이 41px 밖에 안 남았다(실측 2026-09-14).
		     위 칸의 막대 높이를 지키면서 아래 칸에 눈금 세 개가 들어갈 만큼만 늘린다.
		     옆 도넛 카드가 더 높으면 그 높이까지 채운다(chart-box-fill) - 그래프 아래가 70px 비었다(2026-12-23). --%>
		<div class="chart-box chart-box-fill relative h-[280px]">
			<canvas id="${canvasId}" role="img" aria-label="${resolvedTitle}" class="amount-chart"></canvas>
		</div>
`)
