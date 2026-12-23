// 도넛 · 항목 색 · 두 칸 그래프는 stock-charts 한 곳에만 있다(2026-12-17 가계부 · 매매 · 배당의 세 벌을 합쳤다).
import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import test from "node:test";

globalThis.window = globalThis.window ?? {};
globalThis.window.addEventListener = globalThis.window.addEventListener ?? (() => {});
globalThis.document = globalThis.document ?? {
	getElementById: () => null,
	querySelectorAll: () => [],
	addEventListener: () => {},
};
globalThis.Chart = class { constructor(canvas, config) { this.config = config; } };
globalThis.Chart.defaults = {};
globalThis.Chart.instances = {};

await import("../../resources/static/js/stock-charts.js");
const C = globalThis.window.StockCharts;

const bar = { label: "a", type: "bar", values: [1, 2] };
const line = { label: "b", type: "line", values: [1, 2] };
const seriesChart = (data, links) => C.createSeriesChart({}, { labels: ["1", "2"], ...data }, links).config;

test("항목 색은 묶은 나머지의 회색을 건너뛰고, 열아홉 개까지 겹치지 않는다", () => {
	const colors = Array.from({ length: 19 }, (_, i) => C.style.itemColor(i));
	assert.equal(new Set(colors).size, 19);
	assert.ok(!colors.includes(C.style.othersColor));
	assert.equal(C.style.paletteColor(9), C.style.othersColor, "서버(StatsView)가 9번을 회색으로 쓴다");
});

test("선만 있으면 점에 닿지 않아도 가장 가까운 선의 이름과 값이 뜬다", () => {
	const lines = seriesChart({ series: [line, { ...line, label: "c" }], percent: true });
	assert.deepEqual(lines.options.interaction, { mode: "nearest", intersect: false });
	const label = lines.options.plugins.tooltip.callbacks.label;
	assert.equal(label({ dataset: { label: "c" }, parsed: { y: 12.3 } }), "c: 12.3%");
	assert.equal(seriesChart({ series: [bar, line] }).options.interaction, undefined, "막대가 있으면 그대로");
});

test("올린 선만 또렷하고 나머지는 흐리며, 벗어나면 모두 또렷하다", () => {
	const plugin = seriesChart({ series: [line, { ...line, label: "c" }] }).plugins[0];
	const alpha = (active, index) => {
		const chart = { ctx: {}, getActiveElements: () => active };
		plugin.beforeDatasetDraw(chart, { index });
		return chart.ctx.globalAlpha;
	};
	assert.equal(alpha([{ datasetIndex: 1 }], 1), 1);
	assert.ok(alpha([{ datasetIndex: 1 }], 0) < 1);
	assert.equal(alpha([], 0), 1);
});

// Chart.js 는 stack 없는 축의 stackWeight 도 높이에 곱한다 - 배포 화면에서 그래프 아래가 잘렸다(2026-12-17).
test("한 축 그래프에는 stackWeight 가 없고, 두 칸이면 계열 하나가 아래 축으로 간다", () => {
	const one = seriesChart({ series: [bar, line] });
	assert.deepEqual(Object.keys(one.options.scales).sort(), ["x", "y"]);
	assert.equal(one.options.scales.y.stackWeight, undefined);
	const two = seriesChart({ series: [bar, { ...bar, label: "c" }, line], lower: 1 });
	assert.deepEqual(two.data.datasets.map((d) => d.yAxisID), ["y", "lower", "y"]);
	assert.equal(two.options.scales.y.stack, two.options.scales.lower.stack);
	assert.equal(two.options.scales.y.ticks.maxTicksLimit, 6, "위 칸이 낮아 눈금을 건너뛰면 0 이 빠진다");
	const order = Object.keys(two.options.scales);
	assert.ok(order.indexOf("lower") < order.indexOf("y"), "Chart.js 는 먼저 적은 축을 아래에 놓는다");
	const tick = two.options.scales.lower.ticks.callback;
	assert.equal(tick(200, 2, [0, 1, 2]), "", "맨 위 눈금은 위 칸의 0 과 겹친다");
	assert.notEqual(tick(100, 1, [0, 1, 2]), "");
});

test("세로 눈금은 이웃과 같은 글자가 되지 않게 자릿수를 늘린다", () => {
	const { callback } = seriesChart({ series: [bar] }).options.scales.y.ticks;
	const labels = (values) => values.map((value, i) => callback(value, i, values.map((v) => ({ value: v }))));
	assert.equal(new Set(labels([1150, 1200, 1250, 1300])).size, 4);
	assert.deepEqual(labels([0, 500000000, 1000000000]).map((x) => x.length > 0), [true, true, true]);
	assert.equal(labels([1000, 2000])[0], labels([1000, 3000])[0], "겹치지 않으면 한 자리 그대로");
});

test("가로 눈금은 연-월처럼 긴 이름일 때만 사이를 더 띄운다", () => {
	const padding = (labels) => seriesChart({ series: [bar], labels }).options.scales.x.ticks.autoSkipPadding;
	assert.equal(padding(["2025-11", "2025-12"]), 16);
	assert.equal(padding(["2025", "2026"]), undefined);
});

test("가로 막대: 값은 가로축, 이름은 세로축이고 한 줄의 계열을 함께 보여 준다", () => {
	const { options } = seriesChart({ series: [bar, { ...bar, label: "c" }], percent: true, horizontal: true });
	assert.equal(options.indexAxis, "y");
	assert.equal(options.interaction.mode, "index");
	assert.equal(options.plugins.tooltip.callbacks.label({ dataset: { label: "c" }, parsed: { x: -3.5, y: 0 } }), "c: -3.5%");
	assert.equal(options.scales.x.ticks.callback(20), "20%");
	const name = (width, label = "RISE 견본 종목") => options.scales.y.ticks.callback.call({ chart: { width }, getLabelForValue: () => label }, 0);
	assert.equal(name(1200), "RISE 견본 종목");
	assert.deepEqual(name(340), ["RISE", "견본 종목"]);
	assert.deepEqual(name(340, "TIGER 코리아배당다우존스위클리커버드콜"), ["TIGER", "코리아배당다우존스위클리커버…"]);
	assert.equal(options.scales.y.ticks.autoSkip, false, "종목 이름은 빠지지 않는다");
});

test("rebase: 고른 칸이 0% 가 되고, 그때 값이 없던 계열은 빈다", () => {
	// 100 → 200 → 110: 처음부터 보면 +10%, 가운데부터 보면 -45%. 산 날에 따라 순서가 뒤집히는 까닭이다
	assert.deepEqual(C.rebasedValues([100, 200, 110], 0, 2), [0, 100, 10]);
	assert.deepEqual(C.rebasedValues([100, 200, 110], 1, 2), [0, -45]);
	assert.deepEqual(C.rebasedValues([null, 50, 55], 0, 2), []);
	assert.deepEqual(C.rebasedValues([null, 50, 55], 1, 2), [0, 10]);
	assert.ok(Object.is(C.rebasedValues([10000, 9999], 0, 1)[1], 0), "-0 은 화면에 -0% 로 적힌다");

	const canvas = { closest: () => null };
	const { data } = C.createSeriesChart(canvas, { labels: ["1", "2", "3"], percent: true, rebase: "2", series: [{ ...line, values: [100, 200, 110] }] }).config;
	assert.deepEqual(data.labels, ["2", "3"]);
	assert.deepEqual(data.datasets[0].data, [0, -45]);
});

test("고른 기간의 길이는 달력대로 세고, 날짜가 아닌 칸이면 비운다", () => {
	assert.equal(C.periodLength("2025-12-19", "2026-12-22", "ko-KR"), "1년 3일");
	assert.equal(C.periodLength("2025-09-26", "2026-12-22", "ko-KR"), "1년 2개월 26일");
	assert.equal(C.periodLength("2026-11-27", "2026-12-22", "en-US"), "25 days");
	assert.equal(C.periodLength("2025-01-31", "2025-03-01", "ko-KR"), "1개월 1일", "1월 31일의 한 달 뒤는 2월 말일이다");
	assert.equal(C.periodLength("1월", "3월", "ko-KR"), "");
});

test("좁은 그래프의 선 끝 이름은 운용사를 빼되, 첫 계열(기준)은 그대로 적는다", () => {
	const { plugins } = C.createSeriesChart({ closest: () => null }, { labels: ["1", "2"], rebase: "1", percent: true, series: [line, { ...line, label: "c" }] }).config;
	const { name } = plugins.find((x) => x.id === "endLabel");
	assert.equal(name({ width: 340 }, "KOSPI 200", 0), "KOSPI 200");
	assert.equal(name({ width: 340 }, "RISE 견본 종목", 1), "견본 종목");
	assert.equal(name({ width: 1000 }, "RISE 견본 종목", 1), "RISE 견본 종목");
});

test("off 계열은 처음에 꺼져 있고, 골라 둔 것만 켜진 채 열린다", () => {
	const data = { labels: ["1", "2"], series: [line, { ...line, label: "c", off: true }, { ...line, label: "d", off: true }] };
	const hidden = (canvas) => C.createSeriesChart(canvas, data).config.data.datasets.map((x) => x.hidden);
	assert.deepEqual(hidden({}), [false, true, true]);
	globalThis.localStorage = { getItem: (key) => (key === "chartPicked:x" ? '["d"]' : null) };
	assert.deepEqual(hidden({ dataset: { chartKeep: "x" } }), [false, true, false]);
	globalThis.sessionStorage = { getItem: (key) => (key === "chartHidden:x" ? '["b"]' : null) };
	assert.deepEqual(hidden({ dataset: { chartKeep: "x" } }), [true, true, false], "이 탭에서 끈 선은 화면을 새로 열어도 꺼져 있다");
	assert.deepEqual(hidden({ dataset: { chartKeep: "y" } }), [false, true, true], "다른 그래프는 그대로");
	delete globalThis.localStorage;
	delete globalThis.sessionStorage;
});

test("계열 색은 팔레트 번호, 없으면 순서", () => {
	const { datasets } = seriesChart({ series: [bar, { ...bar, color: 9 }, { ...bar, colors: [2, 0] }] }).data;
	assert.equal(datasets[0].backgroundColor, C.style.paletteColor(0));
	assert.equal(datasets[1].backgroundColor, C.style.othersColor);
	assert.deepEqual(datasets[2].backgroundColor, [C.style.paletteColor(2), C.style.paletteColor(0)]);
});

test("막대는 공통 테두리를 따르고 선만 제 색을 테두리로 쓴다", () => {
	const { data } = seriesChart({ series: [{ ...line, type: "bar", color: 4 }, line] });
	assert.equal(data.datasets[0].borderColor, undefined, "막대에 색을 주면 테마를 바꾼 뒤와 모양이 달라진다");
	assert.ok(data.datasets[1].borderColor, "선은 테두리색이 곧 선 색이다");
});

test("묶인 조각은 눌러도 가지 않고 손 모양도 아니다", () => {
	const { onHover, onClick } = C.createDonut({}, { labels: ["a", "b"], values: [1, 2], colors: ["x", "y"] }, { links: ["/a", null] }).config.options;
	const cursor = (index) => { const e = { native: { target: { style: {} } } }; onHover(e, [{ index }]); return e.native.target.style.cursor; };
	assert.equal(cursor(0), "pointer");
	assert.equal(cursor(1), "default");
	onClick({}, [{ index: 1 }]);
	onClick({}, []);
});

test("도넛을 직접 만드는 곳은 공통 파일뿐이다", () => {
	const root = new URL("../../", import.meta.url);
	const found = readdirSync(root, { recursive: true })
		.map((f) => String(f).replaceAll("\\", "/"))
		.filter((f) => /^(jte|frontend\/src)\/.*\.(jte|ts)$/.test(f))
		.filter((f) => /type:\s*["']doughnut["']/.test(readFileSync(new URL(f, root), "utf8")));
	assert.deepEqual(found, ["frontend/src/stock-charts.ts"]);
});

test("차이를 읽는 두 선은 한 칸의 두 값과 차이를 함께 보여 준다", () => {
	const o = seriesChart({ series: [line, { ...line, label: "c" }], gap: "지수보다" });
	assert.equal(o.options.interaction.mode, "index");
	assert.equal(o.plugins.length, 0, "둘 다 읽으므로 한 선을 흐리게 하지 않는다");
	const footer = o.options.plugins.tooltip.callbacks.footer;
	const mine = { datasetIndex: 0, parsed: { y: 100 } };
	const other = { datasetIndex: 1, parsed: { y: 1500 } };
	assert.equal(footer([other, mine]), "지수보다: -1,400");
	assert.equal(footer([{ ...mine, parsed: { y: 1600 } }, other]), "지수보다: +100");
	assert.equal(footer([mine]), "", "하나를 꺼 두면 뺄 짝이 없다");
	const dashed = [2, 3].map((datasetIndex) => ({ datasetIndex, parsed: { y: 7 } }));
	assert.equal(footer([mine, other, ...dashed]), "지수보다: -1,400", "겹쳐 그린 점선은 빼지 않는다");
	assert.equal(footer([mine, ...dashed]), "");
});

test("선 끝 이름표는 순위를 지키며 겹치지 않고 그림 안에 머문다", () => {
	assert.deepEqual(C.spreadLabels([50, 10, 90], 14, 0, 100), [50, 10, 90], "떨어져 있으면 선 끝 그대로");
	assert.deepEqual(C.spreadLabels([21, 20, 22], 14, 0, 100), [34, 20, 48]);
	assert.deepEqual(C.spreadLabels([99, 98, 100], 14, 0, 100), [86, 72, 100], "바닥에 몰리면 위로 민다");
});
