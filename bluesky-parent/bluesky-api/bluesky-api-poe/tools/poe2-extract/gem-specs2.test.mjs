import assert from "node:assert/strict";
import { test } from "node:test";
import { parseSkills } from "../poe-extract/gem-specs.mjs";
import { effectByGemId, parseStatSets, specOf2 } from "./gem-specs2.mjs";

const SKILL = `
skills["BoltPlayer"] = {
	name = "Bolt",
	castTime = 0.7,
	qualityStats = {
		{ "number_of_chains", 0.1, { 0 } },
	},
	levels = {
		[1] = { critChance = 9, levelRequirement = 0, cost = { Mana = 8, }, },
		[20] = { critChance = 9, levelRequirement = 90, cost = { Mana = 56, Ward = 0, }, },
	},
	statSets = {
		[1] = {
			label = "Bolt",
			statDescriptionScope = "skill_stat_descriptions",
			constantStats = {
				{ "projectiles", 3 },
			},
			stats = {
				"min_damage",
				"max_damage",
			},
			levels = {
				[1] = { 1, 5, statInterpolation = { 1, 1, }, actorLevel = 1, },
				[20] = { 11, 216, statInterpolation = { 1, 1, }, actorLevel = 90, },
			},
		},
		[2] = {
			label = "Explosion",
			statDescriptionScope = "bolt_explosion",
			stats = {
				"radius",
			},
			levels = {
				[1] = { 14, statInterpolation = { 1, }, actorLevel = 1, },
			},
		},
	}
}
`;

test("스탯 묶음을 모두 읽어 20레벨 스펙 하나로 모은다", () => {
	const seen = [];
	const describeFor = (scope) => { seen.push(scope); return (map) => [...map].map(([id, v]) => `${id}=${v}`); };
	const spec = specOf2(parseSkills(SKILL).get("BoltPlayer"), parseStatSets(SKILL).get("BoltPlayer"), describeFor);

	assert.deepEqual(spec.fields, { castTime: 0.7, critChance: 9, costMana: 56 });
	assert.deepEqual(spec.lines.map((l) => l.en), ["min_damage=11", "max_damage=216", "projectiles=3", "radius=14"]);
	assert.deepEqual(spec.quality.map((l) => l.en), ["number_of_chains=2"]);
	assert.ok(seen.includes("bolt_explosion"), "묶음마다 제 설명 파일을 쓴다");
});

test("젬은 표의 열쇠가 아니라 gameId 로 찾는다", () => {
	const gems = '\n\t["Metadata/Items/Gems/X"] = {\n\t\tgameId = "Metadata/Items/Gem/X",\n\t\tgrantedEffectId = "XPlayer",\n\t},';
	assert.equal(effectByGemId(gems).get("Metadata/Items/Gem/X"), "XPlayer");
});
