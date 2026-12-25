import assert from "node:assert/strict";
import test from "node:test";
import { skillNames, stripMarkup } from "./common2.mjs";
import { keepImages } from "./paths.mjs";

test("공격판 · 주문판 표식은 글자로, 한국어는 영어 쪽 종류를 따른다", () => {
	assert.deepEqual(skillNames("Catalysing Discharge (<<support_context_spell>>)", "촉진시키는 방출 (<<support_context_attack>>)"), { en: "Catalysing Discharge (Spell)", ko: "촉진시키는 방출 (주문)" });
	assert.deepEqual(skillNames("Fan the Flames (<<support_context_attack>>)", "불난 집 부채질 (<<support_context_attack>)"), { en: "Fan the Flames (Attack)", ko: "불난 집 부채질 (공격)" });
	assert.deepEqual(skillNames("Malignant Growth ([Matching|S])", "불길한 성장 ([Matching|공])"), { en: "Malignant Growth (Spell)", ko: "불길한 성장 (주문)" });
	assert.deepEqual(skillNames("Living Lightning", "살아 있는 번개"), { en: "Living Lightning", ko: "살아 있는 번개" });
	assert.deepEqual(skillNames(null, null), { en: null, ko: null });
	assert.equal(stripMarkup("(<<support_context_attack>>)로 표시되는 [Attack|공격]"), "(공격)로 표시되는 공격");
});

test("새로 만든 목록은 그림 단계 전까지 옛 그림 이름을 이어 쓴다", () => {
	const data = { items: [{ slug: "a" }, { slug: "b", image: "new.png" }, { slug: "c" }] };
	keepImages(data, { items: [{ slug: "a", image: "a.png" }, { slug: "b", image: "b.png" }] });
	assert.deepEqual(data.items.map((x) => x.image), ["a.png", "new.png", undefined]);
	keepImages({ mods: {} }, null);
});

test("이름 틀의 빈자리와 글꼴 표시를 화면에 남기지 않는다", () => {
	assert.deepEqual(skillNames("Command: {0} ", "명령: {0}"), { en: "Command", ko: "명령" });
	assert.equal(stripMarkup("귀한 <i>{세케마}여."), "귀한 세케마여.");
});
