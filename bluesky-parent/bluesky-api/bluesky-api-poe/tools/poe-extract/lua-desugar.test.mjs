import assert from "node:assert/strict";
import test from "node:test";
import { desugarSafeNav, outsideStrings } from "./lua-desugar.mjs";

test("안전 탐색을 nil 보호가 있는 표준 Lua 로 푼다", () => {
	const cases = {
		"x = a.b?.c.d": "x = (a.b and a.b.c.d)",
		"t = SkillType?.[map[k]]": "t = (SkillType and SkillType[map[k]])",
		"if nodes[id]?.alloc then": "if (nodes[id] and nodes[id].alloc) then",
		"#(byName[bases[id]?.name] or {})": "#(byName[(bases[id] and bases[id].name)] or {})",
		"(a or b)?.:lower()": "(a or b):lower()",
		"f(x)?.[1]": "f(x)[1]",
	};
	for (const [from, to] of Object.entries(cases)) assert.equal(outsideStrings(from, desugarSafeNav), to);
});

test("문자열과 주석은 건드리지 않는다", () => {
	const line = `s:match("a?.b") -- a?.b`;
	assert.equal(outsideStrings(line, desugarSafeNav), line);
});
