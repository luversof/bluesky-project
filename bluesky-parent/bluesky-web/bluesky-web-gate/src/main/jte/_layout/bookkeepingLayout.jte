@import java.util.UUID
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@param gg.jte.Content content
@param String title = ""
@param UUID bookId = null
@param String bookName = null
@param String active = ""
@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"

<%-- 가계부 화면 껍데기. 가계부 안이면(bookId) 주식 · PoE 와 같은 좌측 메뉴 틀(lg 미만은 하단 dock)에 본문을 화면 폭 전부로 둔다.
     가계부 밖(목록 · 초대)은 메뉴 없이 본문만. 링크가 bookId 를 품어 설정 메뉴 묶음(navmenu) 대신 여기서 만든다.
     active: month · assets · stats · settings · import · mmbak. --%>
!{ String suffix = BookkeepingView.msg("bookkeeping.title.suffix"); }
!{ String base = bookId == null ? null : "/bookkeeping/" + bookId; }
@template._layout.defaultLayout(
	title = title == null || title.isEmpty() ? suffix : title + " · " + suffix,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	hideHamburger = bookId != null,
	content = @`
		@if(bookId == null)
			<div class="w-full p-4">${content}</div>
		@else
			@template._components.sidebar.frame(
				label = BookkeepingView.msg("bookkeeping.nav.label"),
				header = bookName == null ? null : @`<p class="sidebar-label px-6 pb-2 text-xs font-semibold text-base-content/60 truncate" title="${bookName}">${bookName}</p>`,
				menu = @`
					@template._components.sidebar.link(href = base, label = BookkeepingView.msg("bookkeeping.nav.month"), active = "month".equals(active), messageCode = "bookkeeping.nav.month")
					@template._components.sidebar.link(href = base + "/assets", label = BookkeepingView.msg("bookkeeping.nav.assets"), active = "assets".equals(active), messageCode = "bookkeeping.nav.assets")
					@template._components.sidebar.link(href = base + "/stats", label = BookkeepingView.msg("bookkeeping.nav.stats"), active = "stats".equals(active), messageCode = "bookkeeping.nav.stats")
					@template._components.sidebar.link(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active), messageCode = "bookkeeping.nav.settings")
					@template._components.sidebar.link(href = base + "/import", label = BookkeepingView.msg("bookkeeping.import.link"), active = "import".equals(active), messageCode = "bookkeeping.import.link")
					@template._components.sidebar.link(href = base + "/import/mmbak", label = BookkeepingView.msg("bookkeeping.mmbak.link"), active = "mmbak".equals(active), messageCode = "bookkeeping.mmbak.link")
					@template._components.sidebar.link(href = "/bookkeeping?all=1", label = BookkeepingView.msg("bookkeeping.nav.books"), messageCode = "bookkeeping.nav.books")
				`,
				dock = @`
					@template._components.sidebar.dockItem(href = base, label = BookkeepingView.msg("bookkeeping.nav.month"), active = "month".equals(active), messageCode = "bookkeeping.nav.month")
					@template._components.sidebar.dockItem(href = base + "/assets", label = BookkeepingView.msg("bookkeeping.nav.assets"), active = "assets".equals(active), messageCode = "bookkeeping.nav.assets")
					@template._components.sidebar.dockItem(href = base + "/stats", label = BookkeepingView.msg("bookkeeping.nav.stats"), active = "stats".equals(active), messageCode = "bookkeeping.nav.stats")
					@template._components.sidebar.dockItem(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active), messageCode = "bookkeeping.nav.settings")
					@template._components.sidebar.dockItem(href = "/bookkeeping?all=1", label = BookkeepingView.msg("bookkeeping.nav.books"), messageCode = "bookkeeping.nav.books")
				`,
				content = content
			)
		@endif
	`
)
