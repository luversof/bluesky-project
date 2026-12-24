// 기간을 바꾼 뒤의 뒤로 · 앞으로: 주소만 바뀌고 화면은 그대로 남지 않게 다시 불러야 한다.
//
// 실측 2026-12-24(매매 내역): 전체 -> 올해 -> 배당 내역 -> 뒤로 -> 뒤로 하면 주소는 전체인데 화면은 올해였다.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";

const noop = () => {};
const stubEl = () => ({
	addEventListener: noop, removeEventListener: noop, setAttribute: noop, removeAttribute: noop,
	getAttribute: () => null, hasAttribute: () => false, querySelectorAll: () => [], querySelector: () => null,
	closest: () => null, matches: () => false, appendChild: noop, remove: noop,
	classList: { contains: () => false, add: noop, remove: noop, toggle: noop }, dataset: {}, style: {}, children: [],
});
globalThis.document = Object.assign(stubEl(), {
	documentElement: Object.assign(stubEl(), { lang: "ko-KR" }), body: stubEl(), head: stubEl(), title: "t",
	getElementById: () => null, createElement: () => stubEl(), createTextNode: () => ({}), readyState: "complete",
	addEventListener: noop,
});
globalThis.window = globalThis;
globalThis.MutationObserver = class { observe() {} disconnect() {} };
globalThis.localStorage = { getItem: () => null, setItem: noop, removeItem: noop };
globalThis.sessionStorage = globalThis.localStorage;
globalThis.matchMedia = () => ({ matches: false, addEventListener: noop, addListener: noop });
globalThis.requestAnimationFrame = (fn) => setTimeout(fn, 0);

const source = readFileSync(new URL("../../resources/static/js/common.js", import.meta.url), "utf8");
// 문서 하나를 새로 연다: entryState 는 연 칸의 상태, 돌려주는 함수는 poppedState 칸으로 옮겼을 때 다시 부르는지.
function openPage(entryState) {
	let reloads = 0;
	const pops = [];
	globalThis.location = { search: "", href: "https://x/stock/trade", origin: "https://x", pathname: "/stock/trade", reload: () => reloads++ };
	globalThis.history = { state: entryState, replaceState: noop, pushState: noop };
	globalThis.addEventListener = (type, fn) => type === "popstate" && pops.push(fn);
	// import 는 두 번째부터 캐시를 써서 문서를 새로 연 것이 되지 않는다.
	(0, eval)(source);
	return (poppedState) => {
		pops.forEach((fn) => fn({ state: poppedState }));
		return reloads > 0;
	};
}

test("기간을 바꾼 칸에서 다시 열린 문서는 뒤로 갈 때 다시 부른다", () => {
	const pop = openPage({ gateSyncUrl: true });
	assert.equal(pop(null), true);
});

test("들어올 때 칸에서 다시 열린 문서는 앞으로 갈 때 다시 부른다", () => {
	const pop = openPage(null);
	assert.equal(pop({ gateSyncUrl: true }), true);
});

test("기간을 바꾼 적이 없으면 다시 부르지 않는다", () => {
	const pop = openPage(null);
	assert.equal(pop(null), false);
});
