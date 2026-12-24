// 툴팁 말풍선이 화면 밖으로 나가지 않게 좌/우 끝 맞춤을 고르는 규칙.
//
// 실측 2026-09-11(활동 화면 375px): 트리거가 [309,335] 인 "+N" 계좌 칩의 말풍선(176px)이 [234,410] 으로 놓여
// 35px 잘렸다. 숨어 있어도 레이아웃에 남아 문서가 411px 이 됐다(가로 스크롤 36px). 768px 에서도 [480,800] 이었다.
import assert from "node:assert/strict";
import test from "node:test";

const noop = () => {};
const stubEl = () => ({
	addEventListener: noop, removeEventListener: noop, setAttribute: noop, removeAttribute: noop,
	getAttribute: () => null, hasAttribute: () => false, querySelectorAll: () => [], querySelector: () => null,
	closest: () => null, matches: () => false, appendChild: noop, remove: noop,
	classList: { contains: () => false, add: noop, remove: noop, toggle: noop }, dataset: {}, style: {}, children: [],
});
const documentClicks = [];
globalThis.Element = class {};
globalThis.document = Object.assign(stubEl(), {
	documentElement: Object.assign(stubEl(), { lang: "ko-KR", clientWidth: 375 }), body: stubEl(), head: stubEl(), title: "t",
	getElementById: () => null, createElement: () => stubEl(), createTextNode: () => ({}), readyState: "complete",
	addEventListener: (type, fn) => type === "click" && documentClicks.push(fn),
});
globalThis.window = globalThis;
globalThis.MutationObserver = class { observe() {} disconnect() {} };
globalThis.location = { search: "", href: "https://x/stock", origin: "https://x", pathname: "/stock" };
globalThis.history = { replaceState: noop, pushState: noop };
globalThis.localStorage = { getItem: () => null, setItem: noop, removeItem: noop };
globalThis.sessionStorage = globalThis.localStorage;
globalThis.addEventListener = noop;
globalThis.matchMedia = () => ({ matches: false, addEventListener: noop, addListener: noop });
globalThis.requestAnimationFrame = (fn) => setTimeout(fn, 0);
globalThis.getComputedStyle = () => ({ width: "0px" });

await import("../../resources/static/js/common.js");
const mod = globalThis.__tooltipAlignInternals;

test("가운데로 들어가면 그대로 둔다", () => {
	// 화면 한가운데 트리거: [180,200], 말풍선 176 -> [102,278]
	assert.equal(mod.tooltipAlign(180, 200, 176, 375), "center");
});

test("오른쪽 가장자리 트리거는 오른쪽 끝 맞춤", () => {
	// 실측값: el[309,335] bubble 176 -> 가운데 맞춤이면 오른쪽이 410 (화면 375)
	assert.equal(mod.tooltipAlign(309, 335, 176, 375), "end");
	// 끝 맞춤 결과 [159,335] 는 화면 안
	assert.ok(335 - 176 >= 8);
});

test("왼쪽 가장자리 트리거는 왼쪽 끝 맞춤", () => {
	// 실측값: el[64,95] bubble 176 -> 가운데 맞춤이면 왼쪽이 -9
	assert.equal(mod.tooltipAlign(64, 95, 176, 414), "start");
});

test("넓은 화면에서도 오른쪽 끝 트리거는 끝 맞춤", () => {
	// 실측값: 768px 에서 el[626,653] bubble 320 -> [480,800]
	assert.equal(mod.tooltipAlign(626, 653, 320, 768), "end");
});

test("말풍선이 화면보다 넓으면 남는 공간이 큰 쪽에 붙인다", () => {
	// 트리거가 오른쪽에 있으면 왼쪽 공간이 넓다 -> end(왼쪽으로 펼침)
	assert.equal(mod.tooltipAlign(300, 320, 500, 375), "end");
	// 트리거가 왼쪽이면 반대
	assert.equal(mod.tooltipAlign(20, 40, 500, 375), "start");
});

test("폭을 못 재면 건드리지 않는다", () => {
	assert.equal(mod.tooltipAlign(309, 335, 0, 375), "center");
	assert.equal(mod.tooltipAlign(309, 335, 176, 0), "center");
});

// 실측 2026-10-21(대시보드 1280px): 고정 옆 메뉴가 [0,224] 를 덮는다. 화면 기준이면 트리거 [345,369] 의 말풍선 320 은
// 가운데 [197,517] 로 놓여 왼쪽 27px 이 메뉴에 가렸다. 본문 칸 [224,1280] 기준이면 시작점 맞춤 [345,665].
test("본문 칸이 표시돼 있으면 그 칸을 경계로 잰다", () => {
	const host = { getBoundingClientRect: () => ({ left: 224, right: 1280 }) };
	const el = { closest: (s) => (s === "[data-tooltip-bounds]" ? host : null) };
	const b = mod.tooltipBounds(el, 1280);
	assert.deepEqual(b, { left: 224, width: 1056 });
	assert.equal(mod.tooltipAlign(345, 369, 320, 1280), "center", "화면 기준이면 가운데(메뉴 밑으로 들어감)");
	assert.equal(mod.tooltipAlign(345 - b.left, 369 - b.left, 320, b.width), "start");
});

test("표시가 없거나 칸이 화면 밖이면 화면 전체", () => {
	assert.deepEqual(mod.tooltipBounds({ closest: () => null }, 375), { left: 0, width: 375 });
	const off = { getBoundingClientRect: () => ({ left: 400, right: 900 }) };
	assert.deepEqual(mod.tooltipBounds({ closest: () => off }, 375), { left: 0, width: 375 });
	// 칸이 화면보다 넓으면 화면과 겹치는 부분만
	const wide = { getBoundingClientRect: () => ({ left: -50, right: 2000 }) };
	assert.deepEqual(mod.tooltipBounds({ closest: () => wide }, 1280), { left: 0, width: 1280 });
});

// 요약 줄(overflow-x: clip, [173,778])의 첫 칸 ⓘ [241,257] 은 가운데 맞춤이면 말풍선 320 의 왼쪽이 줄 밖으로 잘렸다.
test("가로로 자르는 조상이 있으면 그 상자를 경계로 잰다", () => {
	const strip = { getBoundingClientRect: () => ({ left: 173, right: 778 }) };
	const el = { closest: () => null, parentElement: strip };
	const saved = globalThis.getComputedStyle;
	globalThis.getComputedStyle = (p) => ({ overflowX: p === strip ? "clip" : "visible" });
	try {
		const b = mod.tooltipBounds(el, 1110);
		assert.deepEqual(b, { left: 173, width: 605 });
		assert.equal(mod.tooltipAlign(241 - b.left, 257 - b.left, 320, b.width), "start");
	} finally {
		globalThis.getComputedStyle = saved;
	}
});

test("세로 변형과 마크업이 고른 끝 맞춤은 건너뛴다", () => {
	const el = (names) => ({ classList: { contains: (n) => names.includes(n) } });
	assert.equal(mod.tooltipAlignable(el(["tooltip", "tooltip-bottom"])), true);
	assert.equal(mod.tooltipAlignable(el(["tooltip", "tooltip-right"])), false);
	assert.equal(mod.tooltipAlignable(el(["tooltip", "tooltip-bottom-end"])), false);
	assert.equal(mod.tooltipAlignable(el(["tooltip", "tooltip-bottom-start"])), false);
});

// 사용자 보고 2026-11-21(시황 분석 일자별 적중): 가로 스크롤 표의 첫 줄에서 위로 펴는 근거 말풍선이 표 상자 위로 잘렸다.
test("위로 펼 자리가 없고 아래가 더 넓으면 아래로 뒤집는다", () => {
	// 표 상자 [100,600], 첫 줄 트리거 [140,160], 말풍선 높이 90 -> 위 40 < 98, 아래 440
	assert.equal(mod.tooltipFlipToBottom(140, 160, 90, 100, 600, false), true);
	// 둘째 줄부터는 위로 자리가 있어 그대로
	assert.equal(mod.tooltipFlipToBottom(260, 280, 90, 100, 600, false), false);
});

test("아래로 펴는 말풍선은 마지막 줄에서 위로 뒤집는다", () => {
	assert.equal(mod.tooltipFlipToBottom(560, 580, 90, 100, 600, true), false);
	assert.equal(mod.tooltipFlipToBottom(140, 160, 90, 100, 600, true), true);
});

test("양쪽 다 모자라면 넓은 쪽, 높이를 모르면 원래 방향", () => {
	assert.equal(mod.tooltipFlipToBottom(130, 150, 300, 100, 260, false), true);
	assert.equal(mod.tooltipFlipToBottom(140, 160, 0, 100, 600, false), false);
});

test("여러 툴팁은 모두 잰 뒤에 적용한다 - 하나마다 섞으면 배치를 개수만큼 다시 계산한다", () => {
	const log = [];
	const tooltip = (left) => {
		const classes = new Set();
		return Object.assign(stubEl(), {
			classList: {
				contains: (c) => classes.has(c), add: (c) => (log.push("쓰기"), classes.add(c)),
				remove: noop, toggle: noop,
			},
			dataset: {}, classes,
			querySelector() { return { parentElement: this, getBoundingClientRect: () => ({ width: 176, height: 40 }) }; },
			getBoundingClientRect: () => (log.push("재기"), { left, right: left + 26, width: 26, top: 300, bottom: 320 }),
		});
	};
	const [first, second] = [tooltip(309), tooltip(10)];
	assert.equal(mod.alignTooltips({ querySelectorAll: () => [first, second] }), 2);
	assert.deepEqual(log, ["재기", "재기", "쓰기", "쓰기"]);
	assert.ok(first.classes.has(mod.TOOLTIP_ALIGN_END) && second.classes.has(mod.TOOLTIP_ALIGN_START));
});

// 375px 의 가로 스크롤 표(폭 275): 오른쪽 끝에 반쯤 걸친 칸 [263,320] 의 말풍선이 표 상자에서 45px 잘렸다(2026-12-24).
test("트리거가 상자 가장자리에 걸치면 걸친 만큼 안쪽으로 민다", () => {
	assert.equal(mod.tooltipAlign(263, 320, 176, 275), "end");
	assert.equal(mod.tooltipShift("end", 263, 320, 275), 45);
	assert.equal(mod.tooltipAlign(-30, 20, 176, 275), "start");
	assert.equal(mod.tooltipShift("start", -30, 20, 275), 30);
	assert.equal(mod.tooltipShift("end", 200, 260, 275), 0);
	assert.equal(mod.tooltipShift("center", 100, 160, 275), 0);
});

// 2026-12-25 자산 성장: 숨은 탭의 툴팁은 폭을 못 재 맞춤이 빠졌고, 탭을 열면 마지막 열 말풍선이 페이지를 88px 옆으로 늘렸다.
test("탭을 누르면 새로 보인 툴팁을 다시 맞춘다", async () => {
	const classes = new Set();
	const tooltip = Object.assign(stubEl(), {
		classList: { contains: (c) => classes.has(c), add: (c) => classes.add(c), remove: noop, toggle: noop },
		querySelector() { return { parentElement: this, getBoundingClientRect: () => ({ width: 176, height: 40 }) }; },
		getBoundingClientRect: () => ({ left: 309, right: 335, width: 26, top: 300, bottom: 320 }),
	});
	globalThis.document.querySelectorAll = (selector) => (selector === ".tooltip" ? [tooltip] : []);
	const target = Object.assign(Object.create(globalThis.Element.prototype), stubEl());
	const click = async (closest) => {
		target.closest = closest;
		documentClicks.forEach((fn) => fn({ target, preventDefault: noop }));
		await new Promise((done) => setTimeout(done, 5));
	};
	await click(() => null);
	assert.equal(classes.size, 0, "아무 데나 누르면 다시 재지 않는다");
	await click((selector) => (selector.includes('[role="tab"]') && selector.includes("summary") ? target : null));
	assert.ok(classes.has(mod.TOOLTIP_ALIGN_END));
});
