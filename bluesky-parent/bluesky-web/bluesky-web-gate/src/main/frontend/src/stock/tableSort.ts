// 클라이언트 측 표 정렬. <table data-sortable> 의 thead <th> 를 클릭하면 해당 열로 tbody 행을 정렬한다.
// 열 타입(숫자/날짜/텍스트)은 셀 내용으로 자동 감지하므로 th 마다 속성을 달 필요가 없다.
// 숫자 열은 큰 값부터, 나머지는 작은 값부터 시작한다(clientTableSort.ts 와 같다).
// tr[data-row-detail] 은 바로 위 줄에 딸려 움직이고, tr[data-sort-pin] 은 언제나 맨 위에 남는다(견주는 기준 줄).
// 상세 페이지의 표(매매·배당·보유 종목)는 한 종목/계좌분이라 작아 서버 왕복 없이 즉시 정렬한다.
// 클릭 위임이라 htmx 로 나중에 삽입된 표에도 동작한다. import/export 없이 classic <script src> 로 로드.
(function () {
	// 셀에 "금액 (증감률%)" 처럼 보조 수치가 붙는 열이 있다. 괄호 뒤까지 숫자로 긁으면 두 수가
	// 이어붙어 정렬 키가 망가지고(실측: "+N (+0.5%)" -> 3000000.5), 괄호 때문에 숫자 판정도
	// 실패해 문자열 정렬로 떨어진다(실측: 오름차순인데 -N / +N / +N / +N).
	// 정렬 기준은 앞의 대표 수치이므로 괄호 앞만 본다.
	// 텍스트 열 정렬에 쓰는 콜레이션 로케일.
	//
	// 같은 앱의 표 정렬 구현이 셋이다 - 이 파일(계좌 상세/종목 상세)과 assetStatus.jte,
	// tabsDividendHistory.jte 의 인라인 정렬기. 뒤의 둘은 'ko' 를 명시하는데 여기만 undefined 라
	// 실행 로케일을 따랐다. 게이트는 영어 번들(gateMessage_en.properties)이 있어 이 차이가 실제로
	// 드러난다 - 실측(같은 종목명 목록):
	//   ko  -> 가나다, 한 종목, 하이닉스, 한 종목, 한 종목, KODEX..., RISE..., TIGER...
	//   en  -> 한 종목, 한 종목, KODEX..., RISE..., TIGER..., 가나다, 한 종목, 하이닉스
	// 즉 영어 로케일 브라우저에서는 자산현황 표와 계좌 상세 표의 종목명 정렬이 서로 뒤집혔다.
	// 표시 언어와 무관하게 종목명 자체가 한국어이므로, 이미 배포된 다수(2/3)와 같은 'ko' 로 맞춘다.
	var TEXT_COLLATION_LOCALE = "ko";

	/** 값 없음: "-" 혼자이거나, 뒤에 화면 읽기용 풀이("-값이 없습니다")가 붙은 칸. 음수와 가른다. */
	var NO_VALUE = /^-(?!\s*[\d.₩]).*$/;

	/** 보이는 글자로는 순서를 알 수 없는 칸(판정 배지, "9종 중 8위")이 따로 적어 둔 정렬 값. */
	function sortValue(cell: Element | undefined): string | null {
		return cell && typeof cell.getAttribute === "function" ? cell.getAttribute("data-sort-value") : null;
	}

	/** 제목 칸의 화살표. 누르기 전에도 ↕ 로 자리를 잡아 둔다 - 누를 때 처음 붙이면 제목이 다음 줄로 밀려 표가 움직였다.
	 * 줄바꿈 없는 빈칸으로 제목 글자에 붙인다. 떨어져 있으면 좁은 열에서 화살표만 다음 줄에 남는다. */
	function arrowOf(th: HTMLElement): HTMLElement {
		var arrow = th.querySelector(".sort-arrow") as HTMLElement | null;
		if (!arrow) {
			arrow = document.createElement("span");
			arrow.className = "sort-arrow";
			arrow.setAttribute("aria-hidden", "true");
			// 서버가 이미 세워 둔 열(data-sort-dir)은 처음부터 그 방향을 보인다.
			var given = th.getAttribute("data-sort-dir");
			arrow.textContent = given === "asc" ? "\u00a0▲" : given === "desc" ? "\u00a0▼" : "\u00a0↕";
			(th.querySelector(".th-label") || th).appendChild(arrow);
		}
		return arrow;
	}

	/** 칸의 대표 값: 첫 줄. 둘째 줄 보조 설명까지 이어 읽으면 숫자로 안 보여 글자 순으로 섞였다(2026-12-22 지수 비교). */
	function firstLine(cell: Element | undefined): string {
		var given = sortValue(cell);
		if (given !== null) return given;
		return ((cell ? cell.textContent : "") || "").trim().split("\n")[0].trim().replace(NO_VALUE, "-");
	}

	function leadingNumericText(text: string): string {
		var head = text.split("(")[0];
		return head.replace(/[,\s%₩원주*]/g, "");
	}

	function columnType(tbody: HTMLTableSectionElement, idx: number): string {
		var rows = tbody.rows;
		for (var i = 0; i < rows.length; i++) {
			var cell = rows[i].children[idx] as HTMLElement | undefined;
			if (!cell) continue;
			var text = firstLine(cell);
			if (!text || text === "-") continue;
			if (/^\d{4}-\d{2}-\d{2}/.test(text)) return "date";
			var stripped = leadingNumericText(text);
			if (/^[+-]?\d+(\.\d+)?$/.test(stripped)) return "num";
			return "text";
		}
		return "text";
	}

	// 값 없는 칸("-" · 빈 칸)은 null - 0 으로 읽으면 매수 줄의 "-" 실현 손익이 손실과 이익 사이에 끼었다(검토 지적 2026-10-29).
	function cellNum(cell: Element | undefined): number | null {
		var raw = firstLine(cell);
		if (!raw || raw === "-") return null;
		var t = leadingNumericText(raw);
		var n = parseFloat(t.replace(/[^0-9.\-]/g, ""));
		return isNaN(n) ? null : n;
	}
	function cellText(cell: Element | undefined): string {
		var given = sortValue(cell);
		if (given !== null) return given;
		return ((cell ? cell.textContent : "") || "").trim();
	}

	function sortTable(table: HTMLTableElement, th: HTMLElement) {
		var headRow = th.parentElement;
		if (!headRow) return;
		var ths = Array.prototype.slice.call(headRow.children);
		var idx = ths.indexOf(th);
		if (idx < 0) return;
		var tbody = table.tBodies[0];
		if (!tbody) return;

		var type = columnType(tbody, idx);
		var current = th.getAttribute("data-sort-dir");
		var dir = current ? (current === "asc" ? "desc" : "asc") : type === "text" ? "asc" : "desc";

		ths.forEach(function (h: HTMLElement) {
			h.removeAttribute("data-sort-dir");
			var a = h.querySelector(".sort-arrow");
			if (a) a.textContent = "\u00a0↕";
		});
		th.setAttribute("data-sort-dir", dir);
		ths.forEach(function (h: HTMLElement) {
			h.setAttribute("aria-sort", "none");
		});
		th.setAttribute("aria-sort", dir === "asc" ? "ascending" : "descending");
		arrowOf(th).textContent = dir === "asc" ? "\u00a0▲" : "\u00a0▼";

		var rows: HTMLTableRowElement[] = [];
		var details = new Map<HTMLTableRowElement, HTMLTableRowElement[]>();
		/** "그 외 N개" 처럼 나머지를 접은 줄: 어떻게 정렬해도 맨 아래. */
		var lasts: HTMLTableRowElement[] = [];
		Array.prototype.slice.call(tbody.rows).forEach(function (r: HTMLTableRowElement) {
			if (r.getAttribute("data-sort-pin") === "last") lasts.push(r);
			if (r.hasAttribute("data-sort-pin")) return;
			if (r.hasAttribute("data-row-detail") && rows.length) details.get(rows[rows.length - 1])!.push(r);
			else {
				rows.push(r);
				details.set(r, []);
			}
		});
		rows.sort(function (a: HTMLTableRowElement, b: HTMLTableRowElement) {
			var ca = a.children[idx];
			var cb = b.children[idx];
			var cmp: number;
			if (type === "num") {
				var na = cellNum(ca);
				var nb = cellNum(cb);
				// 값 없는 칸은 방향과 상관없이 맨 뒤.
				if (na === null || nb === null) return na === nb ? 0 : na === null ? 1 : -1;
				cmp = na - nb;
			} else {
				var ta = cellText(ca);
				var tb = cellText(cb);
				var ea = !ta || NO_VALUE.test(ta);
				var eb = !tb || NO_VALUE.test(tb);
				if (ea || eb) return ea === eb ? 0 : ea ? 1 : -1;
				cmp = ta.localeCompare(tb, TEXT_COLLATION_LOCALE, {
					numeric: true,
				});
			}
			return dir === "asc" ? cmp : -cmp;
		});
		rows.forEach(function (r: HTMLTableRowElement) {
			tbody.appendChild(r);
			details.get(r)!.forEach(function (d) {
				tbody.appendChild(d);
			});
		});
		lasts.forEach(function (r) {
			tbody.appendChild(r);
		});
	}

	// 헤더는 마우스 전용이었다(실측: cursor 는 pointer 인데 focus() 도 안 걸리고 Tab 으로 닿지 않아
	// Enter 로 정렬할 수 없었다). 같은 화면의 다른 표(자산현황/배당)는 th 안에 <button> 을 둬서
	// 키보드로 정렬된다. 여기서는 마크업을 건드리지 않고 tabindex/aria-sort 를 입혀 맞춘다.
	// htmx 로 나중에 삽입된 표도 덮도록 swap 이후에 다시 훑는다.
	function enhanceHeaders() {
		var tables = document.querySelectorAll("table[data-sortable]");
		for (var i = 0; i < tables.length; i++) {
			var head = tables[i].querySelector("thead tr");
			if (!head) continue;
			var cells = head.children;
			for (var j = 0; j < cells.length; j++) {
				var cell = cells[j] as HTMLElement;
				if (cell.tagName !== "TH" || cell.hasAttribute("tabindex")) continue;
				cell.setAttribute("tabindex", "0");
				if (!cell.hasAttribute("aria-sort")) cell.setAttribute("aria-sort", "none");
				arrowOf(cell);
			}
		}
	}

	if (document.readyState === "loading") {
		document.addEventListener("DOMContentLoaded", enhanceHeaders);
	} else {
		enhanceHeaders();
	}
	document.addEventListener("htmx:afterSettle", enhanceHeaders);

	// 조각을 바꿔 끼우면 정렬이 풀려 줄 순서가 처음으로 돌아갔다(2026-12-23 지수 비교의 배당 포함 · 제외). 정렬한 표를 기억했다가
	// 같은 이름의 새 표에 다시 건다. 바뀐 표는 열 구성이 다를 수 있어 열을 순번이 아니라 제목으로 찾는다.
	type SortMemo = { table: string; column: string; dir: string };

	function headerLabel(th: Element): string {
		return firstLine(th.querySelector(".th-label") || th).replace(/\s*[▲▼↕]$/, "");
	}

	function rememberSorts(target: any): SortMemo[] {
		if (!target || typeof target.querySelectorAll !== "function") return [];
		var memos: SortMemo[] = [];
		target.querySelectorAll("table[data-sortable][aria-label] th[data-sort-dir]").forEach(function (th: HTMLElement) {
			memos.push({
				table: th.closest("table")!.getAttribute("aria-label")!,
				column: headerLabel(th),
				dir: th.getAttribute("data-sort-dir")!,
			});
		});
		return memos;
	}

	function restoreSorts(memos: SortMemo[]) {
		if (!memos.length) return;
		document.querySelectorAll("table[data-sortable]").forEach(function (table: any) {
			memos.forEach(function (memo) {
				if (table.getAttribute("aria-label") !== memo.table) return;
				var th: any = Array.from(table.querySelectorAll("thead th")).find(function (h: any) {
					return headerLabel(h) === memo.column;
				});
				if (!th || th.getAttribute("data-sort-dir") === memo.dir) return;
				sortTable(table, th);
				if (th.getAttribute("data-sort-dir") !== memo.dir) sortTable(table, th);
			});
		});
	}

	var sortMemos: SortMemo[] = [];
	document.addEventListener("htmx:beforeSwap", function (e: any) {
		sortMemos = rememberSorts(e.detail && e.detail.target);
	});
	document.addEventListener("htmx:afterSwap", function () {
		restoreSorts(sortMemos.splice(0));
	});

	/** 제목 칸 안에서 눌러도 정렬하지 않는 것: 링크 · 단추, 그리고 ⓘ 설명(role=note) - 도움말을 보려다 줄 순서가 바뀌었다(2026-12-22). */
	var NOT_SORT = "a, button, input, label, select, textarea, [role=note]";

	document.addEventListener("keydown", function (e) {
		var ev = e as KeyboardEvent;
		if (ev.key !== "Enter" && ev.key !== " ") return;
		var target = ev.target as HTMLElement;
		if (!target || typeof target.closest !== "function") return;
		if (target.closest(NOT_SORT)) return;
		var th = target.closest("thead th") as HTMLElement | null;
		if (!th) return;
		var table = th.closest("table") as HTMLTableElement | null;
		if (!table || !table.hasAttribute("data-sortable")) return;
		ev.preventDefault();
		sortTable(table, th);
	});

	// 테스트에서 이 규칙들을 직접 부를 수 있게 노출한다(classic script 라 export 를 쓸 수 없다).
	// 다른 주식 스크립트도 같은 방식이다(__dateRangePickerInternals 등).
	(globalThis as any).__tableSortInternals = {
		leadingNumericText: leadingNumericText,
		columnType: columnType,
		cellNum: cellNum,
		cellText: cellText,
		sortTable: sortTable,
		rememberSorts: rememberSorts,
		restoreSorts: restoreSorts,
		TEXT_COLLATION_LOCALE: TEXT_COLLATION_LOCALE,
	};

	document.addEventListener("click", function (e) {
		var target = e.target as HTMLElement;
		if (!target || typeof target.closest !== "function") return;
		if (target.closest(NOT_SORT)) return;
		var th = target.closest("thead th") as HTMLElement | null;
		if (!th) return;
		var table = th.closest("table") as HTMLTableElement | null;
		if (!table || !table.hasAttribute("data-sortable")) return;
		sortTable(table, th);
	});
})();
