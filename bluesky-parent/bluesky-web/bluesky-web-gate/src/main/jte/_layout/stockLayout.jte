@import io.github.luversof.boot.context.support.MessageUtil
@param gg.jte.Content contentStock
@param boolean isAuthenticated = false
@param String username = ""
@param String loginUrl = "https://user.web.bluesky.local/login/redirect"
@param String profile = "local"
<%-- 화면 이름. 비면 예전처럼 "Bluesky Stock" 만. 실측 2026-09-09: 화면 12개의 <title> 이 전부 같아 탭·히스토리에서 구분이 안 됐다. --%>
@param String pageTitle = ""
<%-- 대시보드면 true(큰 숫자 카드 · 큰 그래프). 나머지 주식 화면은 상세 화면이라 PC 폭에서 촘촘하다(docs/design/gate-density.md). --%>
@param boolean dashboard = false

@template._layout.defaultLayout(
	title = pageTitle == null || pageTitle.isEmpty() ? "Bluesky Stock" : pageTitle + " \u00B7 Bluesky Stock",
	isAuthenticated = isAuthenticated,
	username = username,
	loginUrl = loginUrl,
	profile = profile,
	hideHamburger = true,
	density = dashboard ? "" : "compact",
	showHideAmounts = true,
	content = @`
		<!-- stock 전용 스크립트: 페이지·프래그먼트 스크립트보다 먼저 1회만 로드 (defaultLayout 에서 이관) -->
		<script src="/js/date-range-picker.js"></script>
		<%-- 표 행 선택 합산 공통(배당 변동 요인 · 실현손익 표의 인라인 스크립트가 바로 부른다 - 그래서 본문보다 먼저, classic 으로). --%>
		<script src="/js/stock/rowSelection.js"></script>
		<script type="module" src="/js/stock/selectionStorage.js"></script>
		<script type="module" src="/js/stock/multiSelectInit.js"></script>
		<script type="module" src="/js/stock/tagFilterChips.js"></script>

		<%-- 차트 라이브러리(chart.umd.min.js 203KB)+헬퍼는 전역 선로드하지 않는다.
		     차트를 쓰는 화면에서 window.ensureStockCharts(cb) 로 필요할 때 로드한다.
		     (Chart 를 직접 쓰는 simulator 화면만 예외로 자체 로드) --%>

		@template._components.sidebar.frame(
			label = MessageUtil.getMessage("layout.menu.main.stock"),
			tooltipBounds = true,
			menu = @`@template._components.navmenu(menu = "stock")`,
			dock = @`@template._components.navdock(menu = "stock")`,
			content = @`${contentStock}`
		)

		<!-- Global date-range inputs (used by HTMX initial fragment loads) -->
		<div id="globalDateRangeInputs" style="display:none">
			<input type="hidden" id="globalStartInstantInput" name="startDate" value="">
			<input type="hidden" id="globalEndInstantInput" name="endDate" value="">
			<input type="hidden" id="globalTimeZoneInput" name="timeZone" value="">
			<input type="hidden" id="globalRangeModeInput" name="rangeMode" value="">
		</div>

		<script src="/js/stock/globalDateRange.js"></script>
		<script src="/js/stock/detailFilterState.js"></script>
		<script src="/js/stock/tableSort.js"></script>
		<%-- 브라우저 표 정렬(자산 현황 · 배당 수익 분석). 두 조각이 한 벌씩 들고 있던 것을 모았다(2026-10-22). --%>
		<script src="/js/stock/clientTableSort.js"></script>
		<script src="/js/stock/multiSelectDropdown.js"></script>

		<%-- 조각 교체 알림(보조기술용): common.ts 가 정착 때 '화면 이름: 내용 갱신됨' 을 넣는다(실측 2026-09-10: 알림 0). --%>
		<div id="stockLiveStatus" class="sr-only" role="status" aria-live="polite" data-message-updated="${MessageUtil.getMessage("common.message.content.updated")}"></div>
	`
)
