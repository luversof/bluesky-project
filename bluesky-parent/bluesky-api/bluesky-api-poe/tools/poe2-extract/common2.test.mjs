import assert from "node:assert/strict";
import test from "node:test";
import { skillNames, stripMarkup } from "./common2.mjs";

test("공격판 · 주문판 표식은 글자로, 한국어는 영어 쪽 종류를 따른다", () => {
	assert.deepEqual(skillNames("Catalysing Discharge (<<support_context_spell>>)", "촉진시키는 방출 (<<support_context_attack>>)"), { en: "Catalysing Discharge (Spell)", ko: "촉진시키는 방출 (주문)" });
	assert.deepEqual(skillNames("Fan the Flames (<<support_context_attack>>)", "불난 집 부채질 (<<support_context_attack>)"), { en: "Fan the Flames (Attack)", ko: "불난 집 부채질 (공격)" });
	assert.deepEqual(skillNames("Malignant Growth ([Matching|S])", "불길한 성장 ([Matching|공])"), { en: "Malignant Growth (Spell)", ko: "불길한 성장 (주문)" });
	assert.deepEqual(skillNames("Living Lightning", "살아 있는 번개"), { en: "Living Lightning", ko: "살아 있는 번개" });
	assert.deepEqual(skillNames(null, null), { en: null, ko: null });
	assert.equal(stripMarkup("(<<support_context_attack>>)로 표시되는 [Attack|공격]"), "(공격)로 표시되는 공격");
});
