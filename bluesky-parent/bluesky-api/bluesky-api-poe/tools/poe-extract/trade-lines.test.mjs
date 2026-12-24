import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import { createTradeLineKo } from "./trade-lines.mjs";

test("거래소 문구: 숫자 하나는 자리에 넣고, 둘 이상이거나 없는 줄은 옮기지 않는다", () => {
	const dir = fs.mkdtempSync(path.join(os.tmpdir(), "trade-lines-"));
	try {
		fs.writeFileSync(path.join(dir, "ko.json"), JSON.stringify({ explicit: { "#레벨 저격 부여": "a", "작은 친화력 부여": "b", "# ~ # 피해": "c", "힘 +#": "d" } }));
		fs.writeFileSync(path.join(dir, "en.lua"), [["a", "Grants Level # Snipe"], ["b", "Grants Lesser Affinity"], ["c", "# to # Damage"], ["d", "+# to Strength"]]
			.map(([id, text]) => `{ ["id"] = "${id}", ["text"] = "${text}", ["type"] = "explicit", },`).join("\n"));
		const ko = createTradeLineKo(path.join(dir, "ko.json"), path.join(dir, "en.lua"));
		assert.equal(ko("Grants Level 30 Snipe"), "30레벨 저격 부여");
		assert.equal(ko("Grants Lesser Affinity"), "작은 친화력 부여");
		assert.equal(ko("+(10-20) to Strength"), "힘 +(10-20)");
		assert.equal(ko("1 to 2 Damage"), null);
		assert.equal(ko("Unknown"), null);
	} finally {
		fs.rmSync(dir, { recursive: true, force: true });
	}
	assert.equal(createTradeLineKo("없음", "없음")("Grants Level 30 Snipe"), null);
});
