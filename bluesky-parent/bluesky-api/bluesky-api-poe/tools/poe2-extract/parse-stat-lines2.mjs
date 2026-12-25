// PoE2 옵션 문장 전체(영 · 한 짝) → stat-lines.json. 방식은 PoE1(poe-extract/parse-stat-lines.mjs)과 같다.
// 사용법: node parse-stat-lines2.mjs (사전: extract.mjs)
import path from "node:path";
import { statLines } from "../poe-extract/parse-stat-lines.mjs";
import { CSD_CHAINS, stripMarkup } from "./common2.mjs";
import { FILES_DIR, loadConfig, writeJson } from "./paths.mjs";

const lines = statLines(CSD_CHAINS.passive.map((name) => path.join(FILES_DIR, name)), stripMarkup);
const file = writeJson("stat-lines.json", { patch: loadConfig().patch, lines });
console.log(`옵션 문장 ${lines.length}개 → ${file}`);
