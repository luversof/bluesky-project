import assert from "node:assert/strict";
import { test } from "node:test";
import { fillFromMembers, remeasure, representative } from "./start-builds.mjs";

const member = (name, dps, ehp) => ({ name, level: 98, dps, ehp, life: 1000, es: 0, code: `code-${name}` });

test("중앙값에 가장 가까운 사람을 대표로 고른다", () => {
	const { rep, medianDps } = representative([member("약함", 10, 100), member("가운데", 100, 1000), member("셈", 9000, 5000)]);
	assert.equal(rep.name, "가운데");
	assert.equal(medianDps, 100);
});

test("출발점이 빈 아키타입만 저장된 실빌드로 채운다", () => {
	const archetypes = [
		{ ascendancy: "A", mainSkill: "Spark", sample: 5, lean: "dps" },
		{ ascendancy: "B", mainSkill: "Arc", sample: 3, lean: "ehp" },
		{ ascendancy: "C", mainSkill: "Orb", sample: 2, lean: "ehp" },
	];
	const starts = { "B|Arc": { code: "이미 있음" } };
	const members = { league: "l", archetypes: { "A|Spark": [member("x", 5, 5)], "B|Arc": [member("y", 5, 5)] } };

	assert.equal(fillFromMembers(starts, members, archetypes), 1);
	assert.equal(starts["A|Spark"].code, "code-x");
	assert.equal(starts["A|Spark"].snapshot, null, "조회가 되면 새로 재도록 스냅샷을 비운다");
	assert.equal(starts["B|Arc"].code, "이미 있음");
	assert.equal(starts["C|Orb"], undefined);
});

const viable = (m) => m.dps > 0 && m.ehp >= 3000;
const again = (over) => ({
	starts: { "A|Spark": { snapshot: "s1", dps: 1 } },
	members: { league: "l", archetypes: { "A|Spark": [member("x", 5, 5), member("y", 6, 6), member("z", 7, 7)] } },
	archetypes: { "A|Spark": { sample: 9, lean: "dps" } },
	engine: "2", viable, save: () => {},
	measure: async (code) => ({ dps: { "code-x": 100, "code-y": 0, "code-z": 300 }[code], ehp: 4000, code: `${code}+` }),
	...over,
});

test("엔진 판이 바뀌면 다시 재고 대표를 버틸 수 있는 사람 중에서 고른다", async () => {
	const a = again();
	assert.equal(await remeasure(a), 1);
	assert.equal(a.starts["A|Spark"].dps, 100);
	assert.equal(a.starts["A|Spark"].n, 2, "피해가 0 인 사람은 대표 후보가 아니다");
	assert.equal(a.starts["A|Spark"].snapshot, "s1");
	assert.equal(a.members.archetypes["A|Spark"].length, 3, "실빌드는 버리지 않는다");
	assert.equal(await remeasure(a), 0, "같은 판이면 다시 재지 않는다");
});

test("못 잰 사람은 옛 값을 두고, 아무도 못 재면 멈춘다", async () => {
	const some = again({ measure: async (code) => (code === "code-x" ? null : { dps: 9, ehp: 9000, code }) });
	await remeasure(some);
	assert.equal(some.members.archetypes["A|Spark"][0].dps, 5);
	const none = again({ measure: async () => null });
	await assert.rejects(remeasure(none));
	assert.equal(none.starts["A|Spark"].dps, 1);
});

test("재는 사이 엔진이 바뀌면 적지 않는다", async () => {
	const a = again({ stillCurrent: () => false });
	assert.equal(await remeasure(a), 0);
	assert.equal(a.members.archetypes["A|Spark"][0].dps, 5);
});
