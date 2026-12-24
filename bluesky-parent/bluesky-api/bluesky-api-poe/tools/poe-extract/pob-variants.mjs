// PoB 고유 원문의 줄 고르기 표식 — {variant:…} · {version:…} · {group:…}. PoE1 · PoE2 고유 파서가 같이 쓴다.
//   (PoE1 원문도 3.30 부터 "Version:" · {group:} 를 쓴다 — 모르고 두면 옛 판 줄이 지금 줄과 함께 나온다)
const idSet = (raw, key) => {
	const m = raw.match(new RegExp(`\\{${key}:([^}]*)\\}`));
	return m ? new Set(m[1].split(",").map((s) => Number(s.trim())).filter((n) => Number.isFinite(n))) : null;
};

/** 줄에 붙은 표식. 없는 표식은 null */
export const selectorsOf = (raw) => ({ variants: idSet(raw, "variant"), versions: idSet(raw, "version"), groups: idSet(raw, "group") });

/** "Selected Variant Group: 1=3" → [1, 3], 다른 줄이면 null */
export function groupSelectionOf(line) {
	const m = line.match(/^Selected Variant Group:\s*(\d+)\s*=\s*(\d+)/);
	return m ? [Number(m[1]), Number(m[2])] : null;
}

/**
 * PoB Item.lua 의 CheckModLineVariant 규칙:
 *  - {version:..}: 선택 버전(기본 = 마지막 = Current)에 없으면 제외
 *  - {group:..} 이 있는 아이템: 줄의 그룹 중 하나라도 그 그룹의 선택 변형이 줄 variant 목록에 있으면 포함, 그룹 없는 variant 줄은 제외
 *  - 그 외: variant 없음 → 포함, 있으면 활성 변형(주 변형 + Alt 변형들) 중 하나와 겹치면 포함
 * lines 는 selectorsOf 의 세 값을 가진 객체들, groupSelection 은 원문이 지정한 그룹 → 변형.
 */
export function createVariantPicker({ lines, variantCount, versionCount, selectedVersion, groupSelection }) {
	const version = versionCount ? Math.max(1, Math.min(versionCount, selectedVersion || versionCount)) : null;
	const versionOk = (l) => !l.versions || (version != null && l.versions.has(version));

	// 그룹 → 변형 → 가능한 버전(0 = 전 버전)
	const groups = new Map();
	for (const l of lines) {
		if (!l.groups || !l.variants) continue;
		for (const g of l.groups) {
			if (!groups.has(g)) groups.set(g, new Map());
			for (const v of l.variants) {
				if (v < 1 || v > variantCount) continue;
				const versions = groups.get(g).get(v) || new Set();
				if (l.versions) for (const ver of l.versions) versions.add(ver);
				else versions.add(0);
				groups.get(g).set(v, versions);
			}
		}
	}
	const grouped = groups.size > 0;
	const eligible = (g, v) => {
		const versions = groups.get(g)?.get(v);
		return !!versions && (versions.has(0) || (version != null && versions.has(version)));
	};
	// PoB NormaliseVariantSelections: 지정 선택이 유효하면 쓰고, 아니면 그룹별 첫 가능 변형(다른 그룹과 중복 없이)
	const defaultGroups = new Map();
	const used = new Set();
	const pending = [];
	for (const g of [...groups.keys()].sort((a, b) => a - b)) {
		const sel = groupSelection?.get(g);
		if (sel && eligible(g, sel) && !used.has(sel)) { defaultGroups.set(g, sel); used.add(sel); } else pending.push(g);
	}
	for (const g of pending) {
		for (let v = 1; v <= variantCount; v++) {
			if (eligible(g, v) && !used.has(v)) { defaultGroups.set(g, v); used.add(v); break; }
		}
	}
	return {
		grouped,
		defaultGroups,
		/** 지금 판에서 고를 수 있는 변형인가(그룹 아이템만 가린다) */
		selectable: (v) => !grouped || [...groups.keys()].some((g) => eligible(g, v)),
		/** 기본 선택에서 그 변형의 그룹만 바꿔 끼운 선택 */
		groupsWith: (v) => {
			const sel = new Map(defaultGroups);
			for (const g of groups.keys()) if (eligible(g, v)) sel.set(g, v);
			return sel;
		},
		/** 그 변형 하나에만 붙은 지금 판의 줄 — 라벨을 못 옮긴 변형의 이름으로 쓴다(ownLinesKo) */
		ownLines: (v) => lines.filter((l) => l.variants?.size === 1 && l.variants.has(v) && versionOk(l)),
		includes: (l, active, groupSel = defaultGroups) => {
			if (!versionOk(l)) return false;
			if (grouped) {
				if (!l.groups) return !l.variants;
				return !!l.variants && [...l.groups].some((g) => groupSel.has(g) && l.variants.has(groupSel.get(g)));
			}
			return !l.variants || [...active].some((v) => l.variants.has(v));
		},
	};
}

/** 변형만의 줄(한국어)이 한두 줄이고 다 옮겨졌으면 이어서 이름으로, 아니면 null */
export const ownLinesKo = (ko) =>
	ko.length >= 1 && ko.length <= 2 && ko.every((l) => /[가-힣]/.test(l) && !/[A-Za-z]{3,}/.test(l)) ? ko.join(" · ") : null;
