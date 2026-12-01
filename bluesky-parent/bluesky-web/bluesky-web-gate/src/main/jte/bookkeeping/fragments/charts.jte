@import net.luversof.web.gate.util.CspNonceHolder

<%-- 가계부 차트 공통(분류별 · 수입 · 지출 · 개요). canvas[data-bk-chart] 의 data-bk-data(JSON)를 그린다.
     doughnut: {labels, values}. bar: {labels, series:[{label, values, type: bar|line, dashed}]} - 선 계열은 막대 위에 겹친다. --%>
<script src="/js/vendor/chart.umd.min.js"></script>
<%-- 차트 테마 색 · 애니메이션 기본값을 다른 화면과 맞춘다(ChartSupportScriptTest). --%>
<script src="/js/stock-charts.js"></script>
<script nonce="${CspNonceHolder.getNonce()}">
	(function () {
		var palette = ["#3763d0", "#e0803a", "#2a9d8f", "#c0457a", "#8a6bd1", "#b49a2e", "#4f8fbf", "#a35d3d", "#5c9e5a", "#7f7f8f"];
		var text = getComputedStyle(document.body).color;
		document.querySelectorAll("canvas[data-bk-chart]").forEach(function (canvas) {
			var data = JSON.parse(canvas.getAttribute("data-bk-data"));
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
			new Chart(canvas, {
				type: "bar",
				data: {
					labels: data.labels,
					datasets: data.series.map(function (s, i) {
						var color = palette[i % palette.length];
						var line = s.type === "line";
						return {
							type: line ? "line" : "bar",
							label: s.label,
							data: s.values,
							backgroundColor: color,
							borderColor: color,
							borderDash: s.dashed ? [6, 4] : undefined,
							pointRadius: line ? 2 : undefined,
							tension: line ? 0.2 : undefined,
							order: line ? 0 : 1
						};
					})
				},
				options: { maintainAspectRatio: false, plugins: { legend: { labels: { color: text } } }, scales: { x: { ticks: { color: text } }, y: { ticks: { color: text } } } }
			});
		});
	})();
</script>
