// PoB-PoE2 엔진 점검 — patch-pob2.mjs 뒤에 합성 표본(engine-sample.xml, 워리어/타이탄 — 실제 PoB 코드 아님)을 calc.lua 로 계산해
// @@POB_RESULT@@ 가 나오고 핵심 스탯(생명력·DPS)이 0 보다 큰지 본다. 문법 되돌리기가 하나라도 빠지면 로드 단계에서 죽어 여기서 드러난다.
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { REPO_DIR, WORK_DIR } from "./paths.mjs";

const src = path.join(WORK_DIR, "pob2-src", "src");
const winget = path.join(os.homedir(), "AppData", "Local", "Programs", "LuaJIT", "bin", "luajit.exe");
const luajit = fs.existsSync(winget) ? winget : "luajit";
const calc = path.join(REPO_DIR, "..", "poe-pob", "calc.lua");
const sample = path.join(REPO_DIR, "engine-sample.xml");
function compute(xmlPath) {
	const out = execFileSync(luajit, [calc, xmlPath], { cwd: src, encoding: "utf8", timeout: 120000 });
	const line = out.split(/\r?\n/).find((l) => l.startsWith("@@POB_RESULT@@"));
	if (!line) {
		const err = out.split(/\r?\n/).find((l) => l.startsWith("@@POB_ERROR@@")) || out.slice(-400);
		console.error(`[pob2 엔진] 계산 실패: ${err}`);
		process.exit(1);
	}
	return JSON.parse(line.slice("@@POB_RESULT@@".length));
}
const r = compute(sample);
if (!(r.Life > 0) || !(r.CombinedDPS > 0)) {
	console.error(`[pob2 엔진] 수치 이상: Life ${r.Life} · CombinedDPS ${r.CombinedDPS}`);
	process.exit(1);
}
// 무기 세트 바꾸기(Poe2WeaponSets.withSet 과 같은 속성)가 엔진에 먹는가 — 상류가 저장 형식을 바꾸면 오류 없이 같은 세트를 두 번 재게 된다
//   (0.25 가 useSecondWeaponSet → weaponSet 으로 바꿔 시뮬레이터 개선이 0% 였다). 세트 2 에 피해를 더한 무기를 쥐여 DPS 가 달라야 한다
//   (빈손이면 그 스킬을 못 써 PoB 가 스스로 세트 1 로 돌아간다).
const set2 = path.join(os.tmpdir(), `engine-sample-set2-${process.pid}.xml`);
const sampleXml = fs.readFileSync(sample, "utf8");
const weapon = sampleXml.match(/<Item id="2">[\s\S]*?<\/Item>/)[0].replace('id="2"', 'id="5"').replace("</Item>", "Adds 500 to 1000 Physical Damage\n</Item>");
fs.writeFileSync(
	set2,
	sampleXml
		.replaceAll('useSecondWeaponSet="false"', 'weaponSet="2" useSecondWeaponSet="true"')
		.replace("<ItemSet", weapon + "\n<ItemSet")
		.replace('<Slot itemId="2" name="Weapon 1"/>', '$&<Slot itemId="5" name="Weapon 1 Swap"/>'),
);
const r2 = compute(set2);
// 가이드도 세트 2 표본으로 — 칸을 비웠다 되돌린 뒤 기준선이 어긋나면 스스로 실패한다(PoB 가 계산하며 빌드를 고치면 시뮬레이터가 아무것도 못 고친다)
const guide = execFileSync(luajit, [path.join(REPO_DIR, "..", "poe2-pob", "guide2.lua"), set2, "-", "0/40"], { cwd: src, encoding: "utf8", timeout: 300000, maxBuffer: 64 * 1024 * 1024 });
fs.rmSync(set2, { force: true });
if (!guide.includes("@@POB_GUIDE@@")) {
	console.error(`[pob2 엔진] 가이드 실패: ${guide.split(/\r?\n/).find((l) => l.startsWith("@@POB_ERROR@@")) || guide.slice(-400)}`);
	process.exit(1);
}
if (r2.CombinedDPS === r.CombinedDPS) {
	console.error(`[pob2 엔진] 무기 세트를 바꿔도 값이 같다(DPS ${r.CombinedDPS}) — PoB 저장 형식이 바뀌었는지 ItemsTab.lua 의 ItemSet 속성을 확인`);
	process.exit(1);
}
console.log(`[pob2 엔진] 점검 통과 — 표본 Life ${r.Life} · CombinedDPS ${Math.round(r.CombinedDPS)} · Spirit ${r.Spirit} · 스탯 ${Object.keys(r).length}개`);

// PoB 자체 시험(spec/System, 약 900건·1분 45초) — 상류 커밋이 바뀌었을 때만(또는 --spec). 문법 되돌리기가 계산 의미를 바꾸지 않았는지의 근거.
//   09-30 첫 실행: 통과 900 · 실패 2 · 보류 19. 실패 2건은 상류 시험 자체의 결함(TradeQueryRequests — 코드는 launch:DownloadPage 메서드 호출,
//   시험 대역은 일반 함수라 인자가 한 칸 밀린다; 우리가 손대지 않은 파일)이라 알려진 실패로 뺀다.
//   12-16 v0.26.0: Fox Idol(데이터 문구 "Other Idols socketed…" 를 파서가 모른다 — 시험 셋) · Corrupted Blood · Flame Breath 는 dev 에 수정 커밋이 있는 상류 결함.
//   12-25 v0.28.0: "Bases renamed in 1.0" — 시험은 Runemastered Torment Jacket 을 기대하는데 상류 데이터(Data/Bases/body.lua)에 그 베이스가 없다.
const KNOWN_UPSTREAM_FAIL = /^TradeQueryRequests > |Fox Idol locally|Darkness Enthroned|Test corrupted blood config|Flame Breath attack speed scales DPS|TestItemParse > Bases renamed in 1\.0/;
// pod 안에서 PoE1 갱신과 겹치면 10분을 넘긴다(12-25) — 관리 화면은 "약 20분" 이라고 알린다
const SPEC_TIMEOUT_MS = 40 * 60000;
const root = path.join(WORK_DIR, "pob2-src");
const head = execFileSync("git", ["-C", root, "rev-parse", "--short", "HEAD"], { encoding: "utf8" }).trim();
const stamp = path.join(WORK_DIR, "pob2-spec-verified.txt");
const last = fs.existsSync(stamp) ? fs.readFileSync(stamp, "utf8").trim() : "";
if (head !== last || process.argv.includes("--spec")) {
	const specDir = path.join(root, "spec", "System");
	const specs = fs.readdirSync(specDir).filter((f) => f.endsWith("_spec.lua")).map((f) => "../spec/System/" + f);
	const t0 = Date.now();
	let text, stopped = "";
	try {
		text = execFileSync(luajit, [path.join(REPO_DIR, "pob2-spec-runner.lua"), ...specs], { cwd: src, encoding: "utf8", timeout: SPEC_TIMEOUT_MS, maxBuffer: 64 * 1024 * 1024 });
	} catch (e) {
		text = String(e.stdout || "");
		if (e.code === "ETIMEDOUT") stopped = `시간 초과(${SPEC_TIMEOUT_MS / 60000}분) — 실패한 것이 아니라 끝까지 못 돌았다`;
	}
	const sum = text.split(/\r?\n/).find((l) => l.startsWith("@@SPEC@@"));
	const fails = text.split(/\r?\n/).filter((l) => l.startsWith("@@FAIL@@")).map((l) => l.slice(8));
	const unexpected = fails.filter((l) => !KNOWN_UPSTREAM_FAIL.test(l));
	console.log(`[pob2 엔진] PoB 자체 시험(${head}): ${sum ? sum.slice(8) : stopped || "요약 없음"} · 알려진 상류 실패 ${fails.length - unexpected.length} · 새 실패 ${unexpected.length} (${((Date.now() - t0) / 1000).toFixed(0)}초)`);
	if (!sum || unexpected.length) {
		for (const f of unexpected.slice(0, 10)) console.error("  " + f.slice(0, 300));
		process.exit(1);
	}
	fs.writeFileSync(stamp, head + "\n");
}
