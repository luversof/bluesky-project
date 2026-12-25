// PoE2 파서 공용 도우미 — 마크업 제거·slug·스탯 설명(영/한)·PoB-PoE2 원본 받기.
import { localName } from "./export-skill-desc-name.mjs";
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { createModTranslator, createStatDescriber, parsedBlocks, showBrokenLinks } from "../poe-extract/statDescriptions.mjs";
import { findLuaJit } from "../poe-extract/paths.mjs";
import { FILES_DIR, REPO_DIR, WORK_DIR } from "./paths.mjs";

/** PoE2 문구 마크업 "[Critical|Critical Hit]" → "Critical Hit", "[Spirit]" → "Spirit". 한국어도 같은 규칙. */
export function stripMarkup(text) {
	if (text == null) return text;
	const plain = showBrokenLinks(String(text).replace(/\[([^\]|]*)\|([^\]]*)\]/g, "$2")).replace(/\[([^\]|]*)\]/g, "$1");
	const words = SUPPORT_CONTEXT[/[가-힣]/.test(plain) ? "ko" : "en"];
	// 글꼴 표시 `<i>{바리야}` → 바리야(키스톤 로어)
	return plain.replace(CONTEXT_MARK, (m, kind) => words[kind]).replace(/<[a-z]+>\{([^{}]*)\}/g, "$1");
}
// 보조 젬이 주는 스킬의 공격판 · 주문판 표식 — 게임은 그림으로 그린다. 한국어 원문엔 닫는 괄호가 하나인 것도 있다
const CONTEXT_MARK = /<<support_context_(attack|spell)>{1,2}/g;
const SUPPORT_CONTEXT = { en: { attack: "Attack", spell: "Spell" }, ko: { attack: "공격", spell: "주문" } };

/** 영어 · 한국어 이름 짝을 화면 글자로. 공격판 · 주문판 표식은 한국어 원문이 자주 틀려(두 판이 다 "공격") 영어 쪽을 따른다 */
export function skillNames(en, ko) {
	const kindOf = { A: "attack", S: "spell" };
	const mark = (s) => s?.replace(/\[Matching\|([^\]]+)\]/g, (m, k) => `<<support_context_${kindOf[k] || kind}>>`);
	const kind = (en?.match(/support_context_(attack|spell)/) || [])[1] || kindOf[(en?.match(/\[Matching\|([AS])\]/) || [])[1]];
	const fixed = mark(ko)?.replace(CONTEXT_MARK, `<<support_context_${kind}>>`);
	// "Command: {0} " — 게임이 소환수의 명령 이름을 끼워 넣는 틀. 채울 이름을 모르니 틀만 떼고 "명령" 으로 보인다
	const shown = (s) => stripMarkup(s)?.replace(/\s*:?\s*\{0\}\s*$/, "") ?? null;
	return { en: shown(mark(en)), ko: shown(fixed) };
}

/** 영문 이름 → 소문자 kebab slug(중복이면 -2, -3 …). */
// 키워드 설명(10-04 C110 · C111) — PoE2 는 리마인더 대신 서술 원문의 강조 용어 [Id|표시] 를 KeywordPopups(용어 · 정의)로 풀어 준다(인게임 Alt).
//   markupIds: 원문 한 줄에서 Id 들 / loadKeywords: Id → { term, termKo, def, defKo } (Test · DNT 행 제외, 정의 마크업 제거)
export const markupIds = (s) => [...String(s ?? "").matchAll(/\[([^\]|]+)(?:\|[^\]]*)?\]/g)].map((m) => m[1].trim());
export function loadKeywords(loadTable) {
	const byId = new Map();
	let en = [], ko = [];
	try {
		en = loadTable("English", "KeywordPopups");
		ko = loadTable("Korean", "KeywordPopups");
	} catch {
		return byId; // 테이블 없음(extract 전) → 키워드 생략
	}
	const usable = (s) => s && !/^\[DNT/.test(s) && s !== "WIP";
	const text = (t) => stripMarkup(t).replace(/\r\n/g, "\n").replace(/\n{3,}/g, "\n\n").trim();
	en.forEach((row, i) => {
		if (!row.Id || row.Id === "Test" || !usable(row.Term) || !usable(row.Definition)) return;
		const k = ko[i];
		byId.set(row.Id, {
			term: text(row.Term),
			termKo: usable(k?.Term) ? text(k.Term) : null,
			def: text(row.Definition),
			defKo: usable(k?.Definition) ? text(k.Definition) : null,
		});
	});
	return byId;
}

export function makeSlugger() {
	const used = new Map();
	return (name) => {
		const base =
			String(name)
				.toLowerCase()
				.replace(/['’]/g, "")
				.replace(/[^a-z0-9]+/g, "-")
				.replace(/^-+|-+$/g, "") || "item";
		const n = (used.get(base) || 0) + 1;
		used.set(base, n);
		return n === 1 ? base : `${base}-${n}`;
	};
}

/**
 * 스탯 설명 파일 체인 — 용도별로 다르다. 서술기는 뒤 파일이 이기는 구조라, 젬 설명 파일(gem/skill)을 아이템에 섞으면 같은 스탯이
 * "Supported Skills have …"(보조 대상 스킬 …) 젬 문구로 덮인다(옵션 171줄 오염 실측 2026-09-30). 게임의 include 체인과 같게:
 *   item    = stat_descriptions (장비·증강물·베이스 암시)
 *   gem     = stat + gem + active_skill_gem + skill
 *   passive = stat + passive_skill (패시브 트리)
 */
export const CSD_CHAINS = {
	item: ["data@statdescriptions@stat_descriptions.csd"],
	gem: [
		"data@statdescriptions@stat_descriptions.csd",
		"data@statdescriptions@gem_stat_descriptions.csd",
		"data@statdescriptions@active_skill_gem_stat_descriptions.csd",
		"data@statdescriptions@skill_stat_descriptions.csd",
	],
	passive: ["data@statdescriptions@stat_descriptions.csd", "data@statdescriptions@passive_skill_stat_descriptions.csd"],
	// 아틀라스 패시브 — 아틀라스 전용 스탯(map_*·atlas_*)은 atlas_stat_descriptions 에, 일부 지도 스탯은 map_stat_descriptions 에 있다
	atlas: [
		"data@statdescriptions@stat_descriptions.csd",
		"data@statdescriptions@map_stat_descriptions.csd",
		"data@statdescriptions@atlas_stat_descriptions.csd",
	],
};
export const CSD_FILES = CSD_CHAINS.gem;
export const PASSIVE_CSD = "data@statdescriptions@passive_skill_stat_descriptions.csd";

/**
 * 서술기에 넘기기 전 사본(work/statdesc-clean)을 고친다 — PoE1 서술기는 PoE1 DSL 기준이라 PoE2 파일을 그대로 먹이면 두 곳에서 틀린다
 * (parse-tree2 에서 찾은 것):
 *  (a) `table_only` 변형 = 거래소 표 전용 축약문("…@{0}%")이 맨 앞에 있어 먼저 골라진다 → 지우고 변형 개수를 1 줄인다.
 *  (b) per_minute_to_per_second = PoE1 서술기는 정수 반올림(150/60→3)이지만 PoE2 표기는 2.5 → 소수 유지 핸들러로.
 *  (c) 변형이 **전부** table_only 인 정의는 통째로 뺀다 — 빈 정의가 남으면 뒤 파일이 이기는 규칙 때문에 앞 파일의 제대로 된 문장을
 *      가린다(보조젬: gem_stat_descriptions 의 "Supported Skill has …" 를 skill_stat_descriptions 의 표 전용 정의가 덮어
 *      86개 젬의 문장이 비었다, 2026-09-30).
 */
export const CLEAN_DIR = path.join(WORK_DIR, "statdesc-clean2");
export function cleanCopies(files) {
	fs.mkdirSync(CLEAN_DIR, { recursive: true });
	for (const name of files) {
		const src = path.join(FILES_DIR, name);
		const dst = path.join(CLEAN_DIR, name);
		if (!fs.existsSync(src)) continue;
		if (fs.existsSync(dst) && fs.statSync(dst).mtimeMs >= fs.statSync(src).mtimeMs) continue;
		let text = fs.readFileSync(src).toString("utf16le");
		if (text.charCodeAt(0) === 0xfeff) text = text.slice(1);
		const out = [];
		// 정의(description) 단위로 모았다가, 영어 변형이 하나도 안 남으면 버린다
		let block = null;
		let firstCount = -1; // 이 정의의 첫(영어) 변형 개수 줄 위치(block 안)
		const flush = () => {
			if (!block) return;
			const englishLeft = firstCount >= 0 ? Number(block[firstCount].trim()) : 1;
			if (englishLeft > 0) out.push(...block);
			block = null;
			firstCount = -1;
		};
		let countIdx = -1;
		for (const line of text.split(/\r?\n/)) {
			if (/^\s*description\b/.test(line)) {
				flush();
				block = [line];
				continue;
			}
			const target = block || out;
			if (/^\s*\d+\s*$/.test(line)) {
				countIdx = target.length;
				if (block && firstCount < 0) firstCount = countIdx;
			}
			if (/^\s+[^"]*\btable_only\s+"/.test(line) && countIdx >= 0) {
				target[countIdx] = target[countIdx].replace(/\d+/, (n) => String(Number(n) - 1));
				continue;
			}
			target.push(line.replace(/("\s.*?)\bper_minute_to_per_second(?=\s+\d)/g, (m, pre) => pre + "per_minute_to_per_second_2dp_if_required"));
		}
		flush();
		fs.writeFileSync(dst, Buffer.from("﻿" + out.join("\r\n"), "utf16le"));
	}
}

/**
 * PoB 영어 옵션 줄(마크업 없음) → 강조 용어 Id(10-04 C112). 고유 · 베이스 옵션은 PoB 문장이라 원문 마크업이 없으므로
 * 원문 영어 템플릿을 번역기(createModTranslator)와 같은 뼈대(숫자 · 자리표시 제거, 소문자)로 색인해 그 템플릿의 [Id|…] 를 찾는다.
 * 여러 줄로 쪼갠 모드는 번역기처럼 최대 3줄까지 합쳐 본다. 반환: (lines) => Id 배열(등장 순, 중복 제거)
 */
export function createKeywordIndex(files) {
	cleanCopies(files);
	const TOKEN = /\+?\(?\{[^}]*\}\)?|\+?\(?-?\d[\d.\-]*\)?/g;
	const skel = (text) => text.replace(/\\n/g, " ").replace(TOKEN, "").replace(/\s+/g, " ").trim().toLowerCase();
	const idsByKey = new Map();
	for (const file of files) {
		const full = path.join(CLEAN_DIR, file);
		if (!fs.existsSync(full)) continue;
		for (const block of parsedBlocks(full)) {
			for (const v of block.variants.English || []) {
				const ids = markupIds(v.text);
				if (!ids.length) continue;
				const key = skel(stripMarkup(v.text));
				if (key && !idsByKey.has(key)) idsByKey.set(key, ids);
			}
		}
	}
	return (lines) => {
		const out = new Set();
		for (let i = 0; i < lines.length; i++) {
			for (let w = 1; w <= Math.min(3, lines.length - i); w++) {
				const ids = idsByKey.get(skel(lines.slice(i, i + w).join(" ")));
				if (ids) {
					ids.forEach((id) => out.add(id));
					i += w - 1;
					break;
				}
			}
		}
		return [...out];
	};
}

/** describe(Map<statId, value>, lang) → 마크업을 걷어 낸 문장 배열. chain = item | gem | passive */
export function createDescriber(chain = "item") {
	const files = CSD_CHAINS[chain];
	cleanCopies(files);
	// fileOrder(10-30 R29): 여러 줄 옵션의 줄 순서 = 게임 설명 파일 블록 순서(PoE1 parse-items · transform 짝). 없던 동안 옵션 46개 · 훼손 7 · 에센스 1 이
	//   '방어도 % 증가' 가 '+방어도' 보다 먼저였다(게임 · PoB 는 반대)
	const describe = createStatDescriber(CLEAN_DIR, files, { fileOrder: true });
	// table_only 를 지워도 표 형식만 있는 설명("라벨@값")이 남으면 "라벨: 값" 으로 보인다
	return (statValues, lang) => describe(statValues, lang).map((line) => stripMarkup(line).replace(/^([^@\n]+)@([^@\n]+)$/, "$1: $2"));
}

/**
 * 스킬 문장기 — 공용 젬 사슬 + 그 스킬 전용 설명 파일(specific, 뒤가 이긴다). onEnglish 는 마크업을 지우기 전 영어 줄을 받는다(키워드 모으기).
 * support: 보조 젬은 gem_stat_descriptions 를 맨 뒤(최우선)로(10-09 C231 — 게임 "Supported Skills deal no Elemental Damage" / "보조 대상 스킬로
 *   주는 원소 피해 없음", poe2db 같음. 기본 사슬에선 뒤의 skill_stat_descriptions 가 같은 스탯을 일반 문장 "Deals no Elemental Damage" 로 덮었다 — PoE1 C229 짝)
 */
export function createSkillDescriber(onEnglish = () => {}) {
	const describers = new Map();
	return (specific, support = false, quality = false) => {
		const key = (specific || "") + (support ? "#support" : "") + (quality ? "#quality" : "");
		if (describers.has(key)) return describers.get(key);
		// meta_gem_stat_descriptions 는 gem_stat → stat_descriptions 만 include 한다(10-10 C250) — skill 계열 문장이 섞이면 여분 줄(주문투척 "기원 스킬에 의해 발동 …")
		const files = specific && /meta_gem_stat_descriptions/i.test(specific)
			? ["data@statdescriptions@stat_descriptions.csd", "data@statdescriptions@gem_stat_descriptions.csd"]
			: [...CSD_CHAINS.gem];
		if (specific) files.push(localName(specific));
		if (support) files.push("data@statdescriptions@gem_stat_descriptions.csd");
		cleanCopies(files);
		// 퀄리티 줄은 gem_quality 변형("연쇄 +1회")을, 일반 줄은 그 밖의 변형("3회 연쇄")을 쓴다(10-09 C244, poe2db 아크).
		// 줄 순서 = 게임 설명 파일 순서(10-09 C242, poe2db)
		const d = createStatDescriber(CLEAN_DIR, files, { fileOrder: true, keepLinks: true, gemQuality: quality ? "prefer" : "skip" });
		const describe = (map, lang) =>
			d(map, lang).map((l) => {
				if (lang === "English") onEnglish(l);
				return stripMarkup(l).replace(/^([^@\n]+)@([^@\n]+)$/, "$1: $2");
			});
		describers.set(key, describe);
		return describe;
	};
}

/** 영어 문장 배열 → 한국어(실패 줄은 영어 유지). chain = item | gem | passive */
export function createTranslator(chain = "item") {
	const files = CSD_CHAINS[chain];
	cleanCopies(files);
	const translate = createModTranslator(CLEAN_DIR, files);
	return (lines) => translate(lines.map(stripMarkup)).map(stripMarkup);
}

/** PathOfBuilding-PoE2(dev) 원본 파일 — work/pob 에 캐시(없을 때만 받는다, refresh=true 면 다시). */
export async function pobFile(relPath) {
	return fs.readFileSync(await pobLocal(relPath), "utf8");
}

/**
 * PoB 가 아이템을 나눠 싣는 파일 이름(Data/Bases · Data/Uniques 의 *.lua) — PoB Modules/Data.lua 의 itemTypes 를 그대로 읽는다.
 * 이름을 여기 적어 두면 PoB 가 파일을 나눌 때 조용히 빠진다(1.0: staff → staff · quarterstaff, shield → towershield · targe · crestshield · buckler).
 */
export async function pobItemTypes() {
	const list = (await pobFile("src/Modules/Data.lua")).match(/local itemTypes = \{([^}]*)\}/)?.[1] ?? "";
	const types = [...list.matchAll(/"(\w+)"/g)].map((m) => m[1]);
	if (!types.length) throw new Error("PoB Modules/Data.lua 에서 itemTypes 를 찾지 못함");
	return types.sort();
}

/** 원본을 work/pob 에 받아 두고 그 경로를 돌려준다. 12시간 지난 캐시는 다시 받고, 실패하면 옛 파일로 계속한다
 *  (예전엔 한 번 받으면 영원히 그대로라 1.0 이 나온 뒤에도 0.5 젬 · 베이스 · 트리를 읽었다). */
export async function pobLocal(relPath) {
	const dir = path.join(WORK_DIR, "pob");
	fs.mkdirSync(dir, { recursive: true });
	const local = path.join(dir, relPath.replace(/[\\/]/g, "@"));
	const cached = fs.existsSync(local);
	if (cached && Date.now() - fs.statSync(local).mtimeMs < 12 * 3600 * 1000) return local;
	try {
		const res = await fetch(`https://raw.githubusercontent.com/PathOfBuildingCommunity/PathOfBuilding-PoE2/dev/${relPath}`);
		if (!res.ok) throw new Error(`HTTP ${res.status}`);
		fs.writeFileSync(local, Buffer.from(await res.arrayBuffer()));
	} catch (e) {
		if (!cached) throw new Error(`PoB-PoE2 ${relPath}: ${e.message}`);
		console.warn(`PoB-PoE2 ${relPath} 다시 받기 실패 — 캐시로 계속: ${e.message}`);
	}
	return local;
}

/** 지금 트리 버전("1_0") = PoB treeVersionList 의 마지막. 계산 엔진(릴리스)이 아는 버전이어야 하므로 엔진 소스를 먼저 본다. */
export async function latestTreeVersion() {
	const engine = path.join(WORK_DIR, "pob2-src", "src", "GameVersions.lua");
	const lua = fs.existsSync(engine) ? fs.readFileSync(engine, "utf8") : await pobFile("src/GameVersions.lua");
	const list = [...(lua.match(/treeVersionList = \{([^}]*)\}/)?.[1] ?? "").matchAll(/"([^"]+)"/g)].map((m) => m[1]);
	if (!list.length) throw new Error("PoB GameVersions.lua 에서 트리 버전을 못 읽었다");
	return list[list.length - 1];
}

/** PoB 패시브 트리(tree.lua → 객체). 1.0 부터 PoB 가 tree.json 을 싣지 않아 luajit 으로 푼다(dkjson 은 엔진 소스의 것).
 *  아이콘 경로는 1.0 부터 .png 로 적혀 있지만 게임 파일은 .dds 다. */
export async function loadPobTree(version) {
	const file = await pobLocal(`src/TreeData/${version}/tree.lua`);
	const json = execFileSync(findLuaJit() || "luajit", [path.join(REPO_DIR, "..", "poe2-pob", "dump-tree2.lua"), path.join(WORK_DIR, "pob2-src"), file], {
		encoding: "utf8",
		maxBuffer: 64 * 1024 * 1024,
	});
	return JSON.parse(json, (k, v) => (k === "icon" && typeof v === "string" ? v.replace(/\.png$/, ".dds") : v));
}

/** 한 row 의 Stat1..N / Stat1Value.. 를 Map 으로 (interval 값이면 [min,max] → 중간 대신 min/max 를 따로 준다). */
export function statPairs(row, stats, count = 8) {
	const out = [];
	for (let i = 1; i <= count; i++) {
		const key = row["Stat" + i];
		if (key == null) continue;
		const v = row["Stat" + i + "Value"];
		out.push([stats[key].Id, Array.isArray(v) ? v : [v, v]]);
	}
	return out;
}
