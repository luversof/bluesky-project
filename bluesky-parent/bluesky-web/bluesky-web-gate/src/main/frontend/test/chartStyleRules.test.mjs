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
const { areaGradientPlugin } = globalThis.window.__chartThemeInternals;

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
