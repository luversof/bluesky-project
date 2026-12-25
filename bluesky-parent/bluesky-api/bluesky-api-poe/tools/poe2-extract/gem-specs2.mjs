// PoE2 젬 스펙 스냅숏 — PoE1 gem-specs.mjs 의 짝. 젬 DPS 랭킹 시즌 비교의 "스펙 변경" 칸이 시즌별 파일 두 벌을 견준다(PoeGemSpecDiff).
//   출력: ~/.poe-gamedata/poe2/sim/ranking-seasons/<시즌>.specs.json — 20레벨 · 품질 20, 원천은 PoB-PoE2 Data/Skills
//   지난 시즌 복원: POB_SRC=<PoB-PoE2 체크아웃> PATCH=4.5.5.7 OUT=<파일> node gem-specs2.mjs (4.5 의 마지막 판은 태그 v0.24.0)
import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { parseSkills, specOf } from "../poe-extract/gem-specs.mjs";
import { createSkillDescriber } from "./common2.mjs";
import { localName } from "./export-skill-desc-name.mjs";
import { DATA_DIR, FILES_DIR, WORK_DIR, loadConfig } from "./paths.mjs";

const LEVEL = 20;
const QUALITY = 20;

/** PoB 스킬 블록 → 스탯 묶음마다 { scope, skill }. 묶음은 스킬 블록과 모양이 같고 두 단 더 들여 써 있어, 그만큼 내어 같은 파서로 읽는다. */
export function parseStatSets(text) {
	const out = new Map();
	for (const block of text.replace(/\r\n/g, "\n").split(/\nskills\["/).slice(1)) {
		const id = block.slice(0, block.indexOf('"'));
		const body = block.match(/\n\tstatSets = \{([\s\S]*?)\n\t\}/)?.[1] ?? "";
		const sets = body.split(/\n\t\t\[\d+\] = \{/).slice(1).map((s) => ({
			scope: s.match(/statDescriptionScope = "([^"]+)"/)?.[1] ?? null,
			skill: parseSkills(`\nskills["x"] = {${s.replace(/\n\t\t/g, "\n")}`).get("x"),
		}));
		out.set(id, sets);
	}
	return out;
}

/** 젬 아이템 id → 스킬 id */
export function effectByGemId(gemsLua) {
	const out = new Map();
	for (const block of gemsLua.replace(/\r\n/g, "\n").split(/\n\t\["/).slice(1)) {
		// 표의 열쇠는 게임 id 와 다른 젬이 있어(Gem/ ↔ Gems/) gameId 로 찾는다
		const id = block.match(/\n\t\tgameId = "([^"]*)"/)?.[1], effect = block.match(/\n\t\tgrantedEffectId = "([^"]*)"/)?.[1];
		if (id && effect && !out.has(id)) out.set(id, effect);
	}
	return out;
}

/** 한 젬의 스펙 — 비용 · 치명 등은 스킬 줄에서, 스탯 문장은 모든 묶음에서(같은 줄은 한 번). describeFor(scope, quality) → (스탯, 언어) → 줄 */
export function specOf2(skill, sets, describeFor) {
	if (!skill?.level) return null;
	const specs = sets.filter((s) => s.skill?.level).map(({ scope, skill: set }) => {
		const merged = {
			...skill,
			baseEffectiveness: set.baseEffectiveness, incrementalEffectiveness: set.incrementalEffectiveness,
			stats: set.stats, constantStats: set.constantStats,
			level: { ...skill.level, positional: set.level.positional, interpolation: set.level.interpolation },
		};
		return specOf(merged, (map, lang, { gemQuality }) => describeFor(scope, gemQuality === "prefer")(map, lang));
	});
	if (!specs.length) return null;
	const unique = (key) => [...new Map(specs.flatMap((s) => s[key]).map((l) => [l.en, l])).values()];
	return { ...specs[0], lines: unique("lines"), quality: unique("quality") };
}

function main() {
	const pob = process.env.POB_SRC || path.join(WORK_DIR, "pob2-src");
	const patch = process.env.PATCH || loadConfig().patch;
	const season = patch.split(".").slice(0, 2).join(".");
	const out = process.env.OUT || path.join(DATA_DIR, "sim", "ranking-seasons", season + ".specs.json");
	const describer = createSkillDescriber();
	const fileOf = (scope) => {
		if (!scope || /^(skill|gem|active_skill_gem)_stat_descriptions$/.test(scope)) return null;
		if (scope === "meta_gem_stat_descriptions") return "Data/StatDescriptions/meta_gem_stat_descriptions.csd";
		const file = `Data/StatDescriptions/specific_skill_stat_descriptions/${scope}.csd`;
		return fs.existsSync(path.join(FILES_DIR, localName(file))) ? file : null;
	};
	const skillsDir = path.join(pob, "src", "Data", "Skills");
	const skills = new Map(), statSets = new Map();
	for (const file of fs.readdirSync(skillsDir).filter((f) => /^(act|sup|other).*\.lua$/.test(f))) {
		const text = fs.readFileSync(path.join(skillsDir, file), "utf8");
		for (const [id, s] of parseSkills(text)) skills.set(id, s);
		for (const [id, s] of parseStatSets(text)) statSets.set(id, s);
	}
	const effects = effectByGemId(fs.readFileSync(path.join(pob, "src", "Data", "Gems.lua"), "utf8"));
	const gems = JSON.parse(fs.readFileSync(path.join(DATA_DIR, "gems.json"), "utf8")).gems;
	const specs = {};
	for (const g of gems) {
		const effect = effects.get(g.id);
		const spec = effect && specOf2(skills.get(effect), statSets.get(effect) ?? [], (scope, quality) => describer(fileOf(scope), g.kind === "support", quality));
		if (spec) specs[g.slug] = spec;
	}
	fs.mkdirSync(path.dirname(out), { recursive: true });
	fs.writeFileSync(out, JSON.stringify({ patch, level: LEVEL, quality: QUALITY, specs }));
	console.log(`[poe2] 젬 스펙: ${Object.keys(specs).length}/${gems.length}개 (patch ${patch}) → ${out}`);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) main();
