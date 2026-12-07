@import java.util.UUID
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary
@param gg.jte.Content content
@param String title = ""
@param UUID bookId = null
@param String bookName = null
<%-- 가계부 밖(목록)에서 메뉴를 만들 가계부들. 첫 가계부로 가계부 안과 같은 메뉴를 그린다(2026-12-02 - 목록만 메뉴가 짧아
     항목이 사라진 것처럼 보였다). 비면 메뉴 없이 본문만(초대 · 오류 화면). --%>
@param java.util.List<BookSummary> books = null
@param String active = ""
@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"

<%-- 가계부 화면 껍데기. 가계부 안이면(bookId) 주식 · PoE 와 같은 좌측 메뉴 틀(lg 미만은 하단 dock)에 본문을 화면 폭 전부로 둔다.
     가계부 밖(첫 가계부 만들기 · 초대)은 메뉴 없이 본문만. 링크가 bookId 를 품어 설정 메뉴 묶음(navmenu) 대신 여기서 만든다.
     메뉴는 내역 / 통계 / 자산 / 설정 넷(docs/design/bookkeeping-ui-v3.md). 메뉴 위는 지금 가계부 - 여러 개면 눌러서 다른 가계부로 간다.
     active: books(첫 가계부 만들기) · month · stats · assets · settings. --%>
!{ String suffix = BookkeepingView.msg("bookkeeping.title.suffix"); }
!{ var first = bookId == null && books != null && !books.isEmpty() ? books.get(0).book() : null; }
!{ UUID menuBookId = bookId != null ? bookId : first == null ? null : first.id(); }
!{ String menuBookName = bookId != null ? bookName : first == null ? null : first.name(); }
!{ String base = menuBookId == null ? null : "/bookkeeping/" + menuBookId; }
!{ var others = menuBookId == null ? java.util.List.<net.luversof.web.gate.bookkeeping.httpexchange.BookClient.Book>of() : net.luversof.web.gate.bookkeeping.support.BookSwitcher.mine(); }
<%-- 가계부 화면은 모두 상세 화면이라 PC 폭에서 촘촘하다(density compact, docs/design/gate-density.md). --%>
@template._layout.defaultLayout(
	title = title == null || title.isEmpty() ? suffix : title + " · " + suffix,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	hideHamburger = menuBookId != null,
	density = "compact",
	content = @`
		@if(menuBookId == null)
			<div class="w-full p-4">${content}</div>
		@else
			@template._components.sidebar.frame(
				label = BookkeepingView.msg("bookkeeping.nav.label"),
				tooltipBounds = true,
				header = menuBookName == null ? null : @`@template.bookkeeping.fragments.bookSwitcher(bookId = menuBookId, bookName = menuBookName, books = others, cssClass = "sidebar-label px-4 pb-2")`,
				menu = @`
					@template._components.sidebar.link(href = base, label = BookkeepingView.msg("bookkeeping.nav.month"), active = "month".equals(active), messageCode = "bookkeeping.nav.month")
					@template._components.sidebar.link(href = base + "/stats", label = BookkeepingView.msg("bookkeeping.nav.stats"), active = "stats".equals(active), messageCode = "bookkeeping.nav.stats")
					@template._components.sidebar.link(href = base + "/assets", label = BookkeepingView.msg("bookkeeping.nav.assets"), active = "assets".equals(active), messageCode = "bookkeeping.nav.assets")
					@template._components.sidebar.link(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active), messageCode = "bookkeeping.nav.settings")
				`,
				dock = @`
					@template._components.sidebar.dockItem(href = base, label = BookkeepingView.msg("bookkeeping.nav.month"), active = "month".equals(active), messageCode = "bookkeeping.nav.month")
					@template._components.sidebar.dockItem(href = base + "/stats", label = BookkeepingView.msg("bookkeeping.nav.stats"), active = "stats".equals(active), messageCode = "bookkeeping.nav.stats")
					@template._components.sidebar.dockItem(href = base + "/assets", label = BookkeepingView.msg("bookkeeping.nav.assets"), active = "assets".equals(active), messageCode = "bookkeeping.nav.assets")
					@template._components.sidebar.dockItem(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active), messageCode = "bookkeeping.nav.settings")
				`,
				content = @`
					<%-- 좁은 화면(좌측 메뉴가 숨는 lg 미만)은 본문 위에 가계부 고르기 --%>
					<div class="lg:hidden mb-2">@template.bookkeeping.fragments.bookSwitcher(bookId = menuBookId, bookName = menuBookName, books = others)</div>
					${content}
				`
			)
		@endif
	`
)
