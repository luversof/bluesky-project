import assert from "node:assert/strict";
import test from "node:test";
import { isDevText, showLinks } from "./statDescriptions.mjs";

test("게임 링크 표기를 보이는 글자로 바꾸고 개발 표식 · 여러 낱말 대괄호는 남긴다", () => {
	assert.equal(showLinks("[PlayerItemRarity|아이템 희귀도] +30%"), "아이템 희귀도 +30%");
	assert.equal(showLinks("15% chance to [Blind] Enemies"), "15% chance to Blind Enemies");
	assert.equal(showLinks("[DNT] [UNUSED] [Vial of Fate]"), "[DNT] [UNUSED] [Vial of Fate]");
	assert.deepEqual(showLinks({ id: 1, stats: ["[Poison|중독]"], none: null }), { id: 1, stats: ["중독"], none: null });
});

test("게임 원문의 깨진 링크도 글자만 남긴다", () => {
	assert.equal(showLinks("떨어지는 실낱이 [BlightThread역병 실낱]일 확률"), "떨어지는 실낱이 역병 실낱일 확률");
	assert.equal(showLinks("명중을 Block막아낼] 시 [Guard|방어 상승] 획득"), "명중을 막아낼 시 방어 상승 획득");
	assert.equal(showLinks("1초마다 [EnergyShield|에너지 보호막 400 재생"), "1초마다 에너지 보호막 400 재생");
});

test("개발용 글만 가려낸다", () => {
	for (const text of ["[DNT] Supports bla", "DNT-UNUSED Break Armour", "DNT Maximum 15 Mushrooms", "[DNT-UNUSED] x"]) assert.equal(isDevText(text), true, text);
	for (const text of ["Supports Skills", "", null, "DNTX 1"]) assert.equal(isDevText(text), false, String(text));
});
