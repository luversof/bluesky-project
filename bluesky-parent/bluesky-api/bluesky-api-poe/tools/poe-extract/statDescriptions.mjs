// GGG 스탯 설명 DSL 파서 — stat id + 값 → 사람이 읽는 문장 ("Deals 1640 to 2460 Fire Damage").
// 파일 형식(UTF-16LE):
//   description [이름]
//   \t<개수> statId1 statId2 ...
//   \t<변형수>                  ← 영어(기본) 섹션
//   \t\t<조건들> "텍스트 {0}" [핸들러 인덱스]...
//   \tlang "Korean"             ← 언어 섹션 반복
//   ...
import fs from "node:fs";

// 값 변환 핸들러 — 게임이 내부 값을 표시 값으로 바꿀 때 쓰는 함수들 (모르는 건 항등 처리 후 로그)
const HANDLERS = {
	negate: (v) => -v,
	invert_chance: (v) => 100 - v,
	double: (v) => v * 2,
	milliseconds_to_seconds: (v) => v / 1000,
	milliseconds_to_seconds_0dp: (v) => Math.round(v / 1000),
	milliseconds_to_seconds_1dp: (v) => Math.round(v / 100) / 10,
	milliseconds_to_seconds_2dp: (v) => Math.round(v / 10) / 100,
	milliseconds_to_seconds_2dp_if_required: (v) => Math.round(v / 10) / 100,
	deciseconds_to_seconds: (v) => v / 10,
	divide_by_two_0dp: (v) => Math.round(v / 2),
	divide_by_three: (v) => v / 3,
	divide_by_four: (v) => v / 4,
	divide_by_five: (v) => v / 5,
	divide_by_six: (v) => v / 6,
	divide_by_ten_0dp: (v) => Math.round(v / 10),
	divide_by_ten_1dp: (v) => Math.round(v) / 10,
	divide_by_ten_1dp_if_required: (v) => Math.round(v) / 10,
	divide_by_twelve: (v) => v / 12,
	divide_by_fifteen_0dp: (v) => Math.round(v / 15),
	divide_by_twenty_then_double_0dp: (v) => Math.round(v / 20) * 2,
	divide_by_fifty: (v) => v / 50,
	divide_by_one_hundred: (v) => v / 100,
	divide_by_one_hundred_2dp: (v) => Math.round(v) / 100,
	divide_by_one_hundred_2dp_if_required: (v) => Math.round(v) / 100,
	divide_by_one_hundred_and_negate: (v) => -v / 100,
	divide_by_one_thousand: (v) => v / 1000,
	// 자릿수 표시 없는 per_minute_to_per_second 는 소수 첫째 자리까지 살린다(10-13 C295 — 한국 공식 트리 대조: 분당 6 → "0.1%", 30 → "0.5%", 90 → "1.5%".
	// 정수로 반올림해 "0%" · "1%" · "2%" 로 나왔다). _0dp 는 그대로 정수
	per_minute_to_per_second: (v) => Math.round(v / 6) / 10, // 소수 첫째 자리(PoB 와 같음 — 59278/분 → "988", 9126/분 → "152.1" = poedb "(128.1-152)")
	per_minute_to_per_second_0dp: (v) => Math.round(v / 60),
	per_minute_to_per_second_1dp: (v) => Math.round(v / 6) / 10,
	per_minute_to_per_second_2dp: (v) => Math.round(v / 0.6) / 100,
	per_minute_to_per_second_2dp_if_required: (v) => Math.round(v / 0.6) / 100,
	multiplicative_damage_modifier: (v) => v + 100,
	multiplicative_permyriad_damage_modifier: (v) => v / 100 + 100,
	"30%_of_value": (v) => v * 0.3,
	"60%_of_value": (v) => v * 0.6,
	old_leech_percent: (v) => v / 5,
	old_leech_permyriad: (v) => v / 500,
	times_twenty: (v) => v * 20,
	times_one_point_five: (v) => v * 1.5,
	plus_two_hundred: (v) => v + 200,
	locations_to_metres: (v) => v / 10,
	metres_to_locations: (v) => v * 10,
	// 빠져 있던 계산형 핸들러(10-13 C296 — 한국 공식 아틀라스 트리 대조로 뇌물 "떨어지는 아이템 2% 증폭" ↔ 공식 "200%" 를 찾고, 설명 파일 전체의
	// 핸들러 이름을 표와 맞대 모은 것). 모르는 핸들러는 항등이라 값이 그대로 찍혔다. 색인 → 이름 핸들러(passive_hash 등)는 표가 필요해 아직 없음
	negate_and_double: (v) => -v * 2,
	multiply_by_one_hundred: (v) => v * 100,
	multiply_by_ten: (v) => v * 10,
	multiply_by_four: (v) => v * 4,
	divide_by_one_hundred_0dp: (v) => Math.round(v / 100),
	divide_by_one_hundred_1dp: (v) => Math.round(v / 10) / 10,
	divide_by_ten_thousand_1dp: (v) => Math.round(v / 1000) / 10,
	divide_by_twenty: (v) => v / 20,
	one_hundred_divide_by_value: (v) => (v ? 100 / v : 0),
	subtract_one: (v) => v - 1,
	add_one: (v) => v + 1,
};
const unknownHandlers = new Set();

function decode(file) {
	const buf = fs.readFileSync(file);
	let text = buf.toString("utf16le");
	if (text.charCodeAt(0) === 0xfeff) text = text.slice(1);
	return text;
}

// 변형 라인 파싱: 조건 n개, "텍스트", 후행 핸들러 토큰들
function parseVariant(line, statCount) {
	const tokens = [];
	let i = 0;
	while (i < line.length) {
		if (/\s/.test(line[i])) { i++; continue; }
		if (line[i] === '"') {
			const end = line.indexOf('"', i + 1);
			tokens.push({ quoted: line.slice(i + 1, end) });
			i = end + 1;
		} else {
			let j = i;
			while (j < line.length && !/\s/.test(line[j])) j++;
			tokens.push({ raw: line.slice(i, j) });
			i = j;
		}
	}
	const conditions = tokens.slice(0, statCount).map((t) => t.raw);
	const textToken = tokens.slice(statCount).find((t) => t.quoted !== undefined);
	if (!textToken) return null;
	// 후행 토큰: 핸들러명 + 스탯 위치(1-base) 쌍 / reminderstring 은 ReminderText Id 로 따로 모은다(인게임 회색 부연 줄 — 10-04 C114, 서술 결과엔 영향 없음)
	const rest = tokens.slice(tokens.indexOf(textToken) + 1);
	const handlers = [];
	const reminders = [];
	for (let k = 0; k < rest.length; k++) {
		const name = rest[k].raw ?? "";
		if (name === "reminderstring") { if (rest[k + 1]?.raw) reminders.push(rest[k + 1].raw); k++; continue; }
		const next = rest[k + 1]?.raw;
		if (next !== undefined && /^\d+$/.test(next)) {
			handlers.push({ name, statIndex: Number(next) - 1 });
			k++;
		}
	}
	// 조건과 문장 사이 표식 — gem_quality = 젬 "퀄리티로 인한 추가 효과" 전용 변형(PoE2 "Chains {0:+d} time", 일반 줄은 "{0}회 연쇄", 10-09 C244)
	const quality = tokens.slice(statCount, tokens.indexOf(textToken)).some((t) => t.raw === "gem_quality");
	const v = reminders.length ? { conditions, text: textToken.quoted, handlers, reminders } : { conditions, text: textToken.quoted, handlers };
	if (quality) v.quality = true;
	return v;
}

function parseFile(text, blocks) {
	const lines = text.split(/\r?\n/);
	let i = 0;
	while (i < lines.length) {
		const line = lines[i].trim();
		if (!line.startsWith("description")) { i++; continue; }
		i++;
		const statLine = lines[i]?.trim();
		const statMatch = statLine?.match(/^(\d+)\s+(.+)$/);
		if (!statMatch) continue;
		const stats = statMatch[2].trim().split(/\s+/).slice(0, Number(statMatch[1]));
		i++;
		const block = { stats, variants: { English: [] } };
		let lang = "English";
		while (i < lines.length) {
			const sectionLine = lines[i].trim();
			const langMatch = sectionLine.match(/^lang "(.+)"$/);
			if (langMatch) { lang = langMatch[1]; i++; continue; }
			// 블록 안 빈 줄은 건너뛴다 — 영어와 lang "Korean" 사이에 빈 줄이 낀 블록(PoE1 2 · PoE2 3개)은 여기서 끝나 한국어를 잃었다(10-13 C289,
			// 올로스의 결의 "최대 룬 수호의 {0}% 재생" · "현재 룬 수호와 동일한 가호"). 블록 끝은 다음 description(숫자 아닌 줄)이 정한다
			if (sectionLine === "") { i++; continue; }
			if (!/^\d+$/.test(sectionLine)) break; // 다음 description 등
			const count = Number(sectionLine);
			i++;
			const variants = [];
			for (let v = 0; v < count && i < lines.length; v++, i++) {
				const parsed = parseVariant(lines[i], stats.length);
				if (parsed) variants.push(parsed);
			}
			block.variants[lang] = variants;
		}
		blocks.push(block);
	}
}

// 파일 단위 파싱 캐시 — 같은 파일을 여러 서술기가 쓰면(PoE2 젬: 스킬마다 공용 파일 + 스킬 전용 파일) 매번 다시 파싱하지 않는다.
// 블록 배열은 서술기가 읽기만 하므로 공유해도 결과는 같다. 파일이 바뀌면(mtime) 다시 파싱한다.
const parsedCache = new Map();
// PoE2 키워드 색인(poe2-extract/common2 createKeywordIndex, 10-04 C112)도 원문 블록을 읽는다
export function parsedBlocks(path) {
	const mtime = fs.statSync(path).mtimeMs;
	const hit = parsedCache.get(path);
	if (hit && hit.mtime === mtime) return hit.blocks;
	const blocks = [];
	parseFile(decode(path), blocks);
	parsedCache.set(path, { mtime, blocks });
	return blocks;
}

function conditionMatches(condition, value) {
	if (condition === "#") return true;
	if (condition.includes("|")) {
		const [lo, hi] = condition.split("|");
		if (lo !== "#" && value < Number(lo)) return false;
		if (hi !== "#" && value > Number(hi)) return false;
		return true;
	}
	if (condition.startsWith("!")) return value !== Number(condition.slice(1));
	return value === Number(condition);
}

function formatValue(value) {
	if (Number.isInteger(value)) return String(value);
	return String(Math.round(value * 100) / 100);
}

/**
 * @param extraFiles 마지막에 파싱되어 최우선 적용되는 추가 설명 파일 (예: passive_skill_stat_descriptions)
 * @param options.fileOrder true 면 줄을 설명 파일 순서(앞 파일 → 뒤 파일, 파일 안 블록 순)로 놓는다 — 게임 · poe2db 젬 툴팁 순서
 *   (10-09 C242, 볼 라이트닝 "번개 피해"(stat_descriptions) → "0.2초마다"(active_skill_gem) → "감전"(skill) → "1.8미터"(전용 파일)).
 *   기본은 예전대로 스탯이 들어온 순서
 * @param options.keepLinks true 면 게임 링크 표기를 원문 그대로 둔다 — PoE2 는 거기서 키워드 Id 를 뽑은 뒤 스스로 정리한다
 * @param options.gemQuality "skip" = gem_quality 표식 변형을 건너뜀(젬 일반 줄) · "prefer" = 그 변형 먼저(퀄리티 줄) · 없으면 예전대로 구분 안 함(10-09 C244)
 */
export function createStatDescriber(fileDir, extraFiles = [], options = {}) {
	const blocks = [];
	// 뒤 파일이 앞 파일을 include 하는 구조 — 범용(stat) → 전용 순으로 파싱하고 뒤가 우선하도록 나중에 색인
	for (const name of [
		"metadata@statdescriptions@stat_descriptions.csd",
		"metadata@statdescriptions@gem_stat_descriptions.csd",
		"metadata@statdescriptions@active_skill_gem_stat_descriptions.csd",
		"metadata@statdescriptions@skill_stat_descriptions.csd",
		...extraFiles,
	]) {
		const path = /^([A-Za-z]:)?[\\/]/.test(name) ? name : fileDir + "/" + name; // 절대 경로 = 작업 폴더의 보조 설명 파일(10-13 C291)
		if (fs.existsSync(path)) for (const b of parsedBlocks(path)) blocks.push(b);
	}
	// stat id → 블록 (뒤에 파싱된 블록이 우선)
	const blockByStat = new Map();
	for (const block of blocks) {
		for (const stat of block.stats) blockByStat.set(stat, block);
	}
	const orderOf = new Map(blocks.map((b, i) => [b, i]));

	/** statValues: Map<statId, value> (표시 순서 유지) → 언어별 문장 배열 */
	//  고른 변형의 reminderstring Id 는 describe.reminders 에 결과와 같은 길이로 남긴다(마지막 호출 기준, 10-04 C115)
	// callOptions.gemQuality — 호출마다 덮어쓰기(PoE1 transform: 같은 서술기로 레벨 줄은 skip, 퀄리티 줄은 prefer, 10-10 C245)
	const describe = function describe(statValues, lang, callOptions = {}) {
		const gemQuality = callOptions.gemQuality ?? options.gemQuality;
		const consumed = new Set();
		const result = [];
		const reminders = [];
		const ords = [];
		describe.reminders = reminders;
		for (const [statId] of statValues) {
			if (consumed.has(statId)) continue;
			const block = blockByStat.get(statId);
			if (!block) { consumed.add(statId); continue; }
			block.stats.forEach((s) => consumed.add(s));
			if (block.variants.English?.length && block.variants.English.every((v) => isDevText(v.text))) continue;
			const values = block.stats.map((s) => statValues.get(s) ?? 0);
			if (values.every((v) => v === 0)) continue;
			const variants = block.variants[lang]?.length
				? block.variants[lang]
				: block.variants.English;
			// skip: 퀄리티 표식 변형을 건너뛴다 — 단, 블록에 그것밖에 없으면 그대로 쓴다(10-13 C294: 방패 돌진 상수 스탯 shield_charge_extra_distance 80
			// 의 설명이 gem_quality 표식 하나뿐이라 기본 칸에서 "최대 이동 거리 80% 증가" 가 통째로 빠졌다 — poe2db 는 기본 칸에 보인다)
			const nonQuality = variants.filter((v) => !v.quality);
			const pool = gemQuality === "skip" ? (nonQuality.length ? nonQuality : variants)
				: gemQuality === "prefer" ? [...variants.filter((v) => v.quality), ...variants.filter((v) => !v.quality)]
				: variants;
			const pick = (list) => list.find((v) => v.conditions.every((c, idx) => conditionMatches(c, values[idx])));
			let variant = pick(pool);
			if (!variant && lang !== "English") {
				// 한국어 파일 오류로 줄이 통째로 사라지지 않게 — 영어엔 줄이 있으면: 퀄리티 표식이 엉뚱한 변형에 붙은 것(PoE2 연발 사격
				//   "반복 시 주는 피해 50% 감폭")은 표식을 무시하고 고르고, 조건 자체가 틀린 것(그림자 습격)은 영어 줄을 쓴다
				const english = pick(block.variants.English.filter((v) => gemQuality !== "skip" || !v.quality));
				variant = english && (pick(variants) || english);
			}
			if (!variant) continue;
			const display = [...values];
			for (const h of variant.handlers) {
				const fn = HANDLERS[h.name];
				if (!fn) { unknownHandlers.add(h.name); continue; }
				if (h.statIndex >= 0 && h.statIndex < display.length) {
					display[h.statIndex] = fn(display[h.statIndex]);
				}
			}
			let sequential = 0;
			const text = variant.text
				// 게임 원문 오타 '{0%}' → '{0}%'(10-29 R10 — PoE2 지진 분쇄 퀄리티 한국어 줄이 자리표시자째 나왔다)
				.replace(/\{(\d+)%\}/g, "{$1}%")
				.replace(/\{(\d*)(?::([^}]*))?\}/g, (m, idx, spec) => {
					const position = idx === "" ? sequential++ : Number(idx);
					const value = display[position];
					if (value === undefined) return m;
					const formatted = formatValue(value);
					return spec && spec.includes("+") && value > 0 ? "+" + formatted : formatted;
				})
				.replace(/\\n/g, "\n");
			result.push(options.keepLinks ? text : showLinks(text));
			reminders.push(variant.reminders || []);
			ords.push(orderOf.get(block));
		}
		if (options.fileOrder && result.length > 1) {
			const idx = result.map((_, i) => i).sort((a, b) => ords[a] - ords[b] || a - b);
			describe.reminders = idx.map((i) => reminders[i]);
			return idx.map((i) => result[i]);
		}
		return result;
	};
	describe.reminders = [];
	return describe;
}

export function reportUnknownHandlers() {
	return [...unknownHandlers];
}

/**
 * 영어 모드 문장 배열 → 한국어 배열 역번역기. 스탯 설명의 영어/한국어 변형 텍스트를 토큰(플레이스홀더+고정숫자) 단위로 정렬해
 * PoB 고유 아이템 explicit 을 옮긴다. PoB 가 쪼갠 멀티라인 모드는 인접 라인을 합쳐 시도. 실패 라인은 영어 원문 유지.
 */
/**
 * @param options.keepLineBreaks 게임 설명이 여러 줄("…tree" + "통로" · 아세나스의 두 모드처럼)이고 PoB 도 같은 수의 줄로 쪼갰으면 한국어도 그 줄 수대로 낸다
 *   (10-04 C93). 끄면 예전처럼 공백으로 한 줄 — 고유 툴팁에서 두 옵션이 한 줄로 이어 보이고 영어 · 한국어 줄 수가 어긋났다(PoE1 171종).
 */
/**
 * 화면에 낼 글의 게임 링크 표기 "[Id|보이는 글자]" → 보이는 글자, "[Blind]" → Blind. 문자열 · 배열 · 객체를 속까지 바꾼다.
 * "[DNT]" · "[UNUSED]" 같은 대문자 개발 표식과 낱말이 여럿인 대괄호는 남긴다(unmark 와 다른 점).
 */
export function showLinks(value) {
	if (typeof value === "string") return showBrokenLinks(value.replace(/\[([^\]|]+)\|([^\]]+)\]/g, "$2").replace(/\[([A-Z][a-z][A-Za-z]*)\]/g, "$1"));
	if (Array.isArray(value)) return value.map(showLinks);
	if (value && typeof value === "object") return Object.fromEntries(Object.entries(value).map(([k, v]) => [k, showLinks(v)]));
	return value;
}

/** 게임 한국어 원문의 깨진 링크 — "[BlightThread역병 실낱]" · "Block막아낼]"(막대 · 여는 괄호 빠짐) · "[EnergyShield|에너지 보호막 400"(닫는 괄호 빠짐). 온전한 링크를 푼 뒤에 부른다 */
export const showBrokenLinks = (text) => text.replace(/\[?[A-Za-z]+([가-힣][^[\]]*)\]/g, "$1").replace(/\[[A-Za-z]+\|/g, "");

/** 게임에 안 나오는 개발용 글("[DNT] Supports bla" · "DNT-UNUSED …" · "DNT Maximum 15 Mushrooms")인가 */
export const isDevText = (text) => /^\[?DNT\b/.test(text || "");

/** 게임 원문 마크업 "[Id|보이는 글자]" → 보이는 글자, "[Id]" → Id(10-09 C210). */
export function unmark(text) {
	return showBrokenLinks(text.replace(/\[([^\]|]+)\|([^\]]+)\]/g, "$2")).replace(/\[([^\]|]+)\]/g, "$1");
}

export function createModTranslator(fileDir, extraFiles = [], options = {}) {
	const blocks = [];
	for (const name of [
		"metadata@statdescriptions@stat_descriptions.csd",
		"metadata@statdescriptions@gem_stat_descriptions.csd",
		"metadata@statdescriptions@active_skill_gem_stat_descriptions.csd",
		"metadata@statdescriptions@skill_stat_descriptions.csd",
		...extraFiles,
	]) {
		const path = /^([A-Za-z]:)?[\\/]/.test(name) ? name : fileDir + "/" + name; // 절대 경로 = 작업 폴더의 보조 설명 파일(10-13 C291)
		if (fs.existsSync(path)) for (const b of parsedBlocks(path)) blocks.push(b);
	}

	// 토큰 = 플레이스홀더({..}) 또는 숫자/범위(선행 +, 감싸는 괄호 포함). 둘 다 스켈레톤에서 sentinel 로 바꿔
	// 템플릿의 고정 숫자("2 seconds")도 PoB 라인 숫자와 정렬되게 한다.
	const TOKEN = /\+?\(?\{[^}]*\}\)?|\+?\(?-?\d[\d.\-]*\)?/g;
	// 원문 마크업 "[CrabTotem|Crab Totem]" · "[Ignite]" 은 보이는 글자만 남긴다(10-09 C210 — PoB 줄엔 마크업이 없어 뼈대가 안 맞았다:
	//   "Socketed Spells are Supported by level 20 Crab Totem" · "Brine Charge" 등 영어 그대로 남던 줄). 리마인더 색인도 같은 뼈대
	const skel = (text) => unmark(text).replace(/\\n/g, " ").replace(TOKEN, "").replace(/\s+/g, " ").trim();
	const tokensOf = (text) => unmark(text).replace(/\\n/g, " ").match(TOKEN) || [];
	const isPlaceholder = (token) => token.includes("{");

	// 영어 스켈레톤 → [{ enTokens, koText }] (먼저 등장한 순 — 고정 숫자가 PoB 줄과 맞는 첫 후보를 고른다, 아래 pick)
	const bySkeleton = new Map();
	// 정확 일치가 없을 때만 대소문자 무시(10-09 C210 — PoB "50% Chance to avoid being Stunned during Effect" ↔ 게임 "Avoid". 처음부터 무시하면
	//   "Bleeding cannot be inflicted on you" 가 대소문자만 다른 다른 설명으로 바뀌었다 — 출혈에 면역 → 출혈이 플레이어에게 유발될 수 없음)
	const byLowerSkeleton = new Map();
	for (const block of blocks) {
		const en = block.variants.English || [];
		const ko = block.variants.Korean || [];
		for (let k = 0; k < en.length; k++) {
			if (!ko[k]) continue;
			const key = skel(en[k].text);
			if (!key) continue;
			const entry = { enTokens: tokensOf(en[k].text), koText: ko[k].text };
			if (!bySkeleton.has(key)) bySkeleton.set(key, []);
			bySkeleton.get(key).push(entry);
			if (!byLowerSkeleton.has(key.toLowerCase())) byLowerSkeleton.set(key.toLowerCase(), []);
			byLowerSkeleton.get(key.toLowerCase()).push(entry);
		}
	}

	// 뼈대가 같은 후보 중 템플릿의 고정 숫자가 PoB 줄 숫자와 같은 첫 후보(10-29 R12 — 숫자를 지운 뼈대만 보면
	//   "25% chance to cause Bleeding on Hit"(local_chance_to_bleed_on_hit_25%) 가 "{0}% chance …" 보다 먼저라 (15-25)% 가 한국어로 '25%' 가 됐고,
	//   "per 20 Dexterity" 가 "per 10" 을 이겼다). 맞는 후보가 없으면 null — 틀린 숫자보다 영어 그대로가 낫다
	const bare = (token) => token.replace(/[+()]/g, "");
	const pick = (entries, pobTokens) =>
		(entries || []).find((e) => e.enTokens.length === pobTokens.length && e.enTokens.every((t, i) => isPlaceholder(t) || bare(t) === bare(pobTokens[i])));

	// 단일 라인 번역
	function translateLine(englishLine) {
		const pobTokens = tokensOf(englishLine);
		const entry = pick(bySkeleton.get(skel(englishLine)), pobTokens) || pick(byLowerSkeleton.get(skel(englishLine).toLowerCase()), pobTokens);
		if (!entry) return null;
		// 영어/PoB 토큰은 1:1 정렬 — 플레이스홀더 인덱스별 PoB 값 (고정 숫자는 무시)
		const valueByIndex = new Map();
		let seq = 0;
		entry.enTokens.forEach((enToken, i) => {
			if (!isPlaceholder(enToken)) return;
			const m = enToken.match(/\{(\d*)/);
			valueByIndex.set(m && m[1] !== "" ? Number(m[1]) : seq++, pobTokens[i]);
		});
		let koSeq = 0;
		return unmark(entry.koText)
			.replace(/\\n/g, "\n")
			.replace(/\+?\(?\{[^}]*\}\)?/g, (token) => {
				const m = token.match(/\{(\d*)/);
				const index = m && m[1] !== "" ? Number(m[1]) : koSeq++;
				if (!valueByIndex.has(index)) return "";
				// 한쪽에만 붙은 괄호는 틀의 글자다(10-13 C302 — 도박의 질주 "속성({0}% 감소~{1}% 증가)" 의 "(" 를 값 자리로 먹어
				//   "속성40% 감소~100% 증가)" 가 됐다, poedb 는 괄호 있음). 양쪽이 다 붙은 "({0})" 은 예전처럼 값으로 바꾼다
				const open = /^\+?\(/.test(token);
				const close = token.endsWith(")");
				const value = valueByIndex.get(index);
				return open === close ? value : open ? "(" + value : value + ")";
			})
			.split("\n")
			.map((part) => part.replace(/\s+/g, " ").trim())
			.filter(Boolean)
			.join("\n");
	}

	// 여러 explicit 라인을 한국어로 — PoB 가 한 모드를 여러 라인으로 쪼갠 경우(멀티라인) 합쳐서 시도.
	// 결과 배열은 원본과 길이가 다를 수 있다(합쳐진 모드는 한 줄). 실패 라인은 영어 원문 유지.
	return function translate(lines) {
		const result = [];
		for (let i = 0; i < lines.length; ) {
			let matched = false;
			// 단일 라인 우선, 실패 시에만 다음 라인들과 합쳐 시도 (멀티라인 모드)
			for (let window = 1; window <= Math.min(3, lines.length - i); window++) {
				const joined = lines.slice(i, i + window).join(" ");
				const ko = translateLine(joined);
				if (ko) {
					// 한국어 줄 수가 합친 영어 줄 수와 같을 때만 나눠 낸다(그 밖엔 한 줄 — 줄 맞춤이 깨지지 않게)
					const parts = ko.split("\n");
					if (options.keepLineBreaks && parts.length === window) result.push(...parts);
					else result.push(parts.join(" "));
					i += window;
					matched = true;
					break;
				}
			}
			if (!matched) {
				result.push(lines[i]);
				i++;
			}
		}
		return result;
	};
}

/**
 * 옵션 줄 → 인게임 리마인더(회색 부연) Id(10-04 C114). 번역기(createModTranslator)와 같은 영어 뼈대로 템플릿을 찾아
 * 그 템플릿의 reminderstring Id 를 돌려준다. 여러 줄로 쪼갠 모드(최대 3줄)는 마지막 줄에 붙인다(인게임도 모드 끝에 부연).
 * 반환: (lines) => lines 와 같은 길이의 Id 배열 배열
 */
export function createReminderIndex(fileDir, extraFiles = []) {
	const blocks = [];
	for (const name of [
		"metadata@statdescriptions@stat_descriptions.csd",
		"metadata@statdescriptions@gem_stat_descriptions.csd",
		"metadata@statdescriptions@active_skill_gem_stat_descriptions.csd",
		"metadata@statdescriptions@skill_stat_descriptions.csd",
		...extraFiles,
	]) {
		const path = /^([A-Za-z]:)?[\\/]/.test(name) ? name : fileDir + "/" + name; // 절대 경로 = 작업 폴더의 보조 설명 파일(10-13 C291)
		if (fs.existsSync(path)) for (const b of parsedBlocks(path)) blocks.push(b);
	}
	const TOKEN = /\+?\(?\{[^}]*\}\)?|\+?\(?-?\d[\d.\-]*\)?/g;
	// 번역기(createModTranslator)와 같은 뼈대 — 원문의 글자 그대로 "\n"(역슬래시+n) · 토큰 자리표시 \u0001(10-04 C127 검토 지적)
	const skel = (text) => unmark(text).replace(/\\n/g, " ").replace(TOKEN, "\u0001").replace(/\s+/g, " ").trim();
	const bySkeleton = new Map();
	const byLowerSkeleton = new Map(); // 번역기와 같은 대소문자 폴백(C210)
	for (const block of blocks) {
		for (const v of block.variants.English || []) {
			const key = skel(v.text);
			if (!key || bySkeleton.has(key)) continue;
			bySkeleton.set(key, v.reminders || []);
			if (!byLowerSkeleton.has(key.toLowerCase())) byLowerSkeleton.set(key.toLowerCase(), v.reminders || []);
		}
	}
	return (lines) => {
		const out = lines.map(() => []);
		for (let i = 0; i < lines.length; ) {
			let step = 1;
			for (let w = 1; w <= Math.min(3, lines.length - i); w++) {
				const key = skel(lines.slice(i, i + w).join(" "));
				const ids = bySkeleton.get(key) ?? byLowerSkeleton.get(key.toLowerCase());
				if (ids !== undefined) {
					out[i + w - 1] = [...ids];
					step = w;
					break;
				}
			}
			i += step;
		}
		return out;
	};
}
