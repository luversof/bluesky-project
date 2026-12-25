// 실빌드 코드 한 개를 우리 PoE2 엔진으로 재기 — 새로 받을 때(fetch-ninja-start2)와 엔진 판이 바뀌어 다시 잴 때(remeasure-members2)가 같이 쓴다.
import fs from "node:fs";
import path from "node:path";
import { decodePob, encodePob } from "../poe-extract/ninja-normalize.mjs";
import { WORK_DIR } from "./paths.mjs";

process.env.NODE_TLS_REJECT_UNAUTHORIZED = "0"; // 로컬 api 자가서명 인증서
const API = process.env.POE_API_BASE ?? "https://localhost:40135"; // k8s pod 은 values.yaml 에서 지정

/** 이만큼도 못 버티는 빌드는 대표가 되지 못한다(임포트 손실로 방어가 날아간 것). */
export const MIN_VIABLE_EHP = 3000;
export const viable = (m) => m.dps > 0 && m.ehp >= MIN_VIABLE_EHP;

/** 계산 규칙이 값을 바꾸게 고쳐지면 올린다 — 1 = 옛 코드의 퀘스트 보상을 되살림(Poe2QuestRewards). */
const RULES = 1;

/** API 가 **지금 계산에 쓰는** 엔진의 판 — 데이터 갱신 중에는 받아 둔 소스(work)가 더 새것일 수 있어 API 와 같은 폴더를 본다. */
export function engineVersion() {
	const dir = process.env.POE2_POB_SRC_DIR || path.join(WORK_DIR, "pob2-src");
	const version = fs.readFileSync(path.join(dir, "changelog.txt"), "utf8").match(/VERSION\[([^\]]+)\]/);
	if (!version) throw new Error(`엔진 판을 못 읽음: ${dir}/changelog.txt`);
	return `${version[1]}/${RULES}`;
}

/** 저장 스탯(PlayerStat)을 엔진 계산값으로 — 있는 키만 값을 바꾼다(PoE2 요약·재계산 대조가 저장값을 기준으로 삼는다). */
function withComputedStats(xml, v) {
	return xml.replace(/<PlayerStat\b([^>]*)\/>/g, (tag, attrs) => {
		const stat = (attrs.match(/\bstat="([^"]+)"/) || [])[1];
		if (!stat || v[stat] == null || !Number.isFinite(v[stat])) return tag;
		return tag.replace(/\bvalue="[^"]*"/, `value="${v[stat]}"`);
	});
}

/** 코드 → { dps, ehp, life, es, code(저장 스탯이 잰 값) }. 엔진이 못 재면 null. */
export async function measure(code) {
	const r = await fetch(`${API}/api/poe2/build/recalc`, { method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" }, body: "code=" + encodeURIComponent(code) });
	if (!r.ok) return null;
	const j = await r.json();
	if (!j.available || j.error || !j.rows?.length) return null;
	const v = Object.fromEntries(j.rows.filter((x) => x.computed != null).map((x) => [x.key, x.computed]));
	return { dps: v.CombinedDPS || v.FullDPS || 0, ehp: v.TotalEHP || 0, life: v.Life, es: v.EnergyShield, code: encodePob(withComputedStats(decodePob(code), v)) };
}
