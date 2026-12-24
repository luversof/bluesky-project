import assert from "node:assert/strict";
import test from "node:test";
import { showLinks } from "./statDescriptions.mjs";

test("게임 링크 표기를 보이는 글자로 바꾸고 개발 표식 · 여러 낱말 대괄호는 남긴다", () => {
	assert.equal(showLinks("[PlayerItemRarity|아이템 희귀도] +30%"), "아이템 희귀도 +30%");
	assert.equal(showLinks("15% chance to [Blind] Enemies"), "15% chance to Blind Enemies");
	assert.equal(showLinks("[DNT] [UNUSED] [Vial of Fate]"), "[DNT] [UNUSED] [Vial of Fate]");
	assert.deepEqual(showLinks({ id: 1, stats: ["[Poison|중독]"], none: null }), { id: 1, stats: ["중독"], none: null });
});
