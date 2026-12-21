import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const source = readFileSync(new URL("../src/common.ts", import.meta.url), "utf8").replace(/\r\n/g, "\n");
const body = /function rowGroupSpans\([\s\S]*?\}\[\] \{\n([\s\S]*?)\n\}/.exec(source)[1].replace(/const groups: [^=]*=/, "const groups =");
const spans = new Function("rows", "show", body);
const rows = [0, 1].flatMap(() => [
	{ start: true, detail: true }, { start: false, detail: true }, { start: false, detail: true },
	{ start: false, detail: false }, { start: false, detail: false }, { start: false, detail: false },
]);

test("모두 보이면 이름 칸은 첫 줄에서 여섯 줄을 덮는다", () => {
	assert.deepEqual(spans(rows, true), [{ start: 0, first: 0, span: 6 }, { start: 6, first: 6, span: 6 }]);
});

test("자세한 줄을 숨기면 이름 칸이 남은 첫 줄로 옮겨 간다", () => {
	assert.deepEqual(spans(rows, false), [{ start: 0, first: 3, span: 3 }, { start: 6, first: 9, span: 3 }]);
});
