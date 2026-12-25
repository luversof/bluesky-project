// 젬 스펙 스냅숏 — 젬 DPS 랭킹 시즌 비교의 "스펙 변경" 칸(2026-12-10 사용자 요청: "비교하는 시즌 대비 젬의 스펙이 달라진 점").
// 랭킹 템플릿과 같은 20레벨 · 품질 20 기준으로 PoB Data/Skills 의 수치를 젬 slug 별로 남긴다.
//   출력: ~/.poe-gamedata/poe1/gem-specs.json 과 sim/ranking-seasons/<시즌>.specs.json(시즌 보관 — 다음 시즌에 비교 대상이 된다).
// 게임 번들(skill-gems.json 의 원천)은 CDN 이 지난 패치를 내려 다시 뽑을 수 없다 — PoB 는 git 태그로 지난 시즌을 되살릴 수 있어 이쪽을 원천으로 쓴다.
//   지난 시즌 복원: POB_SRC=<PoB 체크아웃> PATCH=3.29.3.4 OUT=<파일> node gem-specs.mjs (문장은 지금 시즌 설명 파일로 — 두 시즌이 같은 문구를 써 비교가 맞다)
import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { createStatDescriber } from "./statDescriptions.mjs";
import { DATA_DIR, FILES_DIR, WORK_DIR, loadConfig } from "./paths.mjs";

const LEVEL = 20;
const QUALITY = 20;
const POB = process.env.POB_SRC || path.join(WORK_DIR, "pob-src");
const PATCH = process.env.PATCH || loadConfig().patch;
const season = PATCH.split(".").slice(0, 2).join(".");
const OUT = process.env.OUT;

/** Lua 표 한 줄 `{ 0.8, 1.2, 70, critChance = 6, statInterpolation = { 3, 3, 1, }, cost = { Mana = 26, }, }` → 위치 값 · 이름 값 · 하위 표 */
export function parseLevelLine(body) {
	const tables = {};
	const rest = body.replace(/(\w+) = \{([^{}]*)\}/g, (_, key, inner) => {
		tables[key] = inner;
		return "";
	});
	const positional = [];
	const named = {};
	for (const part of rest.split(",").map((s) => s.trim()).filter(Boolean)) {
		const m = part.match(/^(\w+) = (.+)$/);
		if (m) {
			const n = Number(m[2]);
			named[m[1]] = Number.isFinite(n) ? n : m[2].replace(/^"|"$/g, "");
		} else positional.push(Number(part));
	}
	const interpolation = (tables.statInterpolation || "").split(",").map((s) => Number(s.trim())).filter((n) => Number.isFinite(n) && n > 0);
	const cost = {};
	for (const m of (tables.cost || "").matchAll(/(\w+) = ([\d.]+)/g)) cost[m[1]] = Number(m[2]);
	return { positional, named, interpolation, cost };
}

/** PoB Data/Skills/*.lua → 스킬 id → { castTime, baseEffectiveness, incrementalEffectiveness, stats, constantStats, qualityStats, level } */
export function parseSkills(text) {
	const out = new Map();
	// Windows 체크아웃(autocrlf)은 CRLF — 정규식이 \n\t 를 기대한다
	for (const block of text.replace(/\r\n/g, "\n").split(/\nskills\["/).slice(1)) {
		const id = block.slice(0, block.indexOf('"'));
		const num = (key) => {
			const m = block.match(new RegExp(`\\n\\t${key} = ([\\d.]+),`));
			return m ? Number(m[1]) : null;
		};
		const list = (key) => {
			const m = block.match(new RegExp(`\\n\\t${key} = \\{\\n([\\s\\S]*?)\\n\\t\\},`));
			return m ? m[1] : "";
		};
		const pairs = (src) => [...src.matchAll(/\{ "([^"]+)", (-?[\d.]+)(?:, \{[^{}]*\})? \}/g)].map((m) => [m[1], Number(m[2])]);
		// 20레벨, 없으면 그 아래 가장 높은 레벨(아이템이 주는 스킬은 1 · 25 등 몇 줄뿐 — PoB 도 있는 레벨로 맞춘다)
		const levels = [...list("levels").matchAll(/\n?\t\t\[(\d+)\] = \{(.*)\},/g)].map((m) => [Number(m[1]), m[2]]);
		const levelLine = levels.filter(([n]) => n <= LEVEL).sort((a, b) => b[0] - a[0])[0] ?? levels[0];
		out.set(id, {
			name: block.match(/\n\tname = "([^"]*)",/)?.[1] ?? null,
			castTime: num("castTime"),
			baseEffectiveness: num("baseEffectiveness"),
			incrementalEffectiveness: num("incrementalEffectiveness"),
			stats: [...list("stats").matchAll(/"([^"]+)"/g)].map((m) => m[1]),
			constantStats: pairs(list("constantStats")),
			qualityStats: pairs(list("qualityStats")),
			level: levelLine ? parseLevelLine(levelLine[1]) : null,
		});
	}
	return out;
}

/** 젬 이름(보조 젬은 " Support" 를 뗀 것) → grantedEffectId — transform.mjs 의 naturalMaxLevel 과 같은 맞춤 */
export function grantedEffectByName(gemsLua) {
	const map = new Map();
	for (const block of gemsLua.replace(/\r\n/g, "\n").split(/\n\t\["[^"]+"\] = \{/).slice(1)) {
		const name = block.match(/\n\t\tname = "([^"]*)"/)?.[1];
		const effect = block.match(/\n\t\tgrantedEffectId = "([^"]*)"/)?.[1];
		if (name && effect && !map.has(name)) map.set(name, effect);
	}
	return map;
}

const round = (n) => Math.round(n * 1000) / 1000;

/** 한 스킬의 20레벨 스펙 — 이름 수치(치명 · 효율 · 배율 · 비용 …), 기본 피해 지수, 스탯 문장, 품질 문장 */
export function specOf(skill, describe) {
	const lv = skill.level;
	if (!lv) return null;
	const fields = {};
	if (skill.castTime != null) fields.castTime = skill.castTime;
	for (const [k, v] of Object.entries(lv.named)) {
		if (k === "levelRequirement" || k.startsWith("PvP") || typeof v !== "number") continue;
		fields[k] = v;
	}
	// 비용 0 은 "없음" 과 같다 — PoB 가 판에 따라 0 을 적기도 빼기도 해 "0 → -" 헛변경이 보였다
	for (const [k, v] of Object.entries(lv.cost)) if (v) fields["cost" + k] = v;
	// 효율 기반(보간 3) 스탯 = 스킬 기본 피해. 게임 수치는 레벨 · 효율 표가 더 들어가 정확히 재현하지 않고, 두 시즌에 같은 식을 써 증감만 본다
	let damage = 0;
	const levelStats = new Map();
	skill.stats.forEach((id, i) => {
		const value = i < lv.positional.length ? lv.positional[i] : 1;
		if (lv.interpolation[i] === 3) damage += value;
		else levelStats.set(id, value);
	});
	for (const [id, v] of skill.constantStats) if (!levelStats.has(id)) levelStats.set(id, v);
	const base = (skill.baseEffectiveness ?? 1) * Math.pow(1 + (skill.incrementalEffectiveness ?? 0), (lv.named.levelRequirement ?? 1) - 1);
	const lines = (map, gemQuality) => {
		const en = describe(map, "English", { gemQuality });
		const ko = describe(map, "Korean", { gemQuality });
		return en.map((t, i) => ({ en: t, ko: ko[i] ?? t }));
	};
	const quality = new Map(skill.qualityStats.map(([id, v]) => [id, Math.floor(v * QUALITY)]));
	return {
		fields,
		damage: damage > 0 ? round(damage * base) : null,
		lines: lines(levelStats, "skip"),
		quality: lines(quality, "prefer"),
	};
}

function main() {
	const describe = createStatDescriber(FILES_DIR, [], { fileOrder: true });
	const skillsDir = path.join(POB, "src", "Data", "Skills");
	const skills = new Map();
	for (const file of fs.readdirSync(skillsDir).filter((f) => f.endsWith(".lua"))) {
		for (const [id, s] of parseSkills(fs.readFileSync(path.join(skillsDir, file), "utf8"))) skills.set(id, s);
	}
	const skillByName = new Map();
	for (const [id, s] of skills) if (s.name && !skillByName.has(s.name)) skillByName.set(s.name, id);
	const effectByName = grantedEffectByName(fs.readFileSync(path.join(POB, "src", "Data", "Gems.lua"), "utf8"));
	// slug 는 지금 시즌 젬 목록에서 — 지난 시즌 복원도 같은 slug 로 맞아야 비교된다
	const gems = JSON.parse(fs.readFileSync(path.join(DATA_DIR, "skill-gems.json"), "utf8")).gems;
	const specs = {};
	for (const g of gems) {
		// Gems.lua 에 없는 젬(아이템이 주는 스킬: 시기 · 얼음불꽃 …)은 스킬 블록의 name 으로
		const effect = effectByName.get(g.name.replace(/ Support$/, "")) ?? effectByName.get(g.name) ?? skillByName.get(g.name);
		const spec = effect && skills.has(effect) ? specOf(skills.get(effect), describe) : null;
		if (spec) specs[g.slug] = spec;
	}
	const json = JSON.stringify({ patch: PATCH, level: LEVEL, quality: QUALITY, specs });
	const targets = OUT ? [OUT] : [path.join(DATA_DIR, "gem-specs.json"), path.join(DATA_DIR, "sim", "ranking-seasons", season + ".specs.json")];
	for (const t of targets) {
		fs.mkdirSync(path.dirname(t), { recursive: true });
		fs.writeFileSync(t, json);
	}
	console.log(`젬 스펙: ${Object.keys(specs).length}/${gems.length}개 (PoB 스킬 ${skills.size}개, patch ${PATCH}) → ${targets.join(", ")}`);
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) main();
