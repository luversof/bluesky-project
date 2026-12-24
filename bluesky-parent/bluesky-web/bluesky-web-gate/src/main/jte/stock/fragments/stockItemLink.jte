@import net.luversof.web.gate.stock.util.StockDetailLinkUtil

<%-- 종목 이름. 종목을 알면 종목 상세로 잇고, 등록되지 않은 종목은 이름만 적는다. 조각만 갈아 끼우는 상자(hx-boost) 안에서도 화면째 옮긴다. --%>
@param Object stockItemId = null
@param String name
@if(stockItemId != null)<a class="link link-hover" href="${StockDetailLinkUtil.item(stockItemId.toString())}" hx-boost="false">${name}</a>@else${name}@endif