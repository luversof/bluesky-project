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
