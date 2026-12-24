// 공식 거래소 문구로 고유 옵션 한 줄 옮기기 — 번역기가 못 맞춘 줄의 대체 사전. PoE1 · PoE2 고유 파서가 같이 쓴다.
//   영어는 PoB 가 들고 있는 거래소 사전(TradeSiteStats.lua), 한국어는 카카오 거래소 사전(trade-stats.json) — 둘 다 같은 스탯 id 를 쓴다.
import fs from "node:fs";

const NUMBER = /[+-]?\(-?[\d.]+-+[\d.]+\)|[+-]?\d+(?:\.\d+)?/g;
const skeleton = (line) => line.replace(NUMBER, "#").replace(/[+-]#/g, "#").toLowerCase().trim();

/** 영어 줄 → 한국어 줄(못 찾으면 null)을 돌려주는 함수. 사전 파일이 없으면 늘 null */
export function createTradeLineKo(tradeStatsPath, tradeSiteStatsPath) {
	const koBySkeleton = new Map();
	try {
		const koById = new Map();
		for (const section of Object.values(JSON.parse(fs.readFileSync(tradeStatsPath, "utf8")))) {
			if (!section || typeof section !== "object") continue;
			for (const [text, id] of Object.entries(section)) if (typeof id === "string") koById.set(id, text);
		}
		const lua = fs.readFileSync(tradeSiteStatsPath, "utf8");
		for (const m of lua.matchAll(/\["id"\] = "([^"]+)"[^}]*?\["text"\] = "((?:[^"\\]|\\.)*)"/g)) {
			const ko = koById.get(m[1]);
			const en = m[2].replace(/\\n/g, "\n").replace(/\\(.)/g, "$1");
			if (ko && /[가-힣]/.test(ko) && !koBySkeleton.has(skeleton(en))) koBySkeleton.set(skeleton(en), ko);
		}
	} catch (e) {
		console.warn("거래소 문구 사전 없음 — 번역기가 못 맞춘 줄은 영어로 남는다:", e.message);
	}
	return (line) => {
		const ko = koBySkeleton.get(skeleton(line));
		if (!ko) return null;
		// 숫자가 둘 이상이면 한국어 어순에서 어느 자리인지 알 수 없다 → 하나일 때만
		const numbers = line.match(NUMBER) || [];
		const slots = ko.match(/[+-]?#/g) || [];
		if (numbers.length > 1 || numbers.length !== slots.length) return null;
		return ko.replace(/[+-]?#/, () => numbers[0]);
	};
}
