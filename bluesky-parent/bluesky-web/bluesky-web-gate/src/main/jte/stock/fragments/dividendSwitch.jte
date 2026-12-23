@import io.github.luversof.boot.context.support.MessageUtil

<%-- 지수 비교의 배당 포함 | 배당 제외 단추. 화면의 모든 비교가 함께 바뀐다. 구역마다 하나씩 둬 그 그래프가 어느 쪽 값인지 바로 보인다.
     누르면 #indexComparison 만 바꿔 끼우고 누른 단추(key)는 화면의 같은 자리에 둔다. 종이에서는 누를 수 없어 빼고, 어느 쪽 값인지는 화면 설명 줄이 적는다. --%>
@param boolean dividends
@param String key = "top"

<div class="join shrink-0 print:hidden" hx-boost="true" hx-target="#indexComparison" hx-select="#indexComparison" hx-swap="outerHTML show:none" hx-replace-url="true" hx-sync="#indexComparison:replace" data-swap-anchor-key="dividends-${key}" role="group" aria-label="${MessageUtil.getMessage("stock.indexComparison.dividends.switch")}">
	<a id="dividends-${key}-on" class="btn btn-xs join-item ${dividends ? "btn-primary" : "btn-outline"}" aria-current="${dividends ? "true" : null}" href="/stock/index-comparison">${MessageUtil.getMessage("stock.indexComparison.dividends.included")}</a>
	<a id="dividends-${key}-off" class="btn btn-xs join-item ${dividends ? "btn-outline" : "btn-primary"}" aria-current="${dividends ? null : "true"}" href="/stock/index-comparison?dividends=false">${MessageUtil.getMessage("stock.indexComparison.dividends.excluded")}</a>
</div>
