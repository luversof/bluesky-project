// PoE sim 폼의 <select multiple data-poe-multi> 를 '검색 + 태그(칩)' 형태의 토큰 입력으로 점진 향상한다.
//  - 원래 <select multiple> 은 폼 제출 호환을 위해 숨겨서 유지하고, 칩 ↔ option.selected 를 동기화.
//  - 입력창에 타이핑하면 매칭 옵션 드롭다운이 뜨고, 클릭하면 칩으로 추가된다. 칩의 × 로 제거.
//  - 항목이 많아(젬 600+, 유니크 1000+) 검색 필수. tailwind 가 ./src 를 스캔하므로 여기 클래스도 빌드에 포함.
//  - 단일 선택(<select data-poe-multi> 에 multiple 이 없을 때 — PoE2 시뮬 메인 스킬, 10-01): 칩은 하나, 고르면 교체하고 패널을 닫는다.
//    빈 값 옵션이 있으면(안 골라도 되는 칸) × 와 백스페이스로 비울 수 있고, 없으면 필수 값이라 삭제가 없다. 같은 모양·같은 검색을 쓰려고 별도 위젯을 만들지 않았다(PoE1 과 같은 조작감).
(function () {
	type PanelAction = "close" | "pick" | "stay" | "down" | null;
	/** 검색칸에서 누른 키가 할 일 — Enter 는 목록이 열려 있으면 폼을 보내지 않는다(검색어가 있으면 첫 항목을 고른다). */
	function panelKey(key: string, open: boolean, query: string): PanelAction {
		if (key === "ArrowDown") return "down";
		if (!open) return null;
		if (key === "Escape") return "close";
		if (key === "Enter") return query.trim() ? "pick" : "stay";
		return null;
	}
	/** 검색 결과 순서 — 이름이 같은 것, 검색어로 시작하는 것, 나머지. key 는 "한국어이름\n영어이름"(searchKey 를 거친 꼴). */
	function matchRank(key: string, q: string): number {
		if (!q) return 0;
		const names = key.split("\n");
		return names.indexOf(q) >= 0 ? 0 : names.some((n) => n.startsWith(q)) ? 1 : 2;
	}
	(globalThis as any).__poeMultiSelectInternals = { panelKey, matchRank };

	function lang(): string {
		try {
			return (document.documentElement.lang || "ko").toLowerCase();
		} catch (e) {
			return "ko";
		}
	}
	function t(ko: string, en: string): string {
		return lang().indexOf("en") === 0 ? en : ko;
	}

	function enhance(select: HTMLSelectElement) {
		if (!select) return;
		if (select.dataset.poeMsd === "1") {
			select.style.setProperty("display", "none", "important");
			return;
		}
		select.dataset.poeMsd = "1";
		var single = !select.multiple;
		var clearable = !single || Array.prototype.some.call(select.options, function (o: HTMLOptionElement) { return !o.value; });

		var options = Array.prototype.slice.call(select.options) as HTMLOptionElement[];
		var realOpts: HTMLOptionElement[] = options.filter(function (o) {
			return !!o.value;
		});
		var placeholder = select.getAttribute("data-placeholder") || t("검색…", "Search…");

		var wrap = document.createElement("div");
		// 너비는 담는 쪽이 정한다 — 예전엔 sm:w-96 을 박아둬 폭이 유연한 칸(시뮬 폼 한 줄 배치)에서
		// 컨테이너를 384px 로 밀고 나가 가로 스크롤이 생겼다(768px 실측).
		wrap.className = "relative w-full";
		wrap.setAttribute("data-poe-msd-wrap", "1");

		// 칩 + 검색 입력을 담는 가짜 인풋(클릭하면 검색 포커스)
		var control = document.createElement("div");
		// 포커스는 안쪽 검색칸이 받는데 .input:focus 테두리는 이 상자에 걸려 있어 키보드 포커스가 안 보였다(10-02 C13) — 상자에 focus-within 으로 같은 표시
		control.className =
			"flex flex-wrap items-center gap-1 input input-bordered input-sm h-auto min-h-8 py-1 cursor-text focus-within:outline-2 focus-within:outline-offset-0 focus-within:outline-primary focus-within:border-primary";

		var search = document.createElement("input");
		search.type = "text";
		search.className =
			"flex-1 min-w-24 bg-transparent border-0 outline-none text-sm p-0 focus:outline-none";
		search.placeholder = placeholder;
		// 낭독기 이름(10-02 접근성) — 원래 select 의 aria-label · title, 없으면 처음 placeholder. 고른 뒤 placeholder 가 "더 추가…" 로 바뀌어도 이름은 그대로
		search.setAttribute("aria-label", select.getAttribute("aria-label") || select.getAttribute("title") || placeholder);

		var panel = document.createElement("div");
		panel.className =
			"absolute z-30 left-0 right-0 top-full mt-1 bg-base-100 border border-base-300 rounded-box shadow-lg p-1 max-h-72 overflow-auto";
		panel.setAttribute("data-poe-msd-panel", "1");
		panel.hidden = true;

		// 옵션별 드롭다운 항목
		var rowByValue: Record<string, HTMLElement> = {};
		// 띄어쓰기 무시(10-02 C25, 목록 · 트리 검색과 같은 규칙). 한국어 화면에서도 영문 이름(data-en)으로 찾는다
		function searchKey(text: string): string {
			return text.toLowerCase().replace(/[ \t\u00a0]+/g, "");
		}
		var keyByValue: Record<string, string> = {};
		var none = document.createElement("div");
		none.className = "px-2 py-1 text-sm text-base-content/60";
		none.textContent = t("맞는 항목이 없습니다", "No matches");
		none.setAttribute("role", "status");
		none.hidden = true;
		panel.appendChild(none);
		realOpts.forEach(function (opt) {
			var row = document.createElement("button");
			row.type = "button";
			row.className =
				"block w-full text-left text-sm px-2 py-1 rounded hover:bg-base-200 truncate";
			row.textContent = opt.text;
			row.addEventListener("click", function (e) {
				e.preventDefault();
				e.stopPropagation();
				setSelected(opt, true);
				search.value = "";
				filter();
				if (single) {
					// 하나만 고르는 칸 — 골랐으면 끝이다(다중은 이어서 더 고르도록 열어 둔다)
					closeToSearch();
					return;
				}
				try {
					search.focus();
				} catch (err) {}
			});
			panel.appendChild(row);
			rowByValue[opt.value] = row;
			keyByValue[opt.value] = searchKey(opt.text + "\n" + (opt.dataset.en || ""));
		});

		function renderChips() {
			// 기존 칩 제거(검색 입력은 유지)
			Array.prototype.slice
				.call(control.querySelectorAll("[data-poe-chip]"))
				.forEach(function (c: HTMLElement) {
					c.remove();
				});
			var selected = realOpts.filter(function (o) {
				return o.selected;
			});
			selected.forEach(function (opt) {
				var chip = document.createElement("span");
				chip.setAttribute("data-poe-chip", "1");
				chip.className =
					"badge badge-sm badge-primary gap-1 max-w-full whitespace-nowrap";
				var label = document.createElement("span");
				label.className = "truncate";
				label.textContent = opt.text;
				var x = document.createElement("button");
				x.type = "button";
				x.className = "shrink-0 opacity-80 hover:opacity-100";
				x.textContent = "×";
				x.setAttribute("aria-label", t("제거: ", "Remove: ") + opt.text); // 칩 이름까지(10-25 Q204)
				x.addEventListener("click", function (e) {
					e.preventDefault();
					e.stopPropagation();
					setSelected(opt, false);
				});
				chip.appendChild(label);
				if (clearable) chip.appendChild(x);
				control.insertBefore(chip, search);
			});
			// 선택 없으면 placeholder 보이게(검색창이 곧 placeholder 표시)
			var more = single ? t("바꾸기…", "Change…") : t("추가…", "Add…");
			search.placeholder = selected.length ? more : placeholder;
		}

		function setSelected(opt: HTMLOptionElement, sel: boolean) {
			if (single) {
				// 같은 값이면 변경 이벤트도 없다. 해제는 빈 값 옵션이 있을 때만
				if (sel ? opt.selected : !clearable) return;
				select.value = sel ? opt.value : "";
				select.dispatchEvent(new Event("change", { bubbles: true }));
				renderChips();
				filter();
				return;
			}
			opt.selected = sel;
			select.dispatchEvent(new Event("change", { bubbles: true }));
			renderChips();
			filter();
		}

		function filter() {
			var q = searchKey(search.value);
			var shown = 0;
			realOpts.forEach(function (opt) {
				var row = rowByValue[opt.value];
				if (!row) return;
				// 이미 선택된 건 드롭다운에서 숨김(칩으로 표시됨)
				var match = !opt.selected && keyByValue[opt.value].indexOf(q) !== -1;
				row.style.display = match ? "" : "none";
				if (match) shown++;
			});
			none.hidden = shown > 0;
			// 맨 위 = Enter 가 고르는 것. 검색어가 없으면 원래 순서(많이 쓰는 순)로 돌아온다(정렬은 안정 정렬)
			realOpts
				.map(function (o) { return { row: rowByValue[o.value], rank: matchRank(keyByValue[o.value], q) }; })
				.sort(function (a, b) { return a.rank - b.rank; })
				.forEach(function (x) { panel.appendChild(x.row); });
		}

		function openPanel() {
			closeAll(panel);
			panel.hidden = false;
			filter();
		}

		control.addEventListener("click", function () {
			try {
				search.focus();
			} catch (err) {}
			openPanel();
		});
		// 하나만 고르는 칸은 포커스로 열지 않는다 — 고른 뒤 조각이 다시 그려지며 포커스가 돌아올 때 목록이 또 열려 아래 칸을 덮었다.
		// 누르기 · 글자 · 아래 화살표로 연다. 여러 개 고르는 칸은 이어서 고르도록 연다.
		if (!single) search.addEventListener("focus", openPanel);
		search.addEventListener("input", function () {
			panel.hidden = false;
			filter();
			panel.scrollTop = 0;
		});
		function visibleRows(): HTMLElement[] {
			return (Array.prototype.slice.call(panel.querySelectorAll("button")) as HTMLElement[]).filter(function (r) { return r.style.display !== "none"; });
		}
		function closeToSearch() {
			search.focus(); // 포커스가 목록을 다시 열므로 닫기는 그 다음
			panel.hidden = true;
		}
		panel.addEventListener("keydown", function (e) {
			var key = (e as KeyboardEvent).key;
			if (key === "Escape") {
				e.preventDefault();
				closeToSearch();
				return;
			}
			if (key !== "ArrowDown" && key !== "ArrowUp") return;
			e.preventDefault();
			var rows = visibleRows();
			var next = rows.indexOf(document.activeElement as HTMLElement) + (key === "ArrowDown" ? 1 : -1);
			if (next < 0) search.focus();
			else if (next < rows.length) rows[next].focus();
		});
		// Tab 으로 나가면 닫는다(목록 스크롤바를 누를 때는 relatedTarget 이 없다)
		wrap.addEventListener("focusout", function (e) {
			var to = (e as FocusEvent).relatedTarget as Node | null;
			if (to && !wrap.contains(to)) panel.hidden = true;
		});
		// 빈 검색창에서 백스페이스 → 마지막 칩 제거
		search.addEventListener("keydown", function (e) {
			if ((e as KeyboardEvent).isComposing) return; // 한글 조합을 끝내는 Enter
			var action = panelKey((e as KeyboardEvent).key, !panel.hidden, search.value);
			if (action) {
				e.preventDefault();
				if (action === "close") {
					panel.hidden = true;
				} else if (action !== "stay") {
					if (panel.hidden) openPanel();
					var first = visibleRows()[0];
					if (first && action === "pick") first.click();
					else if (first) first.focus();
				}
				return;
			}
			if (clearable && (e as KeyboardEvent).key === "Backspace" && search.value === "") {
				var selected = realOpts.filter(function (o) {
					return o.selected;
				});
				if (selected.length) setSelected(selected[selected.length - 1], false);
			}
		});

		var parent = select.parentNode;
		if (parent) {
			parent.insertBefore(wrap, select);
			select.style.setProperty("display", "none", "important");
			control.appendChild(search);
			wrap.appendChild(control);
			wrap.appendChild(panel);
			wrap.appendChild(select);
		}
		renderChips();
	}

	function closeAll(except: HTMLElement | null) {
		Array.prototype.slice
			.call(document.querySelectorAll("[data-poe-msd-panel]"))
			.forEach(function (p: HTMLElement) {
				if (p !== except) p.hidden = true;
			});
	}

	document.addEventListener("click", function (e) {
		var el = e.target as HTMLElement;
		if (!el || typeof el.closest !== "function" || !el.closest("[data-poe-msd-wrap]")) {
			closeAll(null);
		}
	});

	function enhanceAll() {
		Array.prototype.slice
			.call(document.querySelectorAll("select[data-poe-multi]"))
			.forEach(function (s: HTMLSelectElement) {
				enhance(s);
			});
	}

	if (document.readyState === "loading") {
		document.addEventListener("DOMContentLoaded", enhanceAll);
	} else {
		enhanceAll();
	}
	document.addEventListener("htmx:afterSwap", enhanceAll);
	document.addEventListener("htmx:afterSettle", enhanceAll);

	// 트리 에디터에서 전직까지 정해 넘어온 경우(?ascendancy=) 최적화 폼 셀렉트에 반영한다.
	// JTE 는 속성명 자리 표현식(`<option ${cond ? "selected" : ""}>`)을 금지해 서버 렌더로는 못 박는다.
	// 반영하지 않으면 사용자가 고른 전직이 무시되고 최적화기가 임의로 다시 고른다.
	function applyAscendancyFromUrl() {
		const wanted = new URLSearchParams(globalThis.location.search).get("ascendancy");
		if (!wanted) return;
		const select = document.querySelector<HTMLSelectElement>('select[name="ascendancy"]');
		if (select && Array.prototype.some.call(select.options, (o: HTMLOptionElement) => o.value === wanted)) {
			select.value = wanted;
		}
	}
	applyAscendancyFromUrl();
})();
