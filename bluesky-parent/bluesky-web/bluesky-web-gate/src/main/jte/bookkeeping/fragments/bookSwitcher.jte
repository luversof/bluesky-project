@import java.util.List
@import java.util.UUID
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book
@param UUID bookId
@param String bookName
@param List<Book> books
@param String cssClass = ""

<%-- 지금 가계부 이름. 가계부가 여러 개면 눌러서 다른 가계부의 내역으로 간다(드롭다운 - 스크립트 없이). 하나면 이름만. --%>
<div class="${cssClass}">
	@if(books.size() > 1)
		<details class="dropdown w-full">
			<summary class="btn btn-sm btn-ghost w-full justify-between font-semibold" aria-label="${BookkeepingView.msg("bookkeeping.nav.switchBook")}">
				<span class="truncate" title="${bookName}">${bookName}</span>
				<span aria-hidden="true">▾</span>
			</summary>
			<ul class="menu dropdown-content bg-base-100 rounded-box z-50 mt-1 w-56 p-2 shadow">
				@for(var b : books)
					<li><a href="/bookkeeping/${b.id().toString()}" class="${b.id().equals(bookId) ? "active" : ""}" aria-current="${b.id().equals(bookId) ? "page" : null}"><span class="truncate">${b.name()}</span></a></li>
				@endfor
			</ul>
		</details>
	@else
		<p class="px-3 py-1 text-sm font-semibold truncate" title="${bookName}">${bookName}</p>
	@endif
</div>
