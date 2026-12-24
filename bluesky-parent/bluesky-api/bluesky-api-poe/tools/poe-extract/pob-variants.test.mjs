import assert from "node:assert/strict";
import test from "node:test";
import { createVariantPicker, ownLinesKo, groupSelectionOf, selectorsOf } from "./pob-variants.mjs";

const pick = (raws, options, active = []) => {
	const picker = createVariantPicker({ lines: raws.map(selectorsOf), variantCount: 0, versionCount: 0, ...options });
	return { picker, kept: raws.filter((r) => picker.includes(selectorsOf(r), active)).map((r) => r.replace(/\{[^}]*\}/g, "")) };
};

test("버전: 마지막 판(현재)의 줄만 남는다", () => {
	assert.deepEqual(pick(["공통", "{version:1}옛 줄", "{version:2}새 줄"], { versionCount: 2 }).kept, ["공통", "새 줄"]);
	assert.deepEqual(pick(["{version:1}옛 줄", "{version:2}새 줄"], { versionCount: 2, selectedVersion: 1 }).kept, ["옛 줄"]);
});

test("그룹: 원문이 지정한 변형, 없으면 그룹마다 겹치지 않는 첫 변형", () => {
	const raws = ["{variant:1}{group:1,2}가", "{variant:2}{group:1,2}나", "{version:1}{variant:3}{group:1,2}옛 다"];
	const options = { variantCount: 3, versionCount: 2 };
	const { picker, kept } = pick(raws, options);
	assert.deepEqual(kept, ["가", "나"]);
	assert.equal(picker.selectable(3), false);
	assert.equal(picker.ownLines(2).length, 1);
	assert.equal(picker.ownLines(3).length, 0); // 옛 판의 줄
	assert.equal(ownLinesKo(["하위 용암 친화력 부여"]), "하위 용암 친화력 부여");
	assert.equal(ownLinesKo(["Grants 친화력"]), null);
	assert.deepEqual(pick(raws, { ...options, groupSelection: new Map([groupSelectionOf("Selected Variant Group: 1=2")]) }).picker.defaultGroups, new Map([[1, 2], [2, 1]]));
});

test("변형: 켜진 변형의 줄만", () => {
	assert.deepEqual(pick(["{variant:1}가", "{variant:2,3}나", "공통"], { variantCount: 3 }, [3]).kept, ["나", "공통"]);
});
