@import java.util.List
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary
@param List<BookSummary> books
@param List<String> currencies
@param String error = null
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

!{ String title = BookkeepingView.msg("bookkeeping.title.index"); }
@template._layout.bookkeepingLayout(
	title = title,
	books = books,
	active = "books",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = title, description = BookkeepingView.msg("bookkeeping.index.description"))
		@if(error != null)
			<div role="alert" class="alert alert-error mb-4"><span>${error}</span></div>
		@endif

		@if(books.isEmpty())
			@template._components.ui.emptyState(message = BookkeepingView.msg("bookkeeping.index.empty"), hint = BookkeepingView.msg("bookkeeping.index.empty.hint"), boxed = true)
		@endif
		<div class="mt-6">@template.bookkeeping.fragments.bookList(books = books, currencies = currencies)</div>
	`
)
