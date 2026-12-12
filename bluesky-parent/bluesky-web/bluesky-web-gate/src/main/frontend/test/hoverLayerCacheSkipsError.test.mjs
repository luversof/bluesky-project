// 호버 레이어(#poePreview) 캐시는 서비스 호출 실패 안내(api-error)를 담지 않는다.
//
// 실측 2026-12-13: 배포 직후 PoE 젬 레이어 호출이 한 번 실패하자, 그 오류 문구가 캐시되어 새로 고칠 때까지
// 같은 젬에 호버할 때마다 요청 없이 오류만 다시 떴다.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import test from "node:test";

import { JTE_ROOT } from "./inlineTemplateScript.mjs";

test("레이어 캐시는 api-error 응답을 건너뛴다", () => {
	const source = readFileSync(join(JTE_ROOT, "../resources/static/js/common.js"), "utf8");
	const at = source.indexOf("layerCache.set(");
	assert.ok(at > 0, "layerCache.set 이 있어야 한다");
	const guard = source.slice(Math.max(0, at - 200), at);
	assert.match(guard, /data-alert=\\?["']?api-error/);
});
