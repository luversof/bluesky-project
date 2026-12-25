import test from "node:test";
import assert from "node:assert/strict";
import { consensusTree, growTree, parseBuild } from "./archetype-consensus2.mjs";

const graph = (...edges) => {
	const adj = new Map();
	const link = (a, b) => (adj.get(a) || adj.set(a, new Set()).get(a)).add(b);
	edges.forEach(([a, b]) => { link(a, b); link(b, a); });
	return adj;
};
const all = () => true;

test("이어지지 않아도 되는 노드는 그것만 찍고 거기서 뻗지 않는다", () => {
	const adj = graph([1, 2], [10, 11]);
	const freq = { 2: 1, 10: 1, 11: 1 };
	assert.deepEqual(growTree(adj, [1], freq, 5, all, 0.25, new Set([10])).sort((a, b) => a - b), [2, 10]);
});

test("옛 트리 빌드는 그 판의 길로 이어짐을 본다 — 새 트리에서는 새 길을 채워 잇는다", () => {
	const tree = { treeVersion: "1_0", classes: [{ name: "Monk", startNodeId: 1 }, { name: "Druid", startNodeId: 9 }], nodes: { 1: { kind: "classStart" }, 2: {}, 3: {}, 9: { kind: "classStart" } } };
	const old = graph([1, 3]), now = graph([1, 2], [2, 3], [9, 3]);
	const build = { treeVersion: "0_5", ascendancy: "", main: [3], set1: [], set2: [], asc: [] };
	const agg = { n: 2, className: "Monk", nodes: { 3: 2 }, set1: {}, set2: {}, ascNodes: {}, attrs: {}, points: { main: 2, set1: 0, set2: 0, asc: 0 } };
	const grown = consensusTree(agg, [build, build], tree, now, (v) => (v === "0_5" ? old : now));
	assert.equal(grown.loose, 0);
	assert.deepEqual(grown.nodes, [2, 3]);
	const alt = { ...build, altStarts: ["Druid"] };
	assert.deepEqual(consensusTree(agg, [alt, alt], tree, now, () => now).nodes, [3], "주얼이 연 다른 직업 시작점에서 바로 찍는다");
});

test("다른 직업 시작점 주얼을 지금 직업 이름으로 읽고, 포인트가 아닌 번호는 뺀다", () => {
	const b = parseBuild(`<Build className="Mercenary"/><Spec treeVersion="0_5" nodes="1,2,3"/>Can Allocate Passive Skills from the Shadow&apos;s starting point`, new Set(), [], new Set([2]));
	assert.deepEqual([b.altStarts, b.main, b.treeVersion], [["Monk"], [1, 3], "0_5"]);
});

test("이름이 바뀐 젬은 지금 이름으로 센다", () => {
	const gems = new Map([["SupportGemNova", "Nova Projectiles"], ["SummonBeast", "Companion"]]);
	const gem = (name, id) => `<Gem nameSpec="${name}" gemId="${id}"/>`;
	const b = parseBuild(`<Build mainSocketGroup="1"/><Skill>${gem("Nova Projectiles I", "SupportGemNova")}${gem("Gone Support", "SupportGemGone")}</Skill><Skill>${gem("Companion: Quill Crab", "SummonBeast")}</Skill>`, new Set(), [], new Set(), gems);
	assert.deepEqual([b.supports, b.others], [["Nova Projectiles", "Gone Support"], ["Companion: Quill Crab"]]);
});
