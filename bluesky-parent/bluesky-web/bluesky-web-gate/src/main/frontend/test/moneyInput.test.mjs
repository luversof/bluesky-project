// 금액 입력 칸(_components/ui/moneyInput): 쉼표 찍기와 입력 중 커서 자리. 빌드 산출물(common.js)을 최소 DOM 스텁으로 띄운다.
import assert from "node:assert/strict";
import test from "node:test";

const noop = () => {};
const stubEl = () => ({
	addEventListener: noop, removeEventListener: noop, setAttribute: noop, removeAttribute: noop,
	getAttribute: () => null, hasAttribute: () => false, querySelectorAll: () => [], querySelector: () => null,
	closest: () => null, matches: () => false, appendChild: noop, remove: noop,
	classList: { contains: () => false, add: noop, remove: noop, toggle: noop }, dataset: {}, style: {}, children: [],
	validationMessage: "",
});
const inputHandlers = [];
globalThis.document = Object.assign(stubEl(), {
	documentElement: Object.assign(stubEl(), { lang: "ko-KR" }), body: stubEl(), head: stubEl(), title: "t",
	getElementById: () => null, createElement: () => stubEl(), createTextNode: () => ({}), readyState: "complete",
	addEventListener: (type, fn, capture) => { if (type === "input" && capture === true) inputHandlers.push(fn); },
});
globalThis.window = globalThis;
globalThis.Element = class Element {};
globalThis.MutationObserver = class { observe() {} disconnect() {} };
globalThis.location = { search: "", href: "https://x/stock", origin: "https://x", pathname: "/stock" };
globalThis.history = { replaceState: noop, pushState: noop };
globalThis.localStorage = { getItem: () => null, setItem: noop, removeItem: noop };
globalThis.sessionStorage = globalThis.localStorage;
globalThis.addEventListener = noop;
globalThis.matchMedia = () => ({ matches: false, addEventListener: noop, addListener: noop });
globalThis.requestAnimationFrame = (fn) => setTimeout(fn, 0);

await import("../../resources/static/js/common.js");
const { moneyText, moneyNumber } = globalThis;

/** "12|34" 의 | 가 커서다. 입력 뒤 칸의 모양을 같은 표기로 돌려준다. */
function type(marked, { inputType = "insertText", dataset = {} } = {}) {
	const caret = marked.indexOf("|");
	const input = Object.assign(stubEl(), {
		value: marked.replace("|", ""), selectionEnd: caret, dataset: { moneyInput: "integer", min: "0", ...dataset },
		setSelectionRange(start) { this.selectionEnd = start; }, setCustomValidity: noop,
	});
	document.activeElement = input;
	inputHandlers.forEach((fn) => fn({ target: input, inputType }));
	return input.value.slice(0, input.selectionEnd) + "|" + input.value.slice(input.selectionEnd);
}

test("세 자리마다 쉼표를 찍는다", () => {
	assert.equal(moneyText(1234567), "1,234,567");
	assert.equal(moneyText("999"), "999");
	assert.equal(moneyText(0), "0");
	assert.equal(moneyText(""), "");
	assert.equal(moneyText(null), "");
	assert.equal(moneyText("007"), "7");
	assert.equal(moneyText("₩1,234원"), "1,234");
});

test("소수와 음수", () => {
	assert.equal(moneyText("1234.5678", true), "1,234.5678");
	assert.equal(moneyText("1234.", true), "1,234.", "소수를 적는 중");
	assert.equal(moneyText("1234.56"), "1,234", "정수 칸은 점 뒤를 버린다");
	assert.equal(moneyText("-1234"), "-1,234");
	assert.equal(moneyText("-1234", false, false), "1,234");
});

test("쉼표 있는 글자를 숫자로 읽는다", () => {
	assert.equal(moneyNumber("1,234,567.5"), 1234567.5);
});

test("입력하는 동안 커서가 같은 숫자 사이에 있다", () => {
	assert.equal(type("1234|"), "1,234|");
	assert.equal(type("1,2345|"), "12,345|");
	assert.equal(type("91|,234"), "91|,234");
	assert.equal(type("1,9|234"), "19|,234");
	assert.equal(type("12|,34"), "1,2|34");
});

test("쉼표를 지워도 커서가 갇히지 않는다", () => {
	assert.equal(type("1|234", { inputType: "deleteContentBackward" }), "1|,234");
	assert.equal(type("1|234", { inputType: "deleteContentForward" }), "1,|234");
});

test("소수 · 음수는 칸 설정을 따른다", () => {
	assert.equal(type("-1234.5|", { dataset: { moneyInput: "decimal", min: undefined } }), "-1,234.5|");
	assert.equal(type("-1234|"), "1,234|");
});
