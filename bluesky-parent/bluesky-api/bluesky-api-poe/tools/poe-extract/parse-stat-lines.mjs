// 게임의 옵션 문장 전체(영 · 한 짝) → stat-lines.json.
// 빌드 화면은 PoB 의 영문 줄을 이 짝으로 옮긴다. 옵션 풀(mods.json)만으로는 팅크 · 군 주얼 · 고유 전용 문장이 영어로 남는다.
// 자리({0} · {1})에는 문장에 안 나올 서로 다른 숫자를 넣는다 — 앱(StatLineDictionary)이 값으로 자리를 맞춰, 한국어에서 순서가 뒤집혀도 맞다.
// 사용법: node parse-stat-lines.mjs (사전: extract.mjs)
import fs from "node:fs";
import path from "node:path";
import { DATA_DIR, FILES_DIR, loadConfig } from "./paths.mjs";
import { isDevText, parsedBlocks, unmark } from "./statDescriptions.mjs";

const OUT = path.join(process.env.POE_DATA_OUT || DATA_DIR, "stat-lines.json");
const FILES = ["stat_descriptions", "passive_skill_stat_descriptions", "tincture_stat_descriptions"];

/** 자리에 값을 넣은 한 줄 문장. 번호 없는 {} 는 차례대로. */
export function render(text) {
	let next = 0;
	return unmark(text)
		.replace(/\{(\d*)(?::([^}]*))?\}/g, (_, index, format) => {
			const i = index === "" ? next++ : Number(index);
			return (format?.includes("+") ? "+" : "") + (7001 + i * 101);
		})
		.replace(/\\n/g, " ")
		.replace(/\s+/g, " ")
		.trim();
}

/** 영어 변형과 짝이 되는 한국어 변형 — 개수가 같으면 같은 차례, 다르면 조건이 같은 것. */
export function koreanVariant(block, k) {
	const en = block.variants.English;
	const ko = block.variants.Korean || [];
	if (ko.length === en.length) return ko[k];
	const same = (v) => v.conditions.join(" ") === en[k].conditions.join(" ");
	return ko.find(same);
}

/** 설명 파일들의 [영문, 한국어] 짝(두 게임 공용). clean = 게임 표식을 화면 글자로 */
export function statLines(files, clean = (text) => text) {
	const seen = new Set();
	const lines = [];
	for (const file of files) {
		if (!fs.existsSync(file)) {
			console.warn(`${path.basename(file)} 없음 — 건너뜀`);
			continue;
		}
		for (const block of parsedBlocks(file)) {
			(block.variants.English || []).forEach((variant, k) => {
				const korean = koreanVariant(block, k);
				if (!korean || isDevText(variant.text)) return;
				const en = render(clean(variant.text));
				const ko = render(clean(korean.text));
				if (!en || seen.has(en) || !/[가-힣]/.test(ko)) return;
				seen.add(en);
				lines.push([en, ko]);
			});
		}
	}
	if (!lines.length) throw new Error("옵션 문장을 하나도 못 읽었습니다");
	return lines;
}

if (process.argv[1] && path.resolve(process.argv[1]) === path.resolve(import.meta.filename)) {
	const lines = statLines(FILES.map((name) => path.join(FILES_DIR, `metadata@statdescriptions@${name}.csd`)));
	fs.writeFileSync(OUT, JSON.stringify({ patch: loadConfig().patch, lines }));
	console.log(`옵션 문장 ${lines.length}개 → ${OUT}`);
}
