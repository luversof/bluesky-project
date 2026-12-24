<%-- 한 줄에 들어갈 만큼만 보이는 종목 이름. 잘린 나머지는 도움말로 보이고, 누르면 종목 상세로 간다. 줄 높이 24px 은 누르는 자리다. --%>
@param Object stockItemId = null
@param String name
<span class="max-w-full min-w-0 inline-block tooltip" data-tip="${name}"><span class="truncate block leading-6">@template.stock.fragments.stockItemLink(stockItemId = stockItemId, name = name)</span></span>
