// Frontend-managed TypeScript version of stock-charts
declare const Chart: any;

interface StockChartsAPI {
	/** 지수(원값)를 고른 칸 = 0% 로 맞춘 등락률(검증용). */
	rebasedValues?: (values: (number | null)[], from: number, to: number) => number[];
	periodLength?: (from: string, to: string, locale: string) => string;
	/** 선 끝 이름표를 겹치지 않게 벌린 세로 자리(검증용). */
	spreadLabels?: (ys: number[], gap: number, top: number, bottom: number) => number[];
	/** Chart.js 전역 애니메이션 기본값을 다시 적용한다(검증·재초기화용). */
	applyChartAnimationDefaults?: (chartLib?: any) => number | null;
	applyChartLocaleDefault?: (chartLib?: any) => string | null;
	/** 첫 등장 애니메이션 플러그인(검증용). */
	entryAnimationPlugin?: any;
	initMonthlyFromData?: (
		tradeData: any[],
		canvasId?: string,
		existingInstance?: any,
	) => any;
	initDonutFromData?: (
		tradeData: any[],
		opts?: any,
		existingInstance?: any,
	) => any;
	balancedPercents?: (values: number[], digits?: number) => string[];
	escapeHtml?: (value: unknown) => string;
	renderChartEmptyNote?: (
		canvasId: string,
		isEmpty: boolean,
		message: string,
	) => boolean;
	createChart?: (canvasId: string, config: any, existingInstance?: any) => any;
	/** 항목이 많으면 큰 것 top 개만 남기고 나머지를 하나로 묶는다. */
	groupTop?: typeof groupTop;
	/** 도넛 하나(가계부 분류 · 매매 · 배당이 같이 쓴다). */
	createDonut?: typeof createDonut;
	donutLegendHtml?: typeof donutLegendHtml;
	/** 칸마다 막대 · 선 계열(가계부 통계 · 자산). 계열 하나를 아래 칸에 따로 그릴 수 있다(lower). */
	createSeriesChart?: typeof createSeriesChart;
	dateAxisTicks?: (labels: string[]) => any;
	logTickLabel?: (value: number) => string;
	holdingsChartConfig?: (series: any, texts: any, opts?: any) => any;
	createHoldingsChart?: (
		canvasId: string,
		series: any,
		texts: any,
		opts?: any,
		existingInstance?: any,
	) => any;
	getLocale?: () => string;
	formatNumber?: (value: any) => string;
	formatCurrency?: (value: any) => string;
	formatCompactNumber?: (value: any) => string;
	moneyTick?: (value: any, index?: number, ticks?: { value: number }[]) => string;
	extremeGapText?: (lastV: number, extreme: number) => string;
	canvasFont?: (px: number, weight?: string) => string;
	extremeLabelText?: (isMax: boolean, label: string, extreme: number, lastV: number, gapAmount: boolean) => string;
	candleBuckets?: (series: any, maxCandles?: number) => any;
	splitTooltipLine?: (line: string) => string[];
	nextCandleIndex?: (key: string, current: number, count: number) => number;
	candleYRange?: (candles: any[]) => any;
	candleChartConfig?: (series: any, texts: any) => any;
	createCandleChart?: (canvasId: string, series: any, texts: any, existingInstance?: any) => any;
	resizeIfChanged?: (chart: any) => boolean;
	/** 차트 공통 규칙(색 · 선 · 면 · 막대 · 축 · 범례). 아래 "차트 공통 규칙" 절. */
	style?: ChartStyleAPI;
}

interface ChartStyleAPI {
	colors: Record<string, string>;
	paletteColor: (n: number) => string;
	itemColor: (rank: number) => string;
	othersColor: string;
	alpha: (color: string, a: number) => string;
	line: (color: string, extra?: any) => any;
	area: (color: string, fill?: any, extra?: any) => any;
	bar: (color: any, extra?: any) => any;
	x: (extra?: any) => any;
	y: (extra?: any) => any;
	legend: (extra?: any) => any;
}

const StockCharts: StockChartsAPI = {};

// ---- 차트 공통 규칙(2026-12-02) ----
// 주식 차트의 색 · 선 · 면 · 막대 · 축 · 범례는 여기서만 정한다. 예전에는 차트마다 따로 적어(곡선 0.3 · 0.2 · 0, 격자 실선 · 점선,
// 채움 알파 0.25 고정) 같은 "총 자산" 이 대시보드에선 파란 면, 자산 성장에선 청록 선 + 진분홍 면이었다.
// 모양: 선 2px 하나 + 위에서 아래로 옅어지는 면, 격자는 가로선만 옅게, 점은 가리킬 때만, 막대는 둥근 모서리.
// Chart.defaults 는 건드리지 않는다 - 가계부 화면도 이 파일을 불러 전역 기본값을 바꾸면 그쪽 차트까지 바뀐다.

/**
 * 뜻이 정해진 색. 같은 뜻은 어느 차트에서나 같은 색이다(수익 = 빨강 · 손실 = 파랑, gate-ui-conventions).
 * 선 색은 배경 대비 3:1 을 맞춘 값이다(ChartLineColorContrastTest) - 밝게 바꾸면 선이 배경에 묻힌다.
 */
const CHART_COLORS: Record<string, string> = {
	value: "rgba(62, 159, 159, 1)", // 총 자산 · 보유 평가액
	cost: "rgba(139, 145, 156, 1)", // 투자원금 · 매수 원가
	profit: "rgba(239, 68, 68, 1)", // 수익 · 매수
	loss: "rgba(59, 130, 246, 1)", // 손실 · 매도
	dividend: "rgba(29, 167, 80, 1)", // 배당 · 수익 합산
	realized: "rgba(99, 102, 241, 1)", // 실현 손익 누적
};

/**
 * 뜻이 없는 항목(분류 · 종목 · 계좌)의 색. 서버가 번호로 가리키기도 한다(StatsView - 순서를 바꾸면 안 된다).
 * 9번 회색은 묶은 나머지("그 외 N개")의 몫이라 항목은 건너뛴다. 10번부터는 앞 색의 어두운 짝.
 */
const ITEM_PALETTE = [
	"#3763d0", "#e0803a", "#2a9d8f", "#c0457a", "#8a6bd1", "#b49a2e", "#4f8fbf", "#a35d3d", "#5c9e5a", "#7f7f8f",
	"#1f3a80", "#8f4a16", "#14564d", "#74213f", "#4f3590", "#6b5a12", "#24546f", "#5e3018", "#2f5e2d", "#3d3d4a",
];
const OTHERS_INDEX = 9;

function paletteColor(n: number): string {
	return ITEM_PALETTE[n % ITEM_PALETTE.length];
}

/** 큰 것부터 센 자리(0 부터)의 색. */
function itemColor(rank: number): string {
	const r = rank % (ITEM_PALETTE.length - 1);
	return ITEM_PALETTE[r < OTHERS_INDEX ? r : r + 1];
}

/** 면 그라데이션 위 · 아래 알파. 위가 진하고 바닥으로 갈수록 사라진다. */
const AREA_TOP_ALPHA = 0.22;
const AREA_BOTTOM_ALPHA = 0.02;

/** rgba()/rgb() 색의 알파만 바꾼다. 모르는 형식은 그대로 돌려준다. */
function withAlpha(color: string, a: number): string {
	const m = /^rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)/.exec(String(color || ""));
	return m ? "rgba(" + m[1] + ", " + m[2] + ", " + m[3] + ", " + a + ")" : color;
}

/** 가로 격자색. 테마 본문색을 옅게 - applyChartTheme 이 테마가 바뀔 때마다 다시 잰다. */
let chartGridLineColor = "rgba(128, 128, 128, 0.12)";
function chartGridColor(): string {
	return chartGridLineColor;
}

/**
 * 선 하나. 점은 가리킬 때만, 점 사이는 곧은 선분(2026-12-03). 곡선은 잰 적 없는 값을 그린다 - 예전 tension 은 없던 고점 · 저점을
 * 그렸고(2026-10-27) monotone 은 그건 막았지만 여전히 점 사이를 휘었다. monotone 은 tension 을 무시하니 모드도 default 로 둔다.
 */
function lineStyle(color: string, extra?: any) {
	return Object.assign(
		{
			borderColor: color,
			backgroundColor: color,
			borderWidth: 2,
			pointRadius: 0,
			pointHitRadius: 10,
			pointHoverRadius: 4,
			pointHoverBorderWidth: 2,
			pointHoverBackgroundColor: color,
			tension: 0,
			cubicInterpolationMode: "default",
			fill: false,
		},
		extra || {},
	);
}

/**
 * 선 + 아래 면. 면은 위에서 아래로 옅어진다(areaGradientPlugin 이 칠한다 - 그라데이션은 그림 영역 크기를 알아야 만들 수 있다).
 * fill 이 {target, above, below} 면 above/below 색을 각각 그라데이션으로 바꾼다(보유 평가액: 원가 위 = 수익, 아래 = 손실).
 */
function areaStyle(color: string, fill: any = "origin", extra?: any) {
	const base = lineStyle(color, extra);
	const flat = withAlpha(color, (AREA_TOP_ALPHA + AREA_BOTTOM_ALPHA) / 2);
	if (fill && typeof fill === "object") {
		return Object.assign(base, {
			fill: Object.assign({}, fill, {
				above: fill.above ? withAlpha(fill.above, AREA_TOP_ALPHA) : undefined,
				below: fill.below ? withAlpha(fill.below, AREA_TOP_ALPHA) : undefined,
			}),
			areaFill: { above: fill.above, below: fill.below },
		});
	}
	return Object.assign(base, { fill, backgroundColor: flat, areaFill: color });
}

/** 막대 두께 상한. 36 은 11px 글자 옆에서 뭉툭했다(2026-12-03 실측: 월별 12~13 칸이 25px) - 12px 이 글자와 균형이 맞다. */
const BAR_MAX_THICKNESS = 12;

/**
 * 나란한 막대(매수 | 매도)가 칸에서 차지하는 비율. 두께 상한만 두면 칸이 넓을 때 막대는 그대로인데 자리만 벌어져
 * 짝이 안 맞아 보이고, 한 달만 고르면 막대가 눈금에서 벗어나 섰다(2026-12-23, 1536px) - 막대가 꽉 차는 만큼만 쓴다.
 */
function barGroupShare(ctx: any): number {
	const chart = ctx.chart;
	const slots = chart.data.labels ? chart.data.labels.length : 0;
	// 묶이지 않은 막대(두 칸 차트 · 실현 손익)는 혼자 칸 가운데에 선다
	if (!chart.chartArea || !slots || (ctx.dataset && ctx.dataset.grouped === false)) return 0.8;
	const bars = chart.data.datasets.filter((d: any, i: number) => d.grouped !== false && chart.isDatasetVisible(i)).length;
	const length = chart.options.indexAxis === "y" ? chart.chartArea.height : chart.chartArea.width;
	return Math.min(0.8, (bars * BAR_MAX_THICKNESS) / 0.9 / (length / slots));
}

/** 막대. 둥근 모서리 2 · 두께 상한 BAR_MAX_THICKNESS(쌓은 막대도 같은 2 - 칸마다 둥글어진다). */
function barStyle(color: any, extra?: any) {
	return Object.assign({ backgroundColor: color, borderRadius: 2, maxBarThickness: BAR_MAX_THICKNESS, categoryPercentage: barGroupShare }, extra || {});
}

/** 이보다 좁은 그래프는 간략하게 그린다(휴대폰은 300px 안팎). 화면 폭이 아니라 그래프 폭이라 PC 의 좁은 카드에도 맞는다. */
const COMPACT_CHART_PX = 480;
/** 좁은 그래프의 범례 항목 상한(앞에서부터 = 큰 것부터). 9 개가 여섯 줄로 접혀 그림이 240px 중 90px 만 남았다. 나머지 이름은 툴팁에 있다. */
const COMPACT_LEGEND_ITEMS = 4;

/**
 * 좁은 그래프인가. 좁으면 날짜를 줄이고(shortDateLabel), 세로축 제목을 빼고, 눈금 · 매매 표시 · 최고 최저 글자를 간략하게 한다.
 * 빠진 값은 툴팁에 그대로 있다. Chart.js 가 크기가 바뀔 때마다 옵션을 다시 풀어 폭이 바뀌면 따라 바뀐다.
 */
function isCompactChart(chart: any): boolean {
	const width = (chart && chart.width) || 0;
	return width > 0 && width < COMPACT_CHART_PX;
}

/** 좁은 그래프의 날짜 눈금: "2025-12-14" -> "25.12", 열 달이 안 되는 기간은 "12.14"(월만 적으면 같은 글자가 잇따른다). 날짜가 아니면 그대로. */
function shortDateLabel(label: any, labels: any[]): any {
	const m = /^\d{2}(\d{2})[-.](\d{2})(?:-(\d{2}))?$/.exec(String(label));
	if (!m) return label;
	const days = (Date.parse(labels[labels.length - 1]) - Date.parse(labels[0])) / 86400000;
	return m[3] && days < 300 ? m[2] + "." + m[3] : m[1] + "." + m[2];
}

/** PC 폭(lg)에서 가로축 눈금 하나에 줄 그림 폭. */
const X_TICK_SPACING_PX = 110;

/**
 * 가로축 눈금 수 상한. 호출부 값(5 · 8 · 11 · 12)은 휴대폰 폭에 맞춘 것이라 PC 폭(lg, 64rem 이상)의 넓은 그림에서는
 * 그림 폭 110px 마다 하나까지 늘린다(2026-12-03 - 1615px 캔들에 눈금이 8 개뿐이었다). 좁은 화면은 호출부 값 그대로.
 * Chart.js 의 scriptable 값이라 그릴 때마다(크기가 바뀌어도) 다시 푼다. 글자가 겹칠 만큼은 autoSkip 이 여전히 건너뛴다.
 */
function xTickLimit(base: number) {
	return (ctx: any) =>
		window.matchMedia?.("(min-width: 64rem)").matches
			? Math.max(base, Math.floor((ctx?.chart?.width || 0) / X_TICK_SPACING_PX))
			: base;
}

/** 가로축: 세로 격자 없음, 눕히지 않고 건너뛴다(휴대폰 폭에서 눕힌 눈금이 그림 높이를 먹었다 - 2026-10-28). */
function xAxisStyle(extra?: any) {
	const e = extra || {};
	const ticks = Object.assign(
		{
			font: { size: 11 },
			maxRotation: 0,
			autoSkip: true,
			padding: 6,
			callback: function (this: any, value: any) {
				const label = this.getLabelForValue(value);
				return isCompactChart(this.chart) ? shortDateLabel(label, this.chart.data.labels) : label;
			},
		},
		e.ticks || {},
	);
	// 상한이 없는 축은 autoSkip 이 이미 폭만큼 단다. 해 눈금(dateAxisTicks, autoSkip false)은 스스로 폭을 본다.
	if (typeof ticks.maxTicksLimit === "number") ticks.maxTicksLimit = xTickLimit(ticks.maxTicksLimit);
	return Object.assign({}, e, {
		grid: Object.assign({ display: false }, e.grid || {}),
		border: Object.assign({ color: chartGridColor }, e.border || {}),
		ticks,
	});
}

/** 세로축: 가로 격자만 옅게, 축선 · 눈금 막대 없음. 눈금 수는 Chart.js 가 높이로 정한다 - 6 개로 묶었더니 간격이 2억 -> 5억으로 벌어져 위가 비었다(2026-12-02).
 * 낮은 그래프(300px 이하)는 8 개로, 좁은 그래프만 6 개로 묶고 축 제목(세로로 눕힌 글자)을 뺀다 - 300px 폭에서 제목이 그림 폭을 먹었다. */
function yAxisStyle(extra?: any) {
	const e = extra || {};
	const title = e.title && e.title.display
		? { title: Object.assign({}, e.title, { display: (ctx: any) => !isCompactChart(ctx && ctx.chart) }) }
		: {};
	return Object.assign({}, e, title, {
		grid: Object.assign({ color: chartGridColor, drawTicks: false }, e.grid || {}),
		border: Object.assign({ display: false }, e.border || {}),
		ticks: Object.assign(
			{ font: { size: 11 }, padding: 8, maxTicksLimit: (ctx: any) => {
				const chart = ctx && ctx.chart;
				if (isCompactChart(chart)) return 6;
				// 활동 내역 실현 손익(240 ~ 251px)에 눈금 11 줄이 붙어 빽빽했다. 6 개면 시뮬레이터 축이 ±6억 -> ±10억으로 벌어진다(2026-12-22)
				return chart && chart.height <= 300 ? 8 : 11;
			} },
			e.ticks || {},
		),
	});
}

/**
 * 범례: 아래, 선은 짧은 선(점선이면 점선)으로 · 막대는 둥근 네모로. 면 색은 그라데이션이라 범례 칸(그림 밖)에선 바닥 알파로 사라진다 -
 * 늘 단색(선 색)으로 칠한다.
 */
function legendStyle(extra?: any) {
	const e = extra || {};
	const labels = e.labels || {};
	const custom = labels.generateLabels;
	return Object.assign({ position: "bottom" }, e, {
		labels: Object.assign(
			{ usePointStyle: true, pointStyleWidth: 16, boxHeight: 8, padding: 12, font: { size: 11 } },
			labels,
			{
				generateLabels(chart: any) {
					const all = custom ? custom(chart) : Chart.defaults.plugins.legend.labels.generateLabels(chart);
					const items = isCompactChart(chart) ? all.slice(0, COMPACT_LEGEND_ITEMS) : all;
					return items.map((item: any) => {
						const ds = chart.data.datasets[item.datasetIndex];
						if (!ds) return item;
						const type = ds.type || (chart.config && chart.config.type);
						const solid = typeof ds.borderColor === "string" && type === "line"
							? ds.borderColor
							: typeof item.fillStyle === "string"
								? item.fillStyle
								: ds.borderColor;
						return Object.assign(item, {
							pointStyle: type === "line" ? "line" : "rectRounded",
							fillStyle: solid,
							strokeStyle: type === "line" ? solid : item.strokeStyle,
							// 점 모양 범례는 Chart.js 가 점선을 넘겨주지 않아 실선과 같아 보인다
							lineDash: type === "line" && ds.borderDash?.length ? [4, 2] : [],
						});
					});
				},
			},
		),
	});
}

function makeAreaGradient(chart: any, color: string) {
	const a = chart && chart.chartArea;
	const ctx = chart && chart.ctx;
	if (!a || !ctx || typeof ctx.createLinearGradient !== "function") return withAlpha(color, (AREA_TOP_ALPHA + AREA_BOTTOM_ALPHA) / 2);
	const g = ctx.createLinearGradient(0, a.top, 0, a.bottom);
	g.addColorStop(0, withAlpha(color, AREA_TOP_ALPHA));
	g.addColorStop(1, withAlpha(color, AREA_BOTTOM_ALPHA));
	return g;
}

/**
 * areaStyle 이 표시한 면(areaFill)을 그림 영역 높이에 맞춘 그라데이션으로 칠한다. 배치(afterLayout) 다음에 데이터셋 옵션을 다시 푸니
 * 크기가 바뀔 때마다 새 높이로 다시 만든다. areaFill 이 없는 데이터셋(가계부 차트 등)은 건드리지 않는다.
 */
const areaGradientPlugin = {
	id: "stockAreaGradient",
	afterLayout(chart: any) {
		for (const ds of (chart.data && chart.data.datasets) || []) {
			const f = ds && ds.areaFill;
			if (!f) continue;
			if (typeof f === "string") {
				ds.backgroundColor = makeAreaGradient(chart, f);
			} else if (ds.fill && typeof ds.fill === "object") {
				if (f.above) ds.fill.above = makeAreaGradient(chart, f.above);
				if (f.below) ds.fill.below = makeAreaGradient(chart, f.below);
			}
		}
	},
};

StockCharts.style = {
	colors: CHART_COLORS,
	paletteColor,
	itemColor,
	othersColor: ITEM_PALETTE[OTHERS_INDEX],
	alpha: withAlpha,
	line: lineStyle,
	area: areaStyle,
	bar: barStyle,
	x: xAxisStyle,
	y: yAxisStyle,
	legend: legendStyle,
};

const PROFIT_COLORS_POS = [
	"rgba(239,68,68,0.85)",
	"rgba(220,38,38,0.8)",
	"rgba(249,115,22,0.8)",
	"rgba(253,164,175,0.85)",
	"rgba(236,72,153,0.8)",
	"rgba(245,158,11,0.8)",
];
const PROFIT_COLORS_NEG = [
	"rgba(59,130,246,0.85)",
	"rgba(14,165,233,0.8)",
	"rgba(99,102,241,0.8)",
];

/**
 * 차트 툴팁·라벨의 금액. 앱 로케일을 쓴다.
 *
 * <p>예전에는 "ko-KR" 이 박혀 있었다. 같은 파일의 compactNumber 는 이미 앱 로케일을 보고 있었으므로, 축 라벨과 툴팁이 서로 다른 로케일로
 * 찍힐 수 있는 상태였다(ko/en 은 자릿수 구분이 같아 눈에는 안 보인다).
 */
function fmtAmt(v: any): string {
	return Number(v).toLocaleString(resolveLocale());
}

/**
 * 레이아웃의 #app-config 에 실려 오는 화면 문구를 읽는다.
 * 차트 데이터셋 라벨을 코드에 한글로 박아 두면 영어 화면에도 그대로 나온다(실측: 매매내역 차트의 '매수'/'매도').
 */
function appMessage(key: string, fallback: string): string {
	const cfg = document.getElementById("app-config") as HTMLElement | null;
	const value = cfg?.dataset?.[key];
	return value && value.trim() ? value : fallback;
}

function resolveLocale(): string {
	// 규칙은 common.js 의 appLocale 한 곳에 있다(먼저 로드된다). 없으면 같은 차례로 찾는다.
	const shared = (globalThis as any).appLocale;
	if (typeof shared === "function") {
		return shared();
	}
	return (
		document.body?.dataset?.locale ||
		document.documentElement?.lang ||
		navigator.language ||
		"ko-KR"
	);
}

function compactNumber(value: any): string {
	const numeric = Number(value) || 0;
	let abs = Math.abs(numeric);
	const sign = numeric < 0 ? "-" : "";
	const locale = resolveLocale();

	// 단위를 고른 뒤 반올림하면 경계에서 한 단위 아래 표기가 남는다
	// (실측: N -> "1000K"(1M 이어야 한다), N -> "N만"(1억 이어야 한다)).
	// 표시 자릿수로 먼저 반올림해 보고, 다음 단위에 닿으면 그 단위로 올린다.
	const promote = (unit: number, next: number, digits: number) => {
		if (abs >= unit && abs < next && Number((abs / unit).toFixed(digits)) >= next / unit) {
			abs = next;
		}
	};

	// 한국어가 아니면 국제 표기(B/M/K). 예전에는 로케일과 무관하게 억/만 을 붙여
	// 영어 화면 차트 축에도 "25억" 이 그대로 나왔다(실측).
	if (!locale.toLowerCase().startsWith("ko")) {
		// K · M 은 소수 첫째 자리, B 는 셋째 자리(백만)까지, 끝의 0 은 뗀다(서버 StockFormatUtil.compactWestern 과 같게)
		const trim = (v: number, digits = 1) => String(Number(v.toFixed(digits)));
		promote(1000, 1000000, 1);
		promote(1000000, 1000000000, 1);
		if (abs >= 1000000000) return sign + trim(abs / 1000000000, 3) + "B";
		if (abs >= 1000000) return sign + trim(abs / 1000000) + "M";
		if (abs >= 1000) return sign + trim(abs / 1000) + "K";
		return sign + new Intl.NumberFormat(locale).format(abs);
	}

	promote(10000, 100000000, abs >= 1000000 ? 0 : 1);

	if (abs >= 100000000) {
		const digits = abs >= 1000000000 ? 0 : 1;
		return (
			sign +
			new Intl.NumberFormat(locale, { maximumFractionDigits: digits }).format(
				abs / 100000000,
			) +
			"억"
		);
	}

	if (abs >= 10000) {
		const digits = abs >= 1000000 ? 0 : 1;
		return (
			sign +
			new Intl.NumberFormat(locale, { maximumFractionDigits: digits }).format(
				abs / 10000,
			) +
			"만"
		);
	}

	return sign + new Intl.NumberFormat(locale).format(abs);
}

// htmx 교체 뒤 빈 차트 보정용 resize() 는 크기가 실제로 달라졌을 때만 부른다.
// 실측 2026-09-10(qa/chart-resize-trace.cjs): Chart.js 4.5 retinaScale 은 컨테이너 폭을 0.1 단위로 반올림(570.4)해 정수 canvas.width(570)와
// 비교하므로 소수 폭에선 resize() 마다 '바뀌었다' 고 보고 전부 다시 그렸다(배당 780점 ~100ms, 종목 주가 3,198점 ~256ms @4x CPU).
function chartSizeChanged(chart: any): boolean {
	const canvas = chart?.canvas as HTMLCanvasElement | undefined;
	const parent = canvas?.parentElement;
	if (!canvas || !parent) return false;
	// 백킹 스토어(canvas.width)가 기대 장치 크기와 다르면(교체 직후 기본 300×150 등) 반드시 다시 잡는다.
	const dpr = chart.currentDevicePixelRatio || 1;
	if (canvas.width !== Math.floor((chart.width || 0) * dpr) || canvas.height !== Math.floor((chart.height || 0) * dpr)) return true;
	if (Math.floor(parent.clientWidth) !== Math.floor(chart.width || 0)) return true;
	const keepRatio = chart.options && chart.options.maintainAspectRatio !== false;
	return !keepRatio && Math.floor(parent.clientHeight) !== Math.floor(chart.height || 0);
}
function resizeIfChanged(chart: any): boolean {
	if (!chart || typeof chart.resize !== "function") return false;
	if (!chartSizeChanged(chart)) return false;
	chart.resize();
	return true;
}
StockCharts.resizeIfChanged = resizeIfChanged;
(window as any).__chartResizeInternals = { chartSizeChanged, resizeIfChanged };

StockCharts.getLocale = function () {
	return resolveLocale();
};

/**
 * 조각 백분율을 함께 반올림해 표시값의 합이 100.0 이 되게 한다(최대잔여법).
 *
 * 조각마다 따로 toFixed 하면 합이 어긋난다 - 실측 2026-09-11: 매매 화면 도넛 범례 43개의 합이 99.9% 였다
 * (배당 화면 18개는 우연히 100.0). 표 쪽은 StockFormatUtil.balancedPct 가 같은 규칙을 쓴다.
 * 값이 비었거나 합이 0 이면 "0.0" 을 돌려준다.
 */
function balancedPercents(values: number[], digits?: number): string[] {
	const scale = typeof digits === "number" ? digits : 1;
	const factor = Math.pow(10, scale);
	const list = Array.isArray(values) ? values.map((v) => (Number.isFinite(Number(v)) ? Number(v) : 0)) : [];
	const total = list.reduce((a, b) => a + b, 0);
	if (!list.length || total <= 0) return list.map(() => (0).toFixed(scale));
	const exact = list.map((v) => (v / total) * 100 * factor);
	const floors = exact.map((v) => Math.floor(v));
	let spare = Math.round(100 * factor - floors.reduce((a, b) => a + b, 0));
	const order = exact
		.map((v, i) => ({ i, rem: v - Math.floor(v) }))
		.sort((a, b) => b.rem - a.rem);
	const bumped = floors.slice();
	for (let k = 0; k < order.length && spare > 0; k++, spare--) bumped[order[k].i] += 1;
	return bumped.map((v) => (v / factor).toFixed(scale));
}
StockCharts.balancedPercents = balancedPercents;

/** innerHTML 로 짜는 범례에 넣는 이름 - 종목 · 계좌 이름은 사용자가 넣은 글자라 HTML 로 해석하지 않는다(검토 지적 2026-10-29). */
function escapeHtml(value: unknown): string {
	return String(value == null ? "" : value)
		.replace(/&/g, "&amp;")
		.replace(/</g, "&lt;")
		.replace(/>/g, "&gt;")
		.replace(/"/g, "&quot;")
		.replace(/'/g, "&#39;");
}
StockCharts.escapeHtml = escapeHtml;

StockCharts.formatNumber = function (value: any) {
	return new Intl.NumberFormat(resolveLocale()).format(Number(value) || 0);
};

StockCharts.formatCurrency = function (value: any) {
	const numeric = Math.round(Number(value) || 0);
	return "₩" + StockCharts.formatNumber!(numeric);
};

/**
 * 차트의 최고 · 최저 표시 옆 "지금 대비" 글자. N% 이상이면 배수로 적는다 - 위 요약 카드(assetGrowthPeriodReturnSummary)와
 * 같은 규칙이다. 예전에는 차트만 "+418794.23%" 로 적어 같은 화면의 카드("xN")와 읽기가 갈렸다(실측 2026-10-01 '전체').
 */
function extremeGapText(lastV: number, extreme: number): string {
	if (!extreme || isNaN(lastV)) return "";
	const raw = ((lastV - extreme) / Math.abs(extreme)) * 100;
	if (Math.abs(raw) >= 1000) {
		return "x" + StockCharts.formatNumber!(Math.round(lastV / extreme));
	}
	// 표시 자릿수(2)로 먼저 반올림한다 - 0 에는 방향이 없고 -0.004 는 '0.00%' 다.
	const pct = Number(raw.toFixed(2));
	return (pct > 0 ? "+" : "") + pct.toFixed(2) + "%";
}
StockCharts.extremeGapText = extremeGapText;

/**
 * 최고 · 최저 표시의 글자. 예전엔 그 지점의 평가액("▼ 최고 ₩N (N%)")만 적었다. 자산 성장은 사용자 요청(2026-10-21)으로
 * 금액을 "최고 대비 / 최저 대비 손익" 으로 적는다 - 금액 = 지금 - 그 지점("▼ 최고 대비 -₩N (-5.23%)"). 부호는 반올림 뒤에 정한다(0 엔
 * 방향이 없다 - assetGrowth 의 formatSignedCurrency 와 같은 규칙).
 * 좁은 그래프(compact)는 둘 중 하나만 - "대비" 글자면 비율("▼ 최고 대비 -5.23%"), 아니면 그 지점 값("▼ 최고 ₩N").
 */
function extremeLabelText(isMax: boolean, label: string, extreme: number, lastV: number, gapAmount: boolean, compact?: boolean): string {
	const gap = extremeGapText(lastV, extreme);
	const pct = gap ? " (" + gap + ")" : "";
	const head = (isMax ? "▼ " : "▲ ") + label + " ";
	if (!gapAmount) {
		return head + StockCharts.formatCurrency!(extreme) + (compact ? "" : pct);
	}
	if (compact && gap) return head + gap;
	const diff = Math.round(lastV - extreme);
	const sign = diff > 0 ? "+" : diff < 0 ? "-" : "";
	return head + sign + StockCharts.formatCurrency!(Math.abs(diff)) + pct;
}
StockCharts.extremeLabelText = extremeLabelText;

StockCharts.formatCompactNumber = function (value: any) {
	return compactNumber(value);
};

/**
 * 금액 축 눈금(Chart.js ticks.callback). 짧은 표기를 쓰되 이웃과 같은 글자가 되면 다 달라지는 자릿수까지 늘린다 -
 * 기간을 좁힌 계좌 평가액 축이 "1.3억 · 1.3억 · 1.2억 · 1.2억" 이었다(2026-12-22).
 */
function moneyTick(value: any, _index?: number, ticks: { value: number }[] = []): string {
	const locale = resolveLocale().replace("_", "-");
	const finer = [1, 2, 3].map((digits) => {
		const format = new Intl.NumberFormat(locale, { notation: "compact", maximumFractionDigits: digits, useGrouping: true } as any);
		return (v: any) => format.format(Number(v) || 0);
	});
	const text = [compactNumber, ...finer].find((f) => new Set(ticks.map((t) => f(t.value))).size === ticks.length) ?? finer[2];
	return text(value);
}
StockCharts.moneyTick = moneyTick;

// 거래가 없던 달을 빼면 시간축이 거짓말을 한다.
//
// Chart.js 는 labels 문자열 배열을 카테고리 축으로 그리므로 점 간격이 날짜와 무관하게 
// 모두 같다. 실측 2026-09-12: "월별 매매 금액" 은 2009-10 ~ 2026-09 의 204 개월 중 거래가 있던 
// 61 개월만 그려, 143 개월(70%)이 통째로 빠졌다. 그 탓에 2010-03 → 2014-11 의 4.7 년 공백이 
// 2018-03 → 2018-04 의 한 달과 같은 폭을 차지해, 활동이 17 년 내내 고르게 있었던 것처럼 보였다.
//
// 형제 화면인 배당 내역의 월별 막대는 이미 빈 달을 채운다(실측: 78 개월 전부 연속). 같은 모양의 
// 차트가 화면마다 다른 규칙을 쓰지 않게 여기도 채운다.
// 이 개수를 넘으면 해 단위로 묶는다. 60 개월(5년)까지는 월 막대가 읽힌다(실측 1900px 기준 칸 14px).
const MONTHLY_BAR_LIMIT = 60;

// 매매 막대 아래 칸(실현손익) 눈금. 꼭대기 눈금은 위 칸 바닥과 같은 높이라 위 칸이 그 값에서 시작하는 것처럼
// 읽혔다(실측 2026-10-27: 위 칸 바닥에 "2억"). 다른 양수 눈금이 남을 때만 꼭대기를 비운다 - 그것까지 없으면
// 양수 쪽 배율이 사라진다(2026-09-14 연 단위: 0 과 -1억 만 남았다).
function realizedPanelTick(value: any, index: number, ticks: { value: number }[]): string {
	const isTop = index === ticks.length - 1;
	const otherPositive = ticks.some((t, i) => i !== index && t.value > 0);
	return isTop && otherPositive ? "" : moneyTick(value, index, ticks);
}

function fillMonthGaps(sortedMonths: string[]): string[] {
	if (sortedMonths.length < 2) return sortedMonths;
	const index = (m: string) => {
		const year = Number(m.slice(0, 4));
		const month = Number(m.slice(5, 7));
		return Number.isFinite(year) && Number.isFinite(month) && month >= 1 && month <= 12
			? year * 12 + (month - 1)
			: null;
	};
	const first = index(sortedMonths[0]);
	const last = index(sortedMonths[sortedMonths.length - 1]);
	// 달 모양이 아닌 라벨이 섮이면 손대지 않는다 - 짐작하다 없는 달을 만드느니 그대로 두는 편이 낫다.
	if (first === null || last === null || last < first) return sortedMonths;
	const filled: string[] = [];
	for (let i = first; i <= last; i++) {
		const year = Math.floor(i / 12);
		const month = (i % 12) + 1;
		filled.push(year + "-" + (month < 10 ? "0" + month : String(month)));
	}
	return filled;
}

function buildMonthlyData(tradeData: any[] = []) {
	const buyMap: Record<string, number> = {},
		sellMap: Record<string, number> = {},
		profitMap: Record<string, number> = {};
	let hasSell = false;
	tradeData.forEach((d: any) => {
		if (!d || !d.tradeDate) return;
		const mon = d.tradeDate.slice(0, 7);
		const amt = Number(d.amount) || 0;
		if (d.type === "BUY") buyMap[mon] = (buyMap[mon] || 0) + amt;
		else if (d.type === "SELL") {
			sellMap[mon] = (sellMap[mon] || 0) + amt;
			// 실현손익은 매도에만 붙는다(요약 카드·월별 표와 같은 규칙).
			profitMap[mon] = (profitMap[mon] || 0) + (Number(d.profit) || 0);
			hasSell = true;
		}
	});
	const allMonths = Object.keys(buyMap).concat(Object.keys(sellMap));
	const traded = allMonths.filter((v, i, a) => a.indexOf(v) === i).sort();
	const months = fillMonthGaps(traded);
	// 빈 달을 채우고 나면 전체 기간에서는 칸이 너무 많아진다 - 실측 2026-09-12: 204 개월을
	// 그리면 막대 하나가 1900px 에서 1.5px, 375px 에서 0.38px 로 사실상 안 보인다.
	// 길면 해 단위로 묶는다 - 칸이 줄어드는 것이지 자료가 사라지는 것은 아니며, 빈 해도 그대로 남아
	// 시간축은 계속 정직하다. 월 단위가 보고 싶으면 기간을 좁히면 된다.
	const bucket: "month" | "year" = months.length > MONTHLY_BAR_LIMIT ? "year" : "month";
	if (bucket === "month") {
		return {
			labels: months,
			buyData: months.map((m) => buyMap[m] || 0),
			sellData: months.map((m) => sellMap[m] || 0),
			// 판 달에만 값이 있다. 안 판 달은 null 로 두어 선이 0 으로 꺼지지 않게 한다.
			profitData: months.map((m) => (m in profitMap ? profitMap[m] : null)),
			hasSell,
			bucket,
		};
	}
	const years: string[] = [];
	for (const m of months) {
		const y = m.slice(0, 4);
		if (years[years.length - 1] !== y) years.push(y);
	}
	const sumBy = (map: Record<string, number>, year: string) =>
		months
			.filter((m) => m.slice(0, 4) === year)
			.reduce((acc, m) => acc + (map[m] || 0), 0);
	return {
		labels: years,
		buyData: years.map((y) => sumBy(buyMap, y)),
		sellData: years.map((y) => sumBy(sellMap, y)),
		// 달 단위와 같은 규칙 - 한 번도 안 판 해는 null 로 두어 선을 끊는다.
		profitData: years.map((y) =>
			months.some((m) => m.slice(0, 4) === y && m in profitMap)
				? sumBy(profitMap, y)
				: null,
		),
		hasSell,
		bucket,
	};
}

(window as any).__monthlyChartInternals = {
	logTickLabel,
	yearTickLabel,
	buildDonutData,
	realizedPanelTick,
	fillMonthGaps,
	buildMonthlyData,
	buildRealizedProfitDataset,
	snapLine,
	setSectionTitle,
};

function buildDonutData(
	tradeData: any[] = [],
	metric = "profit",
	groupBy = "stock",
) {
	const map: Record<string, number> = {};
	tradeData.forEach((d) => {
		const key = groupBy === "stock" ? d.stockItem : d.account;
		if (!key) return;
		if (metric === "profit") {
			if (d.type !== "SELL") return;
			map[key] = (map[key] || 0) + (Number(d.profit) || 0);
		} else {
			if (d.type !== "BUY") return;
			map[key] = (map[key] || 0) + (Number(d.amount) || 0);
		}
	});
	// 종목이 많으면 크기 상위 DONUT_TOP 개만 조각으로 두고 나머지는 "기타" 한 조각(2026-10-27). 실측 매매 전체 기간:
	// 43 조각에 색 12 개가 돌아 같은 색이 3~4 번 나왔고 23 조각이 1% 미만이라 안 보였다(상위 10 개가 74%).
	// 계좌는 몇 개뿐이고 문구가 "종목" 이라 종목별만 묶는다.
	// "기타" 조각의 크기는 합의 절댓값이 아니라 각 크기의 합이다(size) - 손익이 섞이면 서로 지워져 조각이 사라진다.
	const { kept: entries, others } = groupTop(
		Object.entries(map),
		groupBy === "stock" ? DONUT_TOP : Infinity,
		appMessage("stockChartLabelOthers", "Other {0} stocks (beyond top {1})"),
	);
	if (metric === "profit") {
		const pos = entries.filter((e) => e[1] >= 0).sort((a, b) => b[1] - a[1]);
		const neg = entries.filter((e) => e[1] < 0).sort((a, b) => a[1] - b[1]);
		const sorted = pos.concat(neg);
		const posLen = pos.length;
		const d = {
			labels: sorted.map((e) => e[0]),
			data: sorted.map((e) => Math.abs(e[1])),
			rawData: sorted.map((e) => e[1]),
			colors: sorted.map((e, i) =>
				e[1] >= 0
					? PROFIT_COLORS_POS[i % PROFIT_COLORS_POS.length]
					: PROFIT_COLORS_NEG[(i - posLen) % PROFIT_COLORS_NEG.length],
			),
		};
		return others ? appendOthers(d, others) : d;
	} else {
		const sorted = entries.sort((a, b) => b[1] - a[1]);
		const d = {
			labels: sorted.map((e) => e[0]),
			data: sorted.map((e) => e[1]),
			rawData: sorted.map((e) => e[1]),
			colors: sorted.map((_, i) => itemColor(i)),
		};
		return others ? appendOthers(d, others) : d;
	}
}

// 날짜(YYYY-MM-DD) 카테고리 축 눈금. 예전엔 45 도로 눕힌 날짜를 다 찍어 자산 성장 17 년치가 눈금 52 개였고, 아래 차트(250px)는
// 축이 68px 를 먹어 그림이 140px 였다(실측 2026-10-27). 3 년 이상이면 해가 바뀌는 점에만 "2014" 를, 폭에 맞춰 몇 해 걸러 단다.
// 짧으면 날짜 그대로 눕히지 않고 몇 개만.
function dateAxisTicks(labels: string[]) {
	const firstYear = Number(String(labels[0] || "").slice(0, 4));
	const lastYear = Number(String(labels[labels.length - 1] || "").slice(0, 4));
	if (!(lastYear - firstYear >= 3)) {
		return { maxRotation: 0, autoSkip: true, maxTicksLimit: 8 };
	}
	return {
		maxRotation: 0,
		autoSkip: false,
		callback: function (this: any, _value: any, index: number) {
			return yearTickLabel(labels, index, firstYear, lastYear, this?.chart?.width || 1000);
		},
	};
}

// 해가 바뀌는 점이면 그 해, 아니면 null(눈금 · 격자 없음). 첫 점은 그해 6 월까지일 때만 단다 - 늦게 시작하면 바로 다음 해 글자와 붙는다.
function yearTickLabel(labels: string[], index: number, firstYear: number, lastYear: number, width: number): string | null {
	const year = String(labels[index] || "").slice(0, 4);
	const isBoundary = index === 0
		? Number(String(labels[0]).slice(5, 7)) <= 6
		: String(labels[index - 1] || "").slice(0, 4) !== year;
	if (!isBoundary) return null;
	// 해 글자 하나에 60px 쯤 - 넘치면 몇 해씩 건너뛴다.
	const every = Math.max(1, Math.ceil((lastYear - firstYear + 1) / Math.max(2, Math.floor(width / 60))));
	return (Number(year) - firstYear) % every === 0 ? year : null;
}

StockCharts.dateAxisTicks = dateAxisTicks;

// 로그 눈금 글자: 1 · 2 · 5 x 10^n 에만 단다(그 사이 눈금은 격자만) - 다 달면 한 자리에 3~9 가 겹친다(자산 성장 세로 눈금, 2026-10-28).
// 범위가 한 자릿수 배 안(최대/최소 < 10)이면 1 · 2 · 5 만으로는 글자가 한둘뿐이라(이번 달: 6억 ~ 20억에 "10억 · 20억") 모든 눈금에 단다.
function logTickLabel(value: number, ticks?: { value: number }[]): string {
	if (!(value > 0)) return "";
	if (ticks && ticks.length > 1) {
		const first = ticks[0].value;
		const last = ticks[ticks.length - 1].value;
		if (first > 0 && last / first < 10) return moneyTick(value, undefined, ticks);
	}
	const exp = Math.floor(Math.log10(value));
	const base = Math.pow(10, exp);
	const significand = Math.round(value / base);
	if (Math.abs(value - significand * base) > base * 1e-6) return "";
	return significand === 1 || significand === 2 || significand === 5 ? compactNumber(value) : "";
}

StockCharts.logTickLabel = logTickLabel;

// 도넛에 따로 두는 조각 수. 넘으면 나머지는 "기타" 한 조각.
const DONUT_TOP = 10;

/**
 * 크기(절댓값)가 큰 top 개만 남기고 나머지를 하나로 묶는다. 나머지가 하나뿐이면 묶지 않는다.
 * label 의 {0} = 묶은 수, {1} = top. others.sum 은 부호 있는 합, others.size 는 크기의 합.
 */
function groupTop(entries: [string, number][], top: number, label: string) {
	if (entries.length <= top + 1) return { kept: entries, others: null };
	const byMagnitude = [...entries].sort((a, b) => Math.abs(b[1]) - Math.abs(a[1]));
	const tail = byMagnitude.slice(top);
	return {
		kept: byMagnitude.slice(0, top),
		others: {
			label: label.replace("{0}", String(tail.length)).replace("{1}", String(top)),
			sum: tail.reduce((acc, e) => acc + e[1], 0),
			size: tail.reduce((acc, e) => acc + Math.abs(e[1]), 0),
		},
	};
}
StockCharts.groupTop = groupTop;

function appendOthers(
	d: { labels: string[]; data: number[]; rawData: number[]; colors: string[] },
	others: { label: string; sum: number; size: number },
) {
	return {
		labels: d.labels.concat(others.label),
		data: d.data.concat(others.size),
		rawData: d.rawData.concat(others.sum),
		colors: d.colors.concat(ITEM_PALETTE[OTHERS_INDEX]),
	};
}

/** 조각 · 막대를 누르면 그 자리의 주소로 간다(links: 순서대로, null 이면 안 간다). */
function linkOptions(links?: (string | null)[] | null) {
	if (!links) return {};
	const target = (items: any[]) => (items.length ? links[items[0].index] : null);
	return {
		onClick: (_: any, items: any[]) => {
			const url = target(items);
			if (url) location.href = url;
		},
		onHover: (e: any, items: any[]) => {
			e.native.target.style.cursor = target(items) ? "pointer" : "default";
		},
	};
}

/** 큰 조각(5% 이상)에 이름 · 비중을 적는다(2026-12-05 사용자 - 항목이 눈에 보이게). 이름이 조각보다 길면 비중만. */
const sliceLabelPlugin = {
	id: "sliceLabels",
	afterDatasetsDraw(chart: any) {
		const values: number[] = chart.data.datasets[0].data;
		const total = values.reduce((a, b) => a + b, 0);
		if (!total) return;
		const ctx = chart.ctx;
		ctx.save();
		ctx.font = canvasFont(12, "600");
		ctx.textAlign = "center";
		ctx.textBaseline = "middle";
		ctx.fillStyle = "#fff";
		chart.getDatasetMeta(0).data.forEach((arc: any, i: number) => {
			if (values[i] / total < 0.05) return;
			const at = arc.tooltipPosition();
			const pct = Math.round((values[i] / total) * 1000) / 10 + "%";
			const room = ((arc.innerRadius + arc.outerRadius) / 2) * arc.circumference;
			if (ctx.measureText(chart.data.labels[i]).width < room * 0.9) {
				ctx.fillText(chart.data.labels[i], at.x, at.y - 7);
				ctx.fillText(pct, at.x, at.y + 8);
			} else {
				ctx.fillText(pct, at.x, at.y);
			}
		});
		ctx.restore();
	},
};

/**
 * 도넛 하나. 범례는 부르는 쪽이 옆에 따로 둔다(표 줄 · donutLegendHtml) - legend: true 면 그림 아래에.
 * cutout: 가운데 구멍. sliceLabels: 조각 위에 이름 · 비중(고리가 두꺼워야 들어간다).
 */
function createDonut(
	canvas: HTMLCanvasElement,
	d: { labels: string[]; values: number[]; colors: string[] },
	opts: { cutout?: string; tooltip?: any; links?: (string | null)[] | null; legend?: boolean; sliceLabels?: boolean } = {},
) {
	return new Chart(canvas, {
		type: "doughnut",
		data: {
			labels: d.labels,
			datasets: [{ data: d.values, backgroundColor: d.colors, borderWidth: 1 }],
		},
		options: {
			responsive: true,
			maintainAspectRatio: false,
			cutout: opts.cutout || "62%",
			...linkOptions(opts.links),
			plugins: {
				legend: opts.legend ? legendStyle() : { display: false },
				tooltip: opts.tooltip || {},
			},
		},
		plugins: opts.sliceLabels ? [sliceLabelPlugin] : [],
	});
}
StockCharts.createDonut = createDonut;

/** 도넛 옆 범례 줄: 색 · 이름 · 비중. note 는 비중 앞 부호와 그 칸의 클래스(기본: 옅게). */
function donutLegendHtml(
	d: { labels: string[]; values: number[]; colors: string[] },
	note: (i: number) => { sign: string; cls: string } = () => ({ sign: "", cls: "opacity-75" }),
): string {
	// 조각마다 따로 반올림하면 범례 백분율의 합이 100.0 이 아니게 된다(실측: 매매 도넛 43개 합 99.9%).
	const percents = balancedPercents(d.values, 1);
	return d.labels
		.map((raw, i) => {
			// 이름은 사용자가 넣은 글자라 HTML 로 해석하지 않는다(따옴표가 title 을 깼다 - 검토 지적 2026-10-29).
			const label = escapeHtml(raw);
			const { sign, cls } = note(i);
			return (
				// pr-3: 목록이 길어 스크롤바가 뜨면 휴대폰에서 비중의 "%" 를 가렸다
				'<div class="flex items-center gap-1 mb-0.5 pr-3">' +
				'<span class="chart-legend-swatch" style="flex-shrink:0;display:inline-block;width:8px;height:8px;border-radius:50%;background:' +
				d.colors[i] +
				'"></span>' +
				// 잘린 이름의 전체 글자는 공용 툴팁으로(2026-11-10 title 대신). 자르는 칸(overflow hidden)이 말풍선도 자르므로 바깥 칸이 툴팁이다.
				'<span class="flex-1 min-w-0 tooltip" data-tip="' +
				label +
				'"><span style="display:block;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">' +
				label +
				"</span></span>" +
				'<span class="shrink-0 ' +
				cls +
				'">' +
				sign +
				percents[i] +
				"%</span>" +
				"</div>"
			);
		})
		.join("");
}
StockCharts.donutLegendHtml = donutLegendHtml;

interface SeriesChartData {
	labels: string[];
	/** dotted: 같은 색의 dashed 계열과 가리게 더 잘게 끊는다. */
	/** group: off 계열을 넣을 접힌 목록의 이름. 없으면 data-legend-more 목록이다. */
	/** off: 견줄 수 있지만 처음에는 꺼 두는 계열. 범례의 접힌 목록에 들어가고, 켠 것은 이 브라우저가 기억한다(appendSeriesLegend). */
	series: { label: string; values: any[]; type: "bar" | "line"; dashed?: boolean; dotted?: boolean; off?: boolean; group?: string; color?: number; colors?: number[] }[];
	/** 막대끼리 쌓기(선은 따로). */
	stacked?: boolean;
	/** 값이 % - 축 · 툴팁. */
	percent?: boolean;
	/** 값이 [아래, 위] - 폭포, 툴팁은 위 - 아래. */
	floating?: boolean;
	/** 선만 있어도 축을 0 부터(누적). */
	zero?: boolean;
	/** 가로 막대 - 칸 이름이 긴 종목일 때. 칸에 올리면 그 줄의 계열을 모두 보여 준다. */
	horizontal?: boolean;
	/** 이 번호의 계열만 아래 칸에 따로 - 축도 따로. 크기대가 다른 두 계열이 한 축이면 작은 쪽이 안 보인다(2026-12-17). */
	lower?: number;
	/**
	 * 값이 지수(원값)인 선 그래프 - 보이는 첫 칸을 0% 로 맞춰 그리고, 아래 기간 막대로 그 칸을 옮긴다. 처음에 맞출 칸 이름을 준다.
	 * 확대만 하면 0% 가 화면 밖 옛날에 남아 같은 기간인데도 순서가 달라 보인다(사용자 2026-12-22: 12개월에서 맨 위인 선이 6개월에서 맨 아래).
	 */
	rebase?: string;
}

/** 기간 막대의 두 손잡이가 이보다 가까워지지 않는다(칸). 겹치면 선이 점 하나가 된다. */
const RANGE_MIN_STEPS = 4;

/** from 칸을 0% 로 맞춘 from ~ to 의 등락률. 그때 값이 없던(늦게 상장한) 계열은 빈다. */
function rebasedValues(values: (number | null)[], from: number, to: number): number[] {
	const base = values[from];
	// + 0: 반올림한 -0 이 "-0%" 로 적히지 않게
	return base ? values.slice(from, to + 1).map((v) => Math.round((Number(v) / base - 1) * 1000) / 10 + 0) : [];
}
StockCharts.rebasedValues = rebasedValues;

/** 두 날(yyyy-MM-dd) 사이를 "1년 2개월 3일" 로. 날짜가 아닌 칸 이름이면 빈 글자. */
function periodLength(from: string, to: string, locale: string): string {
	const [a, b] = [from, to].map((day) => new Date(day + "T00:00:00Z"));
	if (Number.isNaN(a.getTime()) || Number.isNaN(b.getTime())) return "";
	let months = (b.getUTCFullYear() - a.getUTCFullYear()) * 12 + b.getUTCMonth() - a.getUTCMonth();
	let days = b.getUTCDate() - a.getUTCDate();
	if (days < 0) {
		months--;
		// 1월 31일 + 1개월은 2월 말일이다 - 그 달의 끝을 넘겨 빼지 않는다
		const monthEnd = new Date(Date.UTC(b.getUTCFullYear(), b.getUTCMonth(), 0)).getUTCDate();
		days = b.getUTCDate() + Math.max(0, monthEnd - a.getUTCDate());
	}
	return ([[Math.floor(months / 12), "year"], [months % 12, "month"], [days, "day"]] as [number, string][])
		.filter(([n]) => n > 0)
		.map(([n, unit]) => new Intl.NumberFormat(locale, { style: "unit", unit, unitDisplay: "long" } as any).format(n))
		.join(" ");
}
StockCharts.periodLength = periodLength;

/**
 * 그래프 아래 기간 막대: 왼쪽 손잡이 = 0% 로 맞출 날, 오른쪽 = 끝 날. 끌면 모든 선이 그날 0% 에서 다시 출발하고, 범례에 끝 값이 붙는다.
 * 두 날짜 사이에는 고른 기간의 길이를 적는다.
 * 글자는 canvas 의 data-range-from · -to(손잡이 이름) · -title(제목, {0} = 고른 날) · -missing(켰는데 빠진 계열 안내, {0} = 이름들) ·
 * -since(값이 늦게 시작하는 계열의 범례, {0} = 첫날)로 받는다.
 * 같은 구역(section)의 [data-range-start="칸 이름"] 단추는 그 칸 ~ 끝으로 옮기는 지름길이고, [data-range-common] 단추는 켜 둔 계열이 모두
 * 값을 가진 첫 칸 ~ 끝으로 옮긴다 - 눌러 둔 채 계열을 켜고 끄면 따라간다.
 */
function appendRangeBar(box: Element, canvas: HTMLCanvasElement, chart: any, data: SeriesChartData, names: HTMLButtonElement[]): void {
	const text = canvas.dataset;
	const last = data.labels.length - 1;
	const section = canvas.closest("section");
	const heading = section?.querySelector("h2");
	const shortcuts = Array.from(section?.querySelectorAll<HTMLElement>("[data-range-start]") ?? []);
	const common = section?.querySelector<HTMLElement>("[data-range-common]");
	const locale = resolveLocale().replace("_", "-");
	const percent = new Intl.NumberFormat(locale, { minimumFractionDigits: 1, maximumFractionDigits: 1 });
	const firsts = data.series.map((x) => x.values.findIndex((v) => v != null));
	const commonStart = () => Math.min(Math.max(...firsts.filter((_, i) => chart.isDatasetVisible(i)), 0), last - RANGE_MIN_STEPS);

	const bar = document.createElement("div");
	bar.className = "range-bar";
	const track = document.createElement("div");
	track.className = "range-bar-track";
	const dates = document.createElement("div");
	dates.className = "range-bar-dates";
	const missing = document.createElement("p");
	missing.className = "range-bar-note";
	bar.append(track, dates, missing);
	const [from, to] = [text.rangeFrom, text.rangeTo].map((name) => {
		const input = document.createElement("input");
		input.type = "range";
		input.max = String(last);
		input.setAttribute("aria-label", name || "");
		track.append(input);
		const date = document.createElement("span");
		dates.append(date);
		return { input, show: (day: string) => { input.setAttribute("aria-valuetext", day); date.textContent = `${name} ${day}`; } };
	});
	const length = document.createElement("strong");
	dates.insertBefore(length, dates.lastElementChild);
	const values = names.map((button) => button.appendChild(document.createElement("span")));

	const show = (start: number, end: number) => {
		from.input.value = String(start);
		to.input.value = String(end);
		from.show(data.labels[start]);
		to.show(data.labels[end]);
		length.textContent = periodLength(data.labels[start], data.labels[end], locale);
		track.style.setProperty("--from", String(start / last));
		track.style.setProperty("--to", String(end / last));
		// 둘이 오른쪽 끝에 모이면 위에 놓인 끝 손잡이가 시작 손잡이를 덮어 되돌릴 수 없다
		from.input.style.zIndex = start > last / 2 ? "1" : "";
		chart.data.labels = data.labels.slice(start, end + 1);
		const absent: string[] = [];
		data.series.forEach((x, i) => {
			const points = rebasedValues(x.values, start, end);
			chart.data.datasets[i].data = points;
			if (!points.length && chart.isDatasetVisible(i)) absent.push(x.label);
			const change = points[points.length - 1];
			values[i].textContent = points.length
				? (change > 0 ? "+" : "") + percent.format(change) + "%"
				: (text.rangeSince || "").replace("{0}", data.labels[firsts[i]] ?? "");
		});
		missing.hidden = !absent.length;
		// 이름을 다 적으면 휴대폰에서 열두 줄이 된다 - 나머지는 범례의 상장일로 알 수 있다
		const listed = absent.slice(0, 3).join(", ");
		missing.textContent = (text.rangeMissing || "").replace("{0}", absent.length > 3 && text.rangeMissingMore
			? text.rangeMissingMore.replace("{0}", listed).replace("{1}", String(absent.length - 3))
			: absent.join(", "));
		const title = (text.rangeTitle || "").replace("{0}", data.labels[start]);
		if (heading && title) heading.textContent = title;
		if (title) canvas.setAttribute("aria-label", title);
		const press = (button: HTMLElement, on: boolean) => {
			button.setAttribute("aria-pressed", String(on));
			button.classList.toggle("btn-primary", on);
			button.classList.toggle("btn-outline", !on);
		};
		shortcuts.forEach((button) => press(button, end === last && button.dataset.rangeStart === data.labels[start]));
		if (common) press(common, end === last && start === commonStart());
	};
	const move = (start: number, end: number) => {
		show(start, end);
		// 첫 등장 애니메이션이 도는 중이면 옛 값으로 끝난다
		chart.stop();
		chart.update("none");
		rememberChart("session", "chartRange", text.chartKeep, {
			from: data.labels[start],
			to: end === last ? null : data.labels[end],
			common: common?.getAttribute("aria-pressed") === "true",
			// 단추로 고른 기간은 날짜가 아니라 단추로 기억한다 - 날이 바뀌면 "12개월" 의 시작일도 하루 옮겨 간다
			preset: shortcuts.find((button) => button.getAttribute("aria-pressed") === "true")?.textContent,
		});
	};
	from.input.addEventListener("input", () => keepInPlace(track, () => move(Math.min(Number(from.input.value), Number(to.input.value) - RANGE_MIN_STEPS), Number(to.input.value))));
	to.input.addEventListener("input", () => keepInPlace(track, () => move(Number(from.input.value), Math.max(Number(to.input.value), Number(from.input.value) + RANGE_MIN_STEPS))));
	shortcuts.forEach((button) => button.addEventListener("click", () => move(data.labels.indexOf(button.dataset.rangeStart!), last)));
	common?.addEventListener("click", () => move(commonStart(), last));
	// 범례 단추의 처리기가 먼저 켜고 끈 뒤 여기로 올라온다
	const legend = box.nextElementSibling;
	legend?.addEventListener("click", () => keepInPlace(legend, () => {
		if (common?.getAttribute("aria-pressed") === "true") move(commonStart(), last);
		else show(Number(from.input.value), Number(to.input.value));
	}));
	box.after(bar);
	const kept = recallChart("session", "chartRange", text.chartKeep);
	const end = kept?.to ? data.labels.indexOf(kept.to) : last;
	const preset = kept?.preset && shortcuts.find((button) => button.textContent === kept.preset);
	const start = kept?.common ? commonStart() : data.labels.indexOf(preset ? preset.dataset.rangeStart! : kept?.from);
	// 배당을 뺀 지수처럼 자료가 늦게 시작하면 골랐던 날이 없다 - 처음 기간으로 연다
	if (start >= 0 && end - start >= RANGE_MIN_STEPS) move(start, end);
	else show(data.labels.indexOf(data.rebase!), last);
}

/** 선에 올리면 그 선만 또렷하게 두고 나머지를 흐리게 그린다 - 선이 여럿이면 색만으로는 어느 종목인지 가리기 어렵다. */
const focusLinePlugin = {
	id: "focusLine",
	beforeDatasetDraw(chart: any, args: any) {
		const active = chart.getActiveElements();
		chart.ctx.globalAlpha = active.length && !active.some((x: any) => x.datasetIndex === args.index) ? 0.2 : 1;
	},
	afterDatasetDraw(chart: any) {
		chart.ctx.globalAlpha = 1;
	},
};

/**
 * 주소의 show(여러 번)로 부른 계열. 그 이름이 있는 기억하는 차트(data-chart-keep)는 기준과 그 계열만 켠다(내 주식 점검의 1위 종목 링크).
 * 이때 켜고 끈 것은 이 화면을 떠날 때까지만 남기고, 평소 골라 둔 선은 건드리지 않는다.
 */
let askedSeries: string[] = new URLSearchParams(globalThis.location?.search ?? "").getAll("show");

/**
 * 계열이 많은 차트의 범례를 그림 밖에 단추로 둔다. 그림 안 범례는 좁은 화면에서 네 개만 남기고 잘려(COMPACT_LEGEND_ITEMS)
 * 어느 선이 무엇인지 알 수 없고, 넓은 화면에서도 그래프 자리를 먹는다. 누르면 켜고 끄고, 올리면 그 계열을 또렷하게 한다.
 * canvas 에 data-legend-none · data-legend-all 을 주면 한 번에 끄고 켜는 단추가 붙는다 - 첫 계열(기준)은 남겨, 아홉 중 하나만 견줄 때 일곱 번 끄지 않는다.
 * data-legend-group-none 을 주면 접힌 목록마다 그 목록만 한 번에 켜고 끄는 단추가 붙는다(켜는 글자는 data-legend-all).
 * off 계열은 접힌 목록에 둔다 - group 이 있으면 그 이름의 목록, 없으면 data-legend-more 이름의 목록이다. 한 번에 켜는 단추는 이 계열을 켜지 않는다.
 */
function appendSeriesLegend(box: Element, chart: any, data: SeriesChartData, text: DOMStringMap): HTMLButtonElement[] {
	while (box.nextElementSibling?.matches(".series-legend, .range-bar")) box.nextElementSibling.remove();
	const legend = document.createElement("div");
	legend.className = "series-legend";
	const all = document.createElement("button");
	const items: HTMLButtonElement[] = [];
	const folded = new Map<string, HTMLDetailsElement>();
	const foldedList = (name: string) => {
		let more = folded.get(name);
		if (!more) {
			more = document.createElement("details");
			more.className = "series-legend-more";
			more.appendChild(document.createElement("summary")).textContent = name;
			folded.set(name, more);
		}
		return more;
	};
	const relabelGroups: (() => void)[] = [];
	const show = (i: number, on: boolean) => {
		chart.setDatasetVisibility(i, on);
		items[i].setAttribute("aria-pressed", String(on));
	};
	const othersShown = () => items.some((_, i) => i > 0 && chart.isDatasetVisible(i));
	const redraw = () => {
		all.textContent = (othersShown() ? text.legendNone : text.legendAll) ?? "";
		relabelGroups.forEach((relabel) => relabel());
		if (isAsked(data, text.chartKeep)) {
			askedSeries = data.series.filter((_, i) => chart.isDatasetVisible(i)).map((x) => x.label);
		} else {
			rememberChart("local", "chartPicked", text.chartKeep, data.series.filter((x, i) => x.off && chart.isDatasetVisible(i)).map((x) => x.label));
			rememberChart("session", "chartHidden", text.chartKeep, data.series.filter((x, i) => !x.off && !chart.isDatasetVisible(i)).map((x) => x.label));
		}
		chart.setActiveElements([]);
		keepInPlace(legend, () => chart.update());
	};
	chart.data.datasets.forEach((ds: any, i: number) => {
		const button = document.createElement("button");
		button.type = "button";
		const shown = chart.isDatasetVisible(i);
		const { off, dashed, dotted, color, group } = data.series[i];
		const home = off ? foldedList(group || text.legendMore || "") : legend;
		const ink = paletteColor(color ?? i);
		button.setAttribute("aria-pressed", String(shown));
		if (home instanceof HTMLDetailsElement && shown) home.open = true;
		const swatch = document.createElement("span");
		swatch.className = ds.type === "line" ? "series-legend-line" : "series-legend-box";
		const dash = dotted ? 2 : 4;
		swatch.style.background = dashed ? `repeating-linear-gradient(90deg, ${ink} 0 ${dash}px, transparent ${dash}px ${dash + 2}px)` : ink;
		button.append(swatch, ds.label);
		button.addEventListener("click", () => {
			show(i, !chart.isDatasetVisible(i));
			redraw();
		});
		const focus = (on: boolean) => {
			// 구역을 갈아 끼우는 동안 차트는 이미 없앴는데 범례는 아직 화면에 있다
			if (!chart.ctx) return;
			chart.setActiveElements(on && ds.data.length && chart.isDatasetVisible(i) ? [{ datasetIndex: i, index: ds.data.length - 1 }] : []);
			chart.draw();
		};
		button.addEventListener("pointerenter", (e) => { if (e.pointerType === "mouse") focus(true); });
		button.addEventListener("pointerleave", () => focus(false));
		items.push(button);
		home.appendChild(button);
	});
	folded.forEach((more, name) => {
		const members = items.map((_, i) => i).filter((i) => items[i].parentElement === more);
		if (!text.legendGroupNone || members.length < 2) return;
		const allOn = () => members.every((i) => chart.isDatasetVisible(i));
		const toggle = document.createElement("button");
		toggle.type = "button";
		toggle.className = "series-legend-all";
		const relabel = () => {
			toggle.textContent = (allOn() ? text.legendGroupNone : text.legendAll) ?? "";
			toggle.setAttribute("aria-label", `${name}: ${toggle.textContent}`);
		};
		toggle.addEventListener("click", () => {
			const on = !allOn();
			members.forEach((i) => show(i, on));
			redraw();
		});
		relabel();
		relabelGroups.push(relabel);
		more.querySelector("summary")!.after(toggle);
	});
	legend.append(...folded.values());
	if (text.legendNone) {
		all.type = "button";
		all.className = "series-legend-all";
		all.textContent = (othersShown() ? text.legendNone : text.legendAll) ?? "";
		all.addEventListener("click", () => {
			const on = !othersShown();
			items.forEach((_, i) => i > 0 && !(on && data.series[i].off) && show(i, on));
			redraw();
		});
		legend.prepend(all);
	}
	box.after(legend);
	return items;
}

/**
 * 고른 선과 기간을 canvas 의 data-chart-keep 이름으로 기억한다. local 은 다음에 열어도(골라 넣은 비교 대상), session 은 이 탭에서만
 * (끈 선 · 기간 - 배당 포함/제외처럼 화면을 새로 여는 단추를 눌러도 보던 그대로).
 */
function recallChart(store: "local" | "session", name: string, key?: string): any {
	try {
		return key ? JSON.parse((globalThis as any)[store + "Storage"].getItem(name + ":" + key)) : null;
	} catch (e) {
		return null;
	}
}

function isAsked(data: SeriesChartData, key?: string): boolean {
	return !!key && data.series.some((x) => askedSeries.includes(x.label));
}

/** change 로 위쪽 높이가 바뀌어도(선 끝 이름표 수에 따라 그래프가 크고 작아진다) el 이 손 밑에 남게 굴린다. */
function keepInPlace(el: Element, change: () => void): void {
	const top = el.getBoundingClientRect().top;
	change();
	window.scrollBy({ top: el.getBoundingClientRect().top - top, behavior: "instant" });
}

function rememberChart(store: "local" | "session", name: string, key: string | undefined, value: unknown): void {
	try {
		if (key) (globalThis as any)[store + "Storage"].setItem(name + ":" + key, JSON.stringify(value));
	} catch (e) {
		// 저장이 막혀도 켜고 끄기는 된다
	}
}

/** 이름표의 세로 자리: 높은 순서를 지키며 서로 gap 이상 떨어뜨리고 top ~ bottom 안에 둔다. */
function spreadLabels(ys: number[], gap: number, top: number, bottom: number): number[] {
	const order = ys.map((_, i) => i).sort((a, b) => ys[a] - ys[b]);
	const placed = ys.slice();
	order.forEach((i, rank) => {
		placed[i] = Math.max(ys[i], rank ? placed[order[rank - 1]] + gap : top);
	});
	let limit = bottom;
	order.reverse().forEach((i) => {
		placed[i] = Math.min(placed[i], limit);
		limit = placed[i] - gap;
	});
	return placed;
}
StockCharts.spreadLabels = spreadLabels;

const END_LABEL_GAP = 14;

/**
 * 선 오른쪽 끝에 이름과 끝 값을 적는다. 선이 아홉이면 범례 색만으로는 어느 종목인지 되짚어야 하고, 기간을 옮길 때 순위가 바뀌는 것이
 * 안 보인다(사용자 2026-12-22). 좁은 그래프는 이름의 첫 낱말(운용사)을 빼고, 그래도 길면 뒤를 줄인다.
 */
const endLabelPlugin = {
	id: "endLabel",
	font(chart: any, bold = false) {
		chart.ctx.font = canvasFont(11, bold ? "bold" : "");
	},
	name(chart: any, label: string, i: number) {
		// 첫 계열(기준)의 첫 낱말은 운용사가 아니다 - 빼면 "KOSPI 200" 이 "200" 이 된다
		return i && isCompactChart(chart) ? label.slice(label.indexOf(" ") + 1) : label;
	},
	beforeLayout(chart: any) {
		chart.ctx.save();
		this.font(chart, true);
		const longest = Math.max(...chart.data.datasets.map((ds: any, i: number) =>
			chart.isDatasetVisible(i) ? chart.ctx.measureText(this.name(chart, ds.label, i) + " +000.0%").width : 0));
		chart.ctx.restore();
		// 값 자릿수가 바뀌어도 그림 폭이 흔들리지 않게 가장 넓은 값으로 자리를 잡는다
		chart.options.layout.padding = { right: Math.min(Math.ceil(longest) + 22, Math.round(chart.width * 0.38)) };
	},
	ends(chart: any) {
		return chart.data.datasets
			.map((ds: any, i: number) => ({ ds, i, point: chart.getDatasetMeta(i).data[ds.data.length - 1] }))
			.filter((x: any) => x.point && chart.isDatasetVisible(x.i));
	},
	afterUpdate(chart: any) {
		// 이름표가 그래프 높이보다 많으면 위쪽 것이 잘린다 - 모자란 만큼 상자를 키운다
		const axes = chart.height - (chart.chartArea.bottom - chart.chartArea.top);
		const box = chart.canvas.parentElement;
		if (box) box.style.minHeight = `${Math.ceil(axes + this.ends(chart).length * END_LABEL_GAP)}px`;
	},
	afterDatasetsDraw(chart: any) {
		const { ctx, chartArea } = chart;
		const active = chart.getActiveElements();
		const percent = new Intl.NumberFormat(resolveLocale().replace("_", "-"), { minimumFractionDigits: 1, maximumFractionDigits: 1 });
		const ends = this.ends(chart);
		const ys = spreadLabels(ends.map((x: any) => x.point.y), END_LABEL_GAP, chartArea.top, chartArea.bottom);
		ctx.save();
		ctx.textBaseline = "middle";
		ends.forEach(({ ds, i, point }: any, k: number) => {
			const focused = active.some((x: any) => x.datasetIndex === i);
			ctx.globalAlpha = active.length && !focused ? 0.3 : 1;
			const value = ds.data[ds.data.length - 1];
			const text = ` ${value > 0 ? "+" : ""}${percent.format(Number(value.toFixed(1)))}%`;
			const x = point.x + 18;
			ctx.strokeStyle = ds.borderColor;
			ctx.lineWidth = 2;
			ctx.beginPath();
			ctx.moveTo(point.x + 2, point.y);
			ctx.lineTo(point.x + 9, ys[k]);
			ctx.lineTo(x - 3, ys[k]);
			ctx.stroke();
			// 첫 계열은 견주는 기준이다
			this.font(chart, i === 0 || focused);
			const room = chart.width - x - ctx.measureText(text).width;
			let name = this.name(chart, ds.label, i);
			if (ctx.measureText(name).width > room) {
				while (name && ctx.measureText(name + "\u2026").width > room) name = name.slice(0, -1);
				name += "\u2026";
			}
			ctx.fillStyle = chart.options.color;
			ctx.fillText(name + text, x, ys[k]);
		});
		ctx.restore();
	},
};

/** 이보다 줄이 많은 그래프는 움직임 없이 그린다. */
const MANY_SERIES = 20;

/** 칸마다 막대 · 선 계열. 색은 팔레트 번호(없으면 계열 순서). 값 null 은 칸을 비운다. 선 계열은 막대 위에 겹친다. */
function createSeriesChart(canvas: HTMLCanvasElement, data: SeriesChartData, links?: (string | null)[] | null) {
	// 세로축은 짧게(1.2억 · 3,500만) - 전체 금액은 칸에 올리면 툴팁으로 본다.
	const locale = resolveLocale().replace("_", "-");
	const full = new Intl.NumberFormat(locale, { maximumFractionDigits: 2 });
	// 폭포: 시작 · 끝 막대(0 부터)가 축을 0 에 붙이면 수입 · 지출 계단이 납작하다 - 계단 끝값 둘레에서 축을 시작한다(시작 · 끝 막대는 아래가 잘린다)
	let floorMin: number | undefined;
	if (data.floating) {
		const ends = ([] as number[]).concat(...data.series[0].values).filter((v: number) => v !== 0);
		const lo = Math.min(...ends);
		const hi = Math.max(...ends);
		floorMin = lo > 0 ? Math.max(0, lo - (hi - lo) * 0.3) : undefined;
	}
	const split = data.lower !== undefined;
	const start = data.rebase ? data.labels.indexOf(data.rebase) : 0;
	const onlyLines = data.series.every((x) => x.type === "line");
	const picked: string[] = recallChart("local", "chartPicked", canvas.dataset?.chartKeep) ?? [];
	const switchedOff: string[] = recallChart("session", "chartHidden", canvas.dataset?.chartKeep) ?? [];
	const asked = isAsked(data, canvas.dataset?.chartKeep);
	const legendBox = data.rebase || data.series.length > COMPACT_LEGEND_ITEMS ? canvas.closest(".chart-box") : null;
	const valueTicks = { callback: (v: number, _i: number, ticks: { value: number }[]) => (data.percent ? v + "%" : moneyTick(v, _i, ticks)) };
	const scales: Record<string, any> = data.horizontal ? {
		x: yAxisStyle({
			beginAtZero: true,
			ticks: valueTicks,
			// 손실 막대는 왼쪽으로 뻗는다 - 0 이 어디인지 보이게 그 선만 진하게
			grid: { color: (c: any) => (c.tick?.value === 0 ? withAlpha(chartGridColor(), 0.5) : chartGridColor()) },
		}),
		y: xAxisStyle({
			ticks: {
				autoSkip: false,
				// 좁은 그래프는 긴 종목 이름을 첫 칸(운용사)에서 두 줄로 - 한 줄이면 이름이 그림 자리의 절반을 넘는다. 그래도 긴 이름은
				// 앞 글자가 잘려서(375px, 16 자) 뒤를 줄인다. 말풍선 제목은 전체 이름이다
				callback: function (this: any, i: number) {
					const label = String(this.getLabelForValue(i));
					const cut = label.indexOf(" ");
					if (!isCompactChart(this.chart) || cut < 0) return label;
					const rest = label.slice(cut + 1);
					return [label.slice(0, cut), rest.length > 15 ? rest.slice(0, 14) + "\u2026" : rest];
				},
			},
		}),
	} : {
		// Chart.js 는 먼저 적은 축을 아래 칸에 놓는다 - lower 가 y 보다 앞이어야 한다(2026-12-17 순서를 바꿨다가 위아래가 뒤집혔다)
		...(split && {
			lower: yAxisStyle({
				position: "left",
				stack: "flow",
				stackWeight: 2,
				beginAtZero: true,
				ticks: {
					maxTicksLimit: 4,
					// 아래 칸 맨 위 눈금은 위 칸의 0 과 겹쳐 적지 않는다
					callback: (v: number, i: number, ticks: any[]) => (i > 0 && i === ticks.length - 1 ? "" : moneyTick(v, i, ticks)),
				},
			}),
		}),
		// 연-월(-일)이 서로 붙어 한 줄 글자로 읽혔다(주간 1 년, 2026-12-22) - 사이를 띄운다. 연도 · 날처럼 짧은 이름은 기본 간격이어도 읽히고,
		// 띄우면 휴대폰에서 10 년 중 5 년만 적혔다
		x: xAxisStyle({ stacked: !!data.stacked, ticks: data.labels.some((x) => x.length > 5) ? { autoSkipPadding: 16 } : {} }),
		y: yAxisStyle({
			// stackWeight 는 칸을 나눌 때만 준다 - 한 축에 주면 Chart.js 가 축을 그 배수만큼 길게 잡아 그래프가 잘렸다(2026-12-17)
			...(split ? { stack: "flow", stackWeight: 3 } : {}),
			stacked: !!data.stacked,
			min: floorMin,
			beginAtZero: floorMin === undefined && (data.zero || !onlyLines),
			// 위 칸은 전체 높이의 3/5 다. 그대로 두면 눈금을 넘치게 만든 뒤 하나씩 건너뛰어, 손실이 섞이면 0 이 빠졌다(가계부 통계, 2026-12-23)
			ticks: split ? { ...valueTicks, maxTicksLimit: 6 } : valueTicks,
		}),
	};
	const chart = new Chart(canvas, {
		type: "bar",
		data: {
			labels: data.labels.slice(start),
			datasets: data.series.map((x, i) => {
				const color = paletteColor(x.color ?? i);
				const line = x.type === "line";
				return Object.assign(line ? {} : barStyle(color), {
					type: line ? "line" : "bar",
					label: x.label,
					hidden: asked ? i > 0 && !askedSeries.includes(x.label) : x.off ? !picked.includes(x.label) : switchedOff.includes(x.label),
					data: data.rebase ? rebasedValues(x.values, start, data.labels.length - 1) : x.values,
					backgroundColor: x.colors ? x.colors.map(paletteColor) : color,
					// 막대는 공통 테두리(applyChartTheme)를 따른다 - 선 색을 주면 테마를 바꾼 뒤에만 회색이 되고, 막대마다 색이 다르면(colors) 테두리만 딴 색이었다
					borderColor: line ? color : undefined,
					borderDash: x.dotted ? [2, 3] : x.dashed ? [6, 4] : undefined,
					// 점이 촘촘하면 선을 덮는다(주간 1 년 = 52 점)
					pointRadius: line ? (c: any) => (c.chart.data.labels.length > 40 ? 0 : 2) : undefined,
					pointHoverRadius: line ? 4 : undefined,
					// 곡선 보정(tension)은 점 사이를 부풀려 실제로 없는 마이너스 구간을 그렸다 - 직선으로
					tension: 0,
					order: line ? 0 : 1,
					yAxisID: i === data.lower ? "lower" : "y",
					// 두 칸이면 칸마다 막대가 하나라 나란히 두지 않는다
					grouped: !split,
					// 쌓는 차트: 막대끼리만 쌓고 선은 따로
					stack: data.stacked ? (line ? "line" : "bars") : undefined,
				});
			}),
		},
		options: {
			maintainAspectRatio: false,
			// 줄이 많으면 바로 그린다 - 숨은 줄의 움직임까지 계산해 갱신 한 번이 세 배 걸렸다(72줄: 82 → 27ms)
			...(data.series.length > MANY_SERIES ? { animation: false as const } : {}),
			// 선만 있으면 가장 가까운 선의 말풍선을 띄운다(두 칸이면 위아래를 함께 읽게 그 칸 전부) - 점을 안 그리는 촘촘한 선은 점에 닿을 수 없어 아무것도 안 떴다
			...(onlyLines ? { interaction: { mode: split ? "index" : "nearest", intersect: false } } : {}),
			...(data.horizontal ? { indexAxis: "y", interaction: { mode: "index", axis: "y", intersect: false } } : {}),
			...linkOptions(links),
			plugins: {
				a11ySummary: { unit: data.percent ? "%" : "" },
				legend: legendStyle({ display: data.series.length > 1 && !legendBox }),
				tooltip: {
					callbacks: {
						label: (c: any) => {
							const v = data.floating ? c.raw[1] - c.raw[0] : data.horizontal ? c.parsed.x : c.parsed.y;
							return (data.series.length > 1 ? c.dataset.label + ": " : "") + full.format(v) + (data.percent ? "%" : "");
						},
					},
				},
			},
			scales,
		},
		plugins: [...(onlyLines && !split && data.series.length > 1 ? [focusLinePlugin] : []), ...(data.rebase ? [endLabelPlugin] : [])],
	});
	const legend = legendBox ? appendSeriesLegend(legendBox, chart, data, canvas.dataset) : [];
	if (legendBox && data.rebase) appendRangeBar(legendBox, canvas, chart, data, legend);
	return chart;
}
StockCharts.createSeriesChart = createSeriesChart;

function makeDonutTooltipHandler(
	rawData: any[],
	isProfitMode: boolean,
	tooltipId = "tradeDonutTooltipEl",
) {
	return function (context: any) {
		const tooltip = context.tooltip;
		let tooltipEl = document.getElementById(tooltipId) as HTMLElement | null;
		if (!tooltipEl) {
			tooltipEl = document.createElement("div");
			tooltipEl.id = tooltipId;
			// 글꼴 rem · 폭 창 안 - 캔들 툴팁(S68)과 같은 까닭(2026-10-08 S76).
			tooltipEl.style.cssText =
				"position:fixed;z-index:9999;background:rgba(30,30,30,0.92);border:1px solid rgba(255,255,255,0.18);color:#fff;padding:6px 10px;border-radius:6px;font-size:0.75rem;pointer-events:none;white-space:nowrap;max-width:calc(100vw - 16px);overflow-wrap:anywhere;box-sizing:border-box;transition:opacity .1s;";
			document.body.appendChild(tooltipEl);
		}
		if (tooltip.opacity === 0) {
			tooltipEl.style.opacity = "0";
			return;
		}
		const idx =
			tooltip.dataPoints && tooltip.dataPoints[0]
				? tooltip.dataPoints[0].dataIndex
				: 0;
		const label = tooltip.title && tooltip.title[0] ? tooltip.title[0] : "";
		const raw = rawData[idx] !== undefined ? rawData[idx] : 0;
		const sign = isProfitMode ? (raw >= 0 ? "\u25b2 " : "\u25bc ") : "";
		const valText = sign + "\u20a9" + fmtAmt(Math.abs(raw));
		const color = context.chart.data.datasets[0].backgroundColor[idx] || "#999";
		tooltipEl.innerHTML =
			'<div style="font-weight:bold;margin-bottom:3px">' +
			label +
			"</div>" +
			'<div style="display:flex;align-items:center;gap:5px">' +
			'<span style="display:inline-block;width:10px;height:10px;border-radius:2px;background:' +
			color +
			'"></span>' +
			// 이름은 제목 줄에 이미 있다 - 둘째 줄은 값만(2026-10-08 S76: "한 종목" / "한 종목: ▲ ₩..." 로 두 번 읽혔다).
			"<span>" +
			valText +
			"</span>" +
			"</div>";
		const rect = context.chart.canvas.getBoundingClientRect();
		const x = rect.left + tooltip.caretX;
		const y = rect.top + tooltip.caretY;
		tooltipEl.style.opacity = "1";
		tooltipEl.style.left = "0px";
		tooltipEl.style.top = "0px";
		const tw = tooltipEl.offsetWidth;
		const th = tooltipEl.offsetHeight;
		let finalX = x + 12;
		let finalY = y - th - 8;
		if (finalX + tw > window.innerWidth - 8) finalX = x - tw - 12;
		if (finalX < 8) finalX = 8;
		if (finalY < 8) finalY = y + 16;
		if (finalY + th > window.innerHeight - 8) finalY = window.innerHeight - th - 8;
		tooltipEl.style.left = finalX + "px";
		tooltipEl.style.top = finalY + "px";
	};
}

// 자료가 한 점도 없으면 캔버스만 덩그러니 남는다 - 도넛은 이미 캔버스를 감추고 안내를 띄우는데
// 월별 막대(배당·매매)는 그 처리가 없었다. 실측 2026-09-11(2013-01~03 구간): 배당 화면은 도넛 자리에
// "해당 기간에 배당 내역이 없습니다" 가 뜨는데 바로 옆 "월별 배당금" 은 280px 빈 캔버스였고,
// 매매 화면도 같은 모양(220px)이었다. 같은 화면 안에서 빈 상태 규칙이 카드마다 달랐다.
// 자료가 생기면 안내를 걷어내고 캔버스를 되돌린다(조각이 htmx 로 다시 그려질 수 있다).
function renderChartEmptyNote(
	canvasId: string,
	isEmpty: boolean,
	message: string,
): boolean {
	const canvas = document.getElementById(canvasId) as HTMLElement | null;
	if (!canvas) return false;
	const noteId = canvasId + "EmptyNote";
	const existing = document.getElementById(noteId);
	if (!isEmpty) {
		if (existing && existing.parentElement)
			existing.parentElement.removeChild(existing);
		canvas.style.display = "";
		return false;
	}
	canvas.style.display = "none";
	let note = existing;
	if (!note) {
		note = emptyStateNode(message, "h-full");
		note.id = noteId;
		(canvas.parentElement || document.body).appendChild(note);
	}
	(note.querySelector("[data-empty-text]") ?? note).textContent = message;
	return true;
}
StockCharts.renderChartEmptyNote = renderChartEmptyNote;

/**
 * 구역 제목을 바꾸면 위 구역 막대(common.ts buildSectionNav)의 같은 칸도 따라 바꾼다.
 * 막대는 조각이 들어올 때 한 번 만들어져, 그 뒤 바뀐 제목은 옛 이름으로 남았다(2026-12-22: 제목 "연도별", 막대 "월별").
 */
function setSectionTitle(heading: HTMLElement, text: string) {
	heading.textContent = text;
	const link = heading.id
		? document.querySelector(`[data-page-section-nav] a[href="#${heading.id}"]`)
		: null;
	if (link) link.textContent = text;
}

// 해 단위로 묶였으면 제목도 그렇게 말해야 한다 - "월별 매매 금액" 아래에 연 합계가 서 있으면
// 막대 하나가 한 달치로 읽힌다. 제목은 barShell 이 그려 둔 h2(data-page-section)와 캔버스의
// 접근성 이름 둘 다 갈아 끼운다. 서버가 다시 그려 주는 경우를 위해 원래 문구는 남겨 둔다.
function applyMonthlyBucketTitle(
	canvas: HTMLCanvasElement,
	bucket: "month" | "year",
) {
	let scope: HTMLElement | null = canvas.parentElement;
	while (scope && !scope.querySelector("[data-page-section]")) {
		scope = scope.parentElement;
	}
	const heading = scope?.querySelector("[data-page-section]") as HTMLElement | null;
	if (!heading) return;
	if (!heading.dataset.barTitleDefault) {
		heading.dataset.barTitleDefault = heading.textContent || "";
	}
	const yearly = appMessage(
		"stockChartTitleYearlyTradeAmount",
		"Yearly trade amount",
	);
	const next =
		bucket === "year" ? yearly : heading.dataset.barTitleDefault || "";
	if (!next) return;
	setSectionTitle(heading, next);
	canvas.setAttribute("aria-label", next);
}

// 실현손익은 그 달에 <b>판</b> 결과다 - 달과 달 사이에 이어지는 값이 아니다.
//
// 2026-09-14 이전에는 선이었다. 안 판 달을 null 로 두긴 했으나 `spanGaps: true` 가 그 구멍을 건너뛰어
// 이어 버렸고 `tension` 이 두 매도 사이에 없는 궤적까지 그렸다(실측: 18 해 중 11 해만 매도인데 선은 18 칸을
// 끊김 없이 갔다). 그 뒤 점으로 바꿔 봤으나 막대 둘 옆에 점 하나는 문법이 섞여 어색했다.
//
// 그래서 <b>같은 막대 문법으로, 자기 칸에서</b> 읽히게 한다. 실현손익은 그해 거래금액의 0~38%
// (중앙값 3% 안팎)라 같은 축에 두면 대부분의 해에 2~7px 로 뭉개지고, 축만 달리해 막대를 나란히 두면
// 높이가 견줄 수 있는 것처럼 보인다. 위/아래 칸으로 갈라 각자 축에서 읽게 한다.
const REALIZED_PROFIT_COLOR = "rgba(189,44,56,0.75)";
const REALIZED_LOSS_COLOR = "rgba(49,89,196,0.75)";

/**
 * 1 CSS 픽셀 선을 장치 픽셀 격자에 맞춘다.
 *
 * 캔버스 컨텍스트는 이미 DPR 로 확대돼 있으므로 좌표와 두께는 CSS 픽셀로 준다. 그대로 주면
 * 선이 장치 픽셀 사이에 걸쳐 두 줄로 번지고, 정수로 반올림하면 이번엔 제자리를 벗어난다
 * (실측 2026-09-14: 경계가 179.667px 인데 `Math.round(x) + 0.5` 가 180.5px 에 그려 0.83px 어긋났다).
 *
 * 규칙은 하나다 - 장치 픽셀 폭이 <b>홀수면 중심이 반픽셀</b>, 짝수면 정수여야 또렷하다.
 */
function snapLine(position: number, dpr: number) {
	const ratio = dpr > 0 ? dpr : 1;
	const widthDev = Math.max(1, Math.round(ratio));
	// 홀수 폭은 '가장 가까운 반픽셀' 로 가야 한다. 정수로 반올림한 뒤 0.5 를 더하면 최대 0.5 장치픽셀
	// 더 밀린다(실측: 179.667 -> 180.5, 0.83px 어긋남). 내림 후 0.5 가 맞다.
	const centerDev =
		widthDev % 2 === 1
			? Math.floor(position * ratio) + 0.5
			: Math.round(position * ratio);
	return { center: centerDev / ratio, width: widthDev / ratio };
}

/**
 * 두 칸(매매 금액 / 실현손익) 사이의 구분선.
 *
 * 축을 위아래로 쌓으면 경계에 눈금이 두 벌 붙는다 - 위 칸의 0 과 아래 칸의 꼭대기가 나란히 서서
 * 어느 숫자가 어느 칸 것인지 한눈에 안 갈린다(실측 2026-09-14). 선 하나로 칸을 갈라 준다.
 *
 * 선은 두 칸이 맞닿는 자리(`y.bottom` = `y2.top`)에 정확히 놓는다 - 위 칸 막대의 밑변이 거기다.
 */
const panelDividerPlugin = {
	id: "monthlyPanelDivider",
	// 아래 칸에 아주 옅은 바탕을 깐다. 경계의 눈금(아래 칸의 꼭대기 값)이 선 위에 놓여
	// 위 칸의 기준선처럼 읽히던 것을, 구역을 눈으로 갈라 해소한다.
	beforeDatasetsDraw(chart: any) {
		const bottom = chart.scales?.y2;
		const area = chart.chartArea;
		if (!bottom || !bottom.options?.display || !area) return;
		const ctx = chart.ctx;
		ctx.save();
		ctx.fillStyle = "rgba(128,128,128,0.055)";
		// 눈금 자리까지 함께 덮는다 - 경계의 눈금은 아래 칸 값인데, 바탕이 그림 영역에서만 끝나면
		// 그 눈금만 흰 바탕에 남아 여전히 위 칸 것처럼 읽힌다.
		ctx.fillRect(
			0,
			Math.round(bottom.top),
			Math.round(area.right),
			Math.round(bottom.bottom) - Math.round(bottom.top),
		);
		ctx.restore();
	},
	afterDatasetsDraw(chart: any) {
		const top = chart.scales?.y;
		const bottom = chart.scales?.y2;
		if (!top || !bottom || !bottom.options?.display) return;
		const area = chart.chartArea;
		if (!area) return;
		const line = snapLine(top.bottom, chart.currentDevicePixelRatio || 1);
		const ctx = chart.ctx;
		ctx.save();
		ctx.strokeStyle = "rgba(128,128,128,0.45)";
		ctx.lineWidth = line.width;
		ctx.beginPath();
		ctx.moveTo(Math.round(area.left), line.center);
		ctx.lineTo(Math.round(area.right), line.center);
		ctx.stroke();
		ctx.restore();
	},
};

/** 아래 칸에 들어가는 월별 실현손익 막대. */
function buildRealizedProfitDataset(
	profitData: (number | null)[],
	bucket: "month" | "year" = "month",
) {
	const colors = profitData.map((v) =>
		Number(v) < 0 ? REALIZED_LOSS_COLOR : REALIZED_PROFIT_COLOR,
	);
	// 해 단위로 묶였으면 범례도 그렇게 말해야 한다 - 제목은 이미 바꾸는데(applyMonthlyBucketTitle)
	// 범례만 "매도한 달" 로 남으면 한 칸이 한 달로 읽힌다.
	return {
		type: "bar",
		label:
			bucket === "year"
				? appMessage(
						"stockLabelRealizedProfitYears",
						"Realized profit (years with sales)",
					)
				: appMessage(
						"stockLabelRealizedProfitMonths",
						"Realized profit (months with sales)",
					),
		// 판 칸에만 값이 있다. 안 판 칸은 null 이라 막대가 아예 서지 않는다.
		data: profitData,
		// 매수/매도와 <b>같은 x 축</b>을 쓴다. 전용 축을 따로 두면 칸 가운데가 어긋난다
		// (실측 2026-09-14: 매수·매도 쌍의 중앙 349.8px 인데 손익 막대는 373.1px - 23.3px 오른쪽).
		xAxisID: "x",
		yAxisID: "y2",
		// grouped:false 라야 매수/매도 옆 '세 번째 자리' 로 밀리지 않고 칸 한가운데에 선다.
		grouped: false,
		// 묶이지 않으면 칸 전체 폭을 먹어 매수/매도보다 꼭 두 배 두꺼워진다(실측 20.97 vs 10.49).
		// 기본값(0.9)의 절반을 줘서 매수/매도 한 개와 같은 폭으로 맞춘다.
		barPercentage: 0.45,
		...barStyle(colors),
	};
}

StockCharts.initMonthlyFromData = function (
	tradeData: any[],
	canvasId = "tradeMonthlyChart",
	existingInstance?: any,
) {
	const m = buildMonthlyData(tradeData);
	const ctx = document.getElementById(canvasId) as HTMLCanvasElement | null;
	if (!ctx) return null;
	applyMonthlyBucketTitle(ctx, m.bucket);
	if (
		renderChartEmptyNote(
			canvasId,
			m.labels.length === 0,
			appMessage("stockChartMessageNoTradeData", "No trades in this period."),
		)
	) {
		if (existingInstance)
			try {
				existingInstance.destroy();
			} catch (e) {}
		return null;
	}
	if (existingInstance)
		try {
			existingInstance.destroy();
		} catch (e) {}
	// 격자는 공통 규칙(가로선만 옅게 - yAxisStyle). 예전엔 이 차트만 점선이었다.
	const inst = new Chart(ctx, {
		type: "bar",
		plugins: [panelDividerPlugin],
		data: {
			labels: m.labels,
			datasets: [
				barStyle(withAlpha(CHART_COLORS.profit, 0.7), {
					label: appMessage("stockLabelBuy", "Buy"),
					data: m.buyData,
					xAxisID: "x",
					yAxisID: "y",
				}),
				barStyle(withAlpha(CHART_COLORS.loss, 0.7), {
					label: appMessage("stockLabelSell", "Sell"),
					data: m.sellData,
					xAxisID: "x",
					yAxisID: "y",
				}),
				// 실현손익(오른쪽 축). 매도가 하나도 없으면 축도 표식도 없다.
				...(m.hasSell ? [buildRealizedProfitDataset(m.profitData, m.bucket)] : []),
			],
		},
		options: {
			responsive: true,
			maintainAspectRatio: false,
			interaction: { mode: "index", intersect: false },
			plugins: {
				// 범례는 다른 그래프(배당 · 자산 성장 · 시뮬레이터)처럼 아래(2026-10-28 - 이 그래프만 위였다).
				legend: legendStyle(),
				tooltip: {
					callbacks: {
						label: (ctx: any) => {
							if (ctx.parsed.y === null || ctx.parsed.y === undefined) return null;
							// 실현손익만 부호가 뜻이다(아래 칸 막대).
							if (ctx.dataset.yAxisID === "y2") {
								const v = Math.round(Number(ctx.parsed.y) || 0);
								// 0 에는 방향이 없다 - 반올림 뒤에 판정한다.
								const sign = v > 0 ? "+" : v < 0 ? "-" : "";
								return ctx.dataset.label + ": " + sign + "\u20a9" + fmtAmt(Math.abs(v));
							}
							return ctx.dataset.label + ": \u20a9" + fmtAmt(ctx.parsed.y);
						},
					},
				},
			},
			scales: {
				// 세 막대가 한 축을 쓴다 - 같은 달이 같은 세로줄에 서려면 축이 하나여야 한다.
				// 눕히지 않고 건너뛴다 - 휴대폰 폭(400px)에서 해 18 개를 50 도로 눕혀 축이 39px 였다(2026-10-28).
				x: xAxisStyle(),
				// 매도가 있을 때만 칸을 나눈다 - 판 적이 없으면 아래 칸은 빈 띠일 뿐이다.
				//
				// 스택 안에서는 <b>먼저 적은 축이 아래</b>다(실측 2026-09-14: y 를 먼저 적었더니 손익 칸이 위로 갔다).
				// 실현손익 칸은 x 눈금 바로 위에 와야 "이 해에 얼마" 로 읽히므로 y2 를 먼저 적는다.
				y2: yAxisStyle({
					display: m.hasSell,
					stack: "monthly",
					// 1 로 두면 아래 칸이 56px 이라 눈금 간격이 2억 단위로 벌어져 축이 -2~2억 이 된다
					// (실제 값은 -0.07~1.3억). 눈금 셋이 촘촘히 들어갈 만큼만 키운다.
					stackWeight: 1.5,
					// beginAtZero 는 두지 않는다 - 막대 차트는 이미 0 을 기준선으로 잡고, 이걸 켜면
					// 눈금이 대칭으로 벌어져(실측 2026-09-14: 실제 -0.07~1.3억인데 축이 -2~2억) 아래 칸 절반이 빈다.
					ticks: {
						callback: realizedPanelTick,
					},
				}),
				y: yAxisStyle({
					...(m.hasSell ? { stack: "monthly", stackWeight: 3 } : {}),
					ticks: {
						// 위 칸의 0 은 아래 칸의 꼭대기 눈금과 나란히 서서 겹친다. 둘 중 이 0 을 비운다 -
						// 막대가 어디서 시작하는지는 구분선이 말해 주고, 아래 칸은 눈금 하나를 잃으면
						// 양수 쪽 배율이 통째로 사라진다(실측 2026-09-14 연 단위: 0 과 -1억 만 남았다).
						callback: (v: any, i: number, ticks: any[]) =>
							m.hasSell && Number(v) === 0 ? "" : moneyTick(v, i, ticks),
					},
				}),
			},
		},
	});
	return inst;
};

StockCharts.initDonutFromData = function (
	tradeData: any[],
	opts: any = {},
	existingInstance?: any,
) {
	const metric = opts.metric || "profit";
	const groupBy = opts.groupBy || "stock";
	const canvas = document.getElementById(
		opts.canvasId || "tradeDonutChart",
	) as HTMLCanvasElement | null;
	if (!canvas) return null;
	const d = buildDonutData(tradeData, metric, groupBy);
	if (existingInstance)
		try {
			existingInstance.destroy();
		} catch (e) {}
	const oldTip = document.getElementById(
		opts.tooltipId || "tradeDonutTooltipEl",
	);
	if (oldTip) oldTip.style.opacity = "0";
	const isProfitMode = metric === "profit";
	const titleEl = opts.titleId ? document.getElementById(opts.titleId) : null;
	if (titleEl)
		// 레이아웃이 data-stock-chart-title-* 로 실어 보내는 제목을 쓴다(영어 화면 대응).
		setSectionTitle(
			titleEl,
			isProfitMode
				? appMessage("stockChartTitleProfitContribution", "Profit Contribution")
				: appMessage("stockChartTitleBuyConcentration", "Buy Concentration"),
		);
	const legendEl = opts.legendId
		? document.getElementById(opts.legendId)
		: null;
	if (d.labels.length === 0) {
		canvas.style.display = "none";
		if (legendEl) {
			// 레이아웃이 이미 data-stock-chart-message-* 로 실어 보내는 문구다.
			// 예전에는 여기서 한글을 직접 이어 붙여, 영어 화면에도 한글이 그대로 나갔다.
			const emptyText = isProfitMode
				? appMessage("stockChartMessageNoSellData", "No sell trades in this period.")
				: appMessage("stockChartMessageNoBuyData", "No buy trades in this period.");
			legendEl.replaceChildren(emptyStateNode(emptyText));
		}
		return null;
	}
	canvas.style.display = "";
	const donut = { labels: d.labels, values: d.data, colors: d.colors };
	const inst = createDonut(canvas, donut, {
		tooltip: {
			enabled: false,
			external: makeDonutTooltipHandler(
				d.rawData,
				isProfitMode,
				opts.tooltipId || "tradeDonutTooltipEl",
			),
			// 그림 툴팁(위 handler)이 아니라 키보드 알림 칸이 읽는 글(2026-10-08 S74). 조각 크기는 절댓값이라 기본 글은
			// "78,000" 처럼 단위 · 부호가 없어 손실도 이익처럼 읽혔다 - 그림 툴팁과 같은 원 단위 + 부호(+/-)로.
			callbacks: {
				label: (ctx: any) => {
					const raw = d.rawData[ctx.dataIndex] !== undefined ? d.rawData[ctx.dataIndex] : 0;
					const sign = isProfitMode ? (raw > 0 ? "+" : raw < 0 ? "-" : "") : "";
					return sign + "₩" + fmtAmt(Math.abs(raw));
				},
			},
		},
	});
	if (legendEl) {
		// 손익 부호 색은 표와 같은 테마 토큰(text-error/text-info)으로. 인라인 rgba(239,68,68,.9)+opacity .75 는
		// 라이트에서 2.52:1 이었다(axe 실측 2026-09-09, 매매 화면 '실현손익' 도넛 범례 7개 전부).
		legendEl.innerHTML = donutLegendHtml(
			donut,
			isProfitMode
				? (i) => (d.rawData[i] >= 0 ? { sign: "\u25b2 ", cls: "text-error" } : { sign: "\u25bc ", cls: "text-info" })
				: undefined,
		);
	}
	return inst;
};

StockCharts.createChart = function (
	canvasId: string,
	config: any,
	existingInstance?: any,
) {
	const canvas = document.getElementById(canvasId) as HTMLCanvasElement | null;
	if (!canvas) return null;
	if (existingInstance && typeof existingInstance.destroy === "function") {
		try {
			existingInstance.destroy();
		} catch (e) {}
	}
	const ctx = (canvas as HTMLCanvasElement).getContext("2d") as any;
	// 막대차트: 데이터가 적을 때 막대가 카테고리 폭을 가득 채워 과도하게 두꺼워지는 것을 방지.
	// 명시값이 없으면 두께 상한을 기본 적용한다(개별 데이터셋이 지정했으면 존중).
	try {
		const datasets = config && config.data && config.data.datasets;
		if (datasets && datasets.length) {
			const chartIsBar = config.type === "bar";
			datasets.forEach((d: any) => {
				if ((chartIsBar || d.type === "bar") && d.maxBarThickness == null) {
					d.maxBarThickness = BAR_MAX_THICKNESS;
					if (d.categoryPercentage == null) d.categoryPercentage = barGroupShare;
				}
			});
		}
	} catch (e) {}
	const inst = new Chart(ctx, config);
	return inst;
};

// 보유 평가액/원가 추이 공용 차트 (자산 성장 메인 차트와 동일한 표현):
//  - 원금(cost): 회색 점선
//  - 평가액(value): 원금 기준 위=수익(빨강)/아래=손실(파랑) 영역으로 채움
//  - 매수(▲)/매도(▼) 마커, 평가손익 툴팁, 렌더 애니메이션
// 자산 성장과 종목/계좌 상세가 같은 모양이 되도록 한 곳에서 구성한다.
StockCharts.holdingsChartConfig = function (series: any, texts: any, opts?: any) {
	const labels: any[] = (series && series.labels) || [];
	const valueData: any[] = (series && series.value) || [];
	const costData: any[] = (series && series.cost) || [];
	const buyCountData: any[] = (series && series.buyCount) || [];
	const dailyRealizedData: any[] = (series && series.dailyRealized) || [];
	const showMarkers = !opts || opts.showMarkers !== false;
	const animate = opts && opts.animate === false ? false : true;
	const t = texts || {};
	const o = opts || {};
	// maxLabel/minLabel 이 주어진 차트만 범위 내 최고/최저 주석을 그린다
	const showExtremes = !!(t.maxLabel && t.minLabel);
	// maxGapLabel/minGapLabel 까지 주면 그 지점 평가액 대신 "최고 대비 / 최저 대비 손익" 금액(자산 성장 - 2026-10-21 사용자 요청).
	const extremeGapAmount = !!(t.maxGapLabel && t.minGapLabel);

	// 원가 계열이 비어 있으면 그 선은 아예 긋지 않는다. 지금 보유가 없는 종목의 "현재 평균단가" 는
	// 0 이 아니라 없는 값인데, 0 으로 그으면 종가가 20 만 원인 차트 바닥에 선이 깔려 공짜로 산 것처럼
	// 읽힌다(실측 2026-09-12: 매매 이력 43 종목 중 34 종목이 수량 0). 평가액 선의 채움도 원가 선을
	// 기준으로 삼고 있으니(target "-1") 함께 끈다 - 기준이 없는데 위/아래를 칠할 수는 없다.
	const hasCostSeries = costData.length > 0;

	const tradeMarkersPlugin = {
		id: "holdingsTradeMarkers",
		afterDatasetsDraw: function (chart: any) {
			if (!showMarkers) {
				chart.$drawnMarkers = [];
				return;
			}
			const ctx = chart.ctx;
			const xAxis = chart.scales["x"];
			const yAxis = chart.scales["y"];
			if (!xAxis || !yAxis) return;
			const left = chart.chartArea.left;
			const right = chart.chartArea.right;
			// 좁은 그래프: 표시를 작게 하고, 같은 종류가 겹칠 만큼 붙으면 첫 표시 하나로 묶는다(1 년치가 이어진 띠가 되어 선을 가렸다).
			const compact = isCompactChart(chart);
			const arrow = compact ? 4 : 7;
			const last: Record<string, number> = {};
			const crowded = (kind: string, px: number) => {
				if (compact && px - last[kind] < arrow * 2 + 2) return true;
				last[kind] = px;
				return false;
			};
			const drawn: any[] = [];
			function drawArrow(cx: number, cy: number, up: boolean, color: string) {
				ctx.save();
				ctx.fillStyle = color;
				ctx.beginPath();
				if (up) {
					ctx.moveTo(cx, cy);
					ctx.lineTo(cx + arrow, cy + arrow * 1.4);
					ctx.lineTo(cx - arrow, cy + arrow * 1.4);
				} else {
					ctx.moveTo(cx, cy);
					ctx.lineTo(cx + arrow, cy - arrow * 1.4);
					ctx.lineTo(cx - arrow, cy - arrow * 1.4);
				}
				ctx.closePath();
				ctx.fill();
				ctx.restore();
			}
			for (let i = 0; i < labels.length; i++) {
				const cost = parseFloat(costData[i]);
				if (isNaN(cost)) continue;
				const px = xAxis.getPixelForValue(i);
				if (px < left || px > right) continue;
				const py = yAxis.getPixelForValue(cost);
				if (Number(buyCountData[i]) > 0 && !crowded("buy", px)) {
					drawArrow(px, py + 2, true, chartMarkerColors().buy);
					drawn.push({ px: px, py: py + 2 + arrow * 0.7, date: labels[i] });
				}
				if (parseFloat(dailyRealizedData[i]) > 0 && !crowded("sell", px)) {
					drawArrow(px, py - 2, false, chartMarkerColors().sell);
					drawn.push({ px: px, py: py - 2 - arrow * 0.7, date: labels[i] });
				}
			}
			chart.$drawnMarkers = drawn;
		},
	};

	// 범위 내 평가액 최고/최저 지점에 값 + 현재값 대비 % 주석 (네이버 주식 차트 스타일)
	const rangeExtremesPlugin = {
		id: "holdingsRangeExtremes",
		afterDatasetsDraw: function (chart: any) {
			const xAxis = chart.scales["x"];
			const yAxis = chart.scales["y"];
			if (!xAxis || !yAxis) return;
			let maxIdx = -1;
			let minIdx = -1;
			let maxV = -Infinity;
			let minV = Infinity;
			let lastV = NaN;
			for (let i = 0; i < valueData.length; i++) {
				const v = parseFloat(valueData[i]);
				if (isNaN(v)) continue;
				// 마지막 값(현재)은 0 이어도 '지금' 이므로 세되, 고점/저점 후보에서는 평가액 0 인 날을 뺀다.
				// 보유가 하나도 없던 날이라 기준점이 못 된다 - 예전에는 '전체' 기간에서 늘 "최저 0원" 이
				// 그려졌다(실측 2026-08-27: N 일 중 N 일이 평가액 0). 서버 요약도 같은 규칙이라
				// 카드와 차트가 같은 지점을 가리킨다.
				lastV = v;
				if (v <= 0) continue;
				if (v > maxV) {
					maxV = v;
					maxIdx = i;
				}
				if (v < minV) {
					minV = v;
					minIdx = i;
				}
			}
			if (maxIdx < 0 || minIdx < 0 || maxIdx === minIdx || isNaN(lastV)) return;
			const ctx = chart.ctx;
			const area = chart.chartArea;
			let baseColor = "#6b7280";
			try {
				const cv = getComputedStyle(document.documentElement)
					.getPropertyValue("--color-base-content")
					.trim();
				if (cv) baseColor = cv;
			} catch (e) {}
			let backColor = "#ffffff";
			try {
				const bv = getComputedStyle(document.documentElement)
					.getPropertyValue("--color-base-100")
					.trim();
				if (bv) backColor = bv;
			} catch (e) {}
			function drawExtreme(idx: number, v: number, isMax: boolean, label: string) {
				const px = xAxis.getPixelForValue(idx);
				if (px < area.left || px > area.right) return;
				const py = yAxis.getPixelForValue(v);
				const text = extremeLabelText(isMax, label, v, lastV, extremeGapAmount, isCompactChart(chart));
				ctx.save();
				ctx.font = canvasFont(11);
				const w = ctx.measureText(text).width;
				let tx = px - w / 2;
				if (tx < area.left + 2) tx = area.left + 2;
				if (tx + w > area.right - 2) tx = area.right - 2 - w;
				let ty = isMax ? py - 8 : py + 16;
				if (ty < area.top + 12) ty = py + 16;
				if (ty > area.bottom - 4) ty = py - 8;
				ctx.fillStyle = baseColor;
				ctx.globalAlpha = 0.95;
				ctx.beginPath();
				ctx.arc(px, py, 2.5, 0, Math.PI * 2);
				ctx.fill();
				// 글자 뒤에 바탕색을 깐다 - 매매 표시(▲▼)가 먼저 그려져 그 위에 글자가 얹히면 읽을 수 없다
				// (실측 2026-10-01 자산 성장 '전체': "최저" 가 첫 매도 표시 셋에 덮였다).
				ctx.fillStyle = backColor;
				ctx.globalAlpha = 0.85;
				ctx.fillRect(tx - 2, ty - 10, w + 4, 13);
				ctx.fillStyle = baseColor;
				ctx.globalAlpha = 0.95;
				ctx.fillText(text, tx, ty);
				ctx.restore();
			}
			drawExtreme(maxIdx, maxV, true, extremeGapAmount ? t.maxGapLabel : t.maxLabel);
			drawExtreme(minIdx, minV, false, extremeGapAmount ? t.minGapLabel : t.minLabel);
		},
	};

	const inlinePlugins: any[] = [];
	if (showMarkers) inlinePlugins.push(tradeMarkersPlugin);
	if (showExtremes) inlinePlugins.push(rangeExtremesPlugin);

	return {
		type: "line",
		plugins: inlinePlugins,
		data: {
			labels: labels,
			datasets: [
				...(hasCostSeries
					? [
							lineStyle(CHART_COLORS.cost, {
								type: "line",
								label: t.costLabel || "",
								data: costData,
								// 원금은 조연이다 - 평가액 선보다 가늘게, 점선으로.
								borderWidth: 1.5,
								borderDash: [5, 5],
								order: 0,
							}),
						]
					: []),
				// 원가 위(수익)는 빨강 · 아래(손실)는 파랑 면, 위에서 아래로 옅어진다. 예전 알파 0.25 고정 면은 원금 선이 바닥에 깔리면
				// 그림 전체를 진분홍으로 덮었다(2026-12-02 사용자: 참고 화면의 옅은 면 모양이 낫다).
				hasCostSeries
					? areaStyle(CHART_COLORS.value, { target: "-1", above: CHART_COLORS.profit, below: CHART_COLORS.loss }, {
							type: "line",
							label: t.valueLabel || "",
							data: valueData,
							order: 1,
						})
					: lineStyle(CHART_COLORS.value, {
							type: "line",
							label: t.valueLabel || "",
							data: valueData,
							order: 1,
						}),
			],
		},
		options: {
			// animate 를 안 주면 켜 둔다 - 예전에는 그 반대라, 호출부가 한 줄 빠뜨리면
			// 그 화면만 조용히 정지 화면이 됐다.
			animation: animate === false ? false : { duration: CHART_ANIMATION_MS },
			normalized: true,
			// 선 · 점 모양은 데이터셋에 있다(lineStyle - 점 사이 곧은 선분: 잰 적 없는 값을 그리지 않는다, 2026-12-03).
			layout: { padding: { top: 20, bottom: 5 } },
			responsive: true,
			maintainAspectRatio: false,
			interaction: { mode: "index", intersect: false },
			onHover: o.onHover,
			onClick: o.onClick,
			plugins: {
				legend: legendStyle({
					labels: {
						sort: function (a: any, b: any) {
							return a.datasetIndex - b.datasetIndex;
						},
					},
				}),
				tooltip: {
					itemSort: function (a: any, b: any) {
						const av = a && a.parsed ? parseFloat(a.parsed.y) : 0;
						const bv = b && b.parsed ? parseFloat(b.parsed.y) : 0;
						return av === bv ? a.datasetIndex - b.datasetIndex : bv - av;
					},
					callbacks: {
						label: function (context: any) {
							let label = context.dataset.label || "";
							if (label) label += ": ";
							if (context.parsed.y !== null)
								label += StockCharts.formatCurrency!(context.parsed.y);
							return label;
						},
						afterBody: function (items: any) {
							const it = items && items[0];
							if (!it) return [];
							const idx = it.dataIndex;
							const v = parseFloat(valueData[idx]);
							const c = parseFloat(costData[idx]);
							const lines: string[] = [];
							if (!isNaN(v) && !isNaN(c)) {
								const diff = Math.round(v - c);
								const pct = c !== 0 ? Number((((v - c) / c) * 100).toFixed(2)) : 0;
								// 0 에는 방향이 없다 - 둘 다 반올림 뒤에 판정한다.
								const diffSign = diff > 0 ? "+" : diff < 0 ? "-" : "";
								const pctSign = pct > 0 ? "+" : pct < 0 ? "-" : "";
								lines.push("─────────────────");
								lines.push(
									(t.profitLabel || "") +
										": " +
										diffSign +
										StockCharts.formatCurrency!(Math.abs(diff)) +
										" (" +
										pctSign +
										Math.abs(pct).toFixed(2) +
										"%)",
								);
							}
							if (typeof o.tooltipAfterBody === "function") {
								const extra = o.tooltipAfterBody(idx) || [];
								for (let k = 0; k < extra.length; k++) lines.push(extra[k]);
							}
							return lines;
						},
					},
				},
			},
			scales: {
				x: xAxisStyle({ display: true, ticks: dateAxisTicks(labels) }),
				y: yAxisStyle({
					display: true,
					position: "left",
					beginAtZero: false,
					title: { display: !!t.axisLabel, text: t.axisLabel || "" },
					ticks: { callback: moneyTick },
				}),
			},
		},
	};
};

StockCharts.createHoldingsChart = function (
	canvasId: string,
	series: any,
	texts: any,
	opts?: any,
	existingInstance?: any,
) {
	const inst = StockCharts.createChart!(
		canvasId,
		StockCharts.holdingsChartConfig!(series, texts, opts),
		existingInstance,
	);
	// 세로 눈금 전환 단추가 있는 그래프면 이 브라우저가 고른 눈금으로 연다(chartScaleToggle.jte).
	if (inst && document.querySelector('[data-chart-scale-for="' + canvasId + '"]')) {
		applyChartScale(inst, readChartScale());
	}
	return inst;
};

// 보유 평가액 그래프 세로 눈금(일반 | 로그, 2026-10-28). 고른 값은 이 브라우저에만 - 자산 성장 · 계좌 · 종목 상세가 하나를 같이 쓴다.
// 로그는 0 이하를 그릴 수 없어 투자 전 0 구간은 비어 보인다.
const CHART_SCALE_KEY = "stock.chart.yScale";

function readChartScale(): string {
	try {
		return localStorage.getItem(CHART_SCALE_KEY) === "logarithmic" ? "logarithmic" : "linear";
	} catch (e) {
		return "linear";
	}
}

function applyChartScale(chart: any, type: string) {
	const scales = chart.config && chart.config.options && chart.config.options.scales;
	if (!scales || !scales.y) return;
	// 눈금 객체를 통째로 바꾼다 - 해석된 options 의 type 만 고치면 두 번째 전환부터 안 먹었다(실측: 로그 -> 일반 -> 로그 가 일반에 멈춤).
	// update('none') 은 점 위치를 다시 재지 않았다(실측: 2015-01 점 y 380, 맞는 값 180) - 전체 갱신.
	scales.y = Object.assign({}, scales.y, {
		type,
		ticks: Object.assign({}, scales.y.ticks, {
			callback:
				type === "logarithmic"
					? (v: any, _i: number, ticks: { value: number }[]) => logTickLabel(Number(v), ticks)
					: moneyTick,
		}),
	});
	chart.update();
	const id = chart.canvas && chart.canvas.id;
	document.querySelectorAll('[data-chart-scale-for="' + id + '"] [data-chart-scale]').forEach((b: Element) => {
		const on = (b as HTMLElement).dataset.chartScale === type;
		b.setAttribute("aria-pressed", on ? "true" : "false");
		b.classList.toggle("btn-primary", on);
		b.classList.toggle("btn-ghost", !on);
	});
}

// 시험은 addEventListener 없는 가짜 document 로 이 파일을 불러온다.
if (typeof document !== "undefined" && typeof document.addEventListener === "function") document.addEventListener("click", (event: Event) => {
	const button = (event.target as Element | null)?.closest?.("[data-chart-scale]") as HTMLElement | null;
	const group = button?.closest("[data-chart-scale-for]") as HTMLElement | null;
	if (!button || !group) return;
	const type = button.dataset.chartScale === "logarithmic" ? "logarithmic" : "linear";
	try {
		localStorage.setItem(CHART_SCALE_KEY, type);
	} catch (e) {}
	const chart = typeof Chart !== "undefined" && Chart.getChart ? Chart.getChart(group.dataset.chartScaleFor) : null;
	if (chart) applyChartScale(chart, type);
});

// 종목 상세 주가 추이 캔들(사용자 요청 2026-10-02: "일반적인 주식 막대 그래프(시가 · 종가 · 고가 · 저가)").
// 서버는 일봉(시 · 고 · 저 · 종 · 그 날 평균 단가)을 준다. 봉이 너무 많으면(전체 기간 한 종목 1,600 일) 뭉개지므로 증권사 앱처럼
// 일봉 -> 주봉 -> 월봉으로 묶는다: 시가 = 첫날 시가, 종가 = 마지막 날 종가, 고가 = 최고, 저가 = 최저, 평단 = 마지막 날 평단(그 봉이 끝날 때).
// 순수 계산이라 시험에서 직접 부른다.
function candleBuckets(series: any, maxCandles?: number) {
	const limit = maxCandles && maxCandles > 0 ? maxCandles : 130;
	const labels: string[] = (series && series.labels) || [];
	const num = (v: any) => (v === null || v === undefined || v === "" ? null : Number(v));
	const days = labels.map((label: string, i: number) => ({
		date: String(label),
		open: num(series.open[i]),
		high: num(series.high[i]),
		low: num(series.low[i]),
		close: num(series.close[i]),
		avg: series.avg ? num(series.avg[i]) : null,
		buy: series.buy ? Number(series.buy[i]) || 0 : 0,
		sell: series.sell ? Number(series.sell[i]) || 0 : 0,
		dist: series.dist ? Number(series.dist[i]) || 0 : 0,
		// 그 날 보유 평가액 · 원가(2026-10-07, 보유 평가액 추이 차트를 합쳤다) - 보유가 없던 날은 null.
		hv: series.hv ? num(series.hv[i]) : null,
		hc: series.hc ? num(series.hc[i]) : null,
	})).filter((d: any) => d.close !== null);
	function weekKey(date: string): string {
		// 월요일 시작 주. 시간대와 무관하게 날짜만으로 센다(UTC 자정으로 만들어 요일을 읽는다).
		const d = new Date(date + "T00:00:00Z");
		const back = (d.getUTCDay() + 6) % 7;
		d.setUTCDate(d.getUTCDate() - back);
		return d.toISOString().slice(0, 10);
	}
	function group(keyOf: (date: string) => string) {
		const out: any[] = [];
		days.forEach((d: any) => {
			const key = keyOf(d.date);
			const last = out.length ? out[out.length - 1] : null;
			if (last && last.key === key) {
				last.label = d.date;
				if (d.high !== null) last.high = last.high === null ? d.high : Math.max(last.high, d.high);
				if (d.low !== null) last.low = last.low === null ? d.low : Math.min(last.low, d.low);
				last.close = d.close;
				last.avg = d.avg;
				last.buy += d.buy;
				last.sell += d.sell;
				last.dist += d.dist;
				// 평가액 · 원가는 평단처럼 그 봉이 끝날 때 값(합치면 뜻이 없다).
				last.hv = d.hv;
				last.hc = d.hc;
			} else {
				out.push({ key: key, label: d.date, open: d.open, high: d.high, low: d.low, close: d.close, avg: d.avg, buy: d.buy, sell: d.sell, dist: d.dist, hv: d.hv, hc: d.hc });
			}
		});
		return out;
	}
	let unit = "day";
	let candles: any[] = days.map((d: any) => ({ key: d.date, label: d.date, open: d.open, high: d.high, low: d.low, close: d.close, avg: d.avg, buy: d.buy, sell: d.sell, dist: d.dist, hv: d.hv, hc: d.hc }));
	if (candles.length > limit) {
		unit = "week";
		candles = group(weekKey);
	}
	if (candles.length > limit) {
		unit = "month";
		candles = group((date: string) => date.slice(0, 7));
	}
	return { unit: unit, candles: candles };
}
StockCharts.candleBuckets = candleBuckets;

// 세로축 범위(사용자 요청 2026-10-02: "평단이 너무 낮으면 세로축은 캔들 기준으로"). 평단을 넣으면 축이 캔들 범위(저가~고가)의 30% 넘게
// 늘어나는 경우 축을 캔들에 맞추고(위아래 5% 여유) 평단 선은 축 밖에서 잘린다 - 그때는 범례에 축 위/아래와 마지막 평단 값을 적는다.
// 실측: 한 종목 최근 3 개월 캔들 25~30 만인데 평단 7.2 만이라 축이 5 만까지 내려가 캔들이 위쪽에 몰렸다. 아니면 null(Chart.js 자동).
function candleYRange(candles: any[]) {
	let low = Infinity;
	let high = -Infinity;
	let avgLow = Infinity;
	let avgHigh = -Infinity;
	let lastAvg: number | null = null;
	candles.forEach((c: any) => {
		const l = c.low === null || c.low === undefined ? c.close : c.low;
		const h = c.high === null || c.high === undefined ? c.close : c.high;
		if (l !== null && l !== undefined) low = Math.min(low, l);
		if (h !== null && h !== undefined) high = Math.max(high, h);
		if (c.avg !== null && c.avg !== undefined) {
			avgLow = Math.min(avgLow, c.avg);
			avgHigh = Math.max(avgHigh, c.avg);
			lastAvg = c.avg;
		}
	});
	if (!isFinite(low) || !isFinite(high) || !isFinite(avgLow)) return null;
	const span = Math.max(high - low, Math.abs(high) * 0.01);
	const below = low - avgLow > span * 0.3;
	const above = avgHigh - high > span * 0.3;
	if (!below && !above) return null;
	// 축 끝은 보기 좋은 단위로 내림 · 올림한다(18.2 만 · 33.2 만 대신 18 만 · 34 만) - 끝 눈금이 그 값으로 찍힌다.
	const step = Math.pow(10, Math.floor(Math.log10(span / 5)));
	return {
		min: Math.floor((low - span * 0.05) / step) * step,
		max: Math.ceil((high + span * 0.05) / step) * step,
		side: lastAvg !== null && lastAvg > high ? "above" : "below",
		lastAvg: lastAvg,
	};
}
StockCharts.candleYRange = candleYRange;

/**
 * 차트 위 표시(매수 ▲ · 매도 ▼ · 분배락 ◆) 색 - 그릴 때마다 그때 테마로 고른다(테마 전환 · 인쇄 중 라이트 전환에도 맞는다).
 *
 * 실측 2026-10-03(WCAG 1.4.11 비텍스트 대비 3:1, 흰 카드 배경): 옛 색 분홍 ▲ 2.72 · 파랑 ▼ 2.65 · 주황 ◆ 3.00 으로 라이트에서 모자랐다
 * (다크 rgb(15,22,35) 에서는 5.2~6.0 으로 충분). 라이트만 한 단계 진한 색(4.6 · 5.2 · 5.0)으로 바꾼다.
 */
function chartMarkerColors(): { buy: string; sell: string; dist: string } {
	const dark = typeof document !== "undefined" && !!document.documentElement && document.documentElement.getAttribute("data-theme") === "dark";
	return dark
		? { buy: "rgba(255, 99, 132, 0.95)", sell: "rgba(54, 162, 235, 0.95)", dist: "rgba(217, 119, 6, 0.95)" }
		: { buy: "rgb(219, 39, 119)", sell: "rgb(37, 99, 235)", dist: "rgb(180, 83, 9)" };
}
/**
 * 툴팁 한 줄을 이름 · 금액 · 덧붙임으로 가른다(2026-10-07, 금액 열을 자리수대로 세우려고). "평가 손익: +₩N (+278.37%)" ->
 * ["평가 손익", "+₩N", "(+278.37%)"]. ": " 가 없는 줄(▲ 매수 15주)은 이름 칸에만 둔다. 순수 계산이라 시험에서 직접 부른다.
 */
function splitTooltipLine(line: string): string[] {
	const text = String(line);
	const at = text.indexOf(": ");
	if (at < 0) return [text, "", ""];
	const name = text.slice(0, at);
	const rest = text.slice(at + 2);
	const paren = rest.indexOf(" (");
	return paren < 0 ? [name, rest, ""] : [name, rest.slice(0, paren), rest.slice(paren + 1)];
}
StockCharts.splitTooltipLine = splitTooltipLine;

/** 캔들 툴팁(HTML). 금액 칸은 오른쪽 정렬 + 고정폭 숫자(tabular-nums)라 자리수가 세로로 맞는다. 글자는 콜백이 만든 그대로(textContent - 마크업으로 읽지 않는다). */
function candleTooltipHandler(context: any) {
	const tooltip = context.tooltip;
	let el = document.getElementById("candleTooltipEl") as HTMLElement | null;
	if (!el) {
		el = document.createElement("div");
		el.id = "candleTooltipEl";
		el.setAttribute("aria-hidden", "true");
		// 옅은 밝은 테두리 - 다크 테마에선 툴팁 배경이 카드 배경과 비슷해 가장자리가 묻혔다(2026-10-08 S91).
		// 글꼴은 rem - 사용자가 브라우저 글꼴을 키우면 같이 커진다(2026-10-08 S68: 12px 고정이라 200% 에서도 12px 였다).
		// 커진 글꼴에 좁은 폭이면 창보다 넓어지므로 폭을 창 안으로 묶고, 이름 칸만 줄을 바꾼다(금액 · 비율은 한 줄).
		el.style.cssText =
			"position:fixed;z-index:9999;background:rgba(30,30,30,0.92);border:1px solid rgba(255,255,255,0.18);color:#fff;padding:6px 10px;border-radius:6px;font-size:0.75rem;line-height:1.45;pointer-events:none;white-space:nowrap;max-width:calc(100vw - 16px);box-sizing:border-box;transition:opacity .1s;";
		document.body.appendChild(el);
	}
	if (!tooltip || tooltip.opacity === 0) {
		el.style.opacity = "0";
		return;
	}
	el.textContent = "";
	const title = document.createElement("div");
	title.style.cssText = "font-weight:bold;margin-bottom:3px";
	title.textContent = tooltip.title && tooltip.title.length ? tooltip.title.join(" ") : "";
	el.appendChild(title);
	const table = document.createElement("table");
	table.style.cssText = "border-collapse:collapse;font-variant-numeric:tabular-nums";
	(tooltip.body || []).forEach((part: any) => {
		(part.lines || []).forEach((line: string) => {
			const cells = splitTooltipLine(line);
			const tr = document.createElement("tr");
			cells.forEach((cell: string, i: number) => {
				const td = document.createElement("td");
				td.textContent = cell;
				td.style.cssText =
					i === 0
						? "padding:0 10px 0 0;text-align:left"
						: i === 1
							? "padding:0;text-align:right"
							: "padding:0 0 0 6px;text-align:left;opacity:.75";
				if (i === 0 && !cells[1]) td.colSpan = 3;
				if (i === 0 || cells[1]) tr.appendChild(td);
			});
			table.appendChild(tr);
		});
	});
	el.appendChild(table);
	const rect = context.chart.canvas.getBoundingClientRect();
	const x = rect.left + tooltip.caretX;
	const y = rect.top + tooltip.caretY;
	el.style.opacity = "1";
	el.style.left = "0px";
	el.style.top = "0px";
	fitCandleTooltip(el, table);
	const tw = el.offsetWidth;
	const th = el.offsetHeight;
	let finalX = x + 12;
	let finalY = y - th / 2;
	if (finalX + tw > window.innerWidth - 8) finalX = x - tw - 12;
	if (finalX < 8) finalX = 8;
	if (finalY + th > window.innerHeight - 8) finalY = window.innerHeight - th - 8;
	if (finalY < 8) finalY = 8;
	el.style.left = finalX + "px";
	el.style.top = finalY + "px";
}

// 창보다 넓으면 차례로 좁힌다(2026-10-08 S68, 큰 글꼴 + 좁은 폭): 먼저 비율 칸을 금액 아래 줄로 내리고(이름은 한 줄 그대로),
// 그래도 넘치면 이름 칸을 낱말 사이에서 줄 바꾸고, 그래도 넘치면 마지막에야 낱말 중간에서 끊는다.
function fitCandleTooltip(el: HTMLElement, table: HTMLTableElement) {
	const room = () => el.clientWidth - 20;
	if (table.offsetWidth <= room()) return;
	table.querySelectorAll("tr").forEach((tr) => {
		const cells = tr.children;
		if (cells.length !== 3) return;
		const pct = cells[2] as HTMLElement;
		const amount = cells[1] as HTMLElement;
		const span = document.createElement("span");
		span.style.opacity = ".75";
		span.textContent = pct.textContent;
		amount.appendChild(document.createElement("br"));
		amount.appendChild(span);
		pct.remove();
	});
	if (table.offsetWidth <= room()) return;
	const labels = Array.from(table.querySelectorAll("td:first-child")) as HTMLElement[];
	labels.forEach((td) => {
		td.style.whiteSpace = "normal";
		td.style.wordBreak = "keep-all";
	});
	if (table.offsetWidth <= room()) return;
	labels.forEach((td) => (td.style.overflowWrap = "anywhere"));
}

StockCharts.candleChartConfig = function (series: any, texts: any) {
	const t = texts || {};
	const buckets = StockCharts.candleBuckets!(series);
	const candles: any[] = buckets.candles;
	// 한국 관례: 오르면 빨강, 내리면 파랑(손익 색과 같다). 시가 = 종가면 회색.
	const UP = "rgba(220,38,38,0.9)";
	const DOWN = "rgba(37,99,235,0.9)";
	const FLAT = "rgba(128,128,128,0.9)";
	const colorOf = (c: any) =>
		c.open === null || c.close === null || c.close === c.open ? FLAT : c.close > c.open ? UP : DOWN;
	const colors = candles.map(colorOf);
	const labels = candles.map((c: any) => (buckets.unit === "month" ? c.label.slice(0, 7) : c.label));
	// 시가 = 종가인 봉은 몸통 높이가 0 이라 안 보인다 - 아주 얇게라도 남긴다(가격의 0.05%).
	const body = candles.map((c: any) => {
		const o = c.open === null ? c.close : c.open;
		if (o === c.close) {
			const e = Math.max(Math.abs(c.close) * 0.0005, 0.5);
			return [c.close - e, c.close + e];
		}
		return [o, c.close];
	});
	const wick = candles.map((c: any) => [c.low === null ? c.close : c.low, c.high === null ? c.close : c.high]);
	const hasAvg = candles.some((c: any) => c.avg !== null && c.avg !== undefined);
	const fmt = (v: any) => (StockCharts.formatCurrency ? StockCharts.formatCurrency(v) : String(v));
	const yRange = hasAvg ? candleYRange(candles) : null;
	// "{0}주" / "{0} shares"(1 이면 "{0} share") - 서버 메시지 패턴을 받아 숫자만 채운다.
	const shareText = (n: number) => {
		const pattern = n === 1 && t.shareOnePattern ? t.shareOnePattern : t.sharePattern || "{0}";
		return String(pattern).replace("{0}", n.toLocaleString(StockCharts.getLocale ? StockCharts.getLocale() : undefined));
	};
	// 내 매수 ▲(저가 아래) · 매도 ▼(고가 위). 보유 평가액 차트의 표시와 같은 색 · 모양(2026-10-02, "어느 가격대에서 샀는지").
	const tradeMarkers = {
		id: "candleTradeMarkers",
		afterDatasetsDraw: function (chart: any) {
			const ctx = chart.ctx;
			const xAxis = chart.scales["x"];
			const yAxis = chart.scales["y"];
			if (!xAxis || !yAxis || !chart.isDatasetVisible(1)) return;
			const size = isCompactChart(chart) ? 4 : 5;
			const area = chart.chartArea;
			candles.forEach((c: any, i: number) => {
				const px = xAxis.getPixelForValue(i);
				if (px < area.left || px > area.right) return;
				if (c.buy > 0) {
					const py = Math.min(yAxis.getPixelForValue(c.low === null ? c.close : c.low) + 4, area.bottom - size * 1.4);
					ctx.save();
					ctx.fillStyle = chartMarkerColors().buy;
					ctx.beginPath();
					ctx.moveTo(px, py);
					ctx.lineTo(px + size, py + size * 1.4);
					ctx.lineTo(px - size, py + size * 1.4);
					ctx.closePath();
					ctx.fill();
					ctx.restore();
				}
				// 분배락(◆, 2026-10-02): 원주가 차트라 매달 분배금만큼 떨어지는 날이 있다 - 왜 떨어졌는지 보이게 x 축 바로 위에 작은 마름모.
				if (c.dist > 0) {
					const py = area.bottom - 4;
					ctx.save();
					ctx.fillStyle = chartMarkerColors().dist;
					ctx.beginPath();
					ctx.moveTo(px, py - 4);
					ctx.lineTo(px + 3, py);
					ctx.lineTo(px, py + 4);
					ctx.lineTo(px - 3, py);
					ctx.closePath();
					ctx.fill();
					ctx.restore();
				}
				if (c.sell > 0) {
					const py = Math.max(yAxis.getPixelForValue(c.high === null ? c.close : c.high) - 4, area.top + size * 1.4);
					ctx.save();
					ctx.fillStyle = chartMarkerColors().sell;
					ctx.beginPath();
					ctx.moveTo(px, py);
					ctx.lineTo(px + size, py - size * 1.4);
					ctx.lineTo(px - size, py - size * 1.4);
					ctx.closePath();
					ctx.fill();
					ctx.restore();
				}
			});
		},
	};
	// 축 밖 평단을 축 끝 바로 안쪽에 붙인다(축 높이의 0.6%) - 축 선과 겹치면 안 보인다.
	const pinToAxis = (v: number) => {
		if (!yRange) return v;
		const pad = (yRange.max - yRange.min) * 0.006;
		return Math.min(Math.max(v, yRange.min + pad), yRange.max - pad);
	};
	// 축 밖 평단의 실제 값을 선 오른끝에 적는다("평균 단가 72,150 ▼") - 범례만으로는 선이 축 끝에 붙은 까닭을 놓친다.
	const avgEdgeLabel = {
		id: "candleAvgEdgeLabel",
		afterDatasetsDraw: function (chart: any) {
			if (!yRange || yRange.lastAvg === null || yRange.lastAvg === undefined) return;
			// 주가를 끄면 축이 평단에 맞춰져 선이 제자리에 있다 - 축 끝 글자가 필요 없다. 평단을 끄면 글자도 끈다.
			if (!chart.isDatasetVisible(1) || !chart.isDatasetVisible(2)) return;
			const area = chart.chartArea;
			const yAxis = chart.scales["y"];
			if (!area || !yAxis) return;
			const text = (t.avgLabel || "Average cost") + " " + fmt(yRange.lastAvg) + (yRange.side === "above" ? " \u25b2" : " \u25bc");
			const ctx = chart.ctx;
			ctx.save();
			ctx.font = canvasFont(10);
			ctx.textAlign = "right";
			ctx.textBaseline = yRange.side === "above" ? "top" : "bottom";
			ctx.fillStyle = "rgba(120,120,120,0.95)";
			const y = yAxis.getPixelForValue(pinToAxis(yRange.lastAvg)) + (yRange.side === "above" ? 3 : -3);
			ctx.fillText(text, area.right - 2, y);
			ctx.restore();
		},
	};
	// 범위 안 최고가 · 최저가(사용자 요청 2026-10-07: "최고 최저 표시도 주가 추이에") - 합치기 전 보유 평가액 차트가 하던 표시를 캔들에.
	// 최고는 봉의 고가, 최저는 저가 중에서 고른다(종가가 아니다 - 봉이 그리는 끝점이 그 값이어야 표시가 봉 끝에 붙는다). 옆에 마지막 종가가 그 값에서
	// 얼마나 떨어져 있는지(extremeGapText, 자산 성장 차트와 같은 규칙). 매매 표시(고가 위 ▼ · 저가 아래 ▲)와 겹치면 한 칸 더 띄운다.
	const candleExtremes = {
		id: "candleRangeExtremes",
		afterDatasetsDraw: function (chart: any) {
			if (!t.maxLabel || !t.minLabel || candles.length < 2) return;
			const xAxis = chart.scales["x"];
			const yAxis = chart.scales["y"];
			if (!xAxis || !yAxis || !chart.isDatasetVisible(1)) return;
			let maxIdx = -1;
			let minIdx = -1;
			let maxV = -Infinity;
			let minV = Infinity;
			candles.forEach((c: any, i: number) => {
				const h = c.high === null || c.high === undefined ? c.close : c.high;
				const l = c.low === null || c.low === undefined ? c.close : c.low;
				if (h !== null && h > maxV) {
					maxV = h;
					maxIdx = i;
				}
				if (l !== null && l < minV) {
					minV = l;
					minIdx = i;
				}
			});
			const lastClose = candles[candles.length - 1].close;
			if (maxIdx < 0 || minIdx < 0 || maxV === minV || lastClose === null) return;
			const area = chart.chartArea;
			let baseColor = "#6b7280";
			let backColor = "#ffffff";
			try {
				const style = getComputedStyle(document.documentElement);
				baseColor = style.getPropertyValue("--color-base-content").trim() || baseColor;
				backColor = style.getPropertyValue("--color-base-100").trim() || backColor;
			} catch (e) {}
			const ctx = chart.ctx;
			const draw = (idx: number, v: number, isMax: boolean, label: string, bump: boolean) => {
				const px = xAxis.getPixelForValue(idx);
				if (px < area.left || px > area.right) return;
				const py = yAxis.getPixelForValue(v);
				const gap = extremeGapText(lastClose, v);
				const text = label + " " + fmt(v) + (gap && !isCompactChart(chart) ? " (" + gap + ")" : "");
				ctx.save();
				ctx.font = canvasFont(11);
				const w = ctx.measureText(text).width;
				let tx = px - w / 2;
				if (tx < area.left + 2) tx = area.left + 2;
				if (tx + w > area.right - 2) tx = area.right - 2 - w;
				const extra = bump ? 9 : 0;
				let ty = isMax ? py - 6 - extra : py + 15 + extra;
				if (ty < area.top + 11) ty = area.top + 11;
				// 분배락 ◆ 이 있으면 그 줄(축 위 8px) 위에서 멈춘다 - 글자와 겹쳐 둘 다 읽히지 않았다(2026-12-24).
				const floor = area.bottom - (candles.some((c: any) => c.dist > 0) ? 11 : 3);
				if (ty > floor) ty = floor;
				// 글자 뒤에 바탕색을 깐다(봉 · 평단 점선 위에 얹혀도 읽히게 - 보유 평가액 차트와 같은 처리).
				ctx.fillStyle = backColor;
				ctx.globalAlpha = 0.85;
				ctx.fillRect(tx - 2, ty - 10, w + 4, 13);
				ctx.fillStyle = baseColor;
				ctx.globalAlpha = 0.95;
				ctx.fillText(text, tx, ty);
				ctx.restore();
			};
			draw(maxIdx, maxV, true, t.maxLabel, candles[maxIdx].sell > 0);
			draw(minIdx, minV, false, t.minLabel, candles[minIdx].buy > 0);
		},
	};
	const avgLegend =
		(t.avgLabel || "Average cost") +
		(yRange
			? " (" + (yRange.side === "above" ? t.avgAboveLabel || "above the axis" : t.avgBelowLabel || "below the axis") + " " + fmt(yRange.lastAvg) + ")"
			: "");
	const avgPinned = candles.map((c: any) => (c.avg === null || c.avg === undefined ? null : pinToAxis(c.avg)));
	const datasets: any[] = [
		{
			type: "bar",
			label: t.rangeLabel || "High-Low",
			// 화면 낭독 요약에서 뺀다 - 몸통(종가)이 그 날을 말한다(common.ts chartSummaryText).
			summaryHidden: true,
			data: wick,
			backgroundColor: colors,
			borderWidth: 0,
			// 테마 전환이 막대 테두리를 테마 회색으로 덮지 않게(applyChartTheme) - 덮으면 빨강 · 파랑 봉이 회색이 된다(2026-10-02).
			keepEdge: true,
			barPercentage: 0.12,
			categoryPercentage: 1,
			// 봉은 보통 막대의 두께 상한(BAR_MAX_THICKNESS)을 따르지 않는다 - 봉 폭은 칸 비율(barPercentage)이 정한다.
			maxBarThickness: 36,
			grouped: false,
			order: 2,
		},
		{
			type: "bar",
			// 요약이 "종가: 62개 지점, 처음 … 최고 … 최저 …" 로 읽히게 이름은 종가(값은 [시가, 종가] 의 끝).
			label: t.closeLabel || "Close",
			data: body,
			backgroundColor: colors,
			borderWidth: 0,
			keepEdge: true,
			barPercentage: 0.7,
			categoryPercentage: 0.9,
			maxBarThickness: 36,
			grouped: false,
			order: 1,
		},
	];
	if (hasAvg) {
		datasets.push({
			type: "line",
			label: avgLegend,
			// 축이 캔들에 맞춰져 평단이 축 밖이면(사용자 요청 2026-10-02) 선을 축 끝에 붙여 그린다(2026-10-07: "평균 단가가 짧은 기간엔 안 보인다" -
			// 잘려서 아예 없었다). 실제 값은 툴팁 · 범례 · 끝 글자(avgEdgeLabel)가 말한다.
			data: avgPinned,
			// 그린 값은 축 끝에 붙인 값일 수 있다 - 실제 평단은 따로 둔다(탐침 · 시험이 이걸 읽는다, 2026-10-08).
			avgActual: candles.map((c: any) => (c.avg === null || c.avg === undefined ? null : c.avg)),
			borderColor: "rgba(120,120,120,0.9)",
			backgroundColor: "rgba(120,120,120,0.9)",
			borderDash: [5, 4],
			borderWidth: 1.5,
			pointRadius: 0,
			pointHoverRadius: 3,
			spanGaps: false,
			stepped: "after",
			order: 0,
		});
	}
	return {
		unit: buckets.unit,
		config: {
			type: "bar",
			data: { labels: labels, datasets: datasets },
			plugins: [tradeMarkers, avgEdgeLabel, candleExtremes],
			options: {
				responsive: true,
				maintainAspectRatio: false,
				interaction: { mode: "index", intersect: false },
				plugins: {
					// 텍스트 대안에 표시 개수(▲▼◆ 는 모양뿐이라 요약문에 없으면 낭독기 사용자는 모른다, 2026-10-02).
					// 키보드 툴팁(chartKeyboardPlugin): 봉 몸통 자리에 띄우고, 알림 칸은 캔들 탐침이 찾는 이름으로.
					chartKeyboard: { hint: t.keyboardHint, live: "data-candle-live", anchorDataset: 1 },
					a11ySummary: {
						counts: [
							{ label: t.buyLabel || "Buy", count: candles.filter((c: any) => c.buy > 0).length },
							{ label: t.sellLabel || "Sell", count: candles.filter((c: any) => c.sell > 0).length },
							{ label: t.distLabel || "Ex-distribution", count: candles.filter((c: any) => c.dist > 0).length },
						],
					},
					// 범례는 주가 · 평균 단가 - 눌러서 끌 수 있다(사용자 요청 2026-11-20: 평단처럼 주가도). 주가는 몸통 · 꼬리 두 데이터셋을 함께 끈다.
					legend: legendStyle({
						labels: {
							filter: (item: any) => item.datasetIndex >= 1,
							sort: (a: any, b: any) => a.datasetIndex - b.datasetIndex,
							generateLabels: (chart: any) =>
								Chart.defaults.plugins.legend.labels.generateLabels(chart).map((item: any) =>
									item.datasetIndex === 1
										? Object.assign(item, { text: t.priceLabel || "Price", fillStyle: colors[colors.length - 1], strokeStyle: colors[colors.length - 1] })
										: item,
								),
						},
						onClick: (_e: any, item: any, legend: any) => {
							const chart = legend.chart;
							const i = item.datasetIndex;
							if (i !== 1) {
								chart.setDatasetVisibility(i, !chart.isDatasetVisible(i));
								chart.update();
								return;
							}
							const show = !chart.isDatasetVisible(1);
							chart.setDatasetVisibility(0, show);
							chart.setDatasetVisibility(1, show);
							// 주가를 끄면 축을 평단에 맞춘다 - 캔들에 맞춘 축에서는 평단이 축 끝에 붙어 있다(pinToAxis).
							const y = chart.config.options.scales.y;
							y.min = show && yRange ? yRange.min : undefined;
							y.max = show && yRange ? yRange.max : undefined;
							if (hasAvg) chart.data.datasets[2].data = show ? avgPinned : chart.data.datasets[2].avgActual;
							chart.update();
						},
					}),
					tooltip: {
						// 금액 자리수를 맞춰 세운다(사용자 요청 2026-10-07) - 캔버스 툴팁은 줄 단위로만 정렬돼 열을 못 맞춘다. 글자는 아래 콜백이 그대로 만들고
						// (탐침 · 시험이 콜백을 읽는다), 그리기만 HTML 표로 한다(candleTooltipHandler).
						enabled: false,
						external: candleTooltipHandler,
						callbacks: {
							title: (items: any[]) => (items.length ? labels[items[0].dataIndex] : ""),
							label: (ctx: any) => {
								const c = candles[ctx.dataIndex];
								if (ctx.datasetIndex === 0) return null;
								if (ctx.datasetIndex === 2) return c.avg === null || c.avg === undefined ? null : (t.avgLabel || "Average cost") + ": " + fmt(c.avg);
								const lines = [
									(t.openLabel || "Open") + ": " + fmt(c.open),
									(t.highLabel || "High") + ": " + fmt(c.high),
									(t.lowLabel || "Low") + ": " + fmt(c.low),
									(t.closeLabel || "Close") + ": " + fmt(c.close),
								];
								if (c.buy > 0) lines.push("▲ " + (t.buyLabel || "Buy") + " " + shareText(c.buy));
								if (c.sell > 0) lines.push("▼ " + (t.sellLabel || "Sell") + " " + shareText(c.sell));
								if (c.dist > 0) lines.push("◆ " + (t.distLabel || "Ex-distribution") + " " + fmt(c.dist));
								// 그 날 보유 평가액(2026-10-07: 보유 평가액 추이 차트를 합쳤다). 보유가 없던 날은 줄을 안 단다.
								// 순서는 매수 원가 -> 평가액 -> 평가 손익(사용자 요청 2026-10-07) - 셈 흐름(평가액 - 원가 = 손익) 그대로 읽힌다.
								if (c.hv !== null && c.hv !== undefined) {
									const hasCost = c.hc !== null && c.hc !== undefined && c.hc > 0;
									if (hasCost) lines.push((t.holdingCostLabel || "Cost") + ": " + fmt(c.hc));
									lines.push((t.holdingValueLabel || "Holdings value") + ": " + fmt(c.hv));
									if (hasCost) {
										const profit = c.hv - c.hc;
										const pct = (profit / c.hc) * 100;
										const sign = profit > 0 ? "+" : profit < 0 ? "-" : "";
										lines.push((t.holdingProfitLabel || "Unrealized") + ": " + sign + fmt(Math.abs(profit)) + " (" + sign + Math.abs(pct).toFixed(2) + "%)");
									}
								}
								return lines;
							},
						},
					},
				},
				scales: {
					x: xAxisStyle({ stacked: false, ticks: { maxTicksLimit: 8 } }),
					y: yAxisStyle({
						beginAtZero: false,
						min: yRange ? yRange.min : undefined,
						max: yRange ? yRange.max : undefined,
						ticks: { callback: moneyTick },
					}),
				},
			},
		},
	};
};

/**
 * 다음에 고를 봉 차례(키보드). 순수 계산이라 시험에서 직접 부른다. 처음 누르면(current < 0) 왼쪽은 마지막 봉 · 오른쪽은 첫 봉,
 * 끝에서는 멈춘다(돌아가지 않는다 - 맨 끝을 지나쳐 처음으로 가면 어디인지 잃는다). 모르는 키는 -2(처리 안 함).
 */
function nextCandleIndex(key: string, current: number, count: number): number {
	// 시험이 이 함수만 꺼내 돌리므로 상수도 안에 둔다.
	const page = 10;
	if (count <= 0) return -2;
	switch (key) {
		case "ArrowLeft":
			return current < 0 ? count - 1 : Math.max(0, current - 1);
		case "ArrowRight":
			return current < 0 ? 0 : Math.min(count - 1, current + 1);
		// 점이 많은 차트(자산 성장 200 여 점)는 한 칸씩으론 끝까지 수백 번 - 10 칸씩 건너뛴다(2026-10-08 S82).
		// 처음 누르면 화살표처럼 PageUp 은 마지막 점, PageDown 은 첫 점에서 연다.
		case "PageUp":
			return current < 0 ? count - 1 : Math.max(0, current - page);
		case "PageDown":
			return current < 0 ? 0 : Math.min(count - 1, current + page);
		case "Home":
			return 0;
		case "End":
			return count - 1;
		default:
			return -2;
	}
}
StockCharts.nextCandleIndex = nextCandleIndex;

/**
 * 차트 툴팁을 키보드로(2026-10-08 캔들에서 시작, S73 에서 모든 금액 차트로) - 마우스로만 열리면 키보드 · 낭독기 사용자는 요약문(처음 · 끝 ·
 * 최고 · 최저)밖의 그 날 · 그 달 값을 볼 길이 없다(WCAG 2.1.1). 캔버스에 탭으로 들어와 ← → (Home · End)로 항목을 옮기면 마우스와 같은
 * 툴팁이 뜨고, Esc · 포커스를 떠나면 닫힌다. 툴팁은 캔버스 그림(또는 aria-hidden HTML)이라 같은 글을 옆 알림 칸(aria-live)에 적는다.
 * 금액 가리기 중에는 열지 않는다 - 마우스는 가리기의 pointer-events:none 으로 막히는데 키보드는 열려 알림 칸 · HTML 툴팁이 금액을 그대로
 * 읽었다(2026-10-08 실측). 열려 있는 중에 가리기를 켜면 바로 닫는다.
 * 플러그인 옵션(options.plugins.chartKeyboard): hint(낭독기 안내), live(알림 칸 data 속성 이름), anchorDataset(툴팁 위치를 잡을 데이터셋).
 */
const chartKeyboardClosers = new Set<() => void>();
function chartKeyboardAmountsHidden(): boolean {
	return document.documentElement.classList.contains("hide-amounts");
}
if (typeof MutationObserver !== "undefined" && document.documentElement) {
	new MutationObserver(() => {
		if (chartKeyboardAmountsHidden()) chartKeyboardClosers.forEach((close) => close());
	}).observe(document.documentElement, { attributes: true, attributeFilter: ["class"] });
}
function chartKeyboardHint(): string {
	return (document.documentElement.lang || "").toLowerCase().startsWith("ko")
		? "왼쪽 · 오른쪽 화살표로 항목을 옮기며 값을 봅니다. PageUp · PageDown 은 10 칸씩, Home · End 는 처음 · 끝, Esc 는 닫기."
		: "Use the left and right arrow keys to move between points and read their values. PageUp and PageDown move 10 at a time, Home and End jump to the ends, Esc closes.";
}
function attachChartKeyboard(canvas: HTMLCanvasElement, options: any) {
	if (!canvas || (canvas as any).$chartKeys) return;
	(canvas as any).$chartKeys = true;
	const opts = options || {};
	canvas.tabIndex = 0;
	canvas.setAttribute("aria-keyshortcuts", "ArrowLeft ArrowRight PageUp PageDown Home End Escape");
	canvas.setAttribute("aria-description", opts.hint || chartKeyboardHint());
	const live = document.createElement("div");
	live.className = "sr-only";
	live.setAttribute("aria-live", "polite");
	live.setAttribute(opts.live || "data-chart-live", "");
	canvas.insertAdjacentElement("afterend", live);
	// 차트는 같은 캔버스에 다시 만들어진다(기간 바꾸기 등) - 늘 지금 차트를 쓴다.
	const current = () => (globalThis as any).Chart?.getChart?.(canvas) || (canvas as any).$chart;
	let index = -1;
	const close = () => {
		if (index < 0) return;
		index = -1;
		chartKeyboardClosers.delete(close);
		const c = current();
		if (c && c.tooltip) {
			c.tooltip.setActiveElements([], { x: 0, y: 0 });
			c.update("none");
		}
		live.textContent = "";
	};
	canvas.addEventListener("keydown", (event: KeyboardEvent) => {
		const c = current();
		if (!c || !c.tooltip || chartKeyboardAmountsHidden()) return;
		const count = c.data.labels ? c.data.labels.length : 0;
		if (event.key === "Escape") {
			if (index >= 0) {
				close();
				event.preventDefault();
			}
			return;
		}
		const next = nextCandleIndex(event.key, index, count);
		if (next === -2) return;
		event.preventDefault();
		index = next;
		chartKeyboardClosers.add(close);
		// 마우스(같은 날 모든 줄을 고르는 index 모드)와 같은 줄을 같은 차례로 - index 모드처럼 order 로 줄 세운 데이터셋에서
		// 그 날 점이 있는 것만 고른다(2026-10-08: 1 · 2 로 적어 두니 평단 줄이 마우스와 달리 맨 아래로 갔다).
		const active = c
			.getSortedVisibleDatasetMetas()
			.filter((m: any) => m.data && m.data[index] && !m.data[index].skip)
			.map((m: any) => ({ datasetIndex: m.index, index: index }));
		const anchorMeta = opts.anchorDataset != null ? c.getDatasetMeta(opts.anchorDataset) : active.length ? c.getDatasetMeta(active[0].datasetIndex) : null;
		const el = anchorMeta && anchorMeta.data ? anchorMeta.data[index] : null;
		const pos = el ? (typeof el.tooltipPosition === "function" ? el.tooltipPosition(true) : { x: el.x, y: el.y }) : { x: 0, y: 0 };
		c.tooltip.setActiveElements(active, pos);
		c.update("none");
		const tip = c.tooltip;
		const lines: string[] = [];
		if (tip.title && tip.title.length) lines.push(tip.title.join(" "));
		(tip.body || []).forEach((part: any) => (part.lines || []).forEach((line: string) => lines.push(String(line).trim())));
		(tip.afterBody || []).forEach((line: string) => lines.push(String(line).trim()));
		// 구분선(───) 같은 글자 없는 줄은 낭독기가 기호 이름을 줄줄이 읽는다 - 뺀다(자산 성장 툴팁 실측).
		live.textContent = lines.filter((line) => /[\p{L}\p{N}]/u.test(String(line))).join(", ");
	});
	canvas.addEventListener("blur", close);
}
// 금액 차트(canvas.amount-chart)마다 붙인다. 다른 화면의 장식용 차트는 건드리지 않는다.
const chartKeyboardPlugin = {
	id: "chartKeyboard",
	afterInit: (chart: any, _args: any, options: any) => {
		const canvas = chart && chart.canvas;
		if (!canvas || !canvas.classList || !canvas.classList.contains("amount-chart")) return;
		attachChartKeyboard(canvas, options);
	},
};

StockCharts.createCandleChart = function (canvasId: string, series: any, texts: any, existingInstance?: any) {
	const built = StockCharts.candleChartConfig!(series, texts);
	const chart = StockCharts.createChart!(canvasId, built.config, existingInstance);
	if (chart) {
		(chart as any).$candleUnit = built.unit;
		const canvas = document.getElementById(canvasId) as any;
		if (canvas) canvas.$chart = chart;
	}
	return chart;
};

// 축 눈금·범례 글자색을 테마 본문색에 맞춘다. 실측 2026-09-09(qa/chart-tick-contrast.cjs): Chart.js 기본 #666 은 다크 카드 배경
// rgb(15,22,35) 위에서 3.15:1 로 11px 글자 기준(4.5:1)에 못 미쳤다(라이트 5.74:1). --color-base-content 는 oklch 라 1px 캔버스로 rgb 를
// 얻고 alpha .75 로 본문보다 한 단계 옅게 쓴다. 테마 토글(html[data-theme]) 때 살아 있는 차트도 다시 그린다.
/**
 * 차트 애니메이션 길이(ms). <b>한 곳에서만 정한다.</b>
 *
 * 2026-09-14 까지는 화면마다 달랐다 - 자산 성장 · 종목/계좌 상세는 600ms 인데 대시보드 · 매매 · 배당 ·
 * 활동 · 시뮬레이터는 Chart.js 기본값 1000ms 였다(실측 9 화면 12 차트). 같은 앱에서 어떤 차트는 느리게,
 * 어떤 차트는 빠르게 그려지면 화면을 옮길 때마다 리듬이 달라진다.
 *
 * <p><b>prefers-reduced-motion 으로 감싸지 않는다</b> - 이 PC 는 Windows 애니메이션 효과가 꺼져 있어
 * 그 질의가 항상 참이다. 감싸면 의도한 애니메이션이 아예 안 보인다(전에 한 번 겪었다).
 */
const CHART_ANIMATION_MS = 600;

/**
 * 첫 등장 애니메이션.
 *
 * <p>애니메이션 길이를 맞춰도 <b>막대가 자라지 않았다</b>(도넛은 회전이 보였다). 실측 2026-09-14 -
 * 차트를 만들면 Chart.js 가 생성 도중 캔버스를 300x150 에서 실제 크기로 <b>리사이즈</b>하고,
 * 그 리사이즈는 {@code update("resize")} 로 처리되는데 이 전환은 길이가 <b>0</b> 이다. 그래서 최종 모양이
 * 즉시 박히고, 이어지는 첫 {@code update} 는 '같은 값 -> 같은 값' 이라 움직일 것이 남지 않는다:
 *
 * <pre>resize 300x150 -> resize 858x280 -> update(resize) -> update(undefined)</pre>
 *
 * <p>그래서 레이아웃이 끝난 다음 프레임에 <b>한 번만</b> 되감아 다시 그린다. 리사이즈 전환의 길이를 늘리는
 * 방법도 있지만 그러면 창 크기를 바꿀 때마다 모든 차트가 600ms 씩 다시 그려진다 - 이 앱은 그 재렌더를
 * 피하려고 {@code resizeIfChanged} 까지 두고 있다.
 */
const entryAnimationPlugin = {
	id: "chartEntryAnimation",
	afterInit(chart: any) {
		if (!chart || chart.$entryAnimationQueued) return;
		if (chart.options?.animation === false) return;
		chart.$entryAnimationQueued = true;
		const raf =
			typeof requestAnimationFrame === "function"
				? requestAnimationFrame
				: (fn: any) => setTimeout(fn, 16);
		// 두 프레임 기다린다 - 생성 직후의 리사이즈가 한 번 더 오는 경우가 있어(실측 t=11ms),
		// 되감자마자 그것이 다시 최종값으로 박아 버린다.
		raf(() =>
			raf(() => {
				chart.$entryAnimationRewound = true;
				try {
					if (!chart.canvas || !chart.ctx) return;
					chart.reset();
					chart.update();
				} catch (e) {}
			}),
		);
	},
	// 되감기 전에는 그리지 않는다 - 그리면 생성 직후 리사이즈로 박힌 최종 모양이 한 프레임 보였다가 되감기에 사라지고
	// 다시 자라, 그래프가 두 번 그려지듯 깜빡였다(실측 2026-12-08 가계부 통계: 18ms 완성 -> 24ms 되감기).
	// 그 첫 그림은 afterInit 보다 앞(생성 중 리사이즈)에 그려지므로 막는 표시는 beforeInit 에서 세운다.
	beforeInit(chart: any) {
		if (chart && chart.options?.animation !== false) chart.$entryAnimationHold = true;
	},
	beforeDraw(chart: any) {
		if (chart.$entryAnimationHold && !chart.$entryAnimationRewound) return false;
	},
};
StockCharts.entryAnimationPlugin = entryAnimationPlugin;

/** Chart.js 전역 기본값. 개별 차트가 options.animation 을 안 주면 이 값으로 그려진다. */
function applyChartAnimationDefaults(chartLib: any = (globalThis as any).Chart) {
	if (!chartLib?.defaults) return null;
	chartLib.defaults.animation = {
		...(chartLib.defaults.animation || {}),
		duration: CHART_ANIMATION_MS,
	};
	return chartLib.defaults.animation.duration;
}
StockCharts.applyChartAnimationDefaults = applyChartAnimationDefaults;

/**
 * Chart.js 전역 로케일. 기본값이 navigator.language 라, 콜백을 안 준 차트의 툴팁·축은
 * **브라우저 로케일**로 찍힌다(값은 맞고 자릿수 구분만 달라져 한국어 브라우저로는 안 보인다).
 *
 * 실측 2026-09-15: 브라우저를 de-DE 로 두자 매매 도넛의 내부 툴팁 모델이 "466.231.000" 이었다.
 * 그 차트는 external 툴팁으로 따로 그려 화면엔 안 나왔지만, 콜백 없는 차트가 하나라도 생기면
 * 그대로 나간다. 규칙은 appLocale 한 곳이므로 라이브러리 기본값도 거기에 맞춘다.
 */
function applyChartLocaleDefault(chartLib: any = (globalThis as any).Chart) {
	if (!chartLib?.defaults) return null;
	chartLib.defaults.locale = resolveLocale();
	return chartLib.defaults.locale;
}
StockCharts.applyChartLocaleDefault = applyChartLocaleDefault;

/**
 * 그래프 글자(축 · 범례 · 표시 글자)의 글꼴을 본문과 맞춘다. Chart.js 기본값(Helvetica/Arial)은 한글이 맑은 고딕으로 떨어져
 * 같은 화면의 표 · 카드(Pretendard)와 글자 모양이 달랐다(2026-12-23).
 */
function applyChartFontDefault(chartLib: any = (globalThis as any).Chart) {
	if (!chartLib?.defaults) return null;
	let family = "";
	try {
		family = getComputedStyle(document.documentElement).fontFamily;
	} catch (e) {}
	if (!family) return null;
	chartLib.defaults.font = { ...(chartLib.defaults.font || {}), family };
	return family;
}

/** 캔버스에 직접 쓰는 글자의 글꼴. 축 · 범례와 같은 글꼴을 쓴다. */
function canvasFont(px: number, weight = ""): string {
	return `${weight} ${px}px ${(globalThis as any).Chart?.defaults?.font?.family ?? "sans-serif"}`.trim();
}
StockCharts.canvasFont = canvasFont;

function resolveCssColor(css: string): [number, number, number] | null {
	try {
		const cv = document.createElement("canvas") as HTMLCanvasElement;
		cv.width = cv.height = 1;
		const x = cv.getContext && (cv.getContext("2d") as any);
		if (!x) return null;
		x.fillStyle = "#010203";
		x.fillStyle = css;
		if (x.fillStyle === "#010203" && css.trim().toLowerCase() !== "#010203") return null;
		x.fillRect(0, 0, 1, 1);
		const d = x.getImageData(0, 0, 1, 1).data;
		return [d[0], d[1], d[2]];
	} catch (e) {
		return null;
	}
}
function chartTextColor(): string {
	let raw = "";
	try {
		raw = getComputedStyle(document.documentElement).getPropertyValue("--color-base-content").trim();
	} catch (e) {}
	if (!raw) return "#666";
	const rgb = resolveCssColor(raw);
	return rgb ? "rgba(" + rgb.join(",") + ",0.75)" : raw;
}
/**
 * 막대·도넛 조각의 테두리 색. 채움만으로는 요소 경계가 배경과 구분되지 않는다 - 실측 2026-09-10:
 * 라이트 152개 · 다크 47개 요소가 WCAG 1.4.11(비텍스트 3:1) 미달이었고(도넛 amber 1.51 · 막대 1.82~2.88),
 * 막대는 borderWidth 0, 도넛은 테두리색이 배경과 같아(대비 1.00) 채움이 유일한 단서였다.
 * 팔레트를 어둡게 바꾸면 계열끼리 구분이 되레 나빠지므로, 색은 두고 경계를 보이게 한다.
 * 값은 폼 컨트롤 경계와 같은 토큰(--color-control-line: 라이트 3.25 · 다크 3.34)을 쓴다.
 */
function chartElementEdgeColor(): string {
	let raw = "";
	try {
		raw = getComputedStyle(document.documentElement).getPropertyValue("--color-control-line").trim();
	} catch (e) {}
	if (!raw) return "#868fa1";
	const rgb = resolveCssColor(raw);
	return rgb ? "rgb(" + rgb.join(",") + ")" : raw;
}

/** 테두리를 얹을 차트 종류. 선 차트의 borderColor 는 선 자체 색이라 건드리면 안 된다. */
const EDGE_TYPES = ["bar", "doughnut", "pie", "polarArea"];

/**
 * 4px 보다 가는 막대는 테두리를 뺀다. 양쪽 1px 이 막대를 다 덮어 채움색이 사라졌다
 * (적립식 복리 100년: 폭 1.7px, 범례는 보라 · 빨강인데 막대는 모두 회색). 넓어지면 되살린다.
 */
const THIN_BAR_PX = 4;
const thinBarEdgePlugin = {
	id: "stockThinBarEdge",
	beforeDatasetsDraw(chart: any) {
		((chart.data && chart.data.datasets) || []).forEach((ds: any, i: number) => {
			const meta = chart.getDatasetMeta(i);
			if (!meta || meta.type !== "bar" || ds.keepEdge) return;
			for (const el of meta.data) {
				const thickness = el.horizontal ? el.height : el.width;
				const o = el.options;
				if (!o || !Number.isFinite(thickness)) continue;
				// 막대들이 함께 쓰는 옵션은 얼어 있어(Object.freeze) 고치지 않고 새로 끼운다.
				if (thickness < THIN_BAR_PX && o.borderWidth) {
					el.options = { ...o, borderWidth: 0, thinEdge: o.borderWidth };
				} else if (thickness >= THIN_BAR_PX && o.thinEdge) {
					el.options = { ...o, borderWidth: o.thinEdge, thinEdge: 0 };
				}
			}
		});
	},
};

/**
 * 값이 하나뿐인 선에는 점을 찍는다. 점 하나로는 선이 그어지지 않고 점은 가리킬 때만 보여(lineStyle), 하루짜리 기간(매달 1일의 "이번달",
 * 1월 1일의 "올해")에 차트가 빈칸이었다(2026-12-25).
 */
const LONE_POINT_RADIUS = 4;
const lonePointPlugin = {
	id: "stockLonePoint",
	beforeUpdate(chart: any) {
		for (const ds of chart?.data?.datasets || []) {
			if (!ds || !Array.isArray(ds.data) || (ds.pointRadius !== 0 && !ds.lonePoint)) continue;
			const known = ds.data.filter((v: any) => (v && typeof v === "object" ? v.y : v) != null).length;
			ds.lonePoint = known === 1;
			ds.pointRadius = ds.lonePoint ? LONE_POINT_RADIUS : 0;
		}
	},
};

function applyChartTheme(chartLib: any = (globalThis as any).Chart): string | null {
	if (!chartLib || !chartLib.defaults) return null;
	const c = chartTextColor();
	chartLib.defaults.color = c;
	// 공통 규칙의 가로 격자(yAxisStyle)는 이 값을 함수로 읽는다 - 아래 update 때 새 테마 색으로 다시 칠해진다.
	// 본문색을 rgb 로 못 풀었으면(#666 등) 알파를 못 붙이니 중립 회색으로 둔다 - 본문색 그대로면 격자가 글자만큼 진해진다.
	const grid = withAlpha(c, 0.12);
	chartGridLineColor = grid !== c ? grid : "rgba(128, 128, 128, 0.12)";
	const edge = chartElementEdgeColor();
	chartLib.defaults.datasets = chartLib.defaults.datasets || {};
	for (const type of EDGE_TYPES) {
		chartLib.defaults.datasets[type] = chartLib.defaults.datasets[type] || {};
		chartLib.defaults.datasets[type].borderColor = edge;
		chartLib.defaults.datasets[type].borderWidth = 1;
	}
	const instances: any[] = chartLib.instances ? Object.values(chartLib.instances) : [];
	// 살아 있는 차트는 defaults 만 바꿔서는 다시 칠해지지 않는다(실측: 테마 토글 뒤 scale.options.ticks.color 가 옛 값 유지) -
	// 눈금·축 제목·범례 자리에 직접 써 넣고 다시 그린다.
	for (const chart of instances) {
		try {
			chart.options.color = c;
			for (const scale of Object.values(chart.options.scales || {}) as any[]) {
				if (scale && scale.ticks) scale.ticks.color = c;
				if (scale && scale.title) scale.title.color = c;
			}
			const labels = chart.options.plugins && chart.options.plugins.legend && chart.options.plugins.legend.labels;
			if (labels) labels.color = c;
			// 이미 만들어진 차트는 defaults 를 안 다시 읽는다. 데이터셋에 직접 써 넣는다
			// (borderWidth 0 을 명시한 곳이 있어 falsy 면 1 로 올린다).
			for (const ds of (chart.data && chart.data.datasets) || []) {
				const type = ds.type || (chart.config && (chart.config.type || (chart.config._config && chart.config._config.type)));
				if (!EDGE_TYPES.includes(type)) continue;
				// 색이 곧 뜻인 막대(캔들 몸통 · 꼬리)는 건드리지 않는다 - 실측 2026-10-02: 테마를 바꾸면 봉 테두리가 회색 1px 로 덮여
				// 오름(빨강) · 내림(파랑)이 모두 회색으로 보였다.
				if (ds.keepEdge) continue;
				ds.borderColor = edge;
				if (!ds.borderWidth) ds.borderWidth = 1;
			}
			// "none" 으로 다시 그리면 막대들이 함께 쓰는 옵션(테두리색)이 갱신되지 않는다(Chart.js 의 direct 갱신은 shared options 를 건너뛴다) -
			// 실측 2026-10-02: 라이트 -> 다크 전환 뒤 막대 테두리가 라이트 회색(#868fa1) 그대로라 처음부터 다크로 연 화면(#5e6a84)과 달랐다.
			// 기본 갱신으로 옵션을 다시 풀되, 애니메이션은 잠시 꺼서 깜빡이지 않게 한다.
			// 원래 값은 사용자 옵션(config.options)에서 - chart.options 는 해석된 프록시라 그것을 되써 넣으면 겹겹이 쌓인다.
			// update 가 던져도 애니메이션이 꺼진 채 남지 않게 finally 로 되돌린다(2026-10-03 검토).
			const userOptions = chart.config && chart.config.options ? chart.config.options : chart.options;
			const animation = userOptions.animation;
			userOptions.animation = false;
			try {
				chart.update("default");
			} finally {
				userOptions.animation = animation;
			}
		} catch (e) {}
	}
	return c;
}
applyChartTheme();
applyChartAnimationDefaults();
applyChartLocaleDefault();
applyChartFontDefault();
// 본문 글꼴은 글자 묶음별 파일로 나뉘어 늦게 온다. 캔버스는 글꼴이 와도 스스로 다시 그리지 않아 한 번 그려 준다.
document.fonts?.addEventListener?.("loadingdone", () => {
	for (const chart of Object.values((globalThis as any).Chart?.instances || {}) as any[]) chart.draw();
});
try {
	(globalThis as any).Chart?.register?.(entryAnimationPlugin);
} catch (e) {}
try {
	(globalThis as any).Chart?.register?.(areaGradientPlugin);
	(globalThis as any).Chart?.register?.(thinBarEdgePlugin);
	(globalThis as any).Chart?.register?.(lonePointPlugin);
} catch (e) {}
// 차트 텍스트 대안 플러그인(common.ts 정의). 이 파일은 chart.umd 뒤에 로드되므로 여기서 한 번 등록하면 이후 만드는 차트 전부에 적용된다.
try {
	const summaryPlugin = (globalThis as any).__chartSummaryInternals?.chartSummaryPlugin;
	if (summaryPlugin && (globalThis as any).Chart?.register) (globalThis as any).Chart.register(summaryPlugin);
} catch (e) {}
try {
	(globalThis as any).Chart?.register?.(chartKeyboardPlugin);
} catch (e) {}
try {
	if (typeof MutationObserver !== "undefined" && document.documentElement) {
		new MutationObserver(() => applyChartTheme()).observe(document.documentElement, { attributes: true, attributeFilter: ["data-theme"] });
	}
} catch (e) {}
// 종이에는 라이트 팔레트를 쓴다(main.css 의 @media print 가 [data-theme="dark"] 의 --color-* 를 라이트 값으로 덮는다).
// 그런데 캔버스는 CSS 변수 교체에 반응하지 않는다 - 이미 칠해 둔 픽셀이라 그대로 찍힌다. 실측 2026-09-11(816px, print):
// 다크 테마로 인쇄하면 축·범례 글자가 rgb(240,240,240) 로 흰 종이 대비 1.14 였다(자산성장 1,053px · 배당 5,966px).
// 인쇄 직전에 다시 칠하면 라이트와 같은 rgb(24,24,24)·대비 17.76 이 된다. 끝나면 화면 색으로 되돌린다.
try {
	// 실측 2026-10-02(page.pdf 로 실제 인쇄): beforeprint 때는 아직 print 미디어가 아니다(matchMedia("print") false) - CSS 변수가
	// 다크 값 그대로라 위 방식으로 다시 칠해도 다크 글자색(#e6eaf2)이 흰 종이에 찍혔다(9-11 측정은 print 미디어를 먼저 켠 뒤라 통과했다).
	// 그래서 인쇄 동안만 사이트 테마를 라이트로 바꿔(인쇄 CSS 도 어차피 라이트 팔레트다) 그 색으로 칠하고, 끝나면 되돌린다.
	// PoE 화면(html.poe-theme)은 인게임 다크 고정이라 건드리지 않는다.
	let printRestoreTheme: string | null = null;
	if (typeof globalThis.addEventListener === "function") {
		globalThis.addEventListener("beforeprint", () => {
			const html = document.documentElement;
			if (html && html.getAttribute("data-theme") === "dark" && !(html.classList && html.classList.contains("poe-theme"))) {
				printRestoreTheme = "dark";
				html.setAttribute("data-theme", "light");
			}
			applyChartTheme();
		});
		globalThis.addEventListener("afterprint", () => {
			if (printRestoreTheme) {
				document.documentElement.setAttribute("data-theme", printRestoreTheme);
				printRestoreTheme = null;
			}
			applyChartTheme();
		});
	}
} catch (e) {}
(window as any).__chartThemeInternals = { resolveCssColor, chartTextColor, applyChartTheme , applyChartAnimationDefaults, applyChartLocaleDefault, CHART_ANIMATION_MS, areaGradientPlugin, thinBarEdgePlugin, lonePointPlugin };
// Attach to window so templates can use <script src="/js/stock-charts.js"></script>
(window as any).StockCharts = StockCharts;
