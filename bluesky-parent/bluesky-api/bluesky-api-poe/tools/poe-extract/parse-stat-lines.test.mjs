import assert from "node:assert/strict";
import test from "node:test";
import { koreanVariant, render } from "./parse-stat-lines.mjs";

test("자리마다 다른 숫자를 넣고 마크업 · 줄바꿈을 푼다", () => {
	assert.equal(render("{0}% increased Damage per {1} [Str|Strength]\\nwhile moving"), "7001% increased Damage per 7102 Strength while moving");
	assert.equal(render("힘 {1}당 피해 {0:+d}% 증가"), "힘 7102당 피해 +7001% 증가");
});

test("변형 수가 다르면 조건이 같은 한국어를 고른다", () => {
	const block = { variants: { English: [{ conditions: ["1"], text: "a" }, { conditions: ["#"], text: "b" }], Korean: [{ conditions: ["#"], text: "나" }] } };
	assert.equal(koreanVariant(block, 0), undefined);
	assert.equal(koreanVariant(block, 1).text, "나");
});
