// 차트 공통 규칙(StockCharts.style, 2026-12-02): 알파 바꾸기 · 면 그라데이션 · 범례 단색.
//
// 면은 위에서 아래로 옅어지는 그라데이션이라 그림 영역 크기를 알아야 만들 수 있다 - areaGradientPlugin 이 배치 다음에 칠한다.
// 범례 칸은 그림 밖이라 그라데이션으로 칠하면 바닥 알파(0.02)로 사라진다 - 범례는 늘 선 색(단색)이어야 한다.
// 빌드 산출물을 그대로 부른다. 배포되는 것은 그 파일이다.
import assert from "node:assert/strict";
import test from "node:test";

globalThis.window = globalThis.window ?? {};
globalThis.window.addEventListener = globalThis.window.addEventListener ?? (() => {});
globalThis.document = globalThis.document ?? {
	getElementById: () => null,
	querySelectorAll: () => [],
	addEventListener: () => {},
};

await import("../../resources/static/js/stock-charts.js");

const S = globalThis.window.StockCharts.style;
const { areaGradientPlugin, lonePointPlugin } = globalThis.window.__chartThemeInternals;

/** createLinearGradient 를 흉내 내 색 정지점만 모은다. */
function fakeChart(datasets) {
	return {
		chartArea: { top: 10, bottom: 210, left: 0, right: 300 },
		ctx: {
			createLinearGradient: (x0, y0, x1, y1) => ({ y0, y1, stops: [], addColorStop(at, c) { this.stops.push([at, c]); } }),
		},
		data: { datasets },
	};
}

test("알파만 바꾸고 모르는 형식은 그대로 둔다", () => {
	assert.equal(S.alpha("rgba(62, 159, 159, 1)", 0.7), "rgba(62, 159, 159, 0.7)");
	assert.equal(S.alpha("rgb(1,2,3)", 0.5), "rgba(1, 2, 3, 0.5)");
	assert.equal(S.alpha("#7c3aed", 0.5), "#7c3aed");
});

test("면은 그림 영역 위에서 아래로 옅어진다", () => {
	const ds = S.area(S.colors.value, "origin", { data: [1, 2] });
	assert.equal(ds.fill, "origin");
	assert.equal(typeof ds.backgroundColor, "string", "그림 전 기본값은 단색");
	areaGradientPlugin.afterLayout(fakeChart([ds]));
	assert.equal(ds.backgroundColor.y0, 10);
	assert.equal(ds.backgroundColor.y1, 210);
	assert.deepEqual(ds.backgroundColor.stops, [
		[0, "rgba(62, 159, 159, 0.22)"],
		[1, "rgba(62, 159, 159, 0.02)"],
	]);
	// 크기가 바뀌면 다시 칠한다 - 원래 색은 areaFill 에 남는다.
	assert.equal(ds.areaFill, S.colors.value);
});

test("원가 위 · 아래 면(수익 · 손실)은 각각 그라데이션, 기준선은 그대로", () => {
	const ds = S.area(S.colors.value, { target: "-1", above: S.colors.profit, below: S.colors.loss });
	assert.equal(ds.fill.target, "-1");
	areaGradientPlugin.afterLayout(fakeChart([ds]));
	assert.equal(ds.fill.above.stops[0][1], "rgba(239, 68, 68, 0.22)");
	assert.equal(ds.fill.below.stops[0][1], "rgba(59, 130, 246, 0.22)");
	assert.equal(ds.borderColor, S.colors.value, "선 색은 그대로");
});

test("areaFill 이 없는 데이터셋(가계부 차트 등)은 건드리지 않는다", () => {
	const ds = { backgroundColor: "red", fill: true };
	areaGradientPlugin.afterLayout(fakeChart([ds]));
	assert.equal(ds.backgroundColor, "red");
});

test("범례: 선은 짧은 선 · 단색, 막대는 둥근 네모", () => {
	globalThis.Chart = globalThis.Chart ?? {};
	globalThis.Chart.defaults = { plugins: { legend: { labels: { generateLabels: () => [
		{ datasetIndex: 0, fillStyle: { gradient: true } },
		{ datasetIndex: 1, fillStyle: "rgba(1, 2, 3, 0.7)", strokeStyle: "x" },
	] } } } };
	const line = S.area(S.colors.value);
	const bar = S.bar("rgba(1, 2, 3, 0.7)");
	const chart = { config: { type: "line" }, data: { datasets: [line, { ...bar, type: "bar" }] } };
	const items = S.legend().labels.generateLabels(chart);
	assert.equal(items[0].pointStyle, "line");
	assert.equal(items[0].fillStyle, S.colors.value, "그라데이션 대신 선 색");
	assert.equal(items[0].strokeStyle, S.colors.value);
	assert.equal(items[1].pointStyle, "rectRounded");
	assert.equal(items[1].fillStyle, "rgba(1, 2, 3, 0.7)");
	assert.deepEqual(items[0].lineDash, []);
	line.borderDash = [6, 4];
	assert.ok(S.legend().labels.generateLabels(chart)[0].lineDash.length, "점선은 범례에서도 점선");
});

test("선은 점 사이 곧은 선분 - monotone 은 tension 0 을 무시하고 휜다(2026-12-03)", () => {
	for (const ds of [S.line(S.colors.value), S.area(S.colors.value)]) {
		assert.equal(ds.tension, 0);
		assert.equal(ds.cubicInterpolationMode, "default");
	}
});

test("막대 두께 상한 12 · 모서리 2, 두께를 안 준 막대도 12, 봉은 제 상한(36) 그대로", () => {
	assert.equal(S.bar("red").maxBarThickness, 12);
	assert.equal(S.bar("red").borderRadius, 2);
	const SC = globalThis.window.StockCharts;
	const prevChart = globalThis.Chart;
	const prevGet = globalThis.document.getElementById;
	globalThis.Chart = function (ctx, config) { this.config = config; };
	globalThis.document.getElementById = () => ({ getContext: () => ({}) });
	try {
		const plain = SC.createChart("c", { type: "bar", data: { datasets: [{ data: [1] }] } });
		assert.equal(plain.config.data.datasets[0].maxBarThickness, 12);
		const days = ["2026-09-21", "2026-09-22", "2026-09-23"];
		const series = { labels: days, open: [100, 100, 100], high: [110, 110, 110], low: [90, 90, 90], close: [100, 105, 102], avg: [95, 95, 95] };
		const candle = SC.createChart("c", SC.candleChartConfig(series, {}).config);
		assert.deepEqual(candle.config.data.datasets.filter((d) => d.type === "bar").map((d) => d.maxBarThickness), [36, 36], "봉 폭은 칸 비율이 정한다");
	} finally {
		globalThis.Chart = prevChart;
		globalThis.document.getElementById = prevGet;
	}
});

test("나란한 막대는 칸이 넓어도 붙어 선다 - 좁은 칸에서는 기본값 0.8", () => {
	const share = S.bar("red").categoryPercentage;
	const chart = (width, slots, hidden = []) => ({ chart: {
		chartArea: { width, height: 200 }, options: {}, isDatasetVisible: (i) => !hidden.includes(i),
		data: { labels: Array(slots).fill(""), datasets: [{}, {}, { grouped: false }] } } });
	// 1300px 한 칸: 막대 둘(12 / 0.9 씩) = 26.7px 만 쓴다
	assert.ok(Math.abs(share(chart(1300, 1)) * 1300 - 26.67) < 0.01);
	assert.ok(Math.abs(share(chart(1300, 1, [1])) * 1300 - 13.33) < 0.01, "숨긴 막대의 자리는 비우지 않는다");
	assert.equal(share(chart(300, 13)), 0.8);
	assert.equal(share({ chart: { data: {} } }), 0.8, "그리기 전");
	assert.equal(share({ ...chart(1300, 1), dataset: { grouped: false } }), 0.8, "묶이지 않은 막대");
});

test("축: 호출부 눈금 설정이 공통값을 덮되 나머지 공통값은 남는다", () => {
	const y = S.y({ min: 0, ticks: { maxTicksLimit: 4 } });
	assert.equal(y.min, 0);
	assert.equal(y.ticks.maxTicksLimit, 4);
	assert.equal(y.ticks.font.size, 11);
	assert.equal(y.border.display, false);
	assert.equal(typeof y.grid.color, "function", "테마가 바뀌면 다시 읽는다");
	assert.equal(S.x().grid.display, false);
});

test("가로축 눈금 수: PC 폭(lg)의 넓은 그림에서만 110px 마다 하나까지 늘고, 크기가 바뀌면 다시 잰다", () => {
	const limit = S.x({ ticks: { maxTicksLimit: 8 } }).ticks.maxTicksLimit;
	const at = (lg, width) => {
		globalThis.window.matchMedia = (q) => ({ matches: lg && q === "(min-width: 64rem)" });
		return limit({ chart: { width } });
	};
	try {
		assert.equal(at(true, 1615), 14, "1920 폭 캔들");
		assert.equal(at(true, 945), 8, "호출부 값 아래로는 줄지 않는다");
		assert.equal(at(false, 1615), 8, "lg 미만 화면은 호출부 값 그대로");
	} finally {
		delete globalThis.window.matchMedia;
	}
	assert.equal(S.x().ticks.maxTicksLimit, undefined, "상한이 없던 축은 그대로(autoSkip 이 폭만큼 단다)");
	const yearTicks = S.x({ ticks: globalThis.window.StockCharts.dateAxisTicks(["2014-01-02", "2026-12-01"]) }).ticks;
	assert.equal(yearTicks.maxTicksLimit, undefined, "해 눈금은 스스로 폭을 본다");
	assert.equal(yearTicks.autoSkip, false);
});

test("좁은 그래프(480px 미만)는 날짜 · 축 제목 · 눈금 수를 줄이고, 넓으면 그대로", () => {
	const narrow = { width: 300, data: {} };
	const wide = { width: 1100, data: {} };
	const tick = (chart, labels, i) => {
		chart.data.labels = labels;
		return S.x().ticks.callback.call({ chart, getLabelForValue: (v) => labels[v] }, i);
	};
	const year = ["2025-12-14", "2026-06-16", "2026-12-13"];
	assert.equal(tick(narrow, year, 0), "25.12");
	assert.equal(tick(wide, year, 0), "2025-12-14");
	assert.equal(tick(narrow, ["2026-11-02", "2026-12-13"], 1), "12.13", "짧은 기간은 월.일");
	assert.equal(tick(narrow, ["2025-12", "2026-01"], 0), "25.12");
	assert.equal(tick(narrow, ["2025.12", "2026.01"], 0), "25.12", "활동 내역의 점 표기");
	assert.equal(tick(narrow, [2024, 2025], 1), 2025, "날짜가 아니면 그대로");

	const y = S.y({ title: { display: true, text: "총액" } });
	assert.equal(y.title.display({ chart: narrow }), false);
	assert.equal(y.title.display({ chart: wide }), true);
	assert.equal(y.title.text, "총액");
	assert.equal(y.ticks.maxTicksLimit({ chart: narrow }), 6);
	assert.equal(y.ticks.maxTicksLimit({ chart: wide }), 11);
	assert.equal(y.ticks.maxTicksLimit({ chart: { ...wide, height: 300 } }), 8, "넓어도 낮으면 줄인다");
	assert.equal(S.y({ title: { display: false } }).title.display, false, "끈 제목은 끈 채로");
});

test("좁은 그래프의 최고 · 최저 글자는 하나만 적는다", () => {
	const text = globalThis.window.StockCharts.extremeLabelText;
	assert.equal(text(true, "최고 대비", 200, 100, true, true), "▼ 최고 대비 -50.00%");
	assert.equal(text(true, "최고", 200, 100, false, true), "▼ 최고 ₩200");
	assert.equal(text(true, "최고", 200, 100, false), "▼ 최고 ₩200 (-50.00%)");
});

test("좁은 그래프는 붙은 매수 표시를 하나로 묶는다", () => {
	const labels = ["2026-01-01", "2026-01-02", "2026-01-03"];
	const config = globalThis.window.StockCharts.holdingsChartConfig({ labels, value: [1, 1, 1], cost: [1, 1, 1], buyCount: [1, 1, 1], dailyRealized: [0, 0, 0] }, {});
	const marks = config.plugins.find((p) => p.id === "holdingsTradeMarkers");
	const draw = (width) => {
		const ctx = new Proxy({}, { get: () => () => {}, set: () => true });
		// 표시 간격 6px: 좁은 그래프의 묶는 거리(10px)보다 가깝다.
		const chart = { width, ctx, chartArea: { left: 0, right: 100 }, scales: { x: { getPixelForValue: (i) => i * 6 }, y: { getPixelForValue: () => 50 } } };
		marks.afterDatasetsDraw(chart);
		return chart.$drawnMarkers.map((m) => m.date);
	};
	assert.deepEqual(draw(1100), labels);
	assert.deepEqual(draw(300), [labels[0], labels[2]]);
});

test("좁은 그래프의 범례는 앞의 넷만", () => {
	globalThis.Chart = { ...globalThis.Chart, defaults: { plugins: { legend: { labels: { generateLabels: (c) => c.data.datasets.map((_, i) => ({ datasetIndex: i })) } } } } };
	const datasets = Array.from({ length: 9 }, () => S.bar("red"));
	const count = (width) => S.legend().labels.generateLabels({ width, config: { type: "bar" }, data: { datasets } }).length;
	assert.equal(count(300), 4);
	assert.equal(count(1100), 9);
});

// 2026-12-25 자산 성장 하루짜리 기간: 점 하나로는 선이 그어지지 않아 차트가 빈칸이었다.
test("값이 하나뿐인 선에는 점을 찍고, 값이 늘면 점을 뺀다", () => {
	const lone = S.line(S.colors.value, { data: [null, 5, null] });
	const many = S.line(S.colors.cost, { data: [1, 2] });
	const own = { data: [1], pointRadius: 2 };
	const chart = { data: { datasets: [lone, many, own, { data: [1] }] } };
	lonePointPlugin.beforeUpdate(chart);
	assert.deepEqual(chart.data.datasets.map((d) => d.pointRadius), [4, 0, 2, undefined]);
	lone.data = [4, 5];
	lonePointPlugin.beforeUpdate(chart);
	assert.equal(lone.pointRadius, 0);
});
