@import java.util.List
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.controller.BookkeepingSettingsViewController.SettingsPage
@param SettingsPage page
@param List<String> currencies
@param String error = null
@param boolean isAuthenticated = false
@param String username = ""
@param String profile = "local"

!{ String title = BookkeepingView.msg("bookkeeping.title.settings"); }
@template._layout.bookkeepingLayout(
	title = page.book().name() + " " + title,
	bookId = page.book().id(),
	bookName = page.book().name(),
	active = "settings",
	isAuthenticated = isAuthenticated,
	username = username,
	profile = profile,
	content = @`
		@template._components.ui.pageHeader(title = page.book().name(), description = title)
		@if(error != null)
			<div role="alert" class="alert alert-error mb-4"><span>${error}</span></div>
		@endif
		@if(page.notice() != null)
			<div role="status" class="alert alert-success mb-4"><span>${page.notice()}</span></div>
		@endif
		<%-- xl 이상 2열. 분류는 안에서 이미 2열이라 두 칸을 다 쓴다. 칸 높이가 달라 위쪽 정렬. --%>
		<div class="grid gap-x-6 xl:grid-cols-2 items-start">
			@template.bookkeeping.fragments.settingsBook(page = page, currencies = currencies)
			@template.bookkeeping.fragments.settingsMembers(page = page)
			<div class="min-w-0 xl:col-span-2">@template.bookkeeping.fragments.settingsCategories(page = page)</div>
			@template.bookkeeping.fragments.settingsAssets(page = page, currencies = currencies)
			@template.bookkeeping.fragments.settingsBudgets(page = page)
			@template.bookkeeping.fragments.settingsFavorites(page = page)
			@template.bookkeeping.fragments.settingsRecurrings(page = page)
		</div>
	`
)
