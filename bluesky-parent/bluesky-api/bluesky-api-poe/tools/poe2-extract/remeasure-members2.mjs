// 저장된 실빌드를 지금 엔진으로 다시 재기 — PoB-PoE2 판이 바뀌면(게임 패치 포함) 예전에 잰 DPS·EHP 와 "중앙값에 가장 가까운 한 명" 이 낡는다.
//   poe.ninja 는 부르지 않는다. 아키타입마다 잰 엔진 판을 적어, 같은 판이면 아무것도 하지 않고 배포로 끊기면 남은 것부터 잇는다.
// 사용: node remeasure-members2.mjs   (Poe2NinjaSyncService 가 주기마다 부른다)
import fs from "node:fs";
import path from "node:path";
import { remeasure } from "../poe-extract/start-builds.mjs";
import { MEMBERS_PATH, consensusStale, writeConsensus } from "./archetype-consensus2.mjs";
import { engineVersion, measure, viable } from "./engine-measure2.mjs";

const DIR = path.dirname(MEMBERS_PATH);
const startsPath = path.join(DIR, "ninja-start-builds2.json");
if (!fs.existsSync(MEMBERS_PATH) || !fs.existsSync(startsPath)) process.exit(0);

const read = (file) => JSON.parse(fs.readFileSync(file, "utf8"));
/** 쓰는 도중에 끊겨도 옛 파일이 남게 — 실빌드는 다시 받을 수 없다. */
const write = (file, text) => { fs.writeFileSync(`${file}.tmp`, text); fs.renameSync(`${file}.tmp`, file); };

// 트리 판이 바뀌면 옛 길로 만든 공통 트리는 대부분 끊긴다 — 엔진이 필요 없어 먼저 한다
if (consensusStale()) console.log(`[remeasure2] 공통 특성을 다시 만들었다: 아키타입 ${writeConsensus()}개`);

const members = read(MEMBERS_PATH), starts = read(startsPath);
const { archetypes } = read(path.join(DIR, "ninja-archetypes2.json"));
const engine = engineVersion();
const done = await remeasure({
	starts, members, archetypes, engine, measure, viable,
	save: () => { write(MEMBERS_PATH, JSON.stringify(members)); write(startsPath, JSON.stringify(starts, null, 1)); },
	stillCurrent: () => engineVersion() === engine,
});
if (done) console.log(`[remeasure2] 엔진 ${engine} 로 아키타입 ${done}개를 다시 쟀다`);
