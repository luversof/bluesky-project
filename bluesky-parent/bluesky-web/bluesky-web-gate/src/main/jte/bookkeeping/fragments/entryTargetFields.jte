@import net.luversof.web.gate.bookkeeping.constant.AssetKind
@import net.luversof.web.gate.bookkeeping.constant.CategoryKind
@import net.luversof.web.gate.bookkeeping.constant.EntryType
@import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance
@import net.luversof.web.gate.bookkeeping.httpexchange.CategoryClient.Category
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import java.util.List
@import java.util.UUID
@param EntryType type
@param List<AssetBalance> assets
@param List<Category> categories
@param String baseCurrency
@param UUID assetId = null
@param UUID toAssetId = null
@param String toAmount = null
@param UUID categoryId = null
@param boolean required = true

<%-- 자산 · (이체) 받는 자산 · 받는 금액 · 분류 칸. 입력 창과 설정의 반복 · 즐겨찾기 수정 폼이 함께 쓴다. required = false 면 비워 둘 수 있다(즐겨찾기).
     할부 칸은 고른 자산이 신용카드일 때만(main.css [data-bk-installment] - data-credit), 받는 금액 칸은 두 자산의 통화가 다를 때만 보인다([data-bk-toamount] - data-currency). --%>
!{ var credit = assets.stream().filter(a -> a.asset().kind() == AssetKind.CREDIT_CARD).map(a -> a.asset().id()).toList(); }
!{ var currencyOf = assets.stream().collect(java.util.stream.Collectors.toMap(a -> a.asset().id(), a -> a.asset().currency())); }
<label class="form-control">
	<span class="label-text mb-1">${BookkeepingView.msg(type == EntryType.INCOME ? "bookkeeping.field.asset.income" : type == EntryType.EXPENSE ? "bookkeeping.field.asset.expense" : "bookkeeping.field.asset.from")}</span>
	<select name="assetId" required="${required}" class="select select-bordered select-sm w-full">
		@if(!required)
			<option value="">${BookkeepingView.msg("bookkeeping.field.none")}</option>
		@endif
		@for(var o : BookkeepingView.assetOptions(assets, java.util.Collections.singleton(assetId), baseCurrency))
			<option value="${o.id().toString()}" selected="${o.id().equals(assetId)}" data-credit="${credit.contains(o.id())}" data-currency="${currencyOf.get(o.id())}">${o.label()}</option>
		@endfor
	</select>
</label>

@if(type == EntryType.TRANSFER)
	!{ var to = toAssetId != null || !required ? toAssetId : BookkeepingView.otherAsset(assets, assetId); }
	<label class="form-control">
		<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.asset.to")}</span>
		<select name="toAssetId" required="${required}" class="select select-bordered select-sm w-full">
			@if(!required)
				<option value="">${BookkeepingView.msg("bookkeeping.field.none")}</option>
			@endif
			@for(var o : BookkeepingView.assetOptions(assets, java.util.Collections.singleton(toAssetId), baseCurrency))
				<option value="${o.id().toString()}" selected="${o.id().equals(to)}" data-currency="${currencyOf.get(o.id())}">${o.label()}</option>
			@endfor
		</select>
	</label>
	<label class="form-control" data-bk-toamount>
		<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.toAmount")}</span>
		@template._components.ui.moneyInput(name = "toAmount", value = toAmount, decimal = true)
		<span class="label-text-alt text-base-content/60 mt-1">${BookkeepingView.msg("bookkeeping.field.toAmount.hint")}</span>
	</label>
@else
	!{ var kind = type == EntryType.INCOME ? CategoryKind.INCOME : CategoryKind.EXPENSE; }
	!{ var options = BookkeepingView.categoryOptions(categories, kind, java.util.Collections.singleton(categoryId)); }
	<label class="form-control">
		<span class="label-text mb-1">${BookkeepingView.msg("bookkeeping.field.category")}</span>
		<select name="${kind == CategoryKind.INCOME ? "incomeCategoryId" : "expenseCategoryId"}" required="${required}" class="select select-bordered select-sm w-full">
			<%-- 안 고른 채 두면 첫 분류로 저장되던 것을 막는다 --%>
			<%-- 종류를 바꿔 고치면 옛 분류가 목록에 없다 - 빈 선택지가 없으면 브라우저가 첫 분류를 말없이 고른다. --%>
			@if(!required || options.stream().noneMatch(o -> o.id().equals(categoryId)))
				<option value="">${BookkeepingView.msg(required ? "bookkeeping.field.category" : "bookkeeping.field.none")}</option>
			@endif
			@for(var o : options)
				<option value="${o.id().toString()}" selected="${o.id().equals(categoryId)}">${o.child() ? "  · " + o.label() : o.label()}</option>
			@endfor
		</select>
	</label>
@endif
