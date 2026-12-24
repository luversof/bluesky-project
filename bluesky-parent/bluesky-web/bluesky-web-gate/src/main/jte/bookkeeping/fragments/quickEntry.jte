@import net.luversof.web.gate.util.CspNonceHolder
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingViewController.MonthPage
@param MonthPage page

<%-- 빠른 입력 줄(GLOSSARY.md): 지출 | 수입 | 이체 · 날짜 · 금액 · 분류(이체면 받는 자산) · 자산 · 내용 + 저장. 여러 건을 연달아 넣을 때 모달을 여닫지
     않게 늘 펼쳐 둔다(2026-12-04 사용자). 저장하면 같은 화면에 남고(다른 달 날짜면 그 달로) 종류 · 날짜 · 자산은 직전 값(next=quick). 시간 · 할부 · 받는 금액 · 메모 ·
     즐겨찾기 · 반복은 "자세히"(입력 모달). 좁은 화면(lg 미만)은 "내역 추가" 한 줄로 접어 두고 눌러서 펼친다. --%>
!{ var book = page.book(); }
!{ var q = page.quick(); }
<section aria-labelledby="bk-quick-title" class="mb-4 print:hidden">
	<h2 id="bk-quick-title" class="sr-only">${BookkeepingView.msg("bookkeeping.entry.add")}</h2>
	<input type="checkbox" id="bk-quick-open" class="peer sr-only" />
	<label for="bk-quick-open" class="btn btn-sm btn-primary w-full lg:hidden peer-checked:hidden">${BookkeepingView.msg("bookkeeping.entry.add")}</label>
	@template._components.card(cssClass = "hidden peer-checked:flex lg:flex", bodyClass = "p-3", body = @`
		<form method="post" action="/bookkeeping/${book.id().toString()}/entries" class="grid gap-2 lg:grid-cols-[auto_9rem_8rem_minmax(0,1fr)_minmax(0,1fr)_minmax(0,1.5fr)_auto] lg:items-center" data-bk-quick>
			@for(int i = 0; i + 1 < page.back().length; i += 2)
				<input type="hidden" name="${page.back()[i]}" value="${page.back()[i + 1]}" />
			@endfor
			<input type="hidden" name="next" value="quick" />
			<div class="join" role="radiogroup" aria-label="${BookkeepingView.msg("bookkeeping.field.type")}">
				@for(var t : java.util.List.of(EntryType.EXPENSE, EntryType.INCOME, EntryType.TRANSFER))
					<label class="btn btn-sm join-item has-[:checked]:bg-primary has-[:checked]:text-primary-content has-[:checked]:border-primary">
						<input type="radio" name="type" value="${t.name()}" checked="${t == q.type()}" class="sr-only" />${BookkeepingView.msg("bookkeeping.type." + t.name())}
					</label>
				@endfor
			</div>
			<input type="date" name="entryDate" value="${q.date()}" required aria-label="${BookkeepingView.msg("bookkeeping.field.date")}" class="input input-sm input-bordered w-full" />
			@template._components.ui.moneyInput(name = "amount", label = BookkeepingView.msg("bookkeeping.field.amount"), placeholder = BookkeepingView.msg("bookkeeping.field.amount"), decimal = true, required = true)
			<%-- 내용이 분류보다 먼저다: 전에 쓴 내용이면 분류가 저절로 골라진다(categoryFill). --%>
			<input type="text" name="content" maxlength="200" autocomplete="off" list="bk-suggest" placeholder="${BookkeepingView.msg("bookkeeping.field.content")}" aria-label="${BookkeepingView.msg("bookkeeping.field.content")}" class="input input-sm input-bordered w-full" data-bk-suggest />
			<%-- 종류마다 다른 칸: 지출 · 수입 분류, 이체는 받는 자산. 안 쓰는 칸은 꺼서(disabled) 보내지 않는다. --%>
			<select name="expenseCategoryId" data-qe-type="EXPENSE" required hidden="${q.type() != EntryType.EXPENSE}" disabled="${q.type() != EntryType.EXPENSE}" aria-label="${BookkeepingView.msg("bookkeeping.field.category")}" class="select select-sm select-bordered w-full">
				<option value="">${BookkeepingView.msg("bookkeeping.field.category")}</option>
				@for(var o : BookkeepingView.categoryOptions(page.categories(), CategoryKind.EXPENSE, java.util.List.of()))
					<option value="${o.id().toString()}">${o.child() ? "  · " + o.label() : o.label()}</option>
				@endfor
			</select>
			<select name="incomeCategoryId" data-qe-type="INCOME" required hidden="${q.type() != EntryType.INCOME}" disabled="${q.type() != EntryType.INCOME}" aria-label="${BookkeepingView.msg("bookkeeping.field.category")}" class="select select-sm select-bordered w-full">
				<option value="">${BookkeepingView.msg("bookkeeping.field.category")}</option>
				@for(var o : BookkeepingView.categoryOptions(page.categories(), CategoryKind.INCOME, java.util.List.of()))
					<option value="${o.id().toString()}">${o.child() ? "  · " + o.label() : o.label()}</option>
				@endfor
			</select>
			<select name="toAssetId" data-qe-type="TRANSFER" required hidden="${q.type() != EntryType.TRANSFER}" disabled="${q.type() != EntryType.TRANSFER}" aria-label="${BookkeepingView.msg("bookkeeping.field.asset.to")}" class="select select-sm select-bordered w-full">
				<option value="">${BookkeepingView.msg("bookkeeping.field.asset.to")}</option>
				@for(var o : BookkeepingView.assetOptions(page.assets(), java.util.List.of(), page.book().baseCurrency()))
					<option value="${o.id().toString()}">${o.label()}</option>
				@endfor
			</select>
			<select name="assetId" required aria-label="${BookkeepingView.msg("bookkeeping.field.asset")}" class="select select-sm select-bordered w-full">
				<option value="">${BookkeepingView.msg("bookkeeping.field.asset")}</option>
				@for(var o : BookkeepingView.assetOptions(page.assets(), java.util.Collections.singleton(q.assetId()), page.book().baseCurrency()))
					<option value="${o.id().toString()}" selected="${o.id().equals(q.assetId())}">${o.label()}</option>
				@endfor
			</select>
			<div class="flex items-center gap-2">
				<button type="submit" class="btn btn-sm btn-primary">${BookkeepingView.msg("bookkeeping.entry.save")}</button>
				<a href="${page.here("new", "1", "type", q.type().name(), "date", q.date())}" data-bk-carry class="btn btn-sm btn-ghost">${BookkeepingView.msg("bookkeeping.entry.more")}</a>
			</div>
		</form>
	`)
</section>
<script nonce="${CspNonceHolder.getNonce()}">
	document.querySelectorAll("form[data-bk-quick]").forEach(function (form) {
		form.addEventListener("change", function (e) {
			if (e.target.name !== "type") { return; }
			form.querySelectorAll("[data-qe-type]").forEach(function (el) {
				var on = el.getAttribute("data-qe-type") === e.target.value;
				el.hidden = !on;
				el.disabled = !on;
			});
		});
	});
</script>
