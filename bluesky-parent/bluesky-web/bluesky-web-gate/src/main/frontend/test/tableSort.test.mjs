// 상세 화면 표의 클라이언트 정렬(계좌 상세 / 종목 상세)을 검증한다.
//
// 이 파일은 130줄인데 테스트가 하나도 없었고, 주석에는 실측으로 고쳤다는 버그 두 건이 적혀 있었다.
//   1) "금액 (증감률%)" 처럼 괄호에 보조 수치가 붙는 열 - 괄호 뒤까지 긁으면 두 수가 이어붙고
//      ("+300,000 (+0.5%)" -> 3000000.5) 숫자 판정도 실패해 문자열 정렬로 떨어졌다
//      (실측: 오름차순인데 -500,000 / +1,900,000 / +2,000,000 / +300,000).
//   2) 텍스트 콜레이션 로케일 - 여기만 undefined 라 영어 브라우저에서 자산현황 표와 순서가 뒤집혔다.
// 고친 사실을 지키는 테스트가 없어서 다시 깨져도 아무도 모른다.
//
// 빌드 산출물을 그대로 부른다. 배포되는 것은 그 파일이다.
import assert from "node:assert/strict";
import test from "node:test";

const listeners = [];
globalThis.document = {
	readyState: "complete",
	addEventListener: (type, fn) => listeners.push([type, fn]),
	querySelectorAll: () => [],
	createElement: () => ({ className: "", textContent: "", setAttribute() {} }),
};

await import("../../resources/static/js/stock/tableSort.js");
const t = globalThis.__tableSortInternals;

/** columnType 은 tbody 를 받으므로 셀 문자열 목록으로 최소 흉내를 낸다. */
function fakeTbody(values) {
	return { rows: values.map((v) => ({ children: [{ textContent: v }] })) };
}

test("제목 칸의 ⓘ 설명을 눌러도 정렬하지 않는다", () => {
	const click = listeners.find(([type]) => type === "click")[1];
	let asked = 0;
	const target = (inNote) => ({
		closest: (selector) => {
			if (selector === "thead th") {
				asked++;
				return null;
			}
			return inNote && selector.includes("[role=note]") ? {} : null;
		},
	});
	click({ target: target(true) });
	assert.equal(asked, 0, "ⓘ 를 누르면 제목 칸까지 가지 않는다");
	click({ target: target(false) });
	assert.equal(asked, 1, "제목 글자를 누르면 정렬로 간다");
});

test("본문 줄의 이름 칸(th)을 눌러도 정렬하지 않는다", () => {
	const click = listeners.find(([type]) => type === "click")[1];
	const asked = [];
	const target = {
		closest: (selector) => {
			asked.push(selector);
			return null;
		},
	};
	assert.doesNotThrow(() => click({ target }));
	assert.ok(asked.includes("thead th"), asked.join());
	assert.ok(!asked.includes("th"), "맨 th 로 찾으면 줄 제목 칸도 걸린다");
});

test("내부 규칙이 노출돼 있다", () => {
	assert.ok(t, "tableSort 가 __tableSortInternals 를 노출하지 않는다");
	assert.equal(typeof t.columnType, "function");
});

test("괄호 앞의 대표 수치만 정렬 키로 쓴다", () => {
	// 고치기 전에는 3000000.5 처럼 두 수가 이어붙었다.
	assert.equal(t.leadingNumericText("+300,000 (+0.5%)"), "+300000");
	assert.equal(t.cellNum({ textContent: "+300,000 (+0.5%)" }), 300000);
	assert.equal(t.cellNum({ textContent: "-4,900,000 (-18.3%)" }), -4900000);
});

test("괄호가 붙은 손익 열도 숫자로 판정한다", () => {
	// 판정에 실패하면 문자열 정렬로 떨어져 음수가 뒤섞인다.
	assert.equal(t.columnType(fakeTbody(["-4,900,000 (-18.3%)", "+885,600,000 (+246.6%)"]), 0), "num");
});

test("괄호 열이 실제로 부호 순서대로 정렬된다", () => {
	// 실측으로 어긋났던 그 목록.
	const cells = ["-500,000 (-1.0%)", "+1,900,000 (+2.0%)", "+2,000,000 (+3.0%)", "+300,000 (+0.5%)"];
	const sorted = [...cells].sort((a, b) => t.cellNum({ textContent: a }) - t.cellNum({ textContent: b }));
	assert.deepEqual(sorted, [
		"-500,000 (-1.0%)",
		"+300,000 (+0.5%)",
		"+1,900,000 (+2.0%)",
		"+2,000,000 (+3.0%)",
	]);
});

test("둘째 줄의 보조 설명은 정렬에 넣지 않는다", () => {
	const cells = ["\n\t₩1,071,700\n\t연 12.9%\n", "\n\t₩896,700\n\t연 10.8%\n", "\n\t-\n\t코스피200 -44.2%\n"];
	assert.equal(t.columnType(fakeTbody(cells), 0), "num");
	assert.deepEqual(cells.map((c) => t.cellNum({ textContent: c })), [1071700, 896700, null]);
});

test("통화·단위·백분율 기호가 붙어도 숫자다", () => {
	assert.equal(t.columnType(fakeTbody(["1,234 주"]), 0), "num");
	assert.equal(t.columnType(fakeTbody(["₩71,887"]), 0), "num");
	assert.equal(t.columnType(fakeTbody(["83.6%"]), 0), "num");
	assert.equal(t.cellNum({ textContent: "83.6%" }), 83.6);
});

test("ISO 날짜는 날짜 열로 본다", () => {
	assert.equal(t.columnType(fakeTbody(["2026-08-19"]), 0), "date");
	assert.equal(t.columnType(fakeTbody(["2026-08-19T00:00:00Z"]), 0), "date");
});

test("빈 셀과 '-' 는 타입 판정에서 건너뛴다", () => {
	// 첫 행이 자리표시자라고 해서 열 전체가 텍스트가 되면 안 된다.
	assert.equal(t.columnType(fakeTbody(["", "-", "1,234"]), 0), "num");
	assert.equal(t.columnType(fakeTbody(["-", "삼성전자"]), 0), "text");
});

test("텍스트 정렬 로케일은 'ko' 로 고정한다", () => {
	// 실행 로케일을 따르면 영어 브라우저에서 자산현황 표와 순서가 뒤집힌다.
	assert.equal(t.TEXT_COLLATION_LOCALE, "ko");
	const names = ["CJ씨푸드", "삼성전자", "KODEX 200", "하이닉스"];
	const sorted = [...names].sort((a, b) => a.localeCompare(b, t.TEXT_COLLATION_LOCALE, { numeric: true }));
	assert.deepEqual(sorted, ["삼성전자", "하이닉스", "CJ씨푸드", "KODEX 200"]);
});


// 2026-10-29 검토 지적: "-"(값 없음) 칸을 0 으로 읽어 매수 줄의 실현 손익 "-" 가 손실과 이익 사이에 끼었다.
test("값 없는 칸은 숫자가 아니다(null)", () => {
	assert.equal(t.cellNum({ textContent: "-" }), null);
	assert.equal(t.cellNum({ textContent: "  " }), null);
	assert.equal(t.cellNum({ textContent: "+1,200" }), 1200);
});

/** 정렬이 쓰는 만큼만 흉내 낸 표. labels: 열 제목, rows: 줄마다 칸 글자 */
function fakeTable(name, labels, rows) {
	const table = { getAttribute: (n) => (n === "aria-label" ? name : null) };
	const headRow = { children: [] };
	headRow.children = labels.map((label) => {
		const attrs = {};
		const kids = [];
		return {
			parentElement: headRow, attrs,
			get textContent() { return label + kids.map((k) => k.textContent).join(""); },
			getAttribute: (n) => attrs[n] ?? null,
			setAttribute: (n, v) => { attrs[n] = v; },
			removeAttribute: (n) => { delete attrs[n]; },
			hasAttribute: (n) => n in attrs,
			querySelector: (s) => (s === ".sort-arrow" ? kids[0] ?? null : null),
			appendChild: (k) => kids.push(k),
			closest: () => table,
		};
	});
	const body = { rows: rows.map((cells) => ({ children: cells.map((textContent) => ({ textContent })), hasAttribute: (n) => n === cells.mark || (n === "data-sort-pin" && cells.last), getAttribute: (n) => (n === "data-sort-pin" && cells.last ? "last" : null) })) };
	body.appendChild = (r) => { body.rows = [...body.rows.filter((x) => x !== r), r]; };
	const sorted = () => headRow.children.filter((h) => h.attrs["data-sort-dir"]);
	return Object.assign(table, {
		headRow, tBodies: [body],
		querySelector: () => sorted()[0] ?? null,
		querySelectorAll: (s) => (s === "thead th" ? headRow.children : sorted()),
		first: () => body.rows.map((r) => r.children[0].textContent),
	});
}

test("표를 바꿔 끼워도 정렬한 열과 방향이 남는다 - 열 자리가 달라져도 제목으로 찾는다", () => {
	const old = fakeTable("손익", ["종목", "배당", "산 금액"], [["가", "1", "300"], ["나", "2", "100"], ["다", "3", "200"]]);
	t.sortTable(old, old.headRow.children[2]);
	assert.deepEqual(old.first(), ["가", "다", "나"]);
	const memos = t.rememberSorts(old);
	assert.deepEqual(memos, [{ table: "손익", column: "산 금액", dir: "desc" }]);

	const fresh = fakeTable("손익", ["종목", "산 금액"], [["나", "100"], ["가", "300"], ["다", "200"]]);
	const other = fakeTable("다른 표", ["종목", "산 금액"], [["나", "100"], ["가", "300"]]);
	const all = document.querySelectorAll;
	document.querySelectorAll = () => [fresh, other];
	t.restoreSorts(memos);
	document.querySelectorAll = all;
	assert.deepEqual(fresh.first(), ["가", "다", "나"]);
	assert.deepEqual(other.first(), ["나", "가"]);
});

test("사라진 열로 정렬했으면 처음 순서로 둔다", () => {
	const fresh = fakeTable("손익", ["종목"], [["나"], ["가"]]);
	const all = document.querySelectorAll;
	document.querySelectorAll = () => [fresh];
	t.restoreSorts([{ table: "손익", column: "배당", dir: "asc" }]);
	document.querySelectorAll = all;
	assert.deepEqual(fresh.first(), ["나", "가"]);
});

test("숫자 열은 큰 값부터, 기준 줄은 맨 위에, 딸린 줄은 주인 줄 바로 아래에", () => {
	const mark = (cells, name) => Object.assign(cells, { mark: name });
	const table = fakeTable("수익률", ["종목", "1년"], [
		mark(["지수", "+5.0%"], "data-sort-pin"),
		["가", "-1.0%"], mark(["가 배당", "+90.0%"], "data-row-detail"),
		["나", "-"],
		["다", "+9.0%*"], mark(["다 배당", "0.0%"], "data-row-detail"),
	]);
	t.sortTable(table, table.headRow.children[1]);
	assert.deepEqual(table.first(), ["지수", "다", "다 배당", "가", "가 배당", "나"]);
	t.sortTable(table, table.headRow.children[1]);
	assert.deepEqual(table.first(), ["지수", "가", "가 배당", "다", "다 배당", "나"]);
});

test("칸에 적어 둔 정렬 값이 보이는 글자를 이긴다", () => {
	const table = fakeTable("점검", ["종목", "순위"], [["가", ""], ["나", ""], ["다", ""]]);
	["8", "-", "2"].forEach((value, i) => {
		table.tBodies[0].rows[i].children[1] = { textContent: "9종 중 몇 위", getAttribute: (n) => (n === "data-sort-value" ? value : null) };
	});
	t.sortTable(table, table.headRow.children[1]);
	assert.deepEqual(table.first(), ["가", "다", "나"]);
	t.sortTable(table, table.headRow.children[1]);
	assert.deepEqual(table.first(), ["다", "가", "나"]);
});

test("글자 열도 값 없는 줄은 어느 쪽으로 정렬해도 끝에 둔다", () => {
	const table = fakeTable("메모", ["종목", "비고"], [["가", "-"], ["나", "하"], ["다", "라"]]);
	t.sortTable(table, table.headRow.children[1]);
	assert.deepEqual(table.first(), ["다", "나", "가"]);
	t.sortTable(table, table.headRow.children[1]);
	assert.deepEqual(table.first(), ["나", "다", "가"]);
	assert.equal(table.headRow.children[1].textContent, "비고\u00a0▼");
});

test("나머지를 접은 줄은 늘 맨 아래, 화면 읽기용 풀이가 붙은 '-' 는 값 없음", () => {
	const table = fakeTable("기여", ["종목", "실현"], [
		["가", "-값이 0 입니다"], ["나", "-₩1,000"], ["다", "+₩2,000"],
		Object.assign(["그 외 3종목", "+₩9,000"], { last: true }),
	]);
	t.sortTable(table, table.headRow.children[1]);
	assert.deepEqual(table.first(), ["다", "나", "가", "그 외 3종목"]);
	t.sortTable(table, table.headRow.children[1]);
	assert.deepEqual(table.first(), ["나", "다", "가", "그 외 3종목"]);
});

test("날짜 열은 처음 누르면 최근부터 - 목록이 오래된 것부터라 오름차순이면 눌러도 그대로다", () => {
	const table = fakeTable("매매", ["날짜"], [["2020-01-02"], ["2024-05-06"], ["2026-07-08"]]);
	t.sortTable(table, table.headRow.children[0]);
	assert.deepEqual(table.first(), ["2026-07-08", "2024-05-06", "2020-01-02"]);
});

test("서버가 최신순으로 세운 날짜 열은 처음 누르면 오래된 것부터", () => {
	const table = fakeTable("매매", ["날짜"], [["2026-07-08"], ["2024-05-06"], ["2020-01-02"]]);
	const th = table.headRow.children[0];
	th.setAttribute("data-sort-dir", "desc");
	t.sortTable(table, th);
	assert.deepEqual(table.first(), ["2020-01-02", "2024-05-06", "2026-07-08"]);
});
