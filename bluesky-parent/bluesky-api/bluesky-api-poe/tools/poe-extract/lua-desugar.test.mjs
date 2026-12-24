import assert from "node:assert/strict";
import test from "node:test";
import { desugarConst, desugarLambda, desugarSafeNav, outsideStrings } from "./lua-desugar.mjs";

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

test("상수 선언을 local 로 풀고 const 라는 이름 · 문자열 · 주석은 그대로 둔다", () => {
	assert.equal(desugarConst('	const inc, more = mods("const x = 1") -- const y = 2'), '	local inc, more = mods("const x = 1") -- const y = 2');
	assert.equal(desugarConst("if a then const b = 1 end"), "if a then local b = 1 end");
	for (const same of ["const = 1", "t.const = 1", "constant x = 1", "return const"]) assert.equal(desugarConst(same), same);
});

test("짧은 함수는 문자열 · 괄호 · 주석을 넘지 않고 푼다", () => {
	const cases = {
		'xLabel = |v| -> string.format("Hit: %d", v),': 'xLabel = function(v) return string.format("Hit: %d", v) end,',
		"t = { __index = |_, key| -> a[key] or b[key] }": "t = { __index = function(_, key) return a[key] or b[key] end }",
		"f = || -> x -- |y| -> z": "f = function() return x end -- |y| -> z",
		"g = |a| -> |b| -> a + b": "g = function(a) return function(b) return a + b end end",
		'gsub("|x| -> y", z)': 'gsub("|x| -> y", z)',
	};
	for (const [from, to] of Object.entries(cases)) assert.equal(desugarLambda(from), to);
});
