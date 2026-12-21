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
