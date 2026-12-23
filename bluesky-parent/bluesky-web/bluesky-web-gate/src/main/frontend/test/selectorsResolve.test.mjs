// 브라우저 스크립트가 찾는 선택자가 템플릿에 실제로 있는지 본다.
//
// 없는 id/속성을 찾는 코드는 조용히 죽는다 - 예외도 로그도 없고, 그 기능만 아무 일도 하지 않는다.
// 같은 성격의 실측 사례가 서버 쪽에도 있었다: tabsPortfolio.jte 의 정렬 헤더 8개가 존재하지 않는
// #tab-content 를 겨냥하고 있었고, 그건 그 조각 자체가 죽었다는 신호였다(HtmxTargetResolvesTest).
//
// 스크립트가 스스로 만들어 붙이는 마크업은 템플릿에 없는 게 정상이므로 사유와 함께 목록에 둔다.
// 목록에 있는데 실제로는 템플릿에 생겼다면 목록이 낡은 것이므로 그것도 알린다.
import assert from "node:assert/strict";
import test from "node:test";
import { readFileSync, readdirSync, statSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const HERE = dirname(fileURLToPath(import.meta.url));
const MAIN = resolve(HERE, "../..");
const JTE = join(MAIN, "jte");
const TS = join(HERE, "../src");

/** 스크립트가 직접 만들어 붙이는 마크업. 템플릿에 없는 것이 정상이다. */
const SCRIPT_CREATED = new Map([
	["simple-multi-style", "multiSelectInit.ts 가 주입하는 <style> 의 id"],
	["data-msd-wrap", "multiSelectDropdown.ts 가 만드는 드롭다운 껍데기"],
	["data-msd-panel", "multiSelectDropdown.ts 가 만드는 드롭다운 패널"],
	["data-msd-toggle", "multiSelectDropdown.ts 가 만드는 토글 버튼(aria-expanded 를 맞추기 위한 표식)"],
	["data-poe-chip", "poe/multiSelect.ts 가 만드는 칩"],
	["data-poe-msd-wrap", "poe/multiSelect.ts 가 만드는 껍데기"],
	["data-poe-msd-panel", "poe/multiSelect.ts 가 만드는 패널"],
	["data-year-toggle", "stockSimulator.ts 가 표 행을 만들며 붙인다"],
	["data-scenario-id", "stockSimulator.ts 가 시나리오 버튼을 만들며 붙인다"],
	["poeTreeEvalStale", "poe/tree.ts 가 만드는 표식"],
	["data-row-select-checkbox", "common.ts 가 선택 가능한 행(data-row-select)의 첫 칸에 만들어 넣는 체크박스"],
	["data-row-select-all", "common.ts 가 그 행들이 있는 표의 머리 줄 첫 칸에 만들어 넣는 전체 선택 체크박스"],
	["data-page-section-nav", "common.ts 가 만드는 화면 안 구역 막대(구역 표식은 data-page-section)"],
	["data-craft-calc-stale", "common.ts 가 결과 상자에 붙이는 흐림 표식(10-23 Q32)"],
	["data-craft-inv-move-to", "common.ts renderCraftInventory 가 보관함 행마다 만드는 탭 옮기기 고르개(10-23 Q22)"],
	["data-craft-armed", "common.ts 가 고른 화폐 단추에 붙인다(C477 — 고르고 아이템을 눌러 적용)"],
	["data-craft-hit", "common.ts 가 화폐 단추에 붙이는 목표 적중 확률 표(C494)"],
	["data-craft-inv-del", "common.ts 가 보관함 줄마다 만드는 지우기 단추(C518)"],
	["candleTooltipEl", "stock-charts.ts 가 만드는 주가 추이 툴팁(금액 자리수 정렬용 HTML 표, 2026-10-07)"],
]);

/**
 * 읽기만 하고 아무도 만들지 않는 것으로 확인된 것.
 *
 * 2026-09-14 에 비웠다 - 유일한 항목이던 data-overlay / data-overlay-close 는 기록만 해 둘 게 아니라
 * 코드를 걷어내는 쪽이 맞았다(모든 화면에서 클릭·ESC 마다 헛도는 전역 리스너 둘이었다).
 * 여기에 무언가를 새로 적고 싶어지면, 먼저 그 코드를 지울 수 없는지 보라.
 */
const KNOWN_DEAD = new Map([]);

function walk(dir, ext, out = []) {
	for (const name of readdirSync(dir)) {
		const p = join(dir, name);
		if (statSync(p).isDirectory()) walk(p, ext, out);
		else if (name.endsWith(ext)) out.push(p);
	}
	return out;
}

const templateBlob = walk(JTE, ".jte")
	.map((f) => readFileSync(f, "utf8"))
	.join("\n");

function definedInTemplates(name) {
	if (name.startsWith("data-")) return templateBlob.includes(name);
	return (
		templateBlob.includes(`id="${name}"`) || templateBlob.includes(`id = "${name}"`) ||
		// 컴포넌트에 넘기는 id(legendId = "donutLegend")
		templateBlob.includes(`Id = "${name}"`)
	);
}

/** 스크립트가 찾는 이름들. */
function referenced() {
	const found = new Map();
	for (const file of walk(TS, ".ts")) {
		const source = readFileSync(file, "utf8");
		const add = (name) => {
			if (!found.has(name)) found.set(name, file);
		};
		for (const m of source.matchAll(
			/getElementById\(\s*["']([A-Za-z0-9_-]+)["']/g,
		))
			add(m[1]);
		for (const m of source.matchAll(
			/querySelector(?:All)?\(\s*["']#([A-Za-z0-9_-]+)["']/g,
		))
			add(m[1]);
		for (const m of source.matchAll(/["']\[(data-[a-z0-9-]+)[\]=]/g)) add(m[1]);
	}
	return found;
}

test("스크립트가 찾는 선택자가 템플릿에 있다", () => {
	const refs = referenced();
	// 스캔이 조용히 0건이 되면 검사가 무력해진다.
	assert.ok(refs.size >= 20, `선택자를 거의 찾지 못했다: ${refs.size}`);

	const missing = [];
	for (const [name, file] of refs) {
		if (definedInTemplates(name)) continue;
		if (SCRIPT_CREATED.has(name) || KNOWN_DEAD.has(name)) continue;
		missing.push(`${name} (${file.replace(MAIN, "")})`);
	}
	assert.deepEqual(
		missing,
		[],
		"템플릿에 없는 선택자를 찾고 있다. 마크업을 붙이거나," +
			" 스크립트가 직접 만드는 것이면 SCRIPT_CREATED 에, 죽은 코드면 KNOWN_DEAD 에 사유와 함께 등록할 것",
	);
});

test("목록에 등록한 것이 아직도 템플릿에 없다", () => {
	const stale = [];
	for (const [name, why] of [...SCRIPT_CREATED, ...KNOWN_DEAD]) {
		if (definedInTemplates(name)) stale.push(`${name} — ${why}`);
	}
	assert.deepEqual(stale, [], "템플릿에 생겼는데 목록에 남아 있다");
});
