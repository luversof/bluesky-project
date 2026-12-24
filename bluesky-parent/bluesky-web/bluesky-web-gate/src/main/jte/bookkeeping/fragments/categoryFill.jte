@import net.luversof.web.gate.util.CspNonceHolder
@param java.util.UUID bookId

<%-- 분류 자동 고르기: 내용을 적으면(change) 같은 내용의 가장 최근 내역 분류를 고른다. 사용자가 고른 분류는 바꾸지 않는다 -
     빈 칸이거나 앞서 저절로 고른 값일 때만. 못 찾거나 실패하면 그대로 둔다. --%>
<script nonce="${CspNonceHolder.getNonce()}">
	(function () {
		var url = "${"/bookkeeping/" + bookId + "/last-category"}";
		var auto = new WeakMap();
		function pick(form) {
			return form.querySelector("select[name=expenseCategoryId]:enabled, select[name=incomeCategoryId]:enabled");
		}
		function free(select) {
			return select && (select.value === "" || auto.get(select) === select.value);
		}
		document.addEventListener("change", function (e) {
			var input = e.target;
			if (input.name !== "content" || !input.matches("[data-bk-suggest]")) return;
			var select = pick(input.form);
			var content = input.value.trim();
			if (!content || !free(select)) return;
			var type = select.name === "incomeCategoryId" ? "INCOME" : "EXPENSE";
			fetch(url + "?type=" + type + "&content=" + encodeURIComponent(content), { headers: { Accept: "application/json" } })
				.then(function (r) { return r.ok ? r.json() : {}; })
				.then(function (found) {
					if (input.value.trim() !== content || pick(input.form) !== select || !free(select)) return;
					var id = found.categoryId || "";
					if (![].some.call(select.options, function (o) { return o.value === id; })) return;
					select.value = id;
					auto.set(select, id);
				})
				.catch(function () {});
		});
	})();
</script>
