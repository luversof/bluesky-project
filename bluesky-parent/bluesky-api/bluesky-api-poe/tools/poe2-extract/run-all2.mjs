// PoE2 데이터 파이프라인 전체 실행 — 한 번 실행으로 끝나야 한다(수동 복구 절차를 사용자에게 넘기지 않는다).
// 사용: node run-all2.mjs   (작업 폴더 무관, 산출물 ~/.poe-gamedata/poe2)
//   1) 최신 PoE2 패치 버전 확인(패치 서버) → config.json 의 patch 갱신
//   2) 테이블 추출 → 스탯 설명 파일 → 파서들(베이스 → 젬 → 옵션 → 증강물 → 고유 → 트리)
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import net from "node:net";
import path from "node:path";
import { npm } from "../poe-extract/paths.mjs";
import { verifyOrRollBack } from "../poe-extract/pob-verified.mjs";
import { openSteps } from "../poe-extract/steps.mjs";
import { DAT_LIB, POE1_TOOLS, REPO_DIR, WORK_DIR } from "./paths.mjs";

// 추출 라이브러리는 PoE1 폴더 node_modules 를 같이 쓴다. k8s 파드는 이미지에 node_modules 가 없어(git 밖) PoE1 갱신 전엔 비어 있다 → 없으면 먼저 받는다
if (!fs.existsSync(DAT_LIB)) {
	console.log("===== bootstrap: PoE1 폴더 npm install (추출 라이브러리) =====");
	npm("install --no-audit --no-fund", POE1_TOOLS);
}

/** 패치 서버(patch.pathofexile2.com:13060)에 [1,6] 을 보내면 CDN 주소가 UTF-16 으로 온다 → { base, version, kakao }.
 *  해외는 GGG(…/patch/1.0.0.4/), 한국 IP 는 카카오(…kakaogames.com/production/patch/1.0.0.4.3/). 응답이 없으면 null.
 *  번호 앞자리를 못박지 않는다 — 1.0 출시 때 "0." · "4." 만 알아봐 응답을 버리고 옛 번들을 새 스키마로 읽다 죽었다(12-16). */
function patchServer() {
	return new Promise((resolve) => {
		const s = net.connect(13060, "patch.pathofexile2.com", () => s.write(Buffer.from([1, 6])));
		let buf = Buffer.alloc(0);
		const done = () => {
			for (const off of [0, 1]) {
				const text = buf.subarray(off).toString("utf16le");
				const m = text.match(/(https?:\/\/[^\s\u0000]*?\/patch\/(\d+\.\d+\.\d+\.\d+(?:\.\d+)?)\/)/);
				if (m) return resolve({ base: m[1], version: m[2], kakao: m[1].includes("kakaogames.com") });
			}
			resolve(null);
		};
		s.on("data", (d) => {
			buf = Buffer.concat([buf, d]);
			if (buf.length > 64) s.end();
		});
		s.on("close", done);
		s.on("error", () => resolve(null));
		setTimeout(() => s.destroy(), 10000);
	});
}

const step = (name, file) =>
	steps.run(file, () => {
		const t0 = Date.now();
		console.log(`\n=== ${name} ===`);
		execFileSync(process.execPath, [path.join(REPO_DIR, file)], { stdio: "inherit", cwd: REPO_DIR });
		console.log(`(${name} ${((Date.now() - t0) / 1000).toFixed(1)}초)`);
	});

const configPath = path.join(REPO_DIR, "config.json");
const config = JSON.parse(fs.readFileSync(configPath, "utf8"));
// 받는 곳 = 패치 서버가 알려 준 CDN 그대로(10-12 C260 — PoE1 이 최신 버전을 확인해 받듯이). 예전엔 카카오 응답이면 경고만 하고 GGG 4.5.5.4 로
//   받았는데, GGG 가 새 핫픽스(0.5.5e)로 옛 패치 폴더를 내리자 캐시 없는 PC 에서 404(번들 29). 카카오 0.A.B.C.D ↔ GGG 4.A.B.C
//   (0.5.5.4.2 ↔ 4.5.5.4 — 지금까지 받은 데이터와 같다): patch 는 GGG 식 번호(앞서 해보기 4.x, 정식 1.x — "3." 이 아니면 라이브러리가 PoE2 로 읽는다)로 두고,
//   실제 주소는 cdn(cdn-redirect.mjs 가 번들 주소를 바꾼다), 표시용 번호는 cdnVersion.
const info = await patchServer();
if (info) {
	// 1.0 부터 카카오와 GGG 가 같은 번호를 쓴다(1.0.0.4.3 ↔ 1.0.0.4) — 앞서 해보기 때만 0.x ↔ 4.x
	const patch = info.kakao ? info.version.split(".").slice(0, 4).join(".").replace(/^0\./, "4.") : info.version;
	const cdn = info.kakao ? info.base : null;
	const before = { patch: config.patch, cdn: config.cdn || null, cdnVersion: config.cdnVersion || null };
	config.patch = patch;
	if (cdn) {
		config.cdn = cdn;
		config.cdnVersion = info.version;
	} else {
		delete config.cdn;
		delete config.cdnVersion;
	}
	if (before.patch !== config.patch || before.cdn !== (config.cdn || null) || before.cdnVersion !== (config.cdnVersion || null)) {
		fs.writeFileSync(configPath, JSON.stringify(config, null, 2) + "\n");
		// 같은 4.x 번호라도 받는 곳 · 빌드(카카오 다섯째 자리)가 바뀌면 캐시의 색인 · 번들이 옛것 — 비운다(라이브러리가 새로 받는다)
		if (before.patch === config.patch) fs.rmSync(path.join(WORK_DIR, ".cache", config.patch), { recursive: true, force: true });
		console.log(`[poe2] 패치 ${before.patch}${before.cdnVersion ? " (" + before.cdnVersion + ")" : ""} → ${config.patch}${config.cdnVersion ? " (카카오 CDN " + config.cdnVersion + ")" : ""}`);
	} else {
		console.log(`[poe2] 패치 ${config.patch}${config.cdnVersion ? " (카카오 CDN " + config.cdnVersion + ")" : ""} (최신)`);
	}
} else {
	console.log(`[poe2] 패치 ${config.patch} (패치 서버 응답이 없거나 버전을 못 읽음 — 설정값 그대로)`);
}

// 끊겼다 이어서 하는 갱신이면 끝난 단계를 건너뛴다. 받는 곳(카카오 다섯째 자리)까지 같아야 한다
const steps = openSteps(WORK_DIR, `${config.patch} ${config.cdnVersion || ""}`);
step("테이블 추출", "extract.mjs");
step("스탯 설명 파일", "export-files.mjs");
step("스킬 전용 스탯 설명", "export-skill-desc.mjs");
step("베이스 아이템", "parse-items2.mjs");
step("젬", "parse-gems2.mjs");
step("레어 이름 낱말", "rare-names2.mjs"); // 빌드 요약 레어 이름 한국어(10-04 C144)
step("옵션", "parse-mods2.mjs");
step("옵션 문장표", "parse-stat-lines2.mjs"); // 빌드 요약 옵션 줄 한국어(PoE1 과 같다)
step("경로석 옵션", "parse-waystone-mods2.mjs");
step("증강물(룬·영혼 핵)", "parse-augments2.mjs");
// 빌드 엔진(PoB-PoE2) 소스 — 빌드 재계산뿐 아니라 고유 파서도 쓴다(Lua 코드로 만들어지는 고유 8종을 엔진이 덤프) → 파서보다 먼저.
//   실패해도 계속 간다(고유는 파일에서 읽은 것만, 빌드 재계산만 안 된다).
try {
	steps.run("pob-unique-db", () => {
	const t0 = Date.now();
	console.log("\n=== 빌드 엔진(PoB-PoE2) 소스 · 고유 DB 덤프 ===");
	execFileSync(process.execPath, [path.join(REPO_DIR, "patch-pob2.mjs"), "--update"], { stdio: "inherit", cwd: REPO_DIR });
	const winget = path.join(os.homedir(), "AppData", "Local", "Programs", "LuaJIT", "bin", "luajit.exe");
	const out = execFileSync(fs.existsSync(winget) ? winget : "luajit", [path.join(REPO_DIR, "..", "poe2-pob", "dump-uniques2.lua"), path.join(WORK_DIR, "pob-unique-db.json")], {
		cwd: path.join(WORK_DIR, "pob2-src", "src"),
		encoding: "utf8",
		timeout: 120000,
	});
	const n = (out.match(/@@DUMP@@(\d+)/) || [])[1];
	if (!n) throw new Error("고유 DB 덤프 결과 없음");
	console.log(`고유 DB 덤프 ${n}종 (${((Date.now() - t0) / 1000).toFixed(1)}초)`);
	});
} catch (e) {
	console.warn(`[poe2] ⚠ 빌드 엔진 준비 실패 — 고유는 파일에서 읽은 것만, 빌드 재계산은 안 된다: ${String(e.message).split("\n")[0]}`);
}
// 거래소 스탯 사전 · 지금 리그(빌드 화면 아이템 → 거래소 검색 링크, 10-08) — 네트워크 단계라 비치명(실패하면 기존 파일로).
try {
	step("거래소 스탯 사전", "trade-stats2.mjs");
} catch (e) {
	console.warn(`[poe2] ⚠ 거래소 스탯 사전 갱신 실패 — 기존 파일로 계속: ${String(e.message).split("\n")[0]}`);
}
for (const [name, file] of [["고유 아이템", "parse-uniques2.mjs"], ["패시브 트리", "parse-tree2.mjs"], ["아틀라스 트리", "parse-atlas2.mjs"]]) {
	if (fs.existsSync(path.join(REPO_DIR, file))) step(name, file);
}
// 그림은 파서가 만든 JSON 에 image 를 붙이므로 맨 끝(처음 실행은 약 2분, 이후엔 바뀐 것만)
step("아이템 그림", "icons2.mjs");
step("트리 노드 아이콘", "tree-sprites2.mjs");
step("아틀라스 노드 아이콘", "atlas-sprites2.mjs");
step("트리 툴팁 머리 띠", "ui-assets2.mjs"); // PoE2 4K 패시브 머리 띠(10-23 Q60)
// 고유 로어(플레이버)·요구 레벨 — 위키(poe2wiki.net) + 게임 FlavourText(영·한) 매칭(wiki-uniques2 → PoE1 과 같은 runWikiUniques).
//   고유 JSON 을 다시 쓰는 단계(parse-uniques2·icons2) 뒤. 네트워크 단계라 비치명 — 실패하면 캐시로, 그것도 없으면 로어 없이 계속.
try {
	step("고유 로어·요구 레벨(위키)", "wiki-uniques2.mjs");
} catch (e) {
	console.warn(`[poe2] ⚠ 고유 로어·요구 레벨 채우기 실패 — 로어 없이 계속: ${String(e.message).split("\n")[0]}`);
}
// 젬 스펙 시즌 보관(랭킹의 "스펙 변경" 칸) — PoB 소스를 받고 젬 목록을 만든 뒤. 그 칸에만 쓰여 비치명
try {
	step("젬 스펙(시즌 비교)", "gem-specs2.mjs");
} catch (e) {
	console.warn(`[poe2] ⚠ 젬 스펙 실패 — 스펙 변경 칸만 옛것: ${String(e.message).split("\n")[0]}`);
}
// 제작 화면(/poe2/craft) — 옵션 · 징조 · 화폐 · 에센스(parse-craft2), 화폐 그림, 화폐 시세. 제작 화면에만 쓰여 비치명
for (const [name, file] of [["제작 데이터", "parse-craft2.mjs"], ["제작 화폐 그림", "currency-icons2.mjs"], ["화폐 시세(poe.ninja)", "fetch-ninja-prices2.mjs"]]) {
	try {
		step(name, file);
	} catch (e) {
		console.warn(`[poe2] ⚠ ${name} 실패 — 기존 파일로 계속: ${String(e.message).split("\n")[0]}`);
	}
}
// 빌드 재계산 엔진(PoB-PoE2) — 상류 최신으로 받아 표준 LuaJIT 용으로 고치고(patch-pob2) 표본을 계산해 본다(verify-engine2).
//   실패해도 데이터는 멀쩡하다(빌드 화면의 재계산만 안 된다) — 경고로 남기고 끝낸다.
try {
	const t0 = Date.now();
	console.log("\n=== 빌드 엔진(PoB-PoE2) 점검 ===");
	const run = (file) => () => execFileSync(process.execPath, [path.join(REPO_DIR, file)], { stdio: "inherit", cwd: REPO_DIR });
	// 상류가 바뀌면 자체 시험까지 몇 분 걸린다 — 끊긴 갱신이 다시 돌지 않게 단계로 적는다
	steps.run("verify-engine2.mjs", () => {
		verifyOrRollBack(path.join(WORK_DIR, "pob2-src"), run("patch-pob2.mjs"), run("verify-engine2.mjs"));
	});
	console.log(`(엔진 점검 ${((Date.now() - t0) / 1000).toFixed(1)}초)`);
} catch (e) {
	console.warn(`[poe2] ⚠ 빌드 엔진 단계 실패 — 데이터는 정상, 빌드 재계산만 안 된다: ${String(e.message).split("\n")[0]}`);
}
// poe.ninja 실빌드(시뮬레이터 /poe2/sim) — 아키타입 집계(fetch-ninja-builds2) → 실빌드 출발점(fetch-ninja-start2, 엔진 재계산이라 api-poe 필요).
//   네트워크(ninja 레이트리밋)·엔진 의존이라 비치명 — 실패하면 기존 파일로 계속, 출발점은 끊겨도 다음 갱신이 이어서 채운다.
for (const [name, file] of [["poe.ninja 실빌드 집계", "fetch-ninja-builds2.mjs"], ["poe.ninja 실빌드 출발점", "fetch-ninja-start2.mjs"]]) {
	try {
		step(name, file);
	} catch (e) {
		console.warn(`[poe2] ⚠ ${name} 실패 — 기존 파일로 계속: ${String(e.message).split("\n")[0]}`);
	}
}
steps.finish();
console.log("\n[poe2] 전체 완료");
