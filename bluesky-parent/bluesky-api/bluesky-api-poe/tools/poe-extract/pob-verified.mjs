// PoB 소스(PoE1 pob-src · PoE2 pob2-src)를 점검하고, 실패하면 마지막으로 통과한 판으로 되돌린다 — run-all.mjs · run-all2.mjs 공용.
// 상류가 새 문법을 넣을 때마다(12-05 `?.`, 12-25 `const`) 갱신 한 번에 빌드 재계산 · 시뮬레이터 · 랭킹이 모두 멈췄다.
// 시험: node --test pob-verified.test.mjs
import { execFileSync } from "node:child_process";

const REF = "refs/bluesky/verified"; // 통과한 커밋 — 얕은 클론이라 참조로 붙잡아 두지 않으면 git 이 지울 수 있다

/**
 * @param root PoB 저장소 폴더
 * @param patch 표준 LuaJIT 용으로 고치기(되돌린 뒤 다시 입힌다)
 * @param verify 엔진 점검 — 실패하면 던진다
 * @throws 되돌릴 판이 없거나 되돌린 판도 점검에 실패하면 그 오류
 */
export function verifyOrRollBack(root, patch, verify) {
	const git = (...args) => execFileSync("git", ["-C", root, ...args], { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] }).trim();
	try {
		verify();
	} catch (e) {
		let good = null;
		try {
			good = git("rev-parse", "--verify", REF);
		} catch {
			// 아직 통과한 판이 없다
		}
		if (!good || good === git("rev-parse", "HEAD")) throw e;
		console.warn(`⚠ 새 PoB 소스가 점검에 실패해 마지막으로 통과한 판(${git("log", "-1", "--format=%cs %h", REF)})으로 되돌립니다: ${String(e.message).split("\n")[0]}`);
		git("reset", "--hard", REF);
		patch();
		verify();
	}
	git("update-ref", REF, "HEAD");
}
