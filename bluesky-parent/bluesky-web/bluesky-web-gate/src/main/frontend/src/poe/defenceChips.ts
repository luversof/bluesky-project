// 방어구 속성 칩(poe/defenceChips.jte) — PoE1 · PoE2 일반 아이템 화면 공용
(() => {
	document
		.querySelectorAll<HTMLElement>("[data-defence-chips]")
		.forEach((row) => {
			const form = document.getElementById(row.dataset.defenceChips || "");
			const attr = form?.querySelector<HTMLInputElement>("input[name=attr]");
			if (!form || !attr) return;
			const classes = (row.dataset.classes || "").split(",");
			const mark = (v: string) => {
				row.querySelectorAll<HTMLElement>("button[data-attr]").forEach((b) => {
					const on = b.dataset.attr === v;
					b.classList.toggle("btn-primary", on);
					b.classList.toggle("btn-outline", !on);
					b.setAttribute("aria-pressed", on ? "true" : "false");
				});
			};
			const reload = () =>
				form.dispatchEvent(new Event("change", { bubbles: true }));
			row.addEventListener("click", (e) => {
				const b = (e.target as Element).closest<HTMLElement>(
					"button[data-attr]",
				);
				if (!b) return;
				attr.value = b.dataset.attr || "all";
				mark(attr.value);
				reload();
			});
			// 방어구가 아닌 부위로 바꾸면 숨기고 attr 를 되돌린다(무기에 "힘" 이 남아 빈 목록이 되지 않게)
			const sync = () => {
				const el = form.querySelector<HTMLInputElement>(
					"input[name=itemClass]",
				);
				const show = !!el && classes.includes(el.value);
				row.style.display = show ? "flex" : "none";
				if (!show && attr.value !== "all") {
					attr.value = "all";
					mark("all");
				}
			};
			document.addEventListener("click", (e) => {
				if ((e.target as Element).closest("[data-chip-group]"))
					setTimeout(sync, 0);
			});
			form.addEventListener("change", () => {
				setTimeout(sync, 0);
			});
			// 주소의 attr 복원(공유 링크). 첫 목록 요청은 attr 를 안 보내서 바뀌면 다시 부른다 — htmx 가 폼을 준비한 뒤(load)에
			const qa = new URLSearchParams(location.search).get("attr");
			if (
				qa &&
				/^[a-z]+$/.test(qa) &&
				qa !== attr.value &&
				row.querySelector('button[data-attr="' + qa + '"]')
			) {
				attr.value = qa;
				const refire = () => {
					setTimeout(reload, 0);
				};
				if (document.readyState === "complete") refire();
				else window.addEventListener("load", refire);
			}
			mark(attr.value);
			sync();
		});
})();
