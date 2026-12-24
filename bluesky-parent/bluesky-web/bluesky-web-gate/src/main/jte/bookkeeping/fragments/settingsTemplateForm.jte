@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import java.math.BigDecimal
@import java.util.UUID
@param SettingsPage page
@param String action
@param UUID id
@param EntryType type
@param String name = null
@param BigDecimal amount
@param BigDecimal toAmount
@param UUID assetId
@param UUID toAssetId
@param UUID categoryId
@param String content
@param String memo
@param boolean recurring = false
@param String startDate = null
@param String schedule = null
@param String endDate = null

<%-- 반복 · 즐겨찾기 틀 수정. 즐겨찾기만 이름이 있고 나머지 칸을 비워 둘 수 있다. 반복은 종료일이 있다. --%>
<form method="post" action="${action}" class="w-full">
	@if(schedule != null)
		<p class="mb-2 text-sm"><span class="badge badge-sm">${BookkeepingView.msg("bookkeeping.type." + type.name())}</span> ${schedule}</p>
	@endif
	<div class="grid gap-3 sm:grid-cols-2">
		@if(!recurring)
			<label class="form-control">
				<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.favorite.name")}</span>
				<input type="text" name="name" value="${name}" required maxlength="100" class="input input-bordered input-sm w-full" />
			</label>
		@endif
		<label class="form-control">
			<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.amount")}</span>
			@template._components.ui.moneyInput(name = "amount", value = BookkeepingView.plainAmount(amount), decimal = true, required = recurring)
		</label>
		<label class="form-control">
			<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.content")}</span>
			<input type="text" name="content" value="${content}" maxlength="200" class="input input-bordered input-sm w-full" />
		</label>
		@template.bookkeeping.fragments.entryTargetFields(type = type, assets = page.assets(), categories = page.categories(), baseCurrency = page.book().baseCurrency(), assetId = assetId, toAssetId = toAssetId, toAmount = BookkeepingView.plainAmount(toAmount), categoryId = categoryId, required = recurring)
		<label class="form-control">
			<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.memo")}</span>
			<textarea name="memo" maxlength="1000" rows="2" class="textarea textarea-bordered w-full">${memo}</textarea>
		</label>
		@if(recurring)
			<label class="form-control">
				<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.recurring.endDate")}</span>
				<input type="date" name="endDate" value="${endDate}" min="${startDate}" class="input input-bordered input-sm w-full" />
			</label>
		@endif
	</div>
	@if(recurring)
		<p class="mt-2 text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.recurring.edit.hint")}</p>
	@endif
	<div class="mt-3 flex justify-end gap-2">
		<button type="submit" class="btn btn-sm btn-primary">${BookkeepingView.msg("bookkeeping.settings.save")}</button>
		<a href="/bookkeeping/${page.book().id().toString()}/settings/plan#bk-row-${id.toString()}" class="btn btn-sm btn-ghost">${BookkeepingView.msg("bookkeeping.settings.cancel")}</a>
	</div>
</form>
