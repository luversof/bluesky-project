// 트리 노드 아이콘 시트 — 게임 DDS(Art/2DArt/SkillIcons/…)를 하나씩 받아 96px 로 줄이고 16열 격자 한 장으로 붙인다(magick montage).
// 본 트리(tree-sprites2) · 아틀라스(atlas-sprites2)가 같이 쓴다. 본 트리는 예전에 PoB 시트(128px)를 풀었는데 1.0 부터 PoB 시트가 49px 다.
// 출력: <data>/<outName>/skills-96.webp + index.json { icons: { "<아이콘 경로>": {s, x, y, w, h} } }
import { execFileSync } from "node:child_process";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { findImageMagick } from "../poe-extract/paths.mjs";
import { DATA_DIR, WORK_DIR, openLoader } from "./paths.mjs";

const SIZE = 96;
const COLS = 16;

export async function buildIconSheet({ treeFile, outName, tmpName, label }) {
	const OUT = path.join(DATA_DIR, outName);
	const TMP = path.join(WORK_DIR, tmpName);
	fs.mkdirSync(OUT, { recursive: true });
	fs.mkdirSync(TMP, { recursive: true });
	const magickDir = findImageMagick();
	if (!magickDir) {
		console.error(`[${label}] ImageMagick 이 없다 — 건너뜀(아이콘 없이 그려진다)`);
		return;
	}
	const MAGICK = magickDir === "PATH" ? "magick" : path.join(magickDir, "magick.exe");
	const tree = JSON.parse(fs.readFileSync(path.join(DATA_DIR, treeFile), "utf8"));
	const icons = [
		...new Set(
			Object.values(tree.nodes)
				.filter((n) => n.kind !== "mastery")
				.flatMap((n) => [n.icon, ...(n.options || []).map((o) => o.icon)])
				.filter(Boolean),
		),
	].sort();
	const loader = await openLoader();
	const pngs = [];
	const index = {};
	const missing = [];
	for (const icon of icons) {
		const key = crypto.createHash("sha1").update(icon).digest("hex").slice(0, 16);
		const png = path.join(TMP, key + ".png");
		if (!fs.existsSync(png)) {
			const buf = (await loader.get(icon)) || (await loader.get(icon.toLowerCase()));
			if (!buf) {
				missing.push(icon);
				continue;
			}
			const dds = path.join(TMP, key + ".dds");
			fs.writeFileSync(dds, buf);
			execFileSync(MAGICK, [dds, "-resize", `${SIZE}x${SIZE}!`, "-strip", png]);
			fs.rmSync(dds, { force: true });
		}
		const i = pngs.length;
		pngs.push(path.basename(png));
		index[icon] = { s: `skills-${SIZE}.webp`, x: (i % COLS) * SIZE, y: Math.floor(i / COLS) * SIZE, w: SIZE, h: SIZE };
	}
	// 파일 이름만 넘긴다(cwd = TMP) — 600개 넘는 전체 경로는 윈도 명령줄 길이 한도(32KB)를 넘는다
	execFileSync(
		MAGICK,
		["montage", ...pngs, "-background", "none", "-geometry", `${SIZE}x${SIZE}+0+0`, "-tile", `${COLS}x`, "-quality", "88", path.join(OUT, `skills-${SIZE}.webp`)],
		{ cwd: TMP },
	);
	fs.writeFileSync(path.join(OUT, "index.json"), JSON.stringify({ icons: index }));
	console.log(`[${label}] 아이콘 ${pngs.length}/${icons.length}(못 받음 ${missing.length}${missing.length ? ": " + missing.slice(0, 5).join(", ") : ""}) → ${OUT}`);
}
