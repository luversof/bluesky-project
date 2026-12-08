@import java.util.List
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@param SettingsPage page
@param List<String> currencies
@param java.util.Map<String, java.math.BigDecimal> budgetHints = null
@param String error = null
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

<%-- 설정: 탭마다 주소가 따로다(fragments/settingsTabs). 탭에 필요한 것만 컨트롤러가 채운다. --%>
!{ String title = BookkeepingView.msg("bookkeeping.title.settings"); }
!{ String tab = page.tab(); }
@template._layout.bookkeepingLayout(
	title = page.book().name() + " " + title,
	bookId = page.book().id(),
	bookName = page.book().name(),
	active = "settings",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = title)
		@template.bookkeeping.fragments.settingsTabs(bookId = page.book().id(), active = tab)
		@if(error != null)
			<div role="alert" class="alert alert-error mb-4"><span>${error}</span></div>
		@endif
		@if(page.notice() != null)
			<div role="status" class="alert alert-success mb-4"><span>${page.notice()}</span></div>
		@endif
		@if("categories".equals(tab))
			@template.bookkeeping.fragments.settingsCategories(page = page)
		@elseif("plan".equals(tab))
			<%-- xl 이상 2열. 칸 높이가 달라 위쪽 정렬. --%>
			<div class="grid gap-x-6 xl:grid-cols-2 items-start">
				@template.bookkeeping.fragments.settingsBudgets(page = page, hints = budgetHints)
				<div class="min-w-0">
					@template.bookkeeping.fragments.settingsRecurrings(page = page)
					@template.bookkeeping.fragments.settingsFavorites(page = page)
				</div>
			</div>
		@elseif("fx".equals(tab))
			@template.bookkeeping.fragments.settingsFx(page = page)
		@elseif("book".equals(tab))
			<div class="grid gap-x-6 xl:grid-cols-2 items-start">
				@template.bookkeeping.fragments.settingsBook(page = page, currencies = currencies)
				@template.bookkeeping.fragments.settingsMembers(page = page)
			</div>
		@elseif("books".equals(tab))
			@template.bookkeeping.fragments.bookList(books = page.books(), currencies = currencies, current = page.book().id())
		@endif
	`
)
