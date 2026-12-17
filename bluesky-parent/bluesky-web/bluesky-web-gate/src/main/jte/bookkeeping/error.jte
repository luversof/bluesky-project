@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.view.PageContext
@param String error = ""
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS

!{ String title = BookkeepingView.msg("bookkeeping.title.error"); }
@template._layout.bookkeepingLayout(
	title = title,
	ctx = ctx,
	content = @`
		@template._components.pageHeader(title = title)
		@template._components.alert(message = error, cssClass = "")
		<a href="/bookkeeping?all=1" class="btn btn-sm btn-ghost mt-4">${BookkeepingView.msg("bookkeeping.nav.books")}</a>
	`
)
