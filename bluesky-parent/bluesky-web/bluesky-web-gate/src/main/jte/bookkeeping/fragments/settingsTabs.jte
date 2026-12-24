@import java.util.UUID
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param UUID bookId
@param String active
@param String sub = null

<%-- 설정 탭: 탭마다 주소가 따로다. 데이터 탭은 CSV(가져오기 · 내보내기) 화면과 편한가계부 동기화 화면 둘 - sub 로 고른다.
     categories · plan · fx · data · book · books. --%>
!{ String base = "/bookkeeping/" + bookId; }
!{ String[][] tabs = { {"categories", base + "/settings/categories"}, {"plan", base + "/settings/plan"}, {"fx", base + "/settings/fx"}, {"data", base + "/import"}, {"book", base + "/settings/book"}, {"books", base + "/settings/books"} }; }
<nav class="tabs tabs-box mb-4 w-full overflow-x-auto flex-nowrap" aria-label="${BookkeepingView.msg("bookkeeping.settings.tabs")}">
	@for(var t : tabs)
		<a class="tab whitespace-nowrap ${t[0].equals(active) ? "tab-active" : ""}" aria-current="${t[0].equals(active) ? "page" : null}" href="${t[1]}">${BookkeepingView.msg("bookkeeping.settings.tab." + t[0])}</a>
	@endfor
</nav>
@if("data".equals(active))
	<nav class="mb-4 flex gap-4 text-sm" aria-label="${BookkeepingView.msg("bookkeeping.settings.tab.data")}">
		<a class="link tap-target-24 ${"mmbak".equals(sub) ? "link-hover" : "font-semibold"}" aria-current="${"mmbak".equals(sub) ? null : "page"}" href="${base}/import">${BookkeepingView.msg("bookkeeping.import.title")}</a>
		<a class="link tap-target-24 ${"mmbak".equals(sub) ? "font-semibold" : "link-hover"}" aria-current="${"mmbak".equals(sub) ? "page" : null}" href="${base}/import/mmbak">${BookkeepingView.msg("bookkeeping.mmbak.title")}</a>
	</nav>
@endif
