import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import { openSteps } from "./steps.mjs";

test("끊긴 갱신은 끝난 단계를 건너뛰고, 패치 · 스크립트가 바뀌었거나 오래됐거나 끝났으면 처음부터 한다", () => {
	const dir = fs.mkdtempSync(path.join(os.tmpdir(), "steps-"));
	const go = (patch, code, at, names) => {
		const ran = [];
		const steps = openSteps(dir, patch, { code, now: () => at });
		for (const n of names) steps.run(n, () => ran.push(n));
		return { ran, steps };
	};
	try {
		const steps = openSteps(dir, "1", { code: "x", now: () => 0 });
		steps.run("a", () => {});
		assert.throws(() => steps.run("b", () => { throw new Error("끊김"); }));
		assert.deepEqual(go("1", "x", 1000, ["a", "b"]).ran, ["b"]);
		assert.deepEqual(go("2", "x", 1000, ["a"]).ran, ["a"]);
		assert.deepEqual(go("2", "y", 1000, ["a"]).ran, ["a"]);
		assert.deepEqual(go("2", "y", 2 * 3600 * 1000, ["a"]).ran, ["a"]);
		go("2", "y", 2 * 3600 * 1000, []).steps.finish();
		assert.deepEqual(go("2", "y", 2 * 3600 * 1000, ["a"]).ran, ["a"]);
	} finally {
		fs.rmSync(dir, { recursive: true, force: true });
	}
});
