import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import { verifyOrRollBack } from "./pob-verified.mjs";

test("점검에 실패하면 마지막으로 통과한 판으로 되돌리고, 그런 판이 없으면 실패를 알린다", () => {
	const root = fs.mkdtempSync(path.join(os.tmpdir(), "pob-verified-"));
	try {
		const git = (...args) => execFileSync("git", ["-C", root, "-c", "user.name=t", "-c", "user.email=t@example.com", ...args], { stdio: "pipe" });
		const source = path.join(root, "engine.lua");
		const upstream = (text) => {
			fs.writeFileSync(source, text);
			git("add", ".");
			git("commit", "-m", text);
		};
		const verify = () => {
			if (fs.readFileSync(source, "utf8").startsWith("broken")) throw new Error("점검 실패");
		};
		const patch = () => fs.appendFileSync(source, " patched");
		git("init", "-q");

		upstream("broken 0");
		assert.throws(() => verifyOrRollBack(root, patch, verify), /점검 실패/);
		upstream("good 1");
		verifyOrRollBack(root, patch, verify);
		upstream("broken 2");
		verifyOrRollBack(root, patch, verify);
		assert.equal(fs.readFileSync(source, "utf8"), "good 1 patched");
	} finally {
		fs.rmSync(root, { recursive: true, force: true });
	}
});
