import assert from "node:assert/strict";
import { test } from "node:test";
import { fillFromMembers, representative } from "./start-builds.mjs";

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
