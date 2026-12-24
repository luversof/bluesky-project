// 내 주식 점검의 1위 종목 링크(?show=내 종목&show=1위)로 열면 기준과 그 계열만 켠다.
import assert from "node:assert/strict";
import test from "node:test";

globalThis.window = globalThis.window ?? {};
globalThis.window.addEventListener = globalThis.window.addEventListener ?? (() => {});
globalThis.document = { getElementById: () => null, querySelectorAll: () => [], addEventListener: () => {} };
globalThis.location = { search: "?show=" + encodeURIComponent("내 것") + "&show=" + encodeURIComponent("1위") };
globalThis.Chart = class { constructor(canvas, config) { this.config = config; } };
globalThis.Chart.defaults = {};
globalThis.Chart.instances = {};

await import("../../resources/static/js/stock-charts.js");
const C = globalThis.window.StockCharts;

const line = (label, off) => ({ label, off, type: "line", values: [1, 2] });
const hidden = (dataset, series) =>
	C.createSeriesChart({ dataset, closest: () => null }, { labels: ["1", "2"], series }).config.data.datasets.map((x) => !!x.hidden);

test("기준과 부른 계열만 켜고, 평소 켜 두는 선도 끈다", () => {
	const series = [line("기준"), line("내 것"), line("다른 내 것"), line("1위", true), line("미보유", true)];
	assert.deepEqual(hidden({ chartKeep: "indexTrend" }, series), [false, false, true, false, true]);
});

test("부른 이름이 없는 차트와 선택을 기억하지 않는 차트는 그대로다", () => {
	assert.deepEqual(hidden({ chartKeep: "other" }, [line("기준"), line("가"), line("나", true)]), [false, false, true]);
	assert.deepEqual(hidden({}, [line("기준"), line("내 것"), line("가")]), [false, false, false]);
});

test("줄이 많은 그래프는 움직임 없이 그린다", () => {
	const animation = (n) => C.createSeriesChart({ dataset: {}, closest: () => null }, { labels: ["1", "2"], series: Array.from({ length: n }, (_, i) => line("줄" + i)) }).config.options.animation;
	assert.equal(animation(20), undefined);
	assert.equal(animation(21), false);
});
