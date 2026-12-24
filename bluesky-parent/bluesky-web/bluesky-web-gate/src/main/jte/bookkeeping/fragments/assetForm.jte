@import java.util.List
@import net.luversof.web.gate.bookkeeping.constant.AssetKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param String action
@param List<String> currencies
@param AssetKind kind
@param String name
@param String currency
@param String openingBalance
@param Integer paymentDay
<%-- 체크카드 연결 계좌 고르기 목록(같은 가계부의 은행 자산)과 지금 값 --%>
@param List<net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.Asset> banks = List.of()
@param java.util.UUID linkedAssetId = null
@param boolean hidden
@param boolean editing
@param String cancelHref

<%-- 자산 추가 · 수정 폼. 결제일은 신용카드, 연결 계좌는 체크카드가 아니면 API 가 무시하므로 칸도 숨긴다(main.css). 내역이 있는 자산은 통화를 바꿀 수 없다(API 가 거절). --%>
<%-- 입력칸 id: 한 화면에 폼이 여럿(자산마다 고치기 + 새 자산)이라 action 으로 가른다 --%>
!{ String idp = "af" + Integer.toHexString(action.hashCode()); }
<form method="post" action="${action}" class="grid gap-2 sm:grid-cols-3 items-end">
	<label class="form-control w-full">
		<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.kind")}</span>
		<select name="kind" class="select select-sm select-bordered w-full">
			@for(var k : AssetKind.values())
				<option value="${k.name()}" selected="${k == kind}">${BookkeepingView.msg("bookkeeping.assetKind." + k.name())}</option>
			@endfor
		</select>
	</label>
	<label class="form-control w-full">
		<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.name")}</span>
		<input type="text" name="name" value="${name}" required maxlength="100" class="input input-sm input-bordered w-full" />
	</label>
	<label class="form-control w-full">
		<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.currency")}</span>
		<select name="currency" class="select select-sm select-bordered w-full">
			@for(var c : currencies)
				<option value="${c}" selected="${c.equals(currency)}">${c}</option>
			@endfor
		</select>
	</label>
	<label class="form-control w-full">
		<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.openingBalance")} @template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.openingBalance"), forId = idp + "-openingBalance")</span>
		@template._components.ui.moneyInput(name = "openingBalance", value = openingBalance, id = idp + "-openingBalance", describedBy = idp + "-openingBalance-tip", decimal = true)
	</label>
	<label class="form-control w-full" data-bk-payment-day>
		<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.paymentDay")} @template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.paymentDay"), forId = idp + "-paymentDay")</span>
		<input id="${idp}-paymentDay" aria-describedby="${idp}-paymentDay-tip" type="number" name="paymentDay" value="${paymentDay == null ? "" : paymentDay.toString()}" min="1" max="31" class="input input-sm input-bordered w-full" />
	</label>
	<label class="form-control w-full" data-bk-linked-asset>
		<span class="label-text text-xs mb-1">${BookkeepingView.msg("bookkeeping.settings.asset.linkedAsset")} @template._components.ui.infoTip(desc = BookkeepingView.msg("bookkeeping.help.linkedAsset"), forId = idp + "-linkedAsset")</span>
		<select id="${idp}-linkedAsset" aria-describedby="${idp}-linkedAsset-tip" name="linkedAssetId" class="select select-sm select-bordered w-full">
			<option value="">-</option>
			@for(var b : banks)
				<option value="${b.id().toString()}" selected="${b.id().equals(linkedAssetId)}">${b.name()}</option>
			@endfor
		</select>
	</label>
	<div class="flex flex-wrap items-center gap-2">
		@if(editing)
			<label class="flex items-center gap-1 text-xs">
				<input type="checkbox" name="hidden" value="1" checked="${hidden}" class="checkbox checkbox-sm" />
				${BookkeepingView.msg("bookkeeping.settings.hidden")}
			</label>
		@endif
		<button type="submit" class="btn btn-sm btn-primary">${BookkeepingView.msg(editing ? "bookkeeping.settings.save" : "bookkeeping.settings.add")}</button>
		@if(editing)
			<a href="${cancelHref}" class="btn btn-sm btn-ghost">${BookkeepingView.msg("bookkeeping.settings.cancel")}</a>
		@endif
	</div>
</form>
