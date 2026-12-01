@import java.util.UUID
@import net.luversof.web.gate.bookkeeping.support.BookkeepingView
@import net.luversof.web.gate.bookkeeping.httpexchange.BookClient.BookSummary
@param gg.jte.Content content
@param String title = ""
@param UUID bookId = null
@param String bookName = null
<%-- 가계부 밖(목록)에서 좌측 메뉴에 늘어놓을 가계부들. 비면 메뉴 없이 본문만(초대 · 오류 화면). --%>
@param java.util.List<BookSummary> books = null
@param String active = ""
@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"

<%-- 가계부 화면 껍데기. 가계부 안이면(bookId) 주식 · PoE 와 같은 좌측 메뉴 틀(lg 미만은 하단 dock)에 본문을 화면 폭 전부로 둔다.
     가계부 밖(목록 · 초대)은 메뉴 없이 본문만. 링크가 bookId 를 품어 설정 메뉴 묶음(navmenu) 대신 여기서 만든다.
     메뉴는 개요 / 기록 / 분석 / 관리 / 데이터 로 묶는다(docs/design/bookkeeping-ui-v2.md - 항목 8개가 같은 무게로 늘어서 무엇부터 볼지 알 수 없었다).
     active: overview · month · assets · cashflow · stats · settings · import · mmbak. --%>
!{ String suffix = BookkeepingView.msg("bookkeeping.title.suffix"); }
!{ String base = bookId == null ? null : "/bookkeeping/" + bookId; }
!{ boolean listMenu = bookId == null && books != null && !books.isEmpty(); }
@template._layout.defaultLayout(
	title = title == null || title.isEmpty() ? suffix : title + " · " + suffix,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	hideHamburger = bookId != null || listMenu,
	content = @`
		@if(listMenu)
			<%-- 가계부 목록: 가계부 안과 같은 좌측 메뉴 틀에 목록 · 각 가계부 개요 링크(2026-12-01 - 목록에서만 메뉴가 사라져 길을 잃었다) --%>
			@template._components.sidebar.frame(
				label = BookkeepingView.msg("bookkeeping.nav.label"),
				menu = @`
					@template._components.sidebar.link(href = "/bookkeeping?all=1", label = BookkeepingView.msg("bookkeeping.nav.books"), active = true, messageCode = "bookkeeping.nav.books")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.books"))
					@for(var s : books)
						@template._components.sidebar.link(href = "/bookkeeping/" + s.book().id() + "/overview", label = s.book().name(), messageCode = "bookkeeping.nav.overview")
					@endfor
				`,
				dock = @`
					@template._components.sidebar.dockItem(href = "/bookkeeping?all=1", label = BookkeepingView.msg("bookkeeping.nav.books"), active = true, messageCode = "bookkeeping.nav.books")
					@for(var s : books.subList(0, Math.min(4, books.size())))
						@template._components.sidebar.dockItem(href = "/bookkeeping/" + s.book().id() + "/overview", label = s.book().name(), messageCode = "bookkeeping.nav.overview")
					@endfor
				`,
				content = content
			)
		@elseif(bookId == null)
			<div class="w-full p-4">${content}</div>
		@else
			@template._components.sidebar.frame(
				label = BookkeepingView.msg("bookkeeping.nav.label"),
				header = bookName == null ? null : @`<p class="sidebar-label px-6 pb-2 text-xs font-semibold text-base-content/60 truncate" title="${bookName}">${bookName}</p>`,
				menu = @`
					@template._components.sidebar.link(href = base + "/overview", label = BookkeepingView.msg("bookkeeping.nav.overview"), active = "overview".equals(active), messageCode = "bookkeeping.nav.overview")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.record"))
					@template._components.sidebar.link(href = base, label = BookkeepingView.msg("bookkeeping.nav.month"), active = "month".equals(active), messageCode = "bookkeeping.nav.month")
					@template._components.sidebar.link(href = base + "/assets", label = BookkeepingView.msg("bookkeeping.nav.assets"), active = "assets".equals(active), messageCode = "bookkeeping.nav.assets")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.analysis"))
					@template._components.sidebar.link(href = base + "/cashflow", label = BookkeepingView.msg("bookkeeping.nav.cashflow"), active = "cashflow".equals(active), messageCode = "bookkeeping.nav.cashflow")
					@template._components.sidebar.link(href = base + "/stats", label = BookkeepingView.msg("bookkeeping.nav.stats"), active = "stats".equals(active), messageCode = "bookkeeping.nav.stats")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.manage"))
					@template._components.sidebar.link(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active), messageCode = "bookkeeping.nav.settings")
					@template._components.sidebar.link(href = "/bookkeeping?all=1", label = BookkeepingView.msg("bookkeeping.nav.books"), messageCode = "bookkeeping.nav.books")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.data"))
					@template._components.sidebar.link(href = base + "/import", label = BookkeepingView.msg("bookkeeping.import.link"), active = "import".equals(active), messageCode = "bookkeeping.import.link")
					@template._components.sidebar.link(href = base + "/import/mmbak", label = BookkeepingView.msg("bookkeeping.mmbak.link"), active = "mmbak".equals(active), messageCode = "bookkeeping.mmbak.link")
				`,
				dock = @`
					@template._components.sidebar.dockItem(href = base + "/overview", label = BookkeepingView.msg("bookkeeping.nav.overview"), active = "overview".equals(active), messageCode = "bookkeeping.nav.overview")
					@template._components.sidebar.dockItem(href = base, label = BookkeepingView.msg("bookkeeping.nav.month"), active = "month".equals(active), messageCode = "bookkeeping.nav.month")
					@template._components.sidebar.dockItem(href = base + "/assets", label = BookkeepingView.msg("bookkeeping.nav.assets"), active = "assets".equals(active), messageCode = "bookkeeping.nav.assets")
					@template._components.sidebar.dockItem(href = base + "/cashflow", label = BookkeepingView.msg("bookkeeping.nav.analysis"), active = "cashflow".equals(active) || "stats".equals(active), messageCode = "bookkeeping.nav.cashflow")
					@template._components.sidebar.dockItem(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active), messageCode = "bookkeeping.nav.settings")
				`,
				content = content
			)
		@endif
	`
)
