import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

// 표 제목 아래로 열 이름을 옮기는 셈(common.ts theadShift). 원본에서 함수만 떠서 돌린다.
const source = readFileSync(new URL("../src/common.ts", import.meta.url), "utf8");
const body = /function theadShift\([^)]*\): number \{([\s\S]*?)\n\}/.exec(source);
const theadShift = new Function("stuck", "boxTop", "boxHeight", "headHeight", body[1]);

test("표가 붙는 자리 아래에 있으면 옮기지 않는다", () => {
	assert.equal(theadShift(150, 400, 1000, 40), 0);
});

test("지나간 만큼 내려 붙는 자리에 둔다", () => {
	assert.equal(theadShift(150, -100, 1000, 40), 250);
});

test("표가 끝나면 표 밖으로 나가지 않는다", () => {
	assert.equal(theadShift(150, -2000, 1000, 40), 960);
});

const modeBody = /function stickyTableMode\([\s\S]*?\}\): "none" \| "fit" \| "shift" \{([\s\S]*?)\n\}/.exec(source);
const mode = (over) =>
	new Function("t", modeBody[1])({ height: 900, viewport: 800, scrolls: false, clipped: false, headRows: 1, overflows: false, ...over });

test("긴 표는 붙이고, 짧은 표와 제 상자에서 구르는 표는 두고 본다", () => {
	assert.equal(mode({}), "fit");
	assert.equal(mode({ height: 200 }), "none");
	assert.equal(mode({ scrolls: true }), "none");
});

test("sticky 가 갇히는 표는 스크립트가 옮긴다", () => {
	assert.equal(mode({ overflows: true }), "shift", "가로로 넘친다");
	assert.equal(mode({ clipped: true }), "shift", "바깥 상자가 가둔다");
	assert.equal(mode({ headRows: 2 }), "shift", "두 줄 머리는 같은 자리에 겹친다");
});
