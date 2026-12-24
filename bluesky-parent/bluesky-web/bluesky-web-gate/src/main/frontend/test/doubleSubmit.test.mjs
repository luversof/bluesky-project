// 저장 폼을 보내는 동안 다시 누르면 막는다(2026-12-25 - 같은 내역이 두 건 들어갔다).
// 빌드 산출물(common.js)을 최소 DOM 스텁으로 띄운다(confirmDirty.test.mjs 와 같은 방식).
import assert from "node:assert/strict";
import test from "node:test";

const noop = () => {};
const stubEl = () => ({
	addEventListener: noop, removeEventListener: noop, setAttribute: noop, removeAttribute: noop,
	getAttribute: () => null, hasAttribute: () => false, querySelectorAll: () => [], querySelector: () => null,
	closest: () => null, matches: () => false, appendChild: noop, remove: noop,
	classList: { contains: () => false, add: noop, remove: noop, toggle: noop }, dataset: {}, style: {}, children: [],
});
globalThis.Element = class Element {};
globalThis.document = Object.assign(stubEl(), {
	documentElement: Object.assign(stubEl(), { lang: "ko-KR" }), body: stubEl(), head: stubEl(), title: "t",
	getElementById: () => null, createElement: () => stubEl(), createTextNode: () => ({}), readyState: "complete",
	activeElement: null,
});
const submits = [];
const pageshow = [];
let marked = [];
document.addEventListener = (type, fn, capture) => { if (type === "submit" && !capture) submits.push(fn); };
document.querySelectorAll = (css) => (css === "form[data-submitting]" ? marked : []);
globalThis.window = globalThis;
globalThis.MutationObserver = class { observe() {} disconnect() {} };
globalThis.location = { search: "", href: "https://x/poe2/craft", origin: "https://x", pathname: "/poe2/craft" };
globalThis.history = { replaceState: noop, pushState: noop };
globalThis.localStorage = { getItem: () => null, setItem: noop, removeItem: noop };
globalThis.sessionStorage = globalThis.localStorage;
globalThis.addEventListener = (type, fn) => { if (type === "pageshow") pageshow.push(fn); };
globalThis.matchMedia = () => ({ matches: false, addEventListener: noop, addListener: noop });
globalThis.requestAnimationFrame = (fn) => setTimeout(fn, 0);

await import("../../resources/static/js/common.js");

const form = (attrs) => ({
	dataset: {},
	getAttribute: (name) => attrs[name] ?? null,
	hasAttribute: (name) => name in attrs,
	closest: () => null,
	matches: () => false,
	querySelectorAll: () => [],
	querySelector: () => null,
});
/** 보내기를 흉내 낸다. 막혔으면 true. */
function blocked(target, prevented = false) {
	const event = {
		target,
		defaultPrevented: prevented,
		preventDefault() {
			this.defaultPrevented = true;
		},
	};
	for (const fn of submits) fn(event);
	return event.defaultPrevented;
}

test("저장 폼은 한 번만 보낸다", () => {
	const save = form({ method: "post" });
	assert.equal(blocked(save), false);
	assert.equal(blocked(save), true);
	assert.equal(blocked(form({ method: "post" })), false, "다른 폼은 막지 않는다");
});

test("확인 창에서 취소했으면 다시 보낼 수 있다", () => {
	const remove = form({ method: "post" });
	blocked(remove, true);
	assert.equal(blocked(remove), false);
});

test("검색(GET)과 htmx 폼은 막지 않는다", () => {
	for (const free of [form({ method: "get" }), form({}), form({ method: "post", "hx-post": "/x" })]) {
		assert.equal(blocked(free), false);
		assert.equal(blocked(free), false);
	}
});

test("뒤로 가기로 되살아난 화면에서는 다시 보낼 수 있다", () => {
	const save = form({ method: "post" });
	blocked(save);
	marked = [save];
	for (const fn of pageshow) fn({ persisted: true });
	assert.equal(blocked(save), false);
});
