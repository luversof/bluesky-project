// 시뮬 폼의 고르기 칸(poe/multiSelect.ts) — 목록이 열린 채 Enter 를 누르면 폼이 제출돼 고르지도 않은 계산이 시작됐고 Escape 로 안 닫혔다.
import assert from "node:assert/strict";
import test from "node:test";

const noop = () => {};
globalThis.document = { readyState: "complete", documentElement: { lang: "ko" }, addEventListener: noop, querySelectorAll: () => [], querySelector: () => null };
globalThis.location = { search: "" };
await import("../../resources/static/js/poe/multiSelect.js");
const { panelKey, matchRank } = globalThis.__poeMultiSelectInternals;

test("목록이 열려 있으면 Escape 는 닫고, Enter 는 폼을 보내지 않는다", () => {
	assert.equal(panelKey("Escape", true, ""), "close");
	assert.equal(panelKey("Enter", true, "화염"), "pick");
	assert.equal(panelKey("Enter", true, "  "), "stay");
});

test("닫혀 있으면 아래 화살표만 목록을 열고 나머지는 그대로 둔다", () => {
	assert.equal(panelKey("ArrowDown", false, ""), "down");
	assert.equal(panelKey("Enter", false, ""), null);
	assert.equal(panelKey("Escape", false, ""), null);
	assert.equal(panelKey("a", true, "a"), null);
});

test("이름이 같은 것, 검색어로 시작하는 것 순으로 앞에 온다", () => {
	const rank = (ko, en) => matchRank(ko + "\n" + en, "칼날폭풍");
	assert.equal(rank("칼날폭풍", "bladevortex"), 0);
	assert.equal(rank("칼날폭풍의눈", "eye"), 1);
	assert.equal(rank("불확실성의칼날폭풍", "bladevortexofuncertainty"), 2);
	assert.equal(matchRank("화염구\nfireball", "fireball"), 0);
	assert.equal(matchRank("화염구\nfireball", ""), 0);
});
