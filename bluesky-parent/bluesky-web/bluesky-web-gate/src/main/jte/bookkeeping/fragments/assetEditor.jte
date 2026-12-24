@import java.util.List
@import net.luversof.web.gate.bookkeeping.constant.AssetKind
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book
@import net.luversof.web.gate.bookkeeping.httpexchange.AssetClient.AssetBalance
@param Book book
@param List<AssetBalance> assets
@param java.util.UUID editAsset = null
<%-- 저장 · 순서 · 삭제 뒤 돌아왔을 때 접히지 않게 --%>
@param boolean manage = false
@param boolean synced = false
@param List<String> currencies

<%-- 자산 관리(자산 화면 아래): 추가 · 수정(?editAsset=) · 숨김 · 순서(같은 종류 안) · 삭제(내역 있으면 숨김). 결제일은 신용카드, 연결 계좌는 체크카드만 쓴다. --%>
!{ String base = "/bookkeeping/" + book.id() + "/assets"; }
<details id="bk-asset-manage" class="mt-6" open="${manage || editAsset != null}">
	<summary class="tap-target-24 cursor-pointer text-base font-semibold mb-2">${BookkeepingView.msg("bookkeeping.assets.manage")}</summary>
	@template._components.card(bodyClass = "p-0 gap-0", cssClass = "", body = @`<ul class="divide-y divide-base-200">
		@for(var kind : AssetKind.values())
			@for(var ab : assets)
				!{ var a = ab.asset(); }
				<%-- 순서는 같은 종류 안에서 바뀐다(API). 맨 앞의 ↑ · 맨 뒤의 ↓ 는 눌러도 그대로라 끈다. --%>
				!{ var sibs = assets.stream().map(x -> x.asset()).filter(x -> x.kind() == a.kind()).map(x -> x.id()).toList(); }
				@if(a.kind() == kind)
					<li id="bk-row-${a.id().toString()}" class="scroll-mt-24 px-3 py-2">
						@if(a.id().equals(editAsset))
							@template.bookkeeping.fragments.assetForm(action = base + "/" + a.id(), currencies = currencies, kind = a.kind(), name = a.name(), currency = a.currency(), openingBalance = BookkeepingView.plainAmount(a.openingBalance()), paymentDay = a.paymentDay(), hidden = a.hidden(), editing = true, cancelHref = base + "?manage=1#bk-row-" + a.id(), banks = assets.stream().map(x -> x.asset()).filter(x -> x.kind() == AssetKind.BANK && (!x.hidden() || x.id().equals(a.linkedAssetId()))).toList(), linkedAssetId = a.linkedAssetId())
							@template.bookkeeping.fragments.syncedHint(synced = synced)
						@else
							<div class="flex flex-wrap items-center gap-2">
								<span class="min-w-0 flex-1 text-sm wrap-anywhere ${a.hidden() ? "text-base-content/60" : ""}">
									<span class="text-xs text-base-content/60">${BookkeepingView.msg("bookkeeping.assetKind." + a.kind().name())}</span>
									${a.name()} (${a.currency()})
									@if(a.hidden())<span class="badge badge-sm badge-ghost ml-1">${BookkeepingView.msg("bookkeeping.settings.hidden")}</span>@endif
								</span>
								<form method="post" action="${base}/${a.id().toString()}/move" class="contents">
									<input type="hidden" name="direction" value="up" />
									<button type="submit" class="btn btn-xs btn-ghost" disabled="${sibs.get(0).equals(a.id())}" aria-label="${BookkeepingView.msg("bookkeeping.settings.up", a.name())}">↑</button>
								</form>
								<form method="post" action="${base}/${a.id().toString()}/move" class="contents">
									<input type="hidden" name="direction" value="down" />
									<button type="submit" class="btn btn-xs btn-ghost" disabled="${sibs.get(sibs.size() - 1).equals(a.id())}" aria-label="${BookkeepingView.msg("bookkeeping.settings.down", a.name())}">↓</button>
								</form>
								<a href="${base}?editAsset=${a.id().toString()}#bk-row-${a.id().toString()}" class="btn btn-xs btn-ghost">${BookkeepingView.msg("bookkeeping.settings.edit")}</a>
								<form method="post" action="${base}/${a.id().toString()}/delete" class="contents" data-confirm="${BookkeepingView.msg("bookkeeping.settings.delete.confirmUsed", a.name())}">
									<button type="submit" class="btn btn-xs btn-ghost text-error">${BookkeepingView.msg("bookkeeping.settings.delete")}</button>
								</form>
							</div>
						@endif
					</li>
				@endif
			@endfor
		@endfor
	</ul>`)
	@template._components.card(cssClass = "mt-3", bodyClass = "p-3", body = @`<div>
		<h3 class="text-sm font-semibold mb-2">${BookkeepingView.msg("bookkeeping.settings.asset.add")}</h3>
		@template.bookkeeping.fragments.assetForm(action = base, currencies = currencies, kind = AssetKind.BANK, name = "", currency = book.baseCurrency(), openingBalance = "", paymentDay = null, hidden = false, editing = false, cancelHref = "", banks = assets.stream().map(x -> x.asset()).filter(x -> x.kind() == AssetKind.BANK && !x.hidden()).toList(), linkedAssetId = null)
	</div>`)
</details>
