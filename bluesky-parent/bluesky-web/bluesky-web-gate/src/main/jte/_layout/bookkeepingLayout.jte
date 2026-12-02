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
<%-- 대시보드(개요)면 true. 나머지 가계부 화면은 상세 화면이라 PC 폭에서 촘촘하다(docs/design/gate-density.md). --%>
@param boolean dashboard = false

<%-- 가계부 화면 껍데기. 가계부 안이면(bookId) 주식 · PoE 와 같은 좌측 메뉴 틀(lg 미만은 하단 dock)에 본문을 화면 폭 전부로 둔다.
     가계부 밖(목록 · 초대)은 메뉴 없이 본문만. 링크가 bookId 를 품어 설정 메뉴 묶음(navmenu) 대신 여기서 만든다.
     메뉴는 개요 / 기록 / 분석 / 관리 / 데이터 로 묶는다(docs/design/bookkeeping-ui-v2.md - 항목 8개가 같은 무게로 늘어서 무엇부터 볼지 알 수 없었다).
     active: books(목록) · overview · month · assets · cashflow · stats · networth · report · settings · import · mmbak. --%>
!{ String suffix = BookkeepingView.msg("bookkeeping.title.suffix"); }
!{ var first = bookId == null && books != null && !books.isEmpty() ? books.get(0).book() : null; }
!{ UUID menuBookId = bookId != null ? bookId : first == null ? null : first.id(); }
!{ String menuBookName = bookId != null ? bookName : first == null ? null : first.name(); }
!{ String base = menuBookId == null ? null : "/bookkeeping/" + menuBookId; }
@template._layout.defaultLayout(
	title = title == null || title.isEmpty() ? suffix : title + " · " + suffix,
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	hideHamburger = menuBookId != null,
	density = dashboard ? "" : "compact",
	content = @`
		@if(menuBookId == null)
			<div class="w-full p-4">${content}</div>
		@else
			@template._components.sidebar.frame(
				label = BookkeepingView.msg("bookkeeping.nav.label"),
				header = menuBookName == null ? null : @`<p class="sidebar-label px-6 pb-2 text-xs font-semibold text-base-content/60 truncate" title="${menuBookName}">${menuBookName}</p>`,
				menu = @`
					@template._components.sidebar.link(href = base + "/overview", label = BookkeepingView.msg("bookkeeping.nav.overview"), active = "overview".equals(active), messageCode = "bookkeeping.nav.overview")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.record"))
					@template._components.sidebar.link(href = base, label = BookkeepingView.msg("bookkeeping.nav.month"), active = "month".equals(active), messageCode = "bookkeeping.nav.month")
					@template._components.sidebar.link(href = base + "/assets", label = BookkeepingView.msg("bookkeeping.nav.assets"), active = "assets".equals(active), messageCode = "bookkeeping.nav.assets")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.analysis"))
					@template._components.sidebar.link(href = base + "/cashflow", label = BookkeepingView.msg("bookkeeping.nav.cashflow"), active = "cashflow".equals(active), messageCode = "bookkeeping.nav.cashflow")
					@template._components.sidebar.link(href = base + "/stats", label = BookkeepingView.msg("bookkeeping.nav.stats"), active = "stats".equals(active), messageCode = "bookkeeping.nav.stats")
					@template._components.sidebar.link(href = base + "/networth", label = BookkeepingView.msg("bookkeeping.nav.networth"), active = "networth".equals(active), messageCode = "bookkeeping.nav.networth")
					@template._components.sidebar.link(href = base + "/report", label = BookkeepingView.msg("bookkeeping.nav.report"), active = "report".equals(active), messageCode = "bookkeeping.nav.report")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.manage"))
					@template._components.sidebar.link(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active), messageCode = "bookkeeping.nav.settings")
					@template._components.sidebar.link(href = "/bookkeeping?all=1", label = BookkeepingView.msg("bookkeeping.nav.books"), active = "books".equals(active), messageCode = "bookkeeping.nav.books")
					@template._components.sidebar.group(label = BookkeepingView.msg("bookkeeping.nav.group.data"))
					@template._components.sidebar.link(href = base + "/import", label = BookkeepingView.msg("bookkeeping.import.link"), active = "import".equals(active), messageCode = "bookkeeping.import.link")
					@template._components.sidebar.link(href = base + "/import/mmbak", label = BookkeepingView.msg("bookkeeping.mmbak.link"), active = "mmbak".equals(active), messageCode = "bookkeeping.mmbak.link")
				`,
				dock = @`
					@template._components.sidebar.dockItem(href = base + "/overview", label = BookkeepingView.msg("bookkeeping.nav.overview"), active = "overview".equals(active), messageCode = "bookkeeping.nav.overview")
					@template._components.sidebar.dockItem(href = base, label = BookkeepingView.msg("bookkeeping.nav.month"), active = "month".equals(active), messageCode = "bookkeeping.nav.month")
					@template._components.sidebar.dockItem(href = base + "/assets", label = BookkeepingView.msg("bookkeeping.nav.assets"), active = "assets".equals(active), messageCode = "bookkeeping.nav.assets")
					@template._components.sidebar.dockItem(href = base + "/cashflow", label = BookkeepingView.msg("bookkeeping.nav.analysis"), active = "cashflow".equals(active) || "stats".equals(active) || "networth".equals(active) || "report".equals(active), messageCode = "bookkeeping.nav.cashflow")
					@template._components.sidebar.dockItem(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active) || "books".equals(active) || "import".equals(active) || "mmbak".equals(active), messageCode = "bookkeeping.nav.settings")
				`,
				content = @`
					@if("cashflow".equals(active) || "stats".equals(active) || "networth".equals(active) || "report".equals(active))
						@template._components.sidebar.subnav(label = BookkeepingView.msg("bookkeeping.nav.group.analysis"), items = @`
							@template._components.sidebar.subnavItem(href = base + "/cashflow", label = BookkeepingView.msg("bookkeeping.nav.cashflow"), active = "cashflow".equals(active))
							@template._components.sidebar.subnavItem(href = base + "/stats", label = BookkeepingView.msg("bookkeeping.nav.stats"), active = "stats".equals(active))
							@template._components.sidebar.subnavItem(href = base + "/networth", label = BookkeepingView.msg("bookkeeping.nav.networth"), active = "networth".equals(active))
							@template._components.sidebar.subnavItem(href = base + "/report", label = BookkeepingView.msg("bookkeeping.nav.report"), active = "report".equals(active))
						`)
					@elseif("settings".equals(active) || "books".equals(active) || "import".equals(active) || "mmbak".equals(active))
						@template._components.sidebar.subnav(label = BookkeepingView.msg("bookkeeping.nav.group.manage"), items = @`
							@template._components.sidebar.subnavItem(href = base + "/settings", label = BookkeepingView.msg("bookkeeping.nav.settings"), active = "settings".equals(active))
							@template._components.sidebar.subnavItem(href = "/bookkeeping?all=1", label = BookkeepingView.msg("bookkeeping.nav.books"), active = "books".equals(active))
							@template._components.sidebar.subnavItem(href = base + "/import", label = BookkeepingView.msg("bookkeeping.import.link"), active = "import".equals(active))
							@template._components.sidebar.subnavItem(href = base + "/import/mmbak", label = BookkeepingView.msg("bookkeeping.mmbak.link"), active = "mmbak".equals(active))
						`)
					@endif
					${content}
				`
			)
		@endif
	`
)
