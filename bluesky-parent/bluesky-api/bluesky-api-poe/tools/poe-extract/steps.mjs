// 갱신 단계 기록(두 게임 공용) — 배포로 끊긴 갱신이 처음부터가 아니라 끊긴 단계부터 이어 가게 한다.
//   한 번에 6분쯤 걸려 그 사이 배포가 거듭되면 끝나지 못했다. 앱(ExtractResume)이 다시 실행하면 이 기록이 끝난 단계를 건너뛴다.
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const TOOLS_DIR = path.join(path.dirname(fileURLToPath(import.meta.url)), "..");
const MAX_AGE_MS = 60 * 60 * 1000;

/** 갱신 스크립트 내용 — 배포로 파서가 바뀌었으면 앞 단계의 결과도 옛것이라 처음부터 다시 한다. */
function toolsHash() {
	const hash = crypto.createHash("sha256");
	const files = fs.readdirSync(TOOLS_DIR, { recursive: true }).map((f) => String(f).replaceAll("\\", "/"));
	for (const f of files.sort()) {
		if (f.includes("node_modules") || !/\.(mjs|lua)$/.test(f) || f.endsWith(".test.mjs")) continue;
		hash.update(f).update(fs.readFileSync(path.join(TOOLS_DIR, f)));
	}
	return hash.digest("hex");
}

export function openSteps(workDir, patch, { code = toolsHash(), now = Date.now } = {}) {
	const file = path.join(workDir, "extract-steps.json");
	const key = `${patch} ${code}`;
	let done = [];
	try {
		const saved = JSON.parse(fs.readFileSync(file, "utf8"));
		if (saved.key === key && now() - saved.at < MAX_AGE_MS) done = saved.done;
	} catch {
		// 기록이 없거나 깨졌다 — 처음부터
	}
	if (done.length) console.log(`\n끊긴 갱신을 이어서 합니다 — 끝난 단계 ${done.length}개는 건너뜁니다.`);
	return {
		/** 단계를 실행하고 끝나면 적는다. 실패(예외)한 단계는 적지 않는다. */
		run(name, action) {
			if (done.includes(name)) {
				console.log(`(${name} — 이미 끝남)`);
				return;
			}
			action();
			done.push(name);
			fs.mkdirSync(workDir, { recursive: true });
			fs.writeFileSync(file, JSON.stringify({ key, at: now(), done }));
		},
		/** 갱신이 끝났다 — 다음 갱신은 처음부터. */
		finish() {
			fs.rmSync(file, { force: true });
		},
	};
}
