import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import { createStatDescriber } from "./statDescriptions.mjs";

test("한국어 파일의 표식 · 조건 오류로 줄이 사라지지 않고, 개발용 줄은 나오지 않는다", () => {
	const dir = fs.mkdtempSync(path.join(os.tmpdir(), "describer-"));
	try {
		const block = (stat, en, ko) => `description\n\t1 ${stat}\n\t${en.length}\n${en.map((l) => `\t\t${l}\n`).join("")}\tlang "Korean"\n\t${ko.length}\n${ko.map((l) => `\t\t${l}\n`).join("")}\n`;
		const text = block("wrong_mark", ['1|# "Repeats deal {0}% less Damage"'], ['1|# gem_quality "반복 시 주는 피해 {0}% 감폭"', '#|-1 "반복 시 주는 피해 {0}% 증폭" negate 1'])
			+ block("wrong_condition", ['13 "First and third"'], ['23 "두 번째 및 세 번째"'])
			+ block("dev_only", ['# "DNT Maximum {0} Mushrooms"'], ['# "DNT Maximum {0} Mushrooms"']);
		fs.writeFileSync(path.join(dir, "metadata@statdescriptions@stat_descriptions.csd"), "\ufeff" + text, "utf16le");
		const describe = createStatDescriber(dir, [], { gemQuality: "skip" });
		const values = new Map([["wrong_mark", 50], ["wrong_condition", 13], ["dev_only", 15]]);
		assert.deepEqual(describe(values, "English"), ["Repeats deal 50% less Damage", "First and third"]);
		assert.deepEqual(describe(values, "Korean"), ["반복 시 주는 피해 50% 감폭", "First and third"]);
	} finally {
		fs.rmSync(dir, { recursive: true, force: true });
	}
});
