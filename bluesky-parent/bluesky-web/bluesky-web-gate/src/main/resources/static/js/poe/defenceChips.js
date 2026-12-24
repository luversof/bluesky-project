// 방어구 속성 칩(poe/defenceChips.jte) — PoE1 · PoE2 일반 아이템 화면 공용
(function () {
	document.querySelectorAll("[data-defence-chips]").forEach(function (row) {
		var form = document.getElementById(row.dataset.defenceChips);
		var attr = form && form.querySelector("input[name=attr]");
		if (!attr) return;
		var classes = row.dataset.classes.split(",");
		function mark(v) {
			row.querySelectorAll("button[data-attr]").forEach(function (b) {
				var on = b.dataset.attr === v;
				b.classList.toggle("btn-primary", on);
				b.classList.toggle("btn-outline", !on);
				b.setAttribute("aria-pressed", on ? "true" : "false");
			});
		}
		function reload() { form.dispatchEvent(new Event("change", { bubbles: true })); }
		row.addEventListener("click", function (e) {
			var b = e.target.closest("button[data-attr]");
			if (!b) return;
			attr.value = b.dataset.attr;
			mark(attr.value);
			reload();
		});
		// 방어구가 아닌 부위로 바꾸면 숨기고 attr 를 되돌린다(무기에 "힘" 이 남아 빈 목록이 되지 않게)
		function sync() {
			var el = form.querySelector("input[name=itemClass]");
			var show = !!el && classes.includes(el.value);
			row.style.display = show ? "flex" : "none";
			if (!show && attr.value !== "all") { attr.value = "all"; mark("all"); }
		}
		document.addEventListener("click", function (e) { if (e.target.closest("[data-chip-group]")) setTimeout(sync, 0); });
		form.addEventListener("change", function () { setTimeout(sync, 0); });
		// 주소의 attr 복원(공유 링크). 첫 목록 요청은 attr 를 안 보내서 바뀌면 다시 부른다 — htmx 가 폼을 준비한 뒤(load)에
		var qa = new URLSearchParams(location.search).get("attr");
		if (qa && /^[a-z]+$/.test(qa) && qa !== attr.value && row.querySelector('button[data-attr="' + qa + '"]')) {
			attr.value = qa;
			var refire = function () { setTimeout(reload, 0); };
			if (document.readyState === "complete") refire(); else window.addEventListener("load", refire);
		}
		mark(attr.value);
		sync();
	});
})();
