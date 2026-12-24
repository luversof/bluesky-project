@import net.luversof.web.gate.util.CspNonceHolder
@import io.github.luversof.boot.context.support.MessageUtil

@param String title = null
@param String canvasId = "tradeDonutChart"
@param String legendId = "tradeDonutLegend"
@param String titleId = "tradeDonutTitle"
<%-- 고른 탭을 기억하는 이름의 앞부분(stockViewChoice). 매매 · 배당이 따로 기억한다 --%>
@param String choice = "tradeDonut"
<%-- 탭을 누르면 다시 그리는 window 함수 이름 --%>
@param String redraw = "switchTradeDonut"
<%-- 그림이 둘(실현 손익 | 매수 금액)일 때의 지표 탭 --%>
@param boolean metricTabs = true

!{
	String resolvedTitle = title != null ? title : MessageUtil.getMessage("stock.trade.chart.title.buy.concentration");
	String profitLabel = MessageUtil.getMessage("stock.trade.label.realized.profit");
	String buyAmountLabel = MessageUtil.getMessage("stock.trade.label.buy.amount");
	String byStockLabel = MessageUtil.getMessage("stock.label.by.stock");
	String byAccountLabel = MessageUtil.getMessage("stock.label.by.account");
}

<%-- xl:min-w-[30rem]: 1280 ~ 1500px 에서 범례가 도넛 옆에 서고 긴 종목명이 안 잘리는 폭. 2:3 으로만 나누면 범례가 186px 라 이름 다섯이 잘렸다(1366px, 2026-12-23). --%>
@template._components.card(cssClass = "flex-[2] min-w-[200px] xl:min-w-[30rem]", bodyClass = "p-4", body = @`
		<%-- 제목과 지표 탭은 자리가 모자라면 탭을 아래 줄로 내린다 - 한 줄에 밀어 넣으면 글꼴 200% 의 320px 에서 제목 "매수 집중도" 가
		     한 글자씩 세로로 쌓였다(실측 2026-09-17). --%>
		<div class="flex flex-wrap items-center justify-between gap-2 mb-2">
			<h2 id="${titleId}" data-page-section>${resolvedTitle}</h2>
			@if(metricTabs)
			<div role="tablist" class="tabs tabs-box w-full bg-base-200/70 p-1">
				<a class="tab h-auto min-h-8 flex-1 px-2 leading-tight" data-donut-redraw="${redraw}" data-choice-tab="${choice}Metric:profit" tabindex="0" role="tab" aria-controls="${canvasId}Panel">${profitLabel}</a>
				<a class="tab h-auto min-h-8 flex-1 px-2 leading-tight tab-active" data-donut-redraw="${redraw}" data-choice-tab="${choice}Metric:buy" tabindex="0" role="tab" aria-controls="${canvasId}Panel">${buyAmountLabel}</a>
			</div>
			@endif
		</div>
		<%-- 범례는 자리가 모자라면 아래 줄로 내려간다. 캔버스가 flex-shrink-0 w-[200px] 라
		     좁은 카드에서는 남는 폭이 음수가 되고 w-0 flex-1 인 범례가 0px 로 찌부러져 통째로 사라졌다
		     (실측 2026-09-15, 640px 2열 배치: 카드 203px 안에 캔버스 200px + gap 12px - 범례 폭 0).
		     종목별 비중이 안 보이던 자리다.
		     최소 폭은 min(10rem, 100%) - 10rem 만 두면 글꼴을 키울 때 같이 커져 320px + 글꼴 200% 에서 320px 이 되고 카드 밖으로 65px 삐져 페이지를 밀었다(실측 2026-09-17: 매매 · 배당 · 배당 이번달). --%>
		<%-- 범례 높이는 내용대로 - 조각은 상위 몇 개 + 기타라 열 줄 안팎이다. 200px 로 묶었더니 카드 아래가 비어 있는데도 마지막 한 줄 때문에 스크롤이 생겼다(2026-12-23). --%>
		<div id="${canvasId}Panel" role="${metricTabs ? "tabpanel" : null}" class="flex flex-wrap gap-3">
			<div class="chart-box chart-box-square flex-shrink-0 w-[200px] h-[200px]">
				<canvas id="${canvasId}" role="img" aria-label="${resolvedTitle}" class="amount-chart"></canvas>
			</div>
			<div class="flex flex-col min-w-[min(10rem,100%)] flex-1">
				<div role="tablist" class="tabs tabs-box w-full bg-base-200/70 p-1 mb-1">
					<a class="tab h-auto min-h-8 flex-1 px-2 leading-tight tab-active" data-donut-redraw="${redraw}" data-choice-tab="${choice}Group:stock" tabindex="0" role="tab" aria-controls="${legendId}">${byStockLabel}</a>
					<a class="tab h-auto min-h-8 flex-1 px-2 leading-tight" data-donut-redraw="${redraw}" data-choice-tab="${choice}Group:account" tabindex="0" role="tab" aria-controls="${legendId}">${byAccountLabel}</a>
				</div>
				<div id="${legendId}" role="tabpanel" tabindex="0" class="text-[0.72rem]"></div>
			</div>
		</div>
`)

<script nonce="${CspNonceHolder.getNonce()}">
	<%-- 이 컴포넌트는 htmx 스왑마다 재렌더될 수 있으므로 document 위임 + 전역 1회 가드로 바인딩한다. --%>
	if (!window.__donutTabsBound) {
		window.__donutTabsBound = true;
		document.addEventListener('click', function(event) {
			var tab = event.target && event.target.closest ? event.target.closest('[data-donut-redraw]') : null;
			if (!tab || typeof window[tab.dataset.donutRedraw] !== 'function') {
				return;
			}
			window[tab.dataset.donutRedraw]();
		});
	}
</script>
