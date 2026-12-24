// PoB 포크 문법을 표준 LuaJIT 이 읽는 Lua 로 푸는 공용 함수 — patch-pob.mjs(PoE1 · PoE2 공용)와 patch-pob2.mjs 가 쓴다.
// 시험: node --test lua-desugar.test.mjs
export const ID = "[A-Za-z_][A-Za-z0-9_]*";
export const BRACKET = "\\[(?:[^\\[\\]]|\\[[^\\[\\]]*\\])*\\]"; // 한 겹 중첩까지: SkillType?.[skillTypeMap[x]]
const SAFE_RE = new RegExp(`(${ID}(?:\\.${ID}|${BRACKET})*)\\?\\.(${BRACKET}|${ID})((?:\\.${ID}|${BRACKET})*)`, "g");
// 앞이 호출 · 괄호 식이면(`(a or b)?.:lower()`) 두 번 적을 수 없다.
// shortcut: nil 보호 없이 `?.` 만 뗀다(그 경로만 nil 오류, 엔진 로드는 산다). 상류가 계산 경로에서 이 꼴을 쓰면 즉시 실행 함수로 올린다.
const REST_RE = /([\])A-Za-z0-9_])\?\.(:)?(?=[A-Za-z_[])/g;

/** 안전 탐색 `a?.b.c` / `a[i]?.b` / `a?.[k]` → `(a and a.b.c)` — 뒤따르는 `.c` 까지 한 괄호에 넣어야 nil 에서 안 터진다. */
export function desugarSafeNav(code) {
	return code
		.replace(SAFE_RE, (_, obj, first, rest) => `(${obj} and ${obj}${first.startsWith("[") ? "" : "."}${first}${rest})`)
		.replace(REST_RE, (m, prev, colon, at, all) => prev + (colon || (all[at + m.length] === "[" ? "" : ".")));
}

/** 따옴표 밖 구간에만 fn 적용(문자열 패턴 ":?.*" 같은 것은 건드리지 않는다), 줄끝 주석도 제외 */
export function outsideStrings(line, fn) {
	let out = "", buf = "", quote = null;
	for (let i = 0; i < line.length; i++) {
		const c = line[i];
		if (quote) {
			buf += c;
			if (c === "\\") buf += line[++i] ?? "";
			else if (c === quote) {
				out += buf;
				buf = "";
				quote = null;
			}
			continue;
		}
		if (c === "-" && line[i + 1] === "-") return out + fn(buf) + line.slice(i);
		if (c === '"' || c === "'") {
			out += fn(buf);
			buf = c;
			quote = c;
			continue;
		}
		buf += c;
	}
	return out + (quote ? buf : fn(buf));
}

/** 상수 선언 `const a, b = …` → `local a, b = …`(12-25 상류 CalcOffence.lua · Item.lua). 문자열 · 주석은 건드리지 않는다. */
export const desugarConst = (line) => outsideStrings(line, (code) => code.replace(new RegExp(`(^|[^\\w.:])const(\\s+)(?=function\\b|${ID}\\s*(?:[,=]|$))`, "g"), "$1local$2"));

const LAMBDA_HEAD = /\|((?:\s*[A-Za-z_][A-Za-z0-9_]*\s*(?:,\s*[A-Za-z_][A-Za-z0-9_]*\s*)*)?)\|\s*->\s*/;
/**
 * 짧은 함수 `|a, b| -> expr` → `function(a, b) return expr end`. 본문은 깊이 0 의 `,` `}` `)` `]` · 주석 · 줄 끝까지.
 * 본문에 문자열이 들 수 있어(`|v| -> string.format("Hit: %d", v)`) 문자열을 같은 길이로 가린 사본에서 자리를 찾는다.
 */
export function desugarLambda(line) {
	for (;;) {
		const masked = line.replace(/"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|--.*/g, (s) => (s.startsWith("--") ? "\n" : "_").repeat(s.length));
		const head = LAMBDA_HEAD.exec(masked);
		if (!head) return line;
		const start = head.index + head[0].length;
		let end = start;
		for (let depth = 0; end < masked.length; end++) {
			const ch = masked[end];
			if (ch === "\n" || (depth === 0 && ",)]}".includes(ch))) break;
			if ("([{".includes(ch)) depth++;
			else if (")]}".includes(ch)) depth--;
		}
		const body = line.slice(start, end).trimEnd();
		line = `${line.slice(0, head.index)}function(${head[1].trim()}) return ${body} end${line.slice(start + body.length)}`;
	}
}
