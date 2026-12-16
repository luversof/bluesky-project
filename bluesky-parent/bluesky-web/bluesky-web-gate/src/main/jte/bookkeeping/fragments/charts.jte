@import net.luversof.web.gate.util.CspNonceHolder

<%-- 가계부 차트 공통(통계 · 자산). canvas[data-bk-chart] 의 data-bk-data(JSON)를 그린다.
     doughnut: {labels, values, colors, rowColors} - colors · rowColors(조각 · 범례 줄의 팔레트 번호)가 없으면 순서대로. bar: {labels, series:[{label, values, type: bar|line, dashed, colors}]} - 선 계열은 막대 위에 겹친다.
     bar 의 선택 칸: stacked(막대끼리 쌓기), percent(값이 % - 축 · 툴팁), floating(값이 [아래, 위] - 폭포, 툴팁은 위 - 아래),
     colors(막대마다 팔레트 번호), zero(선만 있어도 축을 0 부터 - 누적),
     lower(이 번호의 계열만 아래 칸에 따로 - 축도 따로). 계열의 color 는 팔레트 번호(없으면 순서대로). 값 null 은 칸을 비운다. --%>
<script src="/js/vendor/chart.umd.min.js"></script>
<%-- 차트 테마 색 · 애니메이션 기본값을 다른 화면과 맞춘다(ChartSupportScriptTest). --%>
<script src="/js/stock-charts.js"></script>
<script nonce="${CspNonceHolder.getNonce()}">
	(function () {
		var palette = ["#3763d0", "#e0803a", "#2a9d8f", "#c0457a", "#8a6bd1", "#b49a2e", "#4f8fbf", "#a35d3d", "#5c9e5a", "#7f7f8f",
			// 열 개를 넘는 분류: 위 색의 어두운 짝(9번 회색은 "그 외" 몫)
			"#1f3a80", "#8f4a16", "#14564d", "#74213f", "#4f3590", "#6b5a12", "#24546f", "#5e3018", "#2f5e2d", "#3d3d4a"];
		var text = getComputedStyle(document.body).color;
		// 세로축은 짧게(1.2억 · 3,500만) - 전체 금액은 칸에 올리면 툴팁으로 본다
		var compact = new Intl.NumberFormat(document.documentElement.lang || undefined, { notation: "compact", maximumFractionDigits: 1 });
		var full = new Intl.NumberFormat(document.documentElement.lang || undefined, { maximumFractionDigits: 2 });
		// 숨긴 칸(통계의 기간 칸 · hidden) 안의 차트는 그 칸을 열 때 bkDrawPending 으로 만든다 - 통계 화면은 차트 42개 중
		// 36개가 숨은 칸이라 진입 때 한꺼번에 만들고 있었다(2026-12-08).
		document.querySelectorAll("canvas[data-bk-chart]").forEach(function (canvas) {
			if (canvas.closest("[hidden]")) canvas.setAttribute("data-bk-pending", ""); else draw(canvas);
		});
		window.bkDrawPending = function (root) {
			root.querySelectorAll("canvas[data-bk-pending]").forEach(function (canvas) {
				canvas.removeAttribute("data-bk-pending");
				draw(canvas);
			});
		};
		function draw(canvas) {
			var data = JSON.parse(canvas.getAttribute("data-bk-data"));
			// 금액 숨김(html.hide-amounts)일 때 주식 차트처럼 흐리게 가린다
			canvas.classList.add("amount-chart");
			var links = canvas.hasAttribute("data-bk-links") ? JSON.parse(canvas.getAttribute("data-bk-links")) : null;
			if (canvas.getAttribute("data-bk-chart") === "doughnut") {
				// data-bk-legend: 범례 대신 그 표의 줄(tbody tr, 조각과 같은 순서) 앞에 같은 색 표시를 단다
				var legendTable = document.getElementById(canvas.getAttribute("data-bk-legend") || "");
				if (legendTable) {
					legendTable.querySelectorAll("tbody tr:not([data-filler])").forEach(function (row, i) {
						var swatch = document.createElement("span");
						swatch.setAttribute("aria-hidden", "true");
						swatch.className = "inline-block w-2.5 h-2.5 rounded-sm mr-2 align-middle";
						swatch.style.backgroundColor = palette[(data.rowColors ? data.rowColors[i] : i) % palette.length];
						row.cells[0].prepend(swatch);
					});
				}
				new Chart(canvas, {
					type: "doughnut",
					data: { labels: data.labels, datasets: [{ data: data.values, backgroundColor: data.labels.map(function (_, i) { return palette[(data.colors ? data.colors[i] : i) % palette.length]; }) }] },
					// data-bk-links: 조각 → 그 분류의 내역(통계 분류별)
					options: { onClick: links ? function (_, items) { if (items.length && links[items[0].index]) { location.href = links[items[0].index]; } } : undefined, onHover: links ? function (e, items) { e.native.target.style.cursor = items.length && links[items[0].index] ? "pointer" : "default"; } : undefined, plugins: { legend: { display: !legendTable, position: "bottom", labels: { color: text } } } },
					// 큰 조각(5% 이상)에는 이름 · 비중을 조각 위에 적는다(2026-12-05 사용자 - 항목이 눈에 보이게). 이름이 조각보다 길면 비중만.
					plugins: [{
						id: "bkSliceLabels",
						afterDatasetsDraw: function (chart) {
							var values = data.values, total = values.reduce(function (a, b) { return a + b; }, 0);
							if (!total) return;
							var ctx = chart.ctx;
							ctx.save();
							ctx.font = "600 12px " + getComputedStyle(document.body).fontFamily;
							ctx.textAlign = "center";
							ctx.textBaseline = "middle";
							ctx.fillStyle = "#fff";
							chart.getDatasetMeta(0).data.forEach(function (arc, i) {
								if (values[i] / total < 0.05) return;
								var p = arc.tooltipPosition();
								var pct = Math.round(values[i] / total * 1000) / 10 + "%";
								var room = (arc.innerRadius + arc.outerRadius) / 2 * arc.circumference;
								if (ctx.measureText(data.labels[i]).width < room * 0.9) {
									ctx.fillText(data.labels[i], p.x, p.y - 7);
									ctx.fillText(pct, p.x, p.y + 8);
								} else {
									ctx.fillText(pct, p.x, p.y);
								}
							});
							ctx.restore();
						}
					}]
				});
				return;
			}
			// 폭포: 시작 · 끝 막대(0 부터)가 축을 0 에 붙이면 수입 · 지출 계단이 납작하다 - 계단 끝값 둘레에서 축을 시작한다(시작 · 끝 막대는 아래가 잘린다)
			var floorMin;
			if (data.floating) {
				var ends = data.series[0].values.reduce(function (a, v) { return a.concat(v); }, []).filter(function (v) { return v !== 0; });
				var lo = Math.min.apply(null, ends), hi = Math.max.apply(null, ends);
				floorMin = lo > 0 ? Math.max(0, lo - (hi - lo) * 0.3) : undefined;
			}
			// 축은 공통 규칙(StockCharts.style) - 좁은 그래프에서 날짜 · 눈금이 다른 화면과 같이 간략해진다
			var S = StockCharts.style;
			// 위아래 두 칸: 축을 이어 쌓고(stack) 아래 칸은 0 부터. 칸마다 막대가 하나라 나란히 두지 않는다(grouped)
			// stackWeight 는 칸을 나눌 때만 준다 - 한 축에 주면 Chart.js 가 축을 그 배수만큼 길게 잡아 그래프가 잘렸다(2026-12-17)
			var split = data.lower !== undefined;
			var upperAxis = split ? { stack: "flow", stackWeight: 3 } : {};
			// 아래 칸 맨 위 눈금은 위 칸의 0 과 겹쳐 적지 않는다
			var lowerAxis = !split ? {} : { lower: S.y({ position: "left", stack: "flow", stackWeight: 2, beginAtZero: true, ticks: { color: text, maxTicksLimit: 4, callback: function (v, i, ticks) { return i > 0 && i === ticks.length - 1 ? "" : compact.format(v); } } }) };
			new Chart(canvas, {
				type: "bar",
				data: {
					labels: data.labels,
					datasets: data.series.map(function (s, i) {
						var color = palette[(s.color == null ? i : s.color) % palette.length];
						var line = s.type === "line";
						// 막대 두께 상한 · 모서리는 주식 차트와 같은 공통 규칙(StockCharts.style.bar)
						return Object.assign(line ? {} : StockCharts.style.bar(color), {
							type: line ? "line" : "bar",
							label: s.label,
							data: s.values,
							backgroundColor: s.colors ? s.colors.map(function (n) { return palette[n % palette.length]; }) : color,
							borderColor: color,
							borderDash: s.dashed ? [6, 4] : undefined,
							pointRadius: line ? 2 : undefined,
							// 곡선 보정(tension)은 점 사이를 부풀려 실제로 없는 마이너스 구간을 그렸다 - 직선으로
							tension: 0,
							order: line ? 0 : 1,
							yAxisID: i === data.lower ? "lower" : "y",
							grouped: !split,
							// 쌓는 차트(자산 추이): 막대끼리만 쌓고 선(순자산)은 따로
							stack: data.stacked ? (line ? "line" : "bars") : undefined
						});
					})
				},
				// data-bk-links: 칸마다 누를 주소(통계 → 그 달 내역 · 그 해 월별). 한 계열이면 범례를 뺀다
				options: { maintainAspectRatio: false, onClick: links ? function (_, items) { if (items.length && links[items[0].index]) { location.href = links[items[0].index]; } } : undefined, onHover: links ? function (e, items) { e.native.target.style.cursor = items.length ? "pointer" : "default"; } : undefined, plugins: { a11ySummary: { unit: data.percent ? "%" : "" }, legend: S.legend({ display: data.series.length > 1, labels: { color: text } }), tooltip: { callbacks: { label: function (c) { var v = data.floating ? c.raw[1] - c.raw[0] : c.parsed.y; return (data.series.length > 1 ? c.dataset.label + ": " : "") + full.format(v) + (data.percent ? "%" : ""); } } } }, scales: Object.assign(lowerAxis, { x: S.x({ stacked: !!data.stacked, ticks: { color: text } }), y: S.y(Object.assign(upperAxis, { stacked: !!data.stacked, min: floorMin, beginAtZero: floorMin === undefined && (data.zero || !data.series.every(function (s) { return s.type === "line"; })), ticks: { color: text, callback: function (v) { return data.percent ? v + "%" : compact.format(v); } } })) }) }
			});
		}
	})();
</script>
