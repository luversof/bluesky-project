@import net.luversof.web.gate.util.CspNonceHolder

<%-- 적던 값 들고 가기: 빠른 입력의 "자세히"와 입력 모달의 종류 단추(a[data-bk-carry])는 화면을 다시 열어 적던 값이 지워졌다(2026-12-24).
     금액이 주소에 남지 않게 sessionStorage 로 넘긴다. 저장소를 못 쓰면 빈 폼으로 열린다. --%>
<script nonce="${CspNonceHolder.getNonce()}">
	(function () {
		var KEY = "bkEntryCarry";
		var NAMES = ["entryDate", "entryTime", "amount", "assetId", "toAssetId", "expenseCategoryId", "incomeCategoryId", "content", "memo", "cycle", "endDate"];
		var modal = document.querySelector("[aria-labelledby=bk-entry-title] form");
		try {
			var kept = JSON.parse(sessionStorage.getItem(KEY)) || {};
			sessionStorage.removeItem(KEY);
			NAMES.forEach(function (n) {
				var field = modal && modal.elements[n];
				if (field && kept[n]) { field.value = kept[n]; }
			});
		} catch (e) { /* 빈 폼 */ }
		document.querySelectorAll("a[data-bk-carry]").forEach(function (a) {
			a.addEventListener("click", function (e) {
				if (e.ctrlKey || e.metaKey || e.shiftKey) { return; }
				var quick = a.closest("form");
				var form = quick || modal;
				var now = {};
				NAMES.forEach(function (n) { if (form.elements[n]) { now[n] = form.elements[n].value; } });
				try { sessionStorage.setItem(KEY, JSON.stringify(now)); } catch (x) { /* 빈 폼 */ }
				if (quick) {
					var url = new URL(a.href);
					url.searchParams.set("type", quick.elements.type.value);
					a.href = url;
				}
			});
		});
	})();
</script>
