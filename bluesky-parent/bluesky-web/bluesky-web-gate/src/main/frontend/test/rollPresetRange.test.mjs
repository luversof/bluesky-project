// 저장된 '이번달'·'올해' 가 다음 날 열어도 오늘까지로 보이는지 본다.
// 예전에는 고른 날의 날짜가 그대로 저장·복원돼, 하루 지나면 어제까지로 보였고 프리셋을 다시 눌러야 했다.
//
// 빌드 산출물을 그대로 부른다. 배포되는 것은 그 파일이다.
import assert from "node:assert/strict";
import test from "node:test";

globalThis.window = globalThis.window ?? {};
globalThis.window.addEventListener = globalThis.window.addEventListener ?? (() => {});
globalThis.document = globalThis.document ?? {
	getElementById: () => null,
	querySelector: () => null,
	querySelectorAll: () => [],
	addEventListener: () => {},
};
globalThis.localStorage = globalThis.localStorage ?? { getItem: () => null, setItem: () => {}, removeItem: () => {} };

await import("../../resources/static/js/date-range-picker.js");
const { rollPresetRange } = globalThis.__dateRangePickerInternals;

test("이번달은 오늘이 속한 달 1일~오늘로 다시 맞춘다(달이 바뀌어도)", () => {
	const stored = { start: "2026-11-01", end: "2026-11-30", mode: "mtd", timeZone: "Asia/Seoul" };
	assert.deepEqual(rollPresetRange(stored, "2026-12-10"), {
		start: "2026-12-01",
		end: "2026-12-10",
		mode: "mtd",
		timeZone: "Asia/Seoul",
	});
});

test("올해는 오늘이 속한 해 1월 1일~오늘로 다시 맞춘다", () => {
	const r = rollPresetRange({ start: "2026-01-01", end: "2026-12-09", mode: "ytd" }, "2027-01-02");
	assert.deepEqual(r, { start: "2027-01-01", end: "2027-01-02", mode: "ytd" });
});

test("저장한 날까지였던 개월 수는 오늘까지로 다시 맞춘다", () => {
	const r = rollPresetRange({ start: "2025-12-04", end: "2026-12-03", mode: "12", savedOn: "2026-12-03" }, "2026-12-22");
	assert.deepEqual([r.start, r.end, r.mode], ["2025-12-23", "2026-12-22", "12"]);
});

test("이동해 둔 개월 수 · 저장한 날이 없는 옛 값 · 직접 지정 · 전체는 건드리지 않는다", () => {
	for (const s of [
		{ start: "2026-06-11", end: "2026-12-09", mode: "6" },
		{ start: "2025-06-10", end: "2025-12-09", mode: "6", savedOn: "2026-12-09" },
		{ start: "2026-03-01", end: "2026-12-09", mode: "", savedOn: "2026-12-09" },
		{ start: "2026-03-01", end: "2026-03-31", mode: "" },
		{ start: "", end: "", mode: "all" },
	]) {
		assert.deepEqual(rollPresetRange(s, "2026-12-10"), s);
	}
});
