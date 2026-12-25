// 아키타입 대표 실빌드 고르기(두 게임 공용) — fetch-ninja-seeds · fetch-ninja-start2 가 새로 잰 것과, 저장된 실빌드(ninja-archetype-members2.json)에서 되살리는 것이 같이 쓴다.
// 시험: node --test start-builds.test.mjs
const median = (a) => { const s = a.slice().sort((x, y) => x - y); return s.length ? s[Math.floor((s.length - 1) / 2)] : null; };

/** 재던 사람들 → (DPS, EHP) 로그 중앙값에 가장 가까운 한 명과 중앙값. */
export function representative(measured) {
	const medianDps = median(measured.map((m) => m.dps)), medianEhp = median(measured.map((m) => m.ehp));
	const dist = (m) => Math.hypot(Math.log(m.dps / medianDps), Math.log(m.ehp / medianEhp));
	const rep = measured.slice().sort((x, y) => dist(x) - dist(y))[0];
	return { rep, medianDps, medianEhp };
}

/** 출발점 파일 한 줄. */
export function startOf(measured, archetype, league, snapshot) {
	const { rep, medianDps, medianEhp } = representative(measured);
	return {
		league, snapshot, name: rep.name, level: rep.level,
		dps: rep.dps, ehp: rep.ehp, life: rep.life, es: rep.es,
		n: measured.length, medianDps, medianEhp, sample: archetype.sample, lean: archetype.lean,
		code: rep.code,
		alignV2: true,
	};
}

/**
 * 출발점이 빈 아키타입을 저장된 실빌드로 채운다 — poe.ninja 조회가 닫혀도 시뮬레이터 · 빌드 화면의 "실빌드에서 출발" 이 남게.
 * snapshot 을 비워 두어 조회가 되면 새로 잰다.
 * @returns 채운 수
 */
export function fillFromMembers(starts, members, archetypes) {
	let filled = 0;
	for (const a of archetypes) {
		const key = `${a.ascendancy}|${a.mainSkill}`;
		const measured = members.archetypes?.[key];
		if (starts[key] || !measured?.length) continue;
		starts[key] = startOf(measured, a, members.league, null);
		filled++;
	}
	return filled;
}

/**
 * 저장된 실빌드를 지금 엔진으로 다시 재고 대표를 다시 고른다 — 엔진 판(members.engines)이 다른 아키타입만, 하나 끝날 때마다 save.
 * 못 잰 사람은 옛 값을 두고, 한 명도 못 재면 엔진 문제로 보고 멈춘다. 아무도 못 버티는 아키타입은 피해라도 나오는 사람 중에서 고른다.
 * @returns 다시 잰 아키타입 수
 */
export async function remeasure({ starts, members, archetypes, engine, measure, viable, save, stillCurrent = () => true, parallel = 2 }) {
	const engines = (members.engines ??= {});
	let done = 0;
	for (const [key, list] of Object.entries(members.archetypes ?? {})) {
		if (engines[key] === engine || !list.length) continue;
		const results = [];
		for (let i = 0; i < list.length; i += parallel) results.push(...await Promise.all(list.slice(i, i + parallel).map((m) => measure(m.code))));
		if (results.every((r) => !r)) throw new Error(`${key}: 한 명도 재지 못했다`);
		if (!stillCurrent()) break; // 재는 사이 엔진이 바뀌었다 — 다음 실행이 새 판으로 처음부터
		members.archetypes[key] = list.map((m, i) => (results[i] ? { ...m, ...results[i] } : m));
		const measured = members.archetypes[key].filter((_, i) => results[i]);
		const pool = [viable, (m) => m.dps > 0].map((ok) => measured.filter(ok)).find((l) => l.length);
		const [ascendancy, mainSkill] = key.split("|");
		const archetype = archetypes[key] ?? { ascendancy, mainSkill };
		if (pool) starts[key] = { ...startOf(pool, archetype, members.league, starts[key]?.snapshot ?? null) };
		engines[key] = engine;
		save();
		done++;
	}
	return done;
}
