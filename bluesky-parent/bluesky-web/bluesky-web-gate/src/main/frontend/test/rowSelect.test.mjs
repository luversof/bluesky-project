// 선택 가능한 표의 행 체크박스: 공용 처리 하나가 표 다섯 곳을 모두 덮는다.
//
// 실측 2026-09-10(qa/selectable-rows-a11y.cjs): 선택을 tr 의 aria-selected 로만 표시하던 표 네 곳
// (자산 현황 종목 9행·계좌 5행, 배당 수익률 14행, 매매 실현손익 8행)에서 행을 고른 뒤 그 행의 접근성 노드
// 속성이 focusable/focused 뿐이었다 - 순수 table 안의 row 는 aria-selected 를 접근성 트리에 내보내지 않는다.
// 빌드 산출물(common.js)을 최소 DOM 스텁으로 띄워 확인한다.
import assert from "node:assert/strict";
import test from "node:test";

const noop = () => {};
class FakeElement {
	constructor(tag) {
		this.tagName = String(tag || "div").toUpperCase();
		this.attrs = {};
		this.children = [];
		this.classList = { add: noop, remove: noop, toggle: noop, contains: () => false };
		this.style = {};
		this.dataset = {};
		this.checked = false;
		this.clicked = 0;
	}
	get firstChild() { return this.children[0] || null; }
	setAttribute(name, value) { this.attrs[name] = String(value); }
	getAttribute(name) { return name in this.attrs ? this.attrs[name] : null; }
	removeAttribute(name) { delete this.attrs[name]; }
	hasAttribute(name) { return name in this.attrs; }
	appendChild(child) { this.children.push(child); child.parent = this; return child; }
	insertBefore(child, before) { this.children.unshift(child); child.parent = this; return child; }
	matches(selector) { return selector.startsWith("[") ? selector.replace(/[[\]]/g, "") in this.attrs : this.tagName === selector.toUpperCase(); }
	closest(selector) { let node = this; while (node) { if (node.matches && node.matches(selector)) return node; node = node.parent; } return null; }
	querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }
	querySelectorAll(selector) {
		const wanted = selector.split(",").map((s) => s.trim());
		const out = [];
		const walk = (node) => {
			for (const child of node.children) {
				if (wanted.some((w) => (w.startsWith("[") ? child.matches(w) : child.tagName === w.toUpperCase()))) out.push(child);
				walk(child);
			}
		};
		walk(this);
		return out;
	}
	click() { this.clicked++; if (this.onclick) this.onclick(); }
	cloneNode() {
		const copy = new FakeElement(this.tagName);
		copy.attrs = { ...this.attrs };
		copy._text = this._text; // 자식 글자까지 합친 값을 넣으면 잡음을 걷어내도 남는다
		copy.children = this.children.map((c) => { const cc = c.cloneNode(true); cc.parent = copy; return cc; });
		return copy;
	}
	remove() { if (this.parent) this.parent.children = this.parent.children.filter((c) => c !== this); }
	get textContent() {
		if (this._text !== undefined && this.children.length === 0) return this._text;
		return (this._text || "") + this.children.map((c) => c.textContent).join(" ");
	}
	set textContent(value) { this._text = value; }
}

globalThis.Element = class Element {};
globalThis.Document = class Document {};
globalThis.document = Object.assign(new FakeElement("document"), {
	documentElement: new FakeElement("html"),
	body: new FakeElement("body"),
	head: new FakeElement("head"),
	title: "t",
	readyState: "complete",
	getElementById: () => null,
	createElement: (tag) => new FakeElement(tag),
	createTextNode: () => ({}),
	createTreeWalker: () => ({ nextNode: () => null }),
	addEventListener: noop,
});
globalThis.NodeFilter = { SHOW_TEXT: 4 };
globalThis.window = globalThis;
globalThis.MutationObserver = class { observe() {} disconnect() {} };
globalThis.location = { search: "", href: "https://x/stock", origin: "https://x", pathname: "/stock" };
globalThis.history = { replaceState: noop, pushState: noop };
const stored = {};
globalThis.localStorage = { getItem: (k) => (k in stored ? stored[k] : null), setItem: (k, v) => { stored[k] = v; }, removeItem: (k) => { delete stored[k]; } };
globalThis.sessionStorage = globalThis.localStorage;
globalThis.addEventListener = noop;
globalThis.matchMedia = () => ({ matches: false, addEventListener: noop, addListener: noop });
globalThis.requestAnimationFrame = (fn) => setTimeout(fn, 0);

await import("../../resources/static/js/common.js");
const mod = globalThis.__rowSelectInternals;

/** 첫 칸에 글자가 있는 선택 가능한 행 하나. */
function row({ template = "{0} 선택", selected = false, label = "삼성전자", tabindex = "0" } = {}) {
	const tr = new FakeElement("tr");
	tr.setAttribute("data-row-select", template);
	tr.setAttribute("aria-selected", selected ? "true" : "false");
	if (tabindex !== null) tr.setAttribute("tabindex", tabindex);
	const td = new FakeElement("td");
	td.textContent = "  " + label + "\n  ";
	tr.appendChild(td);
	tr.onclick = () => tr.setAttribute("aria-selected", tr.getAttribute("aria-selected") === "true" ? "false" : "true");
	return tr;
}

test("내부 함수가 노출돼 있다", () => {
	assert.ok(mod && typeof mod.ensureRowCheckbox === "function", "common.js 가 ensureRowCheckbox 를 노출하지 않는다");
});

test("행 첫 칸에 이름 있는 체크박스를 만들어 넣는다", () => {
	const tr = row();
	assert.equal(mod.ensureRowCheckbox(tr), true);
	const box = tr.querySelector("[data-row-select-checkbox]");
	assert.ok(box, "체크박스를 만들지 않았다");
	assert.equal(box.getAttribute("aria-label"), "삼성전자 선택");
	assert.equal(box.type, "checkbox");
	assert.equal(tr.querySelector("td").firstChild.className, "row-select-box", "첫 칸 맨 앞에 넣지 않았다");
});

test("행이 스스로 탭 정지였으면 뗀다 - 행마다 탭 정지가 둘이 되지 않게", () => {
	const tr = row();
	mod.ensureRowCheckbox(tr);
	assert.equal(tr.getAttribute("tabindex"), null);
});

test("이미 선택된 행이면 체크된 채로 만든다", () => {
	const tr = row({ selected: true });
	mod.ensureRowCheckbox(tr);
	assert.equal(tr.querySelector("[data-row-select-checkbox]").checked, true);
});

test("두 번 불러도 하나만 만든다", () => {
	const tr = row();
	assert.equal(mod.ensureRowCheckbox(tr), true);
	assert.equal(mod.ensureRowCheckbox(tr), false);
	assert.equal(tr.querySelectorAll("[data-row-select-checkbox]").length, 1);
});

test("체크박스가 켜지면 행을 클릭해 기존 선택 코드를 태운다", () => {
	const tr = row();
	mod.ensureRowCheckbox(tr);
	const box = tr.querySelector("[data-row-select-checkbox]");
	box.checked = true;
	mod.reconcileRowSelection(box);
	assert.equal(tr.clicked, 1, "행을 클릭하지 않았다");
	assert.equal(tr.getAttribute("aria-selected"), "true");
});

test("이미 맞으면 행을 건드리지 않는다", () => {
	const tr = row({ selected: true });
	mod.ensureRowCheckbox(tr);
	const box = tr.querySelector("[data-row-select-checkbox]");
	mod.reconcileRowSelection(box);
	assert.equal(tr.clicked, 0);
});

test("첫 칸의 펼침 버튼·끌기 손잡이는 이름에서 걷어낸다", () => {
	const tr = row({ label: "AB증권 위탁" });
	const td = tr.querySelector("td");
	const handle = new FakeElement("span");
	handle.setAttribute("data-profile-order-handle", "");
	handle.textContent = "::";
	td.children.unshift(Object.assign(handle, { parent: td }));
	const button = new FakeElement("button");
	button.textContent = "보유 종목 보기 (3)";
	td.appendChild(button);
	mod.ensureRowCheckbox(tr);
	assert.equal(tr.querySelector("[data-row-select-checkbox]").getAttribute("aria-label"), "AB증권 위탁 선택");
});

test("{0} 이 없는 이름틀은 그대로 쓴다", () => {
	assert.equal(mod.rowSelectName(row({ template: "선택" }), "선택"), "선택");
});

// 행 머리 칸(th)의 이름은 자식 글자를 이어 붙여 만들어진다 - 체크박스 이름까지 삼키면 같은 말이 두 번 들린다.
//
// 실측 2026-09-12(접근성 트리): 자산현황 종목별 현황 9/10, 배당 변동 요인 8/8 · 종목별 랭킹 18/19 ·
// 계좌별 랭킹 5/6, 매매 계좌별 6/7 · 종목별 37/38 - 세 화면 행머리 127 중 83 이 «삼성전자 선택 삼성전자» 꼴이었다.
// 행 머리는 그 행의 칸을 옮길 때마다 다시 읽히므로, 11 열짜리 표에서는 한 행에 열한 번 되풀이된다.
function headerRow({ template = "{0} 선택", label = "삼성전자" } = {}) {
	const tr = new FakeElement("tr");
	tr.setAttribute("data-row-select", template);
	tr.setAttribute("aria-selected", "false");
	const th = new FakeElement("th");
	th.setAttribute("scope", "row");
	th.textContent = "  " + label + String.fromCharCode(10) + "  ";
	tr.appendChild(th);
	return tr;
}

test("행 머리 칸은 제 이름을 따로 가진다 - 체크박스 이름이 겹쳐 읽히지 않게", () => {
	const tr = headerRow();
	mod.ensureRowCheckbox(tr);
	const th = tr.querySelector("th");
	assert.equal(th.getAttribute("aria-label"), "삼성전자", "행 머리 칸에 이름이 없다");
	assert.equal(tr.querySelector("[data-row-select-checkbox]").getAttribute("aria-label"), "삼성전자 선택", "체크박스 이름은 그대로여야 한다");
});

test("이미 이름이 있는 행 머리 칸은 건드리지 않는다", () => {
	const tr = headerRow();
	const th = tr.querySelector("th");
	th.setAttribute("aria-label", "직접 지은 이름");
	mod.ensureRowCheckbox(tr);
	assert.equal(th.getAttribute("aria-label"), "직접 지은 이름");
});

test("첫 칸이 td 면 이름을 붙이지 않는다 - 행 머리가 아니라 읽히는 자리가 다르다", () => {
	const tr = row();
	mod.ensureRowCheckbox(tr);
	assert.equal(tr.querySelector("td").getAttribute("aria-label"), null);
});

test("행 머리 이름에는 '선택' 이 붙지 않는다", () => {
	const tr = headerRow({ label: "AB증권 위탁" });
	mod.ensureRowCheckbox(tr);
	const name = tr.querySelector("th").getAttribute("aria-label");
	assert.equal(name, "AB증권 위탁");
	assert.ok(!name.includes("선택"), "행 머리 이름에 체크박스 문구가 섞였다");
});

// 머리 줄의 전체 선택(2026-10-27 사용자 요청 - 선택이 있는 표 모두에 한꺼번에).
function selectionTable({ rows = 3, selected = [], headRows = [["종목"]], template = "{0} 선택" } = {}) {
	const table = new FakeElement("table");
	const thead = table.appendChild(new FakeElement("thead"));
	for (const cells of headRows) {
		const tr = thead.appendChild(new FakeElement("tr"));
		for (const cell of cells) {
			const th = tr.appendChild(new FakeElement("th"));
			if (typeof cell === "object") {
				th.setAttribute("colspan", String(cell.colspan));
				th.textContent = cell.text;
			} else {
				th.textContent = cell;
			}
		}
	}
	const tbody = table.appendChild(new FakeElement("tbody"));
	const list = [];
	for (let i = 0; i < rows; i++) {
		const tr = row({ template, label: "종목" + i, selected: selected.includes(i) });
		tbody.appendChild(tr);
		list.push(tr);
	}
	return { table, rows: list };
}

test("전체 선택: 머리 줄 첫 칸 맨 앞에 이름 있는 체크박스를 붙인다", () => {
	document.documentElement.lang = "ko";
	const { table } = selectionTable();
	assert.equal(mod.ensureSelectAllCheckbox(table), true);
	const box = table.querySelector("[data-row-select-all]");
	assert.ok(box, "전체 선택 체크박스가 없다");
	assert.equal(box.getAttribute("aria-label"), "전체 선택");
	assert.equal(table.querySelector("thead").querySelector("th").firstChild.className, "row-select-box");
	assert.equal(mod.ensureSelectAllCheckbox(table), false, "두 번 붙였다");
	assert.equal(table.querySelectorAll("[data-row-select-all]").length, 1);
});

test("전체 선택: 영어 화면은 Select all", () => {
	document.documentElement.lang = "en";
	const { table } = selectionTable({ template: "Select {0}" });
	mod.ensureSelectAllCheckbox(table);
	assert.equal(table.querySelector("[data-row-select-all]").getAttribute("aria-label"), "Select all");
	document.documentElement.lang = "ko";
});

test("전체 선택: 켜면 안 고른 행만 클릭하고, 숨긴 행은 건드리지 않는다", () => {
	const { table, rows } = selectionTable({ rows: 4, selected: [1] });
	rows[3].hidden = true;
	mod.ensureSelectAllCheckbox(table);
	const box = table.querySelector("[data-row-select-all]");
	box.checked = true;
	mod.applySelectAll(box);
	assert.deepEqual(rows.map((r) => r.clicked), [1, 0, 1, 0]);
	assert.deepEqual(rows.slice(0, 3).map((r) => r.getAttribute("aria-selected")), ["true", "true", "true"]);
	assert.equal(rows[3].getAttribute("aria-selected"), "false", "숨긴 행을 골랐다");
	assert.equal(box.checked, true);
	assert.equal(box.indeterminate, false);
});

test("전체 선택: 끄면 고른 행을 모두 푼다", () => {
	const { table, rows } = selectionTable({ rows: 3, selected: [0, 1, 2] });
	mod.ensureSelectAllCheckbox(table);
	const box = table.querySelector("[data-row-select-all]");
	assert.equal(box.checked, true, "모두 고른 표인데 체크가 안 됐다");
	box.checked = false;
	mod.applySelectAll(box);
	assert.deepEqual(rows.map((r) => r.getAttribute("aria-selected")), ["false", "false", "false"]);
	assert.equal(box.checked, false);
});

test("전체 선택: 일부만 고르면 '일부' 로 보인다", () => {
	const { table } = selectionTable({ rows: 3, selected: [2] });
	mod.ensureSelectAllCheckbox(table);
	const box = table.querySelector("[data-row-select-all]");
	assert.equal(box.checked, false);
	assert.equal(box.indeterminate, true);
});

test("전체 선택: 행 코드가 거부한 행이 있으면 '일부' 로 되맞춘다", () => {
	const { table, rows } = selectionTable({ rows: 2 });
	rows[1].onclick = () => {}; // 이 행은 선택을 받지 않는다
	mod.ensureSelectAllCheckbox(table);
	const box = table.querySelector("[data-row-select-all]");
	box.checked = true;
	mod.applySelectAll(box);
	assert.equal(box.checked, false);
	assert.equal(box.indeterminate, true);
});

test("전체 선택: 첫 머리 줄이 묶음 머리(colspan)면 아래 줄 첫 칸에 붙인다", () => {
	const { table } = selectionTable({ headRows: [[{ colspan: 3, text: "기준 데이터" }], ["종목", "가격"]] });
	mod.ensureSelectAllCheckbox(table);
	const headRows = table.querySelector("thead").querySelectorAll("tr");
	assert.equal(headRows[0].querySelectorAll("[data-row-select-all]").length, 0);
	assert.equal(headRows[1].querySelectorAll("[data-row-select-all]").length, 1);
});

test("전체 선택: 머리 줄이 없는 표는 건너뛴다", () => {
	const table = new FakeElement("table");
	const tbody = table.appendChild(new FakeElement("tbody"));
	tbody.appendChild(row());
	assert.equal(mod.ensureSelectAllCheckbox(table), false);
	assert.equal(table.querySelectorAll("[data-row-select-all]").length, 0);
});

test("전체 선택: 문서를 훑어 표마다 하나씩 붙인다", () => {
	const root = new FakeElement("div");
	const a = selectionTable();
	const b = selectionTable({ rows: 2 });
	root.appendChild(a.table);
	root.appendChild(b.table);
	assert.equal(mod.markSelectAllCheckboxes(root), 2);
	assert.equal(mod.markSelectAllCheckboxes(root), 0, "다시 훑으면 붙이지 않는다");
});

test("합산 칸이 펴지며 밀린 만큼 화면을 굴려 누른 줄을 제자리에 둔다", () => {
	const frames = [];
	const saved = [globalThis.requestAnimationFrame, window.scrollBy, Date.now];
	let top = 200;
	let now = 0;
	globalThis.requestAnimationFrame = (f) => frames.push(f);
	window.scrollBy = ({ top: by }) => { top -= by; };
	Date.now = () => now;
	try {
		globalThis.__holdInPlace({ isConnected: true, getBoundingClientRect: () => ({ top }) }, 200, 100);
		for (const pushed of [30, 40, 0.4]) {
			top += pushed;
			now += 40;
			frames.shift()();
		}
		assert.ok(Math.abs(top - 200) < 1);
		assert.equal(frames.length, 0, "정한 시간이 지나면 놓아준다");
	} finally {
		[globalThis.requestAnimationFrame, window.scrollBy, Date.now] = saved;
	}
});

test("합산 칸이 고정 줄 위로 넘어갔고 고른 표가 보일 때만 알약을 띄운다", () => {
	const needed = globalThis.__selectionPillNeeded;
	const table = { top: 50, bottom: 900 };
	assert.equal(needed(80, 120, table, 800), true);
	assert.equal(needed(300, 120, table, 800), false, "합산 칸이 보이면 없다");
	assert.equal(needed(-2000, 120, { top: -1800, bottom: 100 }, 800), false, "표를 지나갔으면 없다");
	assert.equal(needed(80, 120, null, 800), true);
});

test("선택 합산 칸마다 알약에 실을 핵심 값이 하나 있다", async () => {
	const { readdirSync, readFileSync } = await import("node:fs");
	const root = new URL("../../jte/", import.meta.url);
	let panels = 0;
	for (const file of readdirSync(root, { recursive: true })) {
		if (!String(file).endsWith(".jte")) continue;
		const source = readFileSync(new URL(String(file).replaceAll("\\", "/"), root), "utf8");
		const count = source.split(/\sdata-count-template="/).length - 1;
		if (!count || !source.includes('class="selection-reveal')) continue;
		assert.equal(source.split(" data-selection-key>").length - 1, count, String(file));
		panels += count;
	}
	assert.ok(panels >= 7, `합산 칸 ${panels}`);
});
