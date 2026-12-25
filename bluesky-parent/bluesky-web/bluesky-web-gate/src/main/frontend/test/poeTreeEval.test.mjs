// 트리 계산 결과의 증감 · 낡음 표시(poe/treeEval.ts, PoE1 · PoE2 공용)
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import test from "node:test";
import vm from "node:vm";

import { JTE_ROOT } from "./inlineTemplateScript.mjs";

/** 상자 하나만 있는 가짜 화면. */
function load() {
	const byId = new Map();
	const element = () => {
		const classes = new Set();
		return {
			classes, dataset: {}, children: [], textContent: "",
			classList: { contains: (c) => classes.has(c), toggle: (c, on) => (on ? classes.add(c) : classes.delete(c)) },
			appendChild(c) { this.children.push(c); },
			remove() { byId.delete(this.id); },
		};
	};
	const body = element();
	body.parentElement = { insertBefore: (el) => byId.set(el.id, el) };
	byId.set("xPanel", element());
	byId.set("xBody", body);
	const window = {};
	const document = { getElementById: (id) => byId.get(id) || null, createElement: element };
	vm.runInNewContext(readFileSync(join(JTE_ROOT, "../resources/static/js/poe/treeEval.js"), "utf8"), { window, document });
	const cell = (text, value) => Object.assign(element(), { textContent: text, dataset: value === undefined ? {} : { value } });
	return { view: window.poeTreeEval("x", true), byId, body, cell };
}

test("트리가 잰 때와 달라지면 낡음 표시, 되돌아오면 사라진다", () => {
	const { view, byId, body } = load();
	view.check("A");
	assert.equal(byId.has("xStale"), false, "잰 적이 없으면 표시하지 않는다");
	view.done("A", []);
	view.check("B");
	assert.ok(byId.has("xStale") && body.classes.has("opacity-50"));
	view.check("A");
	assert.ok(!byId.has("xStale") && !body.classes.has("opacity-50"));
});

test("다시 계산하면 값 옆에 증감이 붙는다 — 줄인 표기는 원래 값으로, 나머지는 보이는 값으로", () => {
	const { view, cell } = load();
	const run = (...cells) => { view.done("A", cells); return cells.map(([, c]) => c.children[0]?.textContent); };
	assert.deepEqual(run(["생명력", cell("1,130")], ["DPS", cell("1.20M", "1200000")], ["저항", cell("-60%")], ["속도", cell("+11%", "0.11")]), [undefined, undefined, undefined, undefined]);
	assert.deepEqual(run(["생명력", cell("1,100")], ["DPS", cell("1.25M", "1250000")], ["저항", cell("-55%")], ["속도", cell("+20%", "0.2")]), ["▼30", "▲+50,000", "▲+5", "▲+9"]);
	assert.deepEqual(run(["생명력", cell("1,100")], ["DPS", cell("1.25M", "1250000.01")], ["새 줄", cell("5 (x)")]), [undefined, undefined, undefined]);
});
