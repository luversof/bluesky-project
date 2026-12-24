@import net.luversof.web.gate.util.CspNonceHolder
@import java.util.List
@import net.luversof.web.gate.stock.controller.StockTradeHtmxController.Activity
@import net.luversof.web.gate.stock.domain.Account
@import net.luversof.web.gate.stock.domain.StockItem
@import java.util.UUID
@import java.time.ZoneId
@import java.time.format.DateTimeFormatter
@import java.time.Instant
@import java.math.BigDecimal
@import java.text.DecimalFormat
@import io.github.luversof.boot.context.support.MessageUtil
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.util.StockDetailLinkUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.time.LocalDate
@import java.time.YearMonth
@import java.util.ArrayList
@import java.util.Arrays
@import java.util.Map
@import java.util.Objects
@import java.util.TreeMap
@import java.util.function.Function
@import net.luversof.web.gate.stock.controller.StockTradeHtmxController
@import net.luversof.web.gate.stock.util.ActivityChartBuckets
@import net.luversof.web.gate.stock.util.ChartSeriesJs
@import net.luversof.web.gate.stock.util.StockCoveredRangeUtil
@import net.luversof.web.gate.stock.util.StockMessageSplitUtil
@import net.luversof.web.gate.stock.util.StockZoneUtil

@param List<Activity> activities
@param String activityView = "all"
@param Instant startDate = null
@param Instant endDate = null
@param String timeZone = null
@param String rangeMode = null
@param String dataFirstDate = null
@param List<Account> accountList = null
@param List<StockItem> stockItemList = null
@param List<String> stockTagList = List.of()
@param UUID selectedAccountId = null
@param UUID selectedStockItemId = null
@param List<UUID> selectedAccountIds = List.of()
@param List<UUID> selectedStockItemIds = List.of()
@param List<String> selectedStockTags = List.of()
@param long buyCount = 0L
@param long sellCount = 0L
@param BigDecimal buyAmount = BigDecimal.ZERO
@param BigDecimal sellAmount = BigDecimal.ZERO
@param long dividendCount = 0L
@param BigDecimal dividendAmount = BigDecimal.ZERO
@param Map<UUID, String> accountNames = Map.of()

!{
	DecimalFormat df = StockFormatUtil.wonFormat();
	BigDecimal safeBuy = buyAmount != null ? buyAmount : BigDecimal.ZERO;
	BigDecimal safeSell = sellAmount != null ? sellAmount : BigDecimal.ZERO;
	BigDecimal safeDividend = dividendAmount != null ? dividendAmount : BigDecimal.ZERO;
	Function<Object, String> countMessage = value -> StockViewSupport.msg("common.count", value);
	String advancedSearchLabel = MessageUtil.getMessage("stock.activity.label.advanced.search");
	String accountLabel = MessageUtil.getMessage("common.label.account");
	String stockLabel = MessageUtil.getMessage("common.label.stock");
	String buyLabel = MessageUtil.getMessage("stock.trade.label.buy");
	String sellLabel = MessageUtil.getMessage("stock.trade.label.sell");
	String dividendLabel = MessageUtil.getMessage("stock.activity.label.dividend");
	String realizedProfitLabel = MessageUtil.getMessage("stock.profit.realized");
	String dividendChartTitle = MessageUtil.getMessage("stock.activity.chart.dividend.title");
	String realizedChartTitle = MessageUtil.getMessage("stock.activity.chart.realized.title");
	String tradeStatusLabel = MessageUtil.getMessage("stock.activity.card.trade.status");
	String dividendReceivedLabel = MessageUtil.getMessage("stock.activity.card.dividend.received");
	// 이 목록은 기간이 걸린다. 대시보드의 "최근 활동" 카드는 기간을 안 받으므로 그쪽 문구(no.data)는 그대로 둔다.
		String noActivityDataLabel = MessageUtil.getMessage("stock.activity.message.no.period.data");
	String dateLabel = MessageUtil.getMessage("common.label.date");
	String typeLabel = MessageUtil.getMessage("common.label.type");
	String stockNameLabel = MessageUtil.getMessage("stock.activity.label.stock.name");
	String detailLabel = MessageUtil.getMessage("common.label.detail");
	String amountLabel = MessageUtil.getMessage("common.label.amount");
	String sharesPattern = MessageUtil.getMessage("stock.activity.label.shares");
	// The unit hugs the number in Korean ("111주") but needs a space in English ("111 shares"),
	// so the spacing lives in the message and the template splits it at the placeholder.
	String sharesBefore = StockMessageSplitUtil.beforePlaceholder(sharesPattern);
	String sharesAfter = StockMessageSplitUtil.afterPlaceholder(sharesPattern);
	// 1 주일 때의 뒤 꼬리(영어 " share") - 2026-10-01 영어 점검에서 "1 shares". 한국어는 같은 "주".
	String sharesAfterOne = StockMessageSplitUtil.afterPlaceholder(MessageUtil.getMessage("stock.activity.label.shares.one"));
}

<%-- 보이는 뷰 하나만 그린다. activityView 가 "all" 이면(스크립트 없는 환경/직접 호출) 예전처럼 3종 모두. --%>
!{boolean showCalendarView = "all".equals(activityView) || "calendar".equals(activityView);}
!{boolean showTimelineView = "all".equals(activityView) || "timeline".equals(activityView);}
!{boolean showListView = "all".equals(activityView) || "list".equals(activityView);}
<%-- 매매 화면과 같은 규칙: 서버가 실제로 적용한 기간 프리셋을 실어 보낸다. --%>
<div id="activityListFragment" data-activity-view="${activityView}" data-applied-range-mode="${rangeMode == null ? "" : rangeMode}">

	!{
		boolean isAllMode = "all".equals(rangeMode);
		ZoneId zone = StockZoneUtil.resolve(timeZone);
		LocalDate today = LocalDate.now(zone);
		LocalDate startLocal = startDate != null ? startDate.atZone(zone).toLocalDate() : null;
		LocalDate endLocal = endDate != null ? endDate.atZone(zone).toLocalDate() : null;
		boolean canNext = !isAllMode && endLocal != null && endLocal.isBefore(today);
		boolean canPrev = !isAllMode && startLocal != null && dataFirstDate != null && !dataFirstDate.isEmpty()
			&& startLocal.isAfter(LocalDate.parse(dataFirstDate));
		// '전체' 는 날짜를 안 보내므로 기간 배지가 빌 수밖에 없다. 그때는 이 화면이 실제로 그린 자료의
		// 구간을 대신 적는다 - 화면마다 덮는 범위가 다르므로 사용자 전체의 최초 일자를 쓰면 틀린 날짜가 나온다.
		var coveredRange = StockCoveredRangeUtil.covered(activities, StockTradeHtmxController.Activity::date, zone);
	}
	@template.stock.htmx.fragments.components.dateRangeNavBar(
		pickerName = "activityPicker",
		btnClass = "date-range-btn",
		canPrev = canPrev,
		canNext = canNext,
		rangeMode = rangeMode,
		startDate = startLocal,
		endDate = endLocal,
		coveredStartDate = coveredRange.startDate(),
		coveredEndDate = coveredRange.endDate()
	)

	@template.stock.htmx.fragments.components.listSearchForm(
		formId = "activitySearchForm",
		contentUrl = "/stock/htmx/activity-list",
		fragmentId = "activityListFragment",
		idPrefix = "activity",
		summaryLabel = advancedSearchLabel,
		accountLabel = accountLabel,
		stockLabel = stockLabel,
		accountList = accountList,
		stockItemList = stockItemList,
		stockTagList = stockTagList,
		selectedAccountId = selectedAccountId,
		selectedStockItemId = selectedStockItemId,
		selectedAccountIds = selectedAccountIds,
		selectedStockItemIds = selectedStockItemIds,
		selectedStockTags = selectedStockTags,
		startDate = startDate,
		endDate = endDate,
		timeZone = timeZone,
		rangeMode = rangeMode,
		zone = zone,
		activityRefresh = true
	)


	<%-- Summary Cards --%>
	<%-- 자동 검사가 짚을 자리를 준다(달 카드 · 달력 항목과 같은 관례). 이 카드의 "건" 은 묶인 줄 수를 센 적이 있다. --%>
	<%-- 매매 내역 카드와 같이 화면이 아니라 자리 폭으로 세 칸을 정한다(2026-12-24 실측 640px: 큰 금액이 숫자 중간에서 끊겼다) --%>
	<div class="@container mb-4"><div class="grid grid-cols-1 @3xl:grid-cols-3 gap-3" data-activity-summary="true">

		<%-- Card 1: 매매 현황 --%>
		@template._components.card(bodyClass = "p-4", cssClass = "", body = @`
				<div class="text-xs text-base-content/60 mb-1">${tradeStatusLabel}</div>
				<div class="flex flex-wrap items-baseline gap-1 mb-2">
					<span class="text-xl font-semibold amount-value" data-activity-kind="buy-amount">₩${df.format(safeBuy)}</span>
					<span class="text-xs text-base-content/60">${buyLabel}</span>
				</div>
				<div class="flex gap-4 text-xs text-base-content/60">
					<span class="whitespace-nowrap">${buyLabel} <span class="font-medium text-base-content/70" data-activity-kind="buy-count">${countMessage.apply(buyCount)}</span></span>
					<span>${sellLabel} <span class="font-medium amount-value" data-activity-kind="sell-amount">₩${df.format(safeSell)}</span> <span class="whitespace-nowrap">· <span class="text-base-content/70" data-activity-kind="sell-count">${countMessage.apply(sellCount)}</span></span></span>
				</div>
		`)

		<%-- Card 2: 배당 수령 --%>
		@template._components.card(bodyClass = "p-4", cssClass = "", body = @`
				<div class="text-xs text-base-content/60 mb-1">${dividendReceivedLabel}</div>
				<div class="flex flex-wrap items-baseline gap-1 mb-2">
					<span class="text-xl font-semibold text-dividend amount-value" data-activity-kind="dividend-amount">₩${df.format(safeDividend)}</span>
				</div>
				<div class="text-xs text-base-content/60" data-activity-kind="dividend-count">${countMessage.apply(dividendCount)}</div>
		`)

		<%-- Card 3: 실현 손익. 예전 "활동 합계"(건수)는 앞 두 카드의 건수를 더한 값뿐이었다(2026-12-22). 매매 화면의 실현 손익 카드와 같은 값이다. --%>
		!{
			BigDecimal realizedSum = activities == null ? BigDecimal.ZERO : activities.stream()
				.map(Activity::realizedProfit).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
		}
		@template._components.card(bodyClass = "p-4", cssClass = "", body = @`
				<div class="text-xs text-base-content/60 mb-1 flex items-center gap-1">
					<span>${realizedProfitLabel}</span>
					@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.realized.tooltip.source"))
				</div>
				<div class="text-xl font-semibold ${StockFormatUtil.amountTone(realizedSum)} amount-value" data-activity-kind="realized-amount">${realizedSum.signum() == 0 ? "" : (realizedSum.signum() > 0 ? "+" : "-")}₩${df.format(realizedSum.abs())}</div>
		`)
	</div></div>

	!{
		// 캘린더 뷰: timeZone 적용 LocalDate 기준 일별 그룹핑 → 활동이 있는 월만 그리드 생성
		TreeMap<LocalDate, List<Activity>> activityByDate = new TreeMap<>();
		if (activities != null) {
			for (Activity calActivity : activities) {
				if (calActivity.date() == null) continue;
				activityByDate.computeIfAbsent(StockZoneUtil.recordedDate(calActivity.date(), zone), k -> new ArrayList<Activity>()).add(calActivity);
			}
		}
		List<YearMonth> activityMonths = activityByDate.keySet().stream().map(YearMonth::from).distinct().sorted().toList();
		String[] weekdayLabels = MessageUtil.getMessage("common.calendar.weekdays").split(",");
		String calendarTabLabel = MessageUtil.getMessage("stock.activity.view.calendar");
		String timelineTabLabel = MessageUtil.getMessage("stock.activity.view.timeline");
		String listTabLabel = MessageUtil.getMessage("stock.activity.view.list");
		// 뷰마다 문서 제목을 달리한다. 실측 2026-09-12: 세 뷰가 "활동 내역" 한 종류를 써서 브라우저 탭·기록에서
		// 구분되지 않았다(시뮬레이터 3탭 3종·관리 2탭 2종·배당 2탭 2종은 이미 이름을 붙인다).
		// 이 화면의 전환은 브라우저 안에서 패널을 갈아 끼우므로 서버 렌더만으로는 닿지 않는다 - 탭이 제 제목을 들고 있게 해서
		// 이미 붙어 있는 패널로 되돌아갈 때(요청 없는 전환)도 제목이 맞게 한다.
		String activityTitleBase = MessageUtil.getMessage("stock.page.activity.title") + " · ";

		// 월별 집계: 월(YearMonth) → [배당(세후), 실현손익, 매수, 매도] 합 (활동 있는 월만, 기간 순)
		// [2] 매수 · [3] 매도는 월 카드 헤더의 요약에만 쓴다(2026-09-08). 접힌 달 카드가 건수만 보여 줘
		// 한 화면이 빈 막대 여덟 줄로 채워졌는데, 이 합은 이미 여기서 돌고 있었다.
		// [0] 배당(세후) · [1] 실현손익. 예전에는 매수/매도/배당 금액을 한 축에 올렸는데,
		// 성격이 다른 값이라 작은 쪽이 보이지 않았다(실측 2026-09-07: 배당 중앙값이 최대 막대의
		// 0.62% = 170px 차트에서 1px). 이제 성격별로 나눠 각자 축을 준다.
		TreeMap<YearMonth, BigDecimal[]> monthlyChartAmounts = new TreeMap<>();
		for (Map.Entry<LocalDate, List<Activity>> chartDayEntry : activityByDate.entrySet()) {
			BigDecimal[] monthSums = monthlyChartAmounts.computeIfAbsent(YearMonth.from(chartDayEntry.getKey()), k -> new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO });
			for (Activity chartActivity : chartDayEntry.getValue()) {
				BigDecimal chartAmount = chartActivity.amount() != null ? chartActivity.amount() : BigDecimal.ZERO;
				if ("TRADE".equals(chartActivity.type())) {
					// 실현손익은 매도에만 붙는다(매수는 null). 요약 카드·연도별 표와 같은 규칙이다.
					if (chartActivity.realizedProfit() != null) { monthSums[1] = monthSums[1].add(chartActivity.realizedProfit()); }
					if ("BUY".equals(chartActivity.tradeType())) { monthSums[2] = monthSums[2].add(chartAmount); }
					else { monthSums[3] = monthSums[3].add(chartAmount); }
				} else { monthSums[0] = monthSums[0].add(chartAmount); }
			}
		}
		// 빈 달도 칸을 두고 60 개월이 넘으면 해 단위(매매 화면 월별 막대와 같은 규칙, 2026-10-27) - ActivityChartBuckets.
		String activityChartDataJs = ActivityChartBuckets.js(monthlyChartAmounts)
			+ "var activityChartSeriesLabels=" + ChartSeriesJs.stringArray(Arrays.asList(dividendLabel, realizedProfitLabel)) + ";"
			+ "var activityChartEmptyNotes=" + ChartSeriesJs.stringArray(Arrays.asList(
				MessageUtil.getMessage("stock.dividend.message.no.period.history"),
				MessageUtil.getMessage("stock.trade.chart.message.no.sell.data"))) + ";";
	}

	@if(!activityMonths.isEmpty())
		@template._components.card(cssClass = "mb-4", bodyClass = "p-3 block", body = @`
			<%-- 성격이 다른 둘을 각자 축으로 그린다. 배당은 매달 꾸준하고 작고, 실현손익은 판 달에만
				 크게 난다 - 한 축에 두면 배당이 1px 이 된다. 부호는 손익 차트에만 뜻이 있다
				 (플러스는 벌었고 마이너스는 잃은 것이라 설명이 필요 없다).
				 둘은 축도 가리키기도 따로라 PC 폭(xl)부터 나란히 둔다(2026-12-03 2xl, 12-23 xl - 1280px 에서 쌓으면 목록이 340px 아래로 밀렸다). 칸은 min-w-0 - 없으면 그려 둔 canvas 폭이 칸을 붙잡아 창을 줄여도 안 줄어든다. --%>
			<div class="grid gap-x-4 xl:grid-cols-2">
				<div class="min-w-0">
					<div class="mb-1 text-xs font-medium text-base-content/70">${dividendChartTitle}</div>
					<div class="chart-box relative w-full h-[150px]">
						<canvas id="activityDividendChart" role="img" aria-label="${dividendLabel}" class="amount-chart"></canvas>
					</div>
				</div>
				<div class="min-w-0">
					<div class="mt-3 xl:mt-0 mb-1 text-xs font-medium text-base-content/70">${realizedChartTitle}</div>
					<div class="chart-box relative w-full h-[150px]">
						<canvas id="activityRealizedChart" role="img" aria-label="${realizedProfitLabel}" class="amount-chart"></canvas>
					</div>
				</div>
			</div>
		`)
	@endif

	<%-- View Tabs: 캘린더/타임라인/목록 (클라이언트 사이드 전환, localStorage 유지) --%>
	<div role="tablist" class="tabs tabs-scroll tabs-box w-full bg-base-200/70 p-1 mb-4" id="activityViewTabs">
		<a role="tab" data-activity-view-tab="calendar" data-view-page-title="${activityTitleBase + calendarTabLabel}" aria-controls="${showCalendarView ? "activityCalendarView" : null}" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${calendarTabLabel}</a>
		<a role="tab" data-activity-view-tab="timeline" data-view-page-title="${activityTitleBase + timelineTabLabel}" aria-controls="${showTimelineView ? "activityTimelineView" : null}" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${timelineTabLabel}</a>
		<a role="tab" data-activity-view-tab="list" data-view-page-title="${activityTitleBase + listTabLabel}" aria-controls="${showListView ? "activityListView" : null}" class="tab flex-1 cursor-pointer text-base-content/60 hover:text-base-content" tabindex="0">${listTabLabel}</a>
	</div>

	<%-- Calendar View --%>
	@if(showCalendarView)
	<div id="activityCalendarView" role="tabpanel" class="hidden">
		@if(activityMonths.isEmpty())
			@template._components.emptyState(message = noActivityDataLabel, action = !isAllMode ? @`@template._components.ui.widenRangeButton()` : null)
		@else
			<div class="space-y-3">
				<%-- 기간이 길면 캘린더가 세로로 매우 길어지므로 최신 월만 펼치고 나머지는 접는다 --%>
				!{YearMonth latestActivityMonth = activityMonths.get(activityMonths.size() - 1);}
				<%-- 최신 달부터(타임라인과 같은 차례, 2026-10-28). 오래된 달부터면 전체 기간에 카드 73 개 아래 끝에 펼친 이번 달이 있었다. --%>
				@for(YearMonth activityMonth : activityMonths.reversed())
					!{
						String ymKey = activityMonth.toString();
						LocalDate monthFirstDay = activityMonth.atDay(1);
						int startPad = monthFirstDay.getDayOfWeek().getValue() % 7;
						int daysInMonth = activityMonth.lengthOfMonth();
						int totalCells = ((startPad + daysInMonth + 6) / 7) * 7;
						String monthTitle = activityMonth.getYear() + "." + String.format("%02d", activityMonth.getMonthValue());
						// 줄 수가 아니라 묶이기 전 건수를 센다. 위 '전체 활동' 카드와 같은 규칙이다 - 실측 2026-09-11:
						// 올해 기준 월 카드의 합이 114 인데 헤더는 214 였다(전체 기간은 310 대 460).
						int monthActivityCount = activityByDate.subMap(monthFirstDay, true, activityMonth.atEndOfMonth(), true).values().stream().flatMap(List::stream).mapToInt(Activity::recordCount).sum();
					}
					<details class="surface p-3" open="${activityMonth.equals(latestActivityMonth)}">
						!{BigDecimal[] monthSummary = monthlyChartAmounts.getOrDefault(activityMonth, new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO });}
						<summary class="flex flex-wrap items-baseline gap-x-2 gap-y-1 cursor-pointer select-none tap-target-24">
							<span class="text-sm font-semibold">${monthTitle}</span>
							<span class="text-xs text-base-content/60">${countMessage.apply(monthActivityCount)}</span>
							<%-- 접힌 채로도 그 달에 무슨 일이 있었는지 읽히게. 0 인 항목은 적지 않는다. --%>
							<span class="ml-auto flex flex-wrap gap-x-3 text-xs tabular-nums" data-activity-month-summary>
								@if(monthSummary[2].signum() != 0)
									<span><span class="text-base-content/60">${buyLabel}</span> <span class="amount-value">₩${String.format("%,d", StockFormatUtil.displayWon(monthSummary[2]))}</span></span>
								@endif
								@if(monthSummary[3].signum() != 0)
									<span><span class="text-base-content/60">${sellLabel}</span> <span class="amount-value">₩${String.format("%,d", StockFormatUtil.displayWon(monthSummary[3]))}</span></span>
								@endif
								@if(monthSummary[0].signum() != 0)
									<span><span class="text-base-content/60">${dividendLabel}</span> <span class="amount-value text-dividend">₩${String.format("%,d", StockFormatUtil.displayWon(monthSummary[0]))}</span></span>
								@endif
								@if(monthSummary[1].signum() != 0)
									<span><span class="text-base-content/60">${realizedProfitLabel}</span> <span class="amount-value font-semibold ${StockFormatUtil.amountTone(monthSummary[1])}">${monthSummary[1].signum() == 0 ? "" : (monthSummary[1].signum() > 0 ? "+" : "-")}₩${String.format("%,d", StockFormatUtil.displayWon(monthSummary[1].abs()))}</span></span>
								@endif
							</span>
						</summary>
						<div class="mt-2">
						<%-- 날짜 그리드와 동일한 gap/패딩 + 가운데 정렬로 컬럼 라인을 맞춘다. 토/일은 빨간색 --%>
						<div class="grid grid-cols-7 gap-1 text-2xs text-base-content/60 mb-1 text-center">
							@for(int weekdayIndex = 0; weekdayIndex < weekdayLabels.length; weekdayIndex++)
								<div class="p-1${weekdayIndex == 0 || weekdayIndex == 6 ? " text-error" : ""}">${weekdayLabels[weekdayIndex]}</div>
							@endfor
						</div>
						<div class="grid grid-cols-7 gap-1">
							@for(int cellIndex = 0; cellIndex < totalCells; cellIndex++)
								!{
									LocalDate cellDate = monthFirstDay.plusDays((long) cellIndex - startPad);
									boolean inMonth = cellIndex >= startPad && cellIndex < startPad + daysInMonth;
									List<Activity> dayActivities = inMonth ? activityByDate.get(cellDate) : null;
									boolean hasActivity = dayActivities != null && !dayActivities.isEmpty();
									long dayBuyCount = 0;
									long daySellCount = 0;
									long dayDividendCount = 0;
									BigDecimal dayNetAmount = BigDecimal.ZERO;
									if (hasActivity) {
										for (Activity dayActivity : dayActivities) {
											BigDecimal dayAmount = dayActivity.amount() != null ? dayActivity.amount() : BigDecimal.ZERO;
											// 칸의 ●N 도 줄이 아니라 묶이기 전 건수다(월 카드·타임라인과 같은 규칙).
											int dayRecords = dayActivity.recordCount();
											if ("TRADE".equals(dayActivity.type())) {
												if ("BUY".equals(dayActivity.tradeType())) { dayBuyCount += dayRecords; dayNetAmount = dayNetAmount.subtract(dayAmount); }
												else { daySellCount += dayRecords; dayNetAmount = dayNetAmount.add(dayAmount); }
											} else { dayDividendCount += dayRecords; dayNetAmount = dayNetAmount.add(dayAmount); }
										}
									}
									boolean isToday = inMonth && cellDate.equals(today);
									boolean isWeekend = cellIndex % 7 == 0 || cellIndex % 7 == 6;
									String holidayName = inMonth ? net.luversof.core.calendar.KoreanHolidays.holidayName(cellDate) : null;
									boolean isRedDay = isWeekend || holidayName != null;
								}
								<%-- 칸 하나에 유틸리티 80자가 실려 전체 기간(N칸)에서 210KB 였다. 모양은 main.css 의 .cal-day / .cal-day-act 가 같은 토큰으로 낸다.
								     빠지는 속성(data-cal-*, title)은 줄을 나누면 빈 줄의 탭이 그대로 실리므로 한 줄에 둔다.
								     활동 있는 칸은 클릭으로 그날 상세를 펼치므로 버튼 역할·탭 포커스·aria-expanded 를 준다(수익률 표의 행과 같은 규칙,
								     실측 2026-09-09: 전체 기간 181칸이 키보드로는 열 수 없었다). Enter/Space 는 common.ts 가 받는다. --%>
								<div class="cal-day ${isToday ? "border-primary" : "border-transparent"}${!inMonth ? " cal-day-out" : ""}${hasActivity ? " cal-day-act" : ""} tooltip" data-cal-date="${hasActivity ? cellDate.toString() : null}" data-cal-month="${hasActivity ? ymKey : null}" role="${hasActivity ? "button" : null}" tabindex="${hasActivity ? "0" : null}" aria-expanded="${hasActivity ? "false" : null}" aria-controls="${hasActivity ? "cal-detail-" + cellDate.toString() : null}" data-tip="${holidayName}">
									<%-- 칸은 role=button 이라 버튼 목록에 오른다. 보이는 건 날짜 숫자뿐이지만
									     낭독기에는 온 날짜를 준다 - '6' 만 들으면 어느 달인지 알 수 없다. --%>
									<div class="cal-day-num${isToday ? " text-primary" : (isRedDay ? " text-error" : "")}"><span aria-hidden="true">${cellDate.getDayOfMonth()}</span><span class="sr-only">${cellDate.toString()}</span></div>
									@if(holidayName != null)
										<div class="block tooltip" data-tip="${holidayName}"><div class="text-2xs leading-tight text-error/80 truncate">${holidayName}</div></div>
									@endif
									@if(hasActivity)
										<div class="flex flex-wrap gap-x-1 justify-center leading-tight">
											<%-- 종류를 색으로만 갈랐다 - 낭독기에는 "●8" 로만 들리고, 색으로 못 가르는 사람에게도 뜻이 없다
											     (실측 2026-09-12: 매수 text-profit · 매도 text-loss · 배당 text-dividend 세 가지가 모두 ●N 뿐).
											     보이는 글자는 그대로 두고 이름만 붙인다. --%>
											@if(dayBuyCount > 0)<span class="text-profit tooltip" data-tip="${buyLabel}"><span aria-hidden="true">●</span>${dayBuyCount}<span class="sr-only"> ${buyLabel}</span></span>@endif
											@if(daySellCount > 0)<span class="text-loss tooltip" data-tip="${sellLabel}"><span aria-hidden="true">●</span>${daySellCount}<span class="sr-only"> ${sellLabel}</span></span>@endif
											@if(dayDividendCount > 0)<span class="text-dividend tooltip" data-tip="${dividendLabel}"><span aria-hidden="true">●</span>${dayDividendCount}<span class="sr-only"> ${dividendLabel}</span></span>@endif
										</div>
										<div class="block tooltip" data-tip="${MessageUtil.getMessage("stock.activity.timeline.cash")} ${dayNetAmount.signum() < 0 ? "-" : ""}₩${df.format(dayNetAmount.abs())}"><div class="amount-value text-2xs text-base-content/60 truncate">${dayNetAmount.signum() < 0 ? "-" : ""}₩${df.format(dayNetAmount.abs())}</div></div>
									@endif
								</div>
							@endfor
						</div>
						<%-- 날짜 셀 클릭 시 해당 날짜 상세 목록 표시 (미리 렌더된 hidden 블록을 JS로 토글) --%>
						<div class="selection-reveal mt-2" data-cal-panel="${ymKey}">
							<div>
								@for(Map.Entry<LocalDate, List<Activity>> dayEntry : activityByDate.subMap(monthFirstDay, true, activityMonth.atEndOfMonth(), true).entrySet())
									<div class="hidden rounded-field bg-base-200/50 p-2 mb-1" id="cal-detail-${dayEntry.getKey().toString()}" data-cal-detail="${dayEntry.getKey().toString()}">
										<div class="text-xs font-semibold mb-1">${dayEntry.getKey().toString()}</div>
										<div class="space-y-1">
											@for(Activity dayDetailActivity : dayEntry.getValue())
												!{
													boolean detailIsTrade = "TRADE".equals(dayDetailActivity.type());
													boolean detailIsBuy = detailIsTrade && "BUY".equals(dayDetailActivity.tradeType());
													// 매수·매도 금액은 거래 금액이지 손익이 아니다. 손익 색(빨강=수익 · 파랑=손실)을 현금 방향에 쓰면
													// 이익이 난 매도가 손실 색으로 찍힌다 - 실측 2026-09-11: 매도 금액이 text-loss(rgb 49,89,196) 였다.
													// 같은 화면 목록 뷰와 매매 화면 상세 목록은 둘 다 금액을 기본색으로 두고 배당만 색을 준다 - 그 규칙에 맞춘다.
													String detailAmountColor = detailIsTrade ? "" : "text-dividend";
												}
												<div class="flex items-center gap-2 text-xs flex-wrap">
													@if(detailIsTrade)
														<span class="badge badge-sm badge-outline ${detailIsBuy ? "badge-error" : "badge-info"}">${detailIsBuy ? buyLabel : sellLabel}</span>
													@else
														<span class="badge badge-sm badge-outline badge-success">${dividendLabel}</span>
													@endif
													<a href="${StockDetailLinkUtil.item(dayDetailActivity.stockItemId() != null ? dayDetailActivity.stockItemId().toString() : "")}" class="link link-hover font-semibold">${dayDetailActivity.stockItemName()}</a>
													<span class="text-base-content/60 whitespace-nowrap">
														@if(detailIsTrade)
															${sharesBefore}<span class="amount-value">${String.format("%,d", dayDetailActivity.quantity())}</span>${Integer.valueOf(1).equals(dayDetailActivity.quantity()) ? sharesAfterOne : sharesAfter}
														@else
															${dayDetailActivity.description()}
														@endif
													</span>
													<%-- 이 줄은 (날짜·유형·종목·매매구분) 이 같은 활동을 계좌를 가로질러 묶은 것이라 한 줄이 여러 계좌를 뜻할 수 있다.
													     목록 뷰는 계좌를 적는데 이 상세는 적지 않아 어느 계좌 것인지 알 수 없었다 - 실측 2026-09-11(2026-07-20):
													     "매수 한 ETF 62주" 한 줄이 목록에서는 계좌 3개(연금 계좌·연금 계좌·+1)였다.
													     목록 뷰와 같은 표기(최대 2개 + 나머지는 +N 툴팁)를 쓴다. --%>
													@if(dayDetailActivity.accountIds() != null && !dayDetailActivity.accountIds().isEmpty())
														<span class="flex flex-wrap items-center gap-1 min-w-0" data-cal-detail-accounts>
															@for(int di = 0; di < Math.min(2, dayDetailActivity.accountIds().size()); di++)
																<span class="badge badge-outline h-auto whitespace-normal py-0.5 text-left badge-sm">${accountNames != null ? accountNames.getOrDefault(dayDetailActivity.accountIds().get(di), "") : ""}</span>
															@endfor
															@if(dayDetailActivity.accountIds().size() > 2)
																!{List<String> detailAccountLabels = dayDetailActivity.accountIds().stream().map(id -> accountNames != null ? accountNames.getOrDefault(id, "") : "").filter(n -> n != null && !n.isBlank()).toList();}
																@template._components.ui.tooltip(text = String.join(", ", detailAccountLabels), content = @`<span class="badge badge-outline h-auto whitespace-normal py-0.5 text-left text-base-content/70 badge-sm">+${dayDetailActivity.accountIds().size() - 2}</span>`)
															@endif
														</span>
													@endif
													@template.stock.htmx.fragments.components.mergedRecordBadge(recordCount = dayDetailActivity.recordCount(), accountCount = dayDetailActivity.accountIds() == null ? 0 : dayDetailActivity.accountIds().size())
													<span class="ml-auto tabular-nums font-semibold amount-value ${detailAmountColor}">₩${String.format("%,d", StockFormatUtil.displayWon(dayDetailActivity.amount()))}</span>
												</div>
											@endfor
										</div>
									</div>
								@endfor
							</div>
						</div>
						</div>
					</details>
				@endfor
			</div>
		@endif
	</div>
	@endif

	<%-- Timeline View: 날짜 내림차순 세로 타임라인 --%>
	@if(showTimelineView)
	<div id="activityTimelineView" role="tabpanel" class="hidden">
		@if(activityByDate.isEmpty())
			@template._components.emptyState(message = noActivityDataLabel, action = !isAllMode ? @`@template._components.ui.widenRangeButton()` : null)
		@else
			@template._components.card(cssClass = "", bodyClass = "p-4 block", body = @`
				<%-- 타임라인은 날짜 묶음이 쭉 이어질 뿐이라 5.5화면을 굴려도 지금이 몇 월인지 알 수 없었다
				     (실측 2026-09-10: 이 화면의 제목 수 0, 날짜 묶음 42개). 달이 바뀌는 자리에 구역 제목을 넣는다. --%>
				!{ YearMonth tlPrevMonth = null; }
				<div class="relative border-l-2 border-base-300 ml-1.5 pl-6 space-y-6">
					@for(Map.Entry<LocalDate, List<Activity>> tlEntry : activityByDate.descendingMap().entrySet())
						!{
							LocalDate tlDate = tlEntry.getKey();
							List<Activity> tlActivities = tlEntry.getValue();
							long tlBuyCount = 0;
							long tlSellCount = 0;
							long tlDividendCount = 0;
							BigDecimal tlNetAmount = BigDecimal.ZERO;
							for (Activity tlActivity : tlActivities) {
								BigDecimal tlAmount = tlActivity.amount() != null ? tlActivity.amount() : BigDecimal.ZERO;
								// 하루 요약의 "매수 N건" 도 줄이 아니라 묶이기 전 건수다(캘린더 월 카드와 같은 이유).
								int tlRecords = tlActivity.recordCount();
								if ("TRADE".equals(tlActivity.type())) {
									if ("BUY".equals(tlActivity.tradeType())) { tlBuyCount += tlRecords; tlNetAmount = tlNetAmount.subtract(tlAmount); }
									else { tlSellCount += tlRecords; tlNetAmount = tlNetAmount.add(tlAmount); }
								} else { tlDividendCount += tlRecords; tlNetAmount = tlNetAmount.add(tlAmount); }
							}
							boolean tlNetPositive = tlNetAmount.compareTo(BigDecimal.ZERO) >= 0;
							String tlWeekday = weekdayLabels[tlDate.getDayOfWeek().getValue() % 7];
							String tlDateTitle = tlDate.getMonthValue() + "/" + tlDate.getDayOfMonth() + " (" + tlWeekday + ")";
							StringBuilder tlSummarySb = new StringBuilder();
							if (tlBuyCount > 0) { tlSummarySb.append(buyLabel).append(" ").append(countMessage.apply(tlBuyCount)); }
							if (tlSellCount > 0) { if (tlSummarySb.length() > 0) { tlSummarySb.append(" · "); } tlSummarySb.append(sellLabel).append(" ").append(countMessage.apply(tlSellCount)); }
							if (tlDividendCount > 0) { if (tlSummarySb.length() > 0) { tlSummarySb.append(" · "); } tlSummarySb.append(dividendLabel).append(" ").append(countMessage.apply(tlDividendCount)); }
							String tlSummaryText = tlSummarySb.toString();
						}
						!{
							YearMonth tlMonth = YearMonth.from(tlDate);
							boolean tlMonthChanged = !tlMonth.equals(tlPrevMonth);
							tlPrevMonth = tlMonth;
						}
						@if(tlMonthChanged)
							<h2 class="-ml-[31px] pl-[31px] pt-1" data-page-section="${tlMonth.toString()}">${tlMonth.toString()}</h2>
						@endif
						<div class="relative">
							<span class="absolute -left-[31px] top-1 w-3 h-3 rounded-full bg-primary border-2 border-base-100"></span>
							<div class="flex flex-wrap items-baseline gap-x-2 gap-y-0.5 mb-1">
								<span class="text-sm font-semibold">${tlDateTitle}</span>
								<span class="text-xs text-base-content/60">${tlSummaryText}</span>
								<%-- 손익이 아니라 오간 돈이라 이름을 적고 손익 색을 쓰지 않는다 - 주식을 산 날이 파란 마이너스로 손실처럼 읽혔다(2026-12-22) --%>
								<span class="text-xs text-base-content/60 tooltip" data-tip="${MessageUtil.getMessage("stock.activity.timeline.cash.tip")}">${MessageUtil.getMessage("stock.activity.timeline.cash")}</span>
								<span class="text-xs tabular-nums font-semibold amount-value">${tlNetAmount.signum() == 0 ? "" : (tlNetPositive ? "+" : "-")}₩${df.format(tlNetAmount.abs())}</span>
							</div>
							<div class="space-y-1">
								@for(Activity tlRowActivity : tlActivities)
									!{
										boolean tlIsTrade = "TRADE".equals(tlRowActivity.type());
										boolean tlIsBuy = tlIsTrade && "BUY".equals(tlRowActivity.tradeType());
										// 캘린더 날짜 상세와 같은 이유로 거래 금액에는 손익 색을 쓰지 않는다(목록 뷰 규칙).
										String tlAmountColor = tlIsTrade ? "" : "text-dividend";
									}
									<div class="flex items-center gap-2 text-xs flex-wrap">
										@if(tlIsTrade)
											<span class="badge badge-sm badge-outline ${tlIsBuy ? "badge-error" : "badge-info"}">${tlIsBuy ? buyLabel : sellLabel}</span>
										@else
											<span class="badge badge-sm badge-outline badge-success">${dividendLabel}</span>
										@endif
										<a href="${StockDetailLinkUtil.item(tlRowActivity.stockItemId() != null ? tlRowActivity.stockItemId().toString() : "")}" class="link link-hover font-semibold">${tlRowActivity.stockItemName()}</a>
										<span class="text-base-content/60 whitespace-nowrap">
											@if(tlIsTrade)
												${sharesBefore}<span class="amount-value">${String.format("%,d", tlRowActivity.quantity())}</span>${Integer.valueOf(1).equals(tlRowActivity.quantity()) ? sharesAfterOne : sharesAfter}
											@else
												${tlRowActivity.description()}
											@endif
										</span>
										<%-- 캘린더 날짜 상세와 같은 이유로 계좌를 적는다 - 한 줄이 계좌를 가로질러 묶인 것이라
										     어느 계좌 것인지 보이지 않으면 목록 뷰와 정보가 어긋난다(실측 2026-09-11: 타임라인 계좌 표기 0개). --%>
										@if(tlRowActivity.accountIds() != null && !tlRowActivity.accountIds().isEmpty())
											<span class="flex flex-wrap items-center gap-1 min-w-0" data-timeline-accounts>
												@for(int ti = 0; ti < Math.min(2, tlRowActivity.accountIds().size()); ti++)
													<span class="badge badge-outline h-auto whitespace-normal py-0.5 text-left badge-sm">${accountNames != null ? accountNames.getOrDefault(tlRowActivity.accountIds().get(ti), "") : ""}</span>
												@endfor
												@if(tlRowActivity.accountIds().size() > 2)
													!{List<String> tlAccountLabels = tlRowActivity.accountIds().stream().map(id -> accountNames != null ? accountNames.getOrDefault(id, "") : "").filter(n -> n != null && !n.isBlank()).toList();}
													@template._components.ui.tooltip(text = String.join(", ", tlAccountLabels), content = @`<span class="badge badge-outline h-auto whitespace-normal py-0.5 text-left text-base-content/70 badge-sm">+${tlRowActivity.accountIds().size() - 2}</span>`)
												@endif
											</span>
										@endif
										@template.stock.htmx.fragments.components.mergedRecordBadge(recordCount = tlRowActivity.recordCount(), accountCount = tlRowActivity.accountIds() == null ? 0 : tlRowActivity.accountIds().size())
										<span class="ml-auto tabular-nums font-semibold amount-value ${tlAmountColor}">₩${String.format("%,d", StockFormatUtil.displayWon(tlRowActivity.amount()))}</span>
									</div>
								@endfor
							</div>
						</div>
					@endfor
				</div>
			`)
		@endif
	</div>
	@endif

	<%-- List View (기존 테이블) --%>
	@if(showListView)
	<div id="activityListView" role="tabpanel" class="hidden">
		<div class="card-body">
			@if(activities == null || activities.isEmpty())
				@template._components.emptyState(message = noActivityDataLabel, action = !isAllMode ? @`@template._components.ui.widenRangeButton()` : null)
			@else
				<div class="overflow-x-auto table-head-sticky-xl">
					<table class="table data-table w-full table-pin-rows pin-top-nav" data-activity-list-table data-sortable aria-label="${listTabLabel}">
						<thead>
							<tr>
								<th scope="col" aria-sort="descending" data-sort-dir="desc">${dateLabel}</th>
								<th scope="col" class="hidden sm:table-cell">${typeLabel}</th>
								<th scope="col">${stockNameLabel}</th>
								<th scope="col" class="hidden sm:table-cell">${detailLabel}</th>
								<th scope="col" class="text-right">${amountLabel}</th>
							</tr>
						</thead>
						<tbody>
							<%-- 휴대폰(640px 아래)에서는 구분을 날짜 아래, 수량 · 계좌를 종목명 아래에 접는다. 다섯 열이면 금액이 화면 밖으로 밀렸다(실측 2026-12-23 375px: 표 470px, 상자 311px). --%>
							@for(Activity activity : activities)
								!{boolean trade = "TRADE".equals(activity.type());}
								!{String typeBadgeClass = !trade ? "badge-success" : "BUY".equals(activity.tradeType()) ? "badge-error" : "badge-info";}
								!{String typeText = !trade ? dividendLabel : "BUY".equals(activity.tradeType()) ? buyLabel : sellLabel;}
								!{int accountCount = activity.accountIds() == null ? 0 : activity.accountIds().size();}
								<tr>
									<td class="whitespace-nowrap date-whole">
										${activity.date() != null ? StockZoneUtil.recordedDate(activity.date(), zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) : ""}
										<div class="sm:hidden"><span class="badge badge-sm badge-outline ${typeBadgeClass}">${typeText}</span></div>
									</td>
									<td class="hidden sm:table-cell">
										<span class="badge badge-sm badge-outline ${typeBadgeClass}">${typeText}</span>
									</td>
									<td class="font-semibold"><a href="${StockDetailLinkUtil.item(activity.stockItemId() != null ? activity.stockItemId().toString() : "")}" class="link link-hover">${activity.stockItemName()}</a>
										<div class="text-xs font-normal text-base-content/60 sm:hidden" data-activity-detail-folded>@if(trade)${sharesBefore}<span class="amount-value">${String.format("%,d", activity.quantity())}</span>${Integer.valueOf(1).equals(activity.quantity()) ? sharesAfterOne : sharesAfter}@if(accountCount > 0) · @endif@endif@if(accountCount > 0)${accountNames != null ? accountNames.getOrDefault(activity.accountIds().get(0), "") : ""}@endif@if(accountCount > 1) +${accountCount - 1}@endif @template.stock.htmx.fragments.components.mergedRecordBadge(recordCount = activity.recordCount(), accountCount = accountCount)</div>
									</td>
									<td class="hidden sm:table-cell">
										<div class="flex items-center gap-2 whitespace-nowrap">
											<span>
												@if("TRADE".equals(activity.type()))
													${sharesBefore}<span class="amount-value">${String.format("%,d", activity.quantity())}</span>${Integer.valueOf(1).equals(activity.quantity()) ? sharesAfterOne : sharesAfter}
												@else
													${activity.description()}
												@endif
											</span>

											<%-- Account Badges (Max 2 + Tooltip) --%>
											<%-- 계좌는 id 로 들고 다니고 표시 이름은 accountNames(id -> 이름) 에서 찾는다.
												 예전에는 이름 목록만 있어 화면에서 이름으로 id 를 되찾았다. --%>
											@if(activity.accountIds() != null && !activity.accountIds().isEmpty())
												<span class="flex flex-wrap items-center gap-1 min-w-0">
													@for(int i = 0; i < Math.min(2, activity.accountIds().size()); i++)
														<a href="${StockDetailLinkUtil.account(activity.accountIds().get(i) != null ? activity.accountIds().get(i).toString() : "")}" class="badge badge-outline h-auto whitespace-normal py-0.5 text-left text-base-content/70 link link-hover badge-sm">${accountNames != null ? accountNames.getOrDefault(activity.accountIds().get(i), "") : ""}</a>
													@endfor

													@if(activity.accountIds().size() > 2)
														!{List<String> allAccountLabels = activity.accountIds().stream().map(id -> accountNames != null ? accountNames.getOrDefault(id, "") : "").filter(n -> !n.isEmpty()).toList();}
														@template._components.ui.tooltip(text = String.join(", ", allAccountLabels), content = @`<span class="badge badge-outline h-auto whitespace-normal py-0.5 text-left text-base-content/70 badge-sm">+${activity.accountIds().size() - 2}</span>`)
													@endif
												</span>
											@endif
											@template.stock.htmx.fragments.components.mergedRecordBadge(recordCount = activity.recordCount(), accountCount = accountCount)
										</div>
									</td>
									<td class="text-right font-semibold amount-value ${"DIVIDEND".equals(activity.type()) ? "text-dividend" : ""}">
										₩${String.format("%,d", StockFormatUtil.displayWon(activity.amount()))}
									</td>
								</tr>
							@endfor
						</tbody>
					</table>
				</div>
			@endif
		</div>
	</div>
	@endif

	<script nonce="${CspNonceHolder.getNonce()}">
	(function() {
		const activityPicker = DateRangePicker.create({
			formId:      'activitySearchForm',
			startId:     'activityStartDateInput',
			endId:       'activityEndDateInput',
			instantStartId: 'activityStartInstantInput',
			instantEndId:   'activityEndInstantInput',
			timeZoneId:     'activityTimeZoneInput',
			rangeModeId: 'activityRangeModeInput',
			btnClass:    'date-range-btn',
			minDate:     '${dataFirstDate != null ? dataFirstDate : ""}',
			globalKey:   'globalDateRange',
			rootSelector: '#activityListFragment'
		});
		window.activityPicker = activityPicker;
		<%-- 기본값: 페이지 진입 시 기간 미지정이면 '이번달(mtd)'을 선택 (한번만 적용하도록 세션 가드) --%>
		try {
			if (window.activityPicker && typeof window.activityPicker.getState === 'function') {
				var __s = window.activityPicker.getState();
				if ((!__s || !__s.mode) && (!__s || !__s.start) && (!__s || !__s.end)) {
					var __key = 'dateRangeDefaultApplied:activityPicker';
					try {
						if (!sessionStorage.getItem(__key)) {
						var _btn = document.querySelector('#activityListFragment .date-range-btn');
						window.activityPicker.set('mtd', _btn || null);
						sessionStorage.setItem(__key, '1');
					}
					} catch(e) { window.activityPicker.set('mtd', null); }
				}
			}
		} catch(e) {}
	})();
	</script>

	<%-- 뷰 전환 탭/캘린더 상세 토글은 common.js 의 문서 위임 + htmx:afterSettle 복원으로 처리된다 --%>

	<script nonce="${CspNonceHolder.getNonce()}">
	(function() {
		$unsafe{activityChartDataJs}

		<%-- 월별 차트 두 개 — 배당(매달 꾸준함)과 실현손익(판 달에만)은 크기대가 달라 각자 축을 쓴다. --%>
		<%-- 한 축에 올렸을 때 배당은 최대 막대의 0.62%(약 1px)라 사실상 보이지 않았다(실측 2026-09-07). --%>
		<%-- Chart.js 는 ensureStockCharts 로 필요할 때 불러온다. htmx 재스왑 시 이전 인스턴스를 destroy 한다. --%>
		<%-- 스왑 정착 후 실행(setTimeout 0): 스왑 중엔 이전/새 canvas 가 공존할 수 있다. --%>
		setTimeout(function() {
		if (activityChartLabels.length === 0) return;
		window.ensureStockCharts(function() {
		if (typeof Chart === 'undefined') return;

		<%-- 압축 표기는 공용 포맷터 한 곳에 있다(로케일 + 경계 승격). 여기 사본에는 승격이 빠져 --%>
		<%-- 있었고 억 단위를 소수 없이 잘라 1.5 억이 '2억' 이 됐다(실측 2026-09-15). --%>
		var moneyTick = StockCharts.moneyTick;

		<%-- 색 · 막대 · 축은 공통 규칙(StockCharts.style). --%>
		var S = StockCharts.style;

		function drawActivityBar(canvasId, instKey, label, data, colorFn, signed, emptyNote) {
			var canvas = document.getElementById(canvasId);
			if (!canvas) return;
			if (window[instKey]) {
				try { window[instKey].destroy(); } catch (e) {}
				window[instKey] = null;
			}
			<%-- 값이 하나도 없으면 "1 / 0.8 / 0.6" 눈금만 선 빈 틀이 남는다(배당이 없던 2018 년, 2026-12-22). --%>
			if (StockCharts.renderChartEmptyNote(canvasId, data.every(function(v) { return Number(v) === 0; }), emptyNote)) return;
			window[instKey] = new Chart(canvas, {
				type: 'bar',
				data: {
					labels: activityChartLabels,
					datasets: [S.bar(data.map(colorFn), { label: label, data: data })]
				},
				options: {
					responsive: true,
					maintainAspectRatio: false,
					interaction: { mode: 'index', intersect: false },
					plugins: {
						legend: { display: false },
						tooltip: {
							callbacks: {
								label: function(ctx) {
									var raw = Math.round(Number(ctx.parsed.y) || 0);
									<%-- 손익 차트에서만 부호가 뜻이다. 배당은 늘 들어온 돈이라 부호를 붙이지 않는다. --%>
									<%-- 0 에는 방향이 없다 - 반올림 뒤에 판정한다. --%>
									var prefix = signed ? (raw > 0 ? '+' : (raw < 0 ? '-' : '')) : '';
									return ctx.dataset.label + ': ' + prefix + StockCharts.formatCurrency(Math.abs(raw));
								}
							}
						}
					},
					scales: {
						<%-- 눕히지 않고 건너뛴다 - 휴대폰 폭(400px)에서 50 도로 눕혀 축이 39px, 그림이 102px 였다(2026-10-28). --%>
						<%-- 넓은 화면에서 "2025.12 2026.01" 이 서로 붙어 한 줄로 읽혔다 - 사이를 띄운다(2026-12-22). --%>
						x: S.x({ ticks: { autoSkipPadding: 16 } }),
						y: S.y({ ticks: { callback: moneyTick } })
					}
				}
			});
		}

		<%-- 배당: 늘 들어오는 돈이라 한 가지 색. --%>
		drawActivityBar('activityDividendChart', 'activityDividendChartInst',
			activityChartSeriesLabels[0], activityChartDividend,
			function() { return S.alpha(S.colors.dividend, 0.7); }, false, activityChartEmptyNotes[0]);

		<%-- 실현손익: 부호가 곧 뜻이다 - 이익은 붉게, 손실은 푸르게(이 화면의 손익 색 관례). --%>
		drawActivityBar('activityRealizedChart', 'activityRealizedChartInst',
			activityChartSeriesLabels[1], activityChartRealized,
			function(v) { return Number(v) < 0 ? S.alpha(S.colors.loss, 0.7) : S.alpha(S.colors.profit, 0.7); }, true, activityChartEmptyNotes[1]);
		});
		}, 0);
	})();
	</script>
</div>
