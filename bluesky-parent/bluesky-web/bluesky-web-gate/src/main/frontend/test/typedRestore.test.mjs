// 저장이 실패해 다시 그린 화면(응답 400 이상)에 적던 값을 되돌린다(2026-12-25).
// 빌드 산출물(common.js)을 최소 DOM 스텁으로 띄우고, 다시 돌려 "다음 화면"을 흉내 낸다.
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
const store = new Map();
let submits = [];
let forms = [];
let status = 200;
globalThis.Element = class Element {};
globalThis.HTMLSelectElement = class {};
globalThis.document = Object.assign(stubEl(), {
	documentElement: Object.assign(stubEl(), { lang: "ko-KR" }), body: stubEl(), head: stubEl(), title: "t",
	getElementById: () => null, createElement: () => stubEl(), createTextNode: () => ({}), readyState: "complete",
	activeElement: null,
});
document.addEventListener = (type, fn, capture) => { if (type === "submit" && !capture) submits.push(fn); };
document.querySelectorAll = (css) => (css === "form" ? forms : []);
globalThis.window = globalThis;
globalThis.MutationObserver = class { observe() {} disconnect() {} };
globalThis.location = { search: "", href: "https://x/b/settings/plan", origin: "https://x", pathname: "/b/settings/plan" };
globalThis.history = { replaceState: noop, pushState: noop };
globalThis.localStorage = { getItem: () => null, setItem: noop, removeItem: noop };
globalThis.sessionStorage = { getItem: (k) => store.get(k) ?? null, setItem: (k, v) => store.set(k, v), removeItem: (k) => store.delete(k) };
globalThis.addEventListener = noop;
globalThis.matchMedia = () => ({ matches: false, addEventListener: noop, addListener: noop });
globalThis.requestAnimationFrame = (fn) => setTimeout(fn, 0);
performance.getEntriesByType = () => [{ responseStatus: status }];

const source = readFileSync(new URL("../../resources/static/js/common.js", import.meta.url), "utf8");
function open(path, responseStatus, shown) {
	submits = [];
	forms = shown;
	status = responseStatus;
	location.pathname = path;
	location.href = `https://x${path}`;
	new Function(source)();
}
const field = (name, value, type = "text") => ({ name, value, type, dispatchEvent: noop });
const form = (action, elements) => ({
	dataset: {}, elements,
	getAttribute: (name) => ({ method: "post", action })[name] ?? null,
	hasAttribute: () => false, closest: () => null, matches: () => false, querySelectorAll: () => [], querySelector: () => null,
});
function send(target) {
	for (const fn of submits) fn({ target, submitter: null, defaultPrevented: false, preventDefault: noop });
}
const budget = (a, b, row = "1") => form("/b/budgets", [field("row", row, "hidden"), field("a", a), field("b", b), field("pw", "", "password")]);

test("실패한 화면에는 적던 값이 돌아온다. 숨은 칸이 다른 폼에는 넣지 않는다", () => {
	const typed = budget("100", "200");
	typed.elements[3].value = "secret";
	open("/b/settings/plan", 200, [typed]);
	send(typed);
	assert.ok(!store.get("formTyped").includes("secret"), "비밀번호는 적어 두지 않는다");
	const other = budget("1", "2", "2");
	const same = budget("1", "2");
	open("/b/budgets", 400, [other, same]);
	assert.deepEqual(same.elements.slice(1, 3).map((f) => f.value), ["100", "200"]);
	assert.deepEqual(other.elements.slice(1, 3).map((f) => f.value), ["1", "2"]);
	assert.equal(store.has("formTyped"), false);
});

test("저장된 화면에는 넣지 않고 적어 둔 값을 지운다", () => {
	const typed = budget("100", "200");
	open("/b/settings/plan", 200, [typed]);
	send(typed);
	const saved = budget("1", "2");
	open("/b/budgets", 200, [saved]);
	assert.equal(saved.elements[1].value, "1");
	assert.equal(store.has("formTyped"), false);
});
