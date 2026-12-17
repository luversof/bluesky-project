@import java.util.List
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary
@import net.luversof.web.gate.view.PageContext
@param List<BookSummary> books
@param List<String> currencies
@param String error = null
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

!{ String title = BookkeepingView.msg("bookkeeping.title.index"); }
@template._layout.bookkeepingLayout(
	title = title,
	books = books,
	active = "books",
	ctx = ctx,
	content = @`
		@template._components.pageHeader(title = title, description = BookkeepingView.msg("bookkeeping.index.description"))
		@if(error != null)
			@template._components.alert(message = error)
		@endif

		@if(books.isEmpty())
			@template._components.emptyState(message = BookkeepingView.msg("bookkeeping.index.empty"), hint = BookkeepingView.msg("bookkeeping.index.empty.hint"), boxed = true)
		@endif
		<div class="mt-6">@template.bookkeeping.fragments.bookList(books = books, currencies = currencies)</div>
	`
)
