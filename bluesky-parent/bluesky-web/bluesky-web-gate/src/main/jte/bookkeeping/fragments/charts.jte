@import net.luversof.web.gate.util.CspNonceHolder

<%-- 가계부 차트 공통(통계 · 자산). canvas[data-bk-chart] 의 data-bk-data(JSON)를 그린다.
     doughnut: {labels, values}. bar: {labels, series:[{label, values, type: bar|line, dashed}]} - 선 계열은 막대 위에 겹친다. --%>
<script src="/js/vendor/chart.umd.min.js"></script>
<%-- 차트 테마 색 · 애니메이션 기본값을 다른 화면과 맞춘다(ChartSupportScriptTest). --%>
<script src="/js/stock-charts.js"></script>
<script nonce="${CspNonceHolder.getNonce()}">
	(function () {
		var palette = ["#3763d0", "#e0803a", "#2a9d8f", "#c0457a", "#8a6bd1", "#b49a2e", "#4f8fbf", "#a35d3d", "#5c9e5a", "#7f7f8f"];
		var text = getComputedStyle(document.body).color;
		// 세로축은 짧게(1.2억 · 3,500만) - 전체 금액은 칸에 올리면 툴팁으로 본다
		var compact = new Intl.NumberFormat(document.documentElement.lang || undefined, { notation: "compact", maximumFractionDigits: 1 });
		document.querySelectorAll("canvas[data-bk-chart]").forEach(function (canvas) {
			var data = JSON.parse(canvas.getAttribute("data-bk-data"));
			// 금액 숨김(html.hide-amounts)일 때 주식 차트처럼 흐리게 가린다
			canvas.classList.add("amount-chart");
			if (canvas.getAttribute("data-bk-chart") === "doughnut") {
				// data-bk-legend: 범례 대신 그 표의 줄(tbody tr, 조각과 같은 순서) 앞에 같은 색 표시를 단다
				var legendTable = document.getElementById(canvas.getAttribute("data-bk-legend") || "");
				if (legendTable) {
					legendTable.querySelectorAll("tbody tr").forEach(function (row, i) {
						var swatch = document.createElement("span");
						swatch.setAttribute("aria-hidden", "true");
						swatch.className = "inline-block w-2.5 h-2.5 rounded-sm mr-2 align-middle";
						swatch.style.backgroundColor = palette[i % palette.length];
						row.cells[0].prepend(swatch);
					});
				}
				new Chart(canvas, {
					type: "doughnut",
					data: { labels: data.labels, datasets: [{ data: data.values, backgroundColor: data.labels.map(function (_, i) { return palette[i % palette.length]; }) }] },
					options: { plugins: { legend: { display: !legendTable, position: "bottom", labels: { color: text } } } }
				});
				return;
			}
			var links = canvas.hasAttribute("data-bk-links") ? JSON.parse(canvas.getAttribute("data-bk-links")) : null;
			new Chart(canvas, {
				type: "bar",
				data: {
					labels: data.labels,
					datasets: data.series.map(function (s, i) {
						var color = palette[i % palette.length];
						var line = s.type === "line";
						// 막대 두께 상한 · 모서리는 주식 차트와 같은 공통 규칙(StockCharts.style.bar)
						return Object.assign(line ? {} : StockCharts.style.bar(color), {
							type: line ? "line" : "bar",
							label: s.label,
							data: s.values,
							backgroundColor: color,
							borderColor: color,
							borderDash: s.dashed ? [6, 4] : undefined,
							pointRadius: line ? 2 : undefined,
							// 곡선 보정(tension)은 점 사이를 부풀려 실제로 없는 마이너스 구간을 그렸다 - 직선으로
							tension: 0,
							order: line ? 0 : 1,
							// 쌓는 차트(자산 추이): 막대끼리만 쌓고 선(순자산)은 따로
							stack: data.stacked ? (line ? "line" : "bars") : undefined
						});
					})
				},
				// data-bk-links: 칸마다 누를 주소(통계 → 그 날 · 그 달 내역). 한 계열이면 범례를 뺀다
				options: { maintainAspectRatio: false, onClick: links ? function (_, items) { if (items.length && links[items[0].index]) { location.href = links[items[0].index]; } } : undefined, onHover: links ? function (e, items) { e.native.target.style.cursor = items.length ? "pointer" : "default"; } : undefined, plugins: { legend: { display: data.series.length > 1, labels: { color: text } } }, scales: { x: { stacked: !!data.stacked, ticks: { color: text } }, y: { stacked: !!data.stacked, beginAtZero: !data.series.every(function (s) { return s.type === "line"; }), ticks: { color: text, callback: function (v) { return compact.format(v); } } } } }
			});
		});
	})();
</script>
