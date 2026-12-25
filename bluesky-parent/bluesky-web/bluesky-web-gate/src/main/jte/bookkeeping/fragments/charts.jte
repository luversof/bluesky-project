@import net.luversof.web.gate.util.CspNonceHolder

<%-- 가계부 차트(통계 · 자산). canvas[data-bk-chart] 의 data-bk-data(JSON)를 공통 차트(stock-charts.ts)로 그린다 - 색 · 모양은 여기서 정하지 않는다.
     doughnut: {labels, values, colors, rowColors} - colors · rowColors(조각 · 범례 줄의 팔레트 번호)가 없으면 순서대로(createDonut).
     bar: createSeriesChart 의 SeriesChartData. data-bk-links: 조각 · 칸마다 누를 주소. --%>
<script src="/js/vendor/chart.umd.min.js"></script>
<%-- 차트 테마 색 · 애니메이션 기본값을 다른 화면과 맞춘다(ChartSupportScriptTest). --%>
<script src="/js/stock-charts.js"></script>
<script nonce="${CspNonceHolder.getNonce()}">
	(function () {
		var color = StockCharts.style.paletteColor;
		// 숨긴 칸(통계의 기간 칸 · hidden) 안의 차트는 그 칸을 열 때 bkDrawPending 으로 만든다 - 통계 화면은 차트 42개 중
		// 36개가 숨은 칸이라 진입 때 한꺼번에 만들고 있었다(2026-12-08).
		function drawNew() {
			document.querySelectorAll("canvas[data-bk-chart]:not([data-bk-pending])").forEach(function (canvas) {
				if (Chart.getChart(canvas)) return;
				if (canvas.closest("[hidden]")) canvas.setAttribute("data-bk-pending", ""); else draw(canvas);
			});
		}
		drawNew();
		document.addEventListener("htmx:afterSettle", drawNew); // 바꿔 끼운 본문의 새 캔버스
		window.bkDrawPending = function (root) {
			root.querySelectorAll("canvas[data-bk-pending]").forEach(function (canvas) {
				canvas.removeAttribute("data-bk-pending");
				draw(canvas);
			});
		};
		function draw(canvas) {
			var data = JSON.parse(canvas.getAttribute("data-bk-data"));
			// 금액 숨김(html.hide-amounts)일 때 주식 차트처럼 흐리게 가린다. data-rate-only: 내 금액이 없는 공개 수익률 차트라 둔다
			if (!canvas.hasAttribute("data-rate-only")) canvas.classList.add("amount-chart");
			var links = canvas.hasAttribute("data-bk-links") ? JSON.parse(canvas.getAttribute("data-bk-links")) : null;
			if (canvas.getAttribute("data-bk-chart") === "doughnut") {
				// data-bk-legend: 범례 대신 그 표의 줄(tbody tr, 조각과 같은 순서) 앞에 같은 색 표시를 단다
				var legendTable = document.getElementById(canvas.getAttribute("data-bk-legend") || "");
				if (legendTable) {
					legendTable.querySelectorAll("tbody tr:not([data-filler])").forEach(function (row, i) {
						// 조각이 없는 줄("이번에 없음")에는 달지 않는다
						if (data.rowColors && i >= data.rowColors.length) return;
						var swatch = document.createElement("span");
						swatch.setAttribute("aria-hidden", "true");
						swatch.className = "inline-block w-2.5 h-2.5 rounded-sm mr-2 align-middle";
						swatch.style.backgroundColor = color(data.rowColors ? data.rowColors[i] : i);
						row.cells[0].prepend(swatch);
					});
				}
				StockCharts.createDonut(canvas, {
					labels: data.labels,
					values: data.values,
					colors: data.labels.map(function (_, i) { return color(data.colors ? data.colors[i] : i); })
				}, { cutout: "50%", links: links, legend: !legendTable, sliceLabels: true });
				return;
			}
			StockCharts.createSeriesChart(canvas, data, links);
		}
	})();
</script>
