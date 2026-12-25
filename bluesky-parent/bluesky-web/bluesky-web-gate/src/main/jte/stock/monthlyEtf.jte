@import io.github.luversof.boot.context.support.MessageUtil
@import java.math.BigDecimal
@import java.text.DecimalFormat
@import java.util.List
@import net.luversof.web.gate.stock.dto.view.MonthlyEtfRowView
@import net.luversof.web.gate.stock.service.MonthlyContributionPickSupport
@import net.luversof.web.gate.stock.service.MonthlyEtfViewSupport
@import net.luversof.web.gate.stock.util.StockFormatUtil
@import net.luversof.web.gate.stock.support.StockViewSupport
@import java.math.RoundingMode
@import java.text.MessageFormat
@import java.time.LocalDate
@import java.time.ZoneId
@import java.util.Map
@import java.util.function.Function
@import java.util.function.Predicate
@import java.util.regex.Pattern
@import net.luversof.web.gate.stock.dto.view.RecordDateBuyByView
@import net.luversof.web.gate.stock.util.StockPickBasisLabelUtil
@import net.luversof.web.gate.view.PageContext

<%-- 월배당 ETF 목록. 등록된 월배당 기준 데이터(프로필 + 지급 이력)로 만든 **종목 단위** 정보다.
     사용자 요청 2026-09-21: 내가 받을 배당금(시뮬레이터 월배당 탭)과 성격이 다르므로 화면을 나눴다.
     금액 · 수량 · 예상 배당금은 여기에 없다 - 보유 중인지만 표시한다. --%>
@param PageContext ctx = net.luversof.web.gate.view.PageContext.ANONYMOUS
@param List<MonthlyEtfRowView> monthlyEtfRows = List.of()
@param int monthlyEtfTotalCount = 0
@param long monthlyEtfHeldCount = 0L
@param long monthlyEtfMissingPayoutCount = 0L
@param String monthlyEtfSort = "display-order"
@param String monthlyEtfDirection = "asc"
@param String monthlyEtfKeyword = ""
@param BigDecimal monthlyEtfMinAnnualYield = null
@param String monthlyEtfPayoutWindow = ""
<%-- 지급 시기 칩의 개수(다른 조건은 그대로, 지급 시기만 바꿨을 때 남는 줄). 키 "" 는 전체. --%>
@param Map<String, Integer> monthlyEtfPayoutWindowCounts = Map.of()
@param String monthlyEtfHolding = "all"
@param String monthlyEtfAccount = ""
@param List<RecordDateBuyByView> monthlyEtfBuyBy = List.of()
@param List<MonthlyEtfViewSupport.MonthlyEtfPick> monthlyEtfPicks = List.of()
@param Map<String, MonthlyContributionPickSupport.ContributionPick> monthlyEtfContributionPicks = Map.of()
@param String monthlyEtfView = ""
<%-- 이번 매수 탭에서만 온다(종목코드 -> 점검 판정) --%>
@param Map<String, net.luversof.web.gate.stock.service.EtfCheckSupport.EtfCheck> monthlyEtfChecks = Map.of()
@param int monthlyEtfPeriod = 12
@param String monthlyEtfBasis = "dividend"
@param Map<String, MonthlyContributionPickSupport.ContributionCandidate> monthlyEtfCandidates = Map.of()
@param List<Integer> monthlyEtfPeriods = List.of(1, 3, 6, 12)

!{
	DecimalFormat amountFormat = StockFormatUtil.wonFormat();
	// 이번 매수 탭(view=contribution)은 살 종목만 다룬다 - 목록의 요약 · 좁히기 폼 · 눈여겨볼 종목은 전체 목록 탭에만 둔다(2026-12-23).
	boolean buying = "contribution".equals(monthlyEtfView);
	DecimalFormat percentFormat = new DecimalFormat("#,##0.00");
	DecimalFormat expenseFormat = new DecimalFormat("0.00##");
	String referenceManageUrl = "/stock/admin?tab=monthly-reference";
	String simulatorUrl = "/stock/simulator?tab=monthly-dividend";
	// 머리칸 정렬 링크는 화면의 필터를 함께 싣는다 - 안 그러면 정렬 한 번에 검색어 · 필터가 조용히 풀린다
	// (시뮬레이터 표에서 실제로 났던 일, 2026-09-13).
	String baseUrl = "/stock/monthly-etf?"
		+ (monthlyEtfKeyword == null || monthlyEtfKeyword.isBlank() ? ""
			: "keyword=" + java.net.URLEncoder.encode(monthlyEtfKeyword, java.nio.charset.StandardCharsets.UTF_8) + "&")
		+ (monthlyEtfMinAnnualYield == null ? "" : "minAnnualYield=" + monthlyEtfMinAnnualYield.toPlainString() + "&")
		+ (monthlyEtfPayoutWindow == null || monthlyEtfPayoutWindow.isBlank() ? "" : "payoutWindow=" + monthlyEtfPayoutWindow + "&")
		+ ("all".equals(monthlyEtfHolding) ? "" : "holding=" + monthlyEtfHolding + "&")
		+ (monthlyEtfAccount == null || monthlyEtfAccount.isBlank() ? "" : "account=" + monthlyEtfAccount + "&")
		+ (monthlyEtfView == null || monthlyEtfView.isBlank() ? "" : "view=" + monthlyEtfView + "&")
		+ ("dividend".equals(monthlyEtfBasis) ? "" : "basis=" + monthlyEtfBasis + "&")
		+ "period=" + monthlyEtfPeriod + "&";
	// 추천 기준 단추는 자기 기준만 갈아 끼운다(사용자 요청 2026-10-06) - 필터 · 보기 · 기간 · 정렬은 그대로.
	String basisBase = baseUrl.replaceAll("basis=[a-z]+&", "");
	String basisSortQuery = "sort=" + monthlyEtfSort + "&direction=" + monthlyEtfDirection;
	// 기간 단추는 자기 기간만 갈아 끼운다 - 나머지 필터와 정렬은 그대로 들고 간다.
	String periodQuery = baseUrl.substring("/stock/monthly-etf?".length())
		.replaceAll("period=[0-9]+&", "")
		+ "sort=" + monthlyEtfSort + "&direction=" + monthlyEtfDirection + "&";
	// 지급 시기 칩(2026-10-13 사용자 요청): 기준 주소에서 지급 시기만 빼고 정렬을 붙인다 - 다른 필터 · 보기 · 기간 · 정렬은 그대로.
	String windowChipBase = baseUrl.replaceAll("payoutWindow=[A-Z_]+&", "");
	String windowChipLabel = MessageUtil.getMessage("stock.monthly.etf.filter.payout.window");
	// 초기화는 보이는 필터만 비운다 - 폼 밖에서 고른 보기(이번 적립) · 지급 시기(칩) · 기간 · 정렬은 지킨다
	// (실측 2026-09-24: 이번 적립 보기에서 초기화를 누르면 전체 보기 · 기간 1년으로 튕겼다).
	String resetUrl = "/stock/monthly-etf?"
		+ (monthlyEtfPayoutWindow == null || monthlyEtfPayoutWindow.isBlank() ? "" : "payoutWindow=" + monthlyEtfPayoutWindow + "&")
		+ (monthlyEtfView == null || monthlyEtfView.isBlank() ? "" : "view=" + monthlyEtfView + "&")
		+ ("dividend".equals(monthlyEtfBasis) ? "" : "basis=" + monthlyEtfBasis + "&")
		+ "period=" + monthlyEtfPeriod + "&sort=" + monthlyEtfSort + "&direction=" + monthlyEtfDirection;
	String minAnnualYieldValue = monthlyEtfMinAnnualYield != null ? monthlyEtfMinAnnualYield.stripTrailingZeros().toPlainString() : "";
	// 숫자 열에서는 이름 앞에 폭 0(-ml-3 w-3)으로 그린다. 폭을 차지하면 정렬하는 순간 표가 상자를 넘어 마지막 열이 잘렸다.
	String directionIndicator = "asc".equals(monthlyEtfDirection) ? "▲" : "▼";
	String midMonthLabel = MessageUtil.getMessage("stock.page.dividend.monthly.reference.profile.payout.window.mid.month");
	String monthEndLabel = MessageUtil.getMessage("stock.page.dividend.monthly.reference.profile.payout.window.month.end");
	String otherWindowLabel = MessageUtil.getMessage("stock.page.dividend.monthly.reference.profile.payout.window.other");
	String unknownWindowLabel = MessageUtil.getMessage("stock.page.dividend.monthly.reference.profile.payout.window.unknown");
	String latestLabel = MessageUtil.getMessage("stock.simulator.monthly.table.cell.latest.short");
	String averageLabel = MessageUtil.getMessage("stock.simulator.monthly.table.cell.average.short");
	String trendLabel = MessageUtil.getMessage("stock.monthly.etf.table.cell.trend.short");
	// 추천 문구에 적는 기간 이름(기간 단추와 같은 말) - 2026-10-14 기간이 추천에 쓰이면서.
	String pickPeriodLabel = monthlyEtfPeriod == 12 ? MessageUtil.getMessage("stock.monthly.etf.period.year") : StockViewSupport.msg("stock.monthly.etf.period.month", monthlyEtfPeriod);
	// 위험 지표는 1 년 기준이다. 이력이 그만큼 없는 종목은 "언제부터" 를 적어야 "1 년 기준" 이 거짓이 되지 않는다.
	// 며칠 어긋나는 것까지 적으면 거의 모든 줄에 붙으므로, 한 달 넘게 모자랄 때만 적는다.
	LocalDate riskFullFrom = LocalDate.now(ZoneId.of("Asia/Seoul")).minusMonths(12).plusMonths(1);
	Predicate<LocalDate> riskPartial = from -> from.isAfter(riskFullFrom);
	String trendUnknownLabel = MessageUtil.getMessage("stock.monthly.etf.table.cell.trend.unknown");
	// 날짜는 한 덩어리로 둔다(사용자 요청 2026-09-30: "날짜 줄바꿈도 날짜만 묶어서"). 칸이 좁으면 "2024-12-/03" 처럼 하이픈에서 갈렸다.
	// 날짜 줄 전체를 묶으면 표가 1134 -> 1245px 로 넘친다(실측) - 날짜만 묶고 앞뒤 낱말은 흐르게 둔다.
	// 문장 속 날짜 자리({0})에 표식을 넣어 앞뒤를 가른다. 표식은 제어 문자라 메시지에 나올 일이 없다.
	String dateMark = String.valueOf((char) 1);
	Function<String, String[]> aroundDate = key -> {
		String[] parts = MessageFormat.format(MessageUtil.getMessage(key), dateMark).split(Pattern.quote(dateMark), -1);
		return parts.length == 2 ? parts : new String[] { parts[0], "" };
	};
	String[] listingDateParts = aroundDate.apply("stock.monthly.etf.table.cell.listing.date");
	String[] riskFromParts = aroundDate.apply("stock.monthly.etf.table.cell.risk.from");
	String[] periodBaseParts = aroundDate.apply("stock.monthly.etf.table.cell.period.base");
	String[] periodMissingParts = aroundDate.apply("stock.monthly.etf.table.cell.period.missing");
}

@template._layout.stockLayout(
	pageTitle = MessageUtil.getMessage("stock.page.monthly.etf.title"),
	ctx = ctx,
	contentStock = @`
		<div class="space-y-6">
			@template._components.pageHeader(title = MessageUtil.getMessage("stock.page.monthly.etf.title"), description = MessageUtil.getMessage("stock.page.monthly.etf.desc"))

			@template.stock.fragments.monthlyEtfTabs(current = buying ? "buy" : "list")

			<%-- 다음 분배금 기준일 · 매수 마감일(2026-10-20) - 필터와 무관해 결과 구역 밖. --%>
			@if(buying)
				@template.stock.fragments.recordDateBuyBy(rows = monthlyEtfBuyBy)
			@endif

			<%-- 결과 구역(요약 숫자 · 붙는 필터 줄 · 추천 · 표). 좁히기 폼 · 지급 시기 / 기간 / 추천 기준 칩 · 이번 적립 보기 · 정렬 머리 · 초기화는
			     페이지를 새로 부르지 않고 이 구역만 바꿔 끼운다(사용자 요청 2026-10-13 - 시뮬레이터와 같은 방식). 숫자는 서버가 다시 낸다.
			     show:none = 부스트 기본값(맨 위로)을 끈다. 주소는 갈아 끼운다(replace). 기간에 따라 요약 숫자도 달라질 수 있어 구역에 넣는다. --%>
			<div class="space-y-6" id="monthlyEtfResults" hx-target="#monthlyEtfResults" hx-select="#monthlyEtfResults" hx-swap="outerHTML show:none" hx-push-url="false" hx-replace-url="true" data-swap-announce="${buying ? MessageUtil.getMessage("stock.simulator.monthly.contribution.title") : MessageUtil.getMessage("stock.monthly.etf.section.table.title")}">
			@if(!buying)
			@template._components.ui.statStrip(inline = true, content = @`
				@template._components.ui.statCard(label = MessageUtil.getMessage("stock.monthly.etf.summary.count"), value = amountFormat.format(monthlyEtfTotalCount), amount = false, sub = MessageUtil.getMessage("stock.monthly.etf.summary.count.sub"))
				@template._components.ui.statCard(label = MessageUtil.getMessage("stock.monthly.etf.summary.held"), value = amountFormat.format(monthlyEtfHeldCount), amount = false, sub = MessageUtil.getMessage("stock.monthly.etf.summary.held.sub"))
				@if(monthlyEtfMissingPayoutCount > 0)
				@template._components.ui.statCard(label = MessageUtil.getMessage("stock.monthly.etf.summary.missing.payout"), value = amountFormat.format(monthlyEtfMissingPayoutCount), amount = false, sub = MessageUtil.getMessage("stock.monthly.etf.summary.missing.payout.sub"), tone = "warning")
				@endif
			`)
			@endif

			@template._components.card(bodyClass = "gap-5", cssClass = "", body = @`

				<%-- 표 제목·검색·기간 줄을 헤더 아래에 붙여 둔다(사용자 요청 2026-09-22). 목록이 21 행이 되면서
				     좁하려고 맨 위까지 되돌아가야 했고, 어느 표를 보는 중인지도 사라진다.
				     좁은 화면에서는 안 붙는다(main.css 참고). --%>
				<div class="table-filter-sticky space-y-3" hx-boost="true" data-swap-anchor-key="etf-filter">
					<div class="flex flex-col gap-3 md:flex-row md:items-start md:justify-between">
						<div class="space-y-2">
							<h2 class="card-title">${buying ? MessageUtil.getMessage("stock.simulator.monthly.contribution.title") : MessageUtil.getMessage("stock.monthly.etf.section.table.title")}</h2>
							@if(buying)
								<p class="text-sm leading-6 text-base-content/60" data-contribution-view-desc>${MessageUtil.getMessage("stock.monthly.etf.view.contribution.desc")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.view.contribution.desc.tip"))</p>
								@if(!"total".equals(monthlyEtfBasis))<p class="text-xs leading-5 text-base-content/60" data-pick-behind-note>${MessageUtil.getMessage("stock.monthly.etf.pick.behind")}</p>@endif
							@else
								<p class="text-sm leading-6 text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.section.table.desc")}</p>
							@endif
						</div>
						<div class="flex flex-wrap items-center gap-2 md:shrink-0">
							<a href="${referenceManageUrl}" class="btn btn-outline btn-sm h-auto max-w-full whitespace-normal" hx-boost="false">${MessageUtil.getMessage("stock.monthly.etf.manage")}</a>
							<a href="${simulatorUrl}" class="btn btn-sm h-auto max-w-full whitespace-normal btn-outline" hx-boost="false">${MessageUtil.getMessage("stock.monthly.etf.simulator.link")}</a>
						</div>
					</div>
					@if(!buying)
					<form method="get" action="/stock/monthly-etf" class="grid grid-cols-2 items-end gap-3 rounded-box bg-base-200/40 p-3 xl:grid-cols-5">
						<input type="hidden" name="sort" value="${monthlyEtfSort}" />
						<input type="hidden" name="direction" value="${monthlyEtfDirection}" />
						<%-- 기간도 이어진다 - 정렬 링크처럼(없으면 필터를 적용할 때마다 기간이 기본값으로 풀렸다, 2026-09-24). --%>
						<input type="hidden" name="period" value="${monthlyEtfPeriod}" />
						@if(!"dividend".equals(monthlyEtfBasis))<input type="hidden" name="basis" value="${monthlyEtfBasis}" />@endif
						<label class="form-control min-w-0 max-w-full">
							<div class="label py-1"><span class="label-text text-xs font-medium">${MessageUtil.getMessage("stock.monthly.etf.filter.keyword")}</span></div>
							<input name="keyword" type="search" value="${monthlyEtfKeyword}" placeholder="${MessageUtil.getMessage("stock.monthly.etf.filter.keyword.placeholder")}" class="input input-bordered input-sm w-full max-w-full" />
						</label>
						<label class="form-control min-w-0 max-w-full">
							<div class="label py-1"><span class="label-text text-xs font-medium">${MessageUtil.getMessage("stock.monthly.etf.filter.min.annual.yield")}</span></div>
							<input name="minAnnualYield" type="number" step="0.01" min="0" value="${minAnnualYieldValue}" class="input input-bordered input-sm w-full max-w-full" />
						</label>
						<%-- 지급 시기는 아래 칩 줄에서 고른다(사용자 결정 2026-10-13 - 시뮬레이터와 같이 칩만). 적용해도 풀리지 않게 지금 값을 싣는다. --%>
						@if(monthlyEtfPayoutWindow != null && !monthlyEtfPayoutWindow.isBlank())<input type="hidden" name="payoutWindow" value="${monthlyEtfPayoutWindow}" />@endif
						<label class="form-control min-w-0 max-w-full">
							<div class="label py-1"><span class="label-text text-xs font-medium">${MessageUtil.getMessage("stock.monthly.etf.filter.account")}</span></div>
						<%-- 과세표준 비중 10% 를 기준으로 가른다 - 적립 추천과 같은 규칙이다(사용자 요청 2026-09-22). --%>
						<select name="account" class="select select-bordered select-sm w-full max-w-full">
							<option value="" selected="${monthlyEtfAccount == null || monthlyEtfAccount.isBlank()}">${MessageUtil.getMessage("stock.monthly.etf.filter.account.all")}</option>
							<option value="BROKERAGE" selected="${"BROKERAGE".equals(monthlyEtfAccount)}">${MessageUtil.getMessage("stock.monthly.etf.filter.account.brokerage")}</option>
							<option value="PENSION" selected="${"PENSION".equals(monthlyEtfAccount)}">${MessageUtil.getMessage("stock.monthly.etf.filter.account.pension")}</option>
						</select>
					</label>
					<label class="form-control min-w-0 max-w-full">
						<div class="label py-1"><span class="label-text text-xs font-medium">${MessageUtil.getMessage("stock.monthly.etf.filter.holding")}</span></div>
							<select name="holding" class="select select-bordered select-sm w-full max-w-full">
								<option value="all" selected="${"all".equals(monthlyEtfHolding)}">${MessageUtil.getMessage("stock.monthly.etf.filter.holding.all")}</option>
								<option value="held" selected="${"held".equals(monthlyEtfHolding)}">${MessageUtil.getMessage("stock.monthly.etf.filter.holding.held")}</option>
								<option value="not-held" selected="${"not-held".equals(monthlyEtfHolding)}">${MessageUtil.getMessage("stock.monthly.etf.filter.holding.not.held")}</option>
							</select>
						</label>
						<div class="flex items-end gap-2">
							<button type="submit" class="btn btn-primary btn-sm max-sm:h-auto max-sm:min-h-0 max-sm:py-2 max-sm:whitespace-normal max-sm:break-keep max-sm:wrap-anywhere">${MessageUtil.getMessage("stock.monthly.etf.filter.apply")}</button>
							<%-- 필터 지우기 링크는 일부러 기준 주소(필터를 싣는 주소)를 쓰지 않는다. --%>
							<a data-filter-reset href="${resetUrl}" class="btn btn-sm max-sm:h-auto max-sm:min-h-0 max-sm:py-2 max-sm:whitespace-normal max-sm:break-keep max-sm:wrap-anywhere btn-outline">${MessageUtil.getMessage("stock.monthly.etf.filter.reset")}</a>
						</div>
					</form>
					@endif

					<%-- 기간을 고르는 단추 한 줄(사용자 결정 2026-09-21). 열을 여덟 개 더 늘리는 대신 한 번에 한 기준만 본다.
					     정렬도 이 기간을 따른다 - 주소에 period 를 싣고 다니므로 정렬 링크를 눌러도 기간이 풀리지 않는다. --%>
					<%-- 기간 · 추천 기준을 한 줄에(사용자 요청 2026-10-08: "추천 기준도 sticky") - 이 줄이 붙어 있으므로 표를 내려 봐도 기준을 바꿀 수 있다.
					     넓은 화면(1280px~)에서 한 줄로 접혀 붙은 줄이 높아지지 않는다. 표가 비면 고를 것이 없으니 기준 단추를 내지 않는다. --%>
					<%-- 칸 사이 gap-x-4: 지급 시기 칩을 더하자 1280px(붙는 폭의 시작)에서 gap-x-6 로는 974px 상자에 979px 이 들어가 두 줄이 되어 붙은 줄이 216 → 260px 이 됐다(실측 2026-10-13). --%>
					<div class="flex flex-wrap items-center gap-x-4 gap-y-2">
						<%-- 지급 시기 칩(2026-10-13 사용자 요청). 기타 · 미확인은 그런 종목이 있거나 지금 고른 값일 때만 낸다(평소엔 0 이라 칩만 늘어난다). --%>
						@if(!buying)
						<div class="flex flex-wrap items-center gap-2" role="group" aria-label="${windowChipLabel}" data-etf-window-chips>
							<span class="text-sm font-medium text-base-content/70">${windowChipLabel}</span>
							@for(String windowOption : List.of("", "MID_MONTH", "MONTH_END", "OTHER", "UNKNOWN"))
								!{boolean windowSelected = windowOption.equals(monthlyEtfPayoutWindow == null ? "" : monthlyEtfPayoutWindow);}
								!{Integer windowCount = monthlyEtfPayoutWindowCounts.get(windowOption);}
								@if(windowSelected || windowOption.isEmpty() || "MID_MONTH".equals(windowOption) || "MONTH_END".equals(windowOption) || (windowCount != null && windowCount > 0))
									!{String windowText = windowOption.isEmpty() ? MessageUtil.getMessage("stock.monthly.etf.filter.payout.window.all") : ("MID_MONTH".equals(windowOption) ? midMonthLabel : ("MONTH_END".equals(windowOption) ? monthEndLabel : ("OTHER".equals(windowOption) ? otherWindowLabel : unknownWindowLabel)));}
									<a href="${windowChipBase + (windowOption.isEmpty() ? "" : "payoutWindow=" + windowOption + "&") + basisSortQuery}" class="btn btn-sm h-auto min-h-8 whitespace-normal py-2 leading-snug break-keep ${windowSelected ? "btn-primary" : "btn-ghost border border-base-300"}" aria-current="${windowSelected ? "true" : null}" data-etf-window-chip="${windowOption.isEmpty() ? "all" : windowOption}">${windowText}@if(windowCount != null) <span class="tabular-nums">${String.valueOf(windowCount)}</span>@endif</a>
								@endif
							@endfor
						</div>
						@endif
						<div class="flex flex-wrap items-center gap-2" role="group" aria-label="${MessageUtil.getMessage("stock.monthly.etf.period.label")}">
							<span class="text-sm font-medium text-base-content/70">${MessageUtil.getMessage("stock.monthly.etf.period.label")}</span>
							@for(int periodOption : monthlyEtfPeriods)
								!{String periodLabel = periodOption == 12
								    ? MessageUtil.getMessage("stock.monthly.etf.period.year")
								    : StockViewSupport.msg("stock.monthly.etf.period.month", periodOption);}
								!{boolean periodSelected = periodOption == monthlyEtfPeriod;}
								<a data-period-option href="/stock/monthly-etf?${periodQuery}period=${periodOption}"
									class="btn btn-sm h-auto min-h-8 whitespace-normal py-2 leading-snug ${periodSelected ? "btn-primary" : "btn-ghost border border-base-300"}"
									aria-current="${periodSelected ? "true" : "false"}">${periodLabel}</a>
							@endfor
						</div>
						@if(monthlyEtfRows != null && !monthlyEtfRows.isEmpty() && (!monthlyEtfPicks.isEmpty() || !monthlyEtfContributionPicks.isEmpty() || !"dividend".equals(monthlyEtfBasis)))
						<div class="flex flex-wrap items-center gap-2" data-pick-basis="${monthlyEtfBasis}" role="group" aria-label="${MessageUtil.getMessage("stock.pick.basis.label")}">
							<span class="text-sm font-medium text-base-content/70">${MessageUtil.getMessage("stock.pick.basis.label")}</span>
							@for(String basisOption : List.of("dividend", "total", "stable", "steady"))
								<a href="${basisBase + ("dividend".equals(basisOption) ? "" : "basis=" + basisOption + "&") + basisSortQuery}" class="btn btn-sm h-auto min-h-8 whitespace-normal py-2 leading-snug break-keep ${basisOption.equals(monthlyEtfBasis) ? "btn-primary" : "btn-ghost border border-base-300"}" aria-current="${basisOption.equals(monthlyEtfBasis) ? "true" : null}" data-pick-basis-link="${basisOption}">${StockPickBasisLabelUtil.label(basisOption)}</a>
							@endfor
						</div>
						@endif
					</div>
				</div>

				@if(monthlyEtfRows == null || monthlyEtfRows.isEmpty())
					<div class="rounded-box border border-dashed border-base-300 bg-base-50 px-6 py-10 text-center">
						@if(monthlyEtfTotalCount > 0)
							<p class="text-lg font-semibold text-base-content">${MessageUtil.getMessage("stock.monthly.etf.empty.filtered.title")}</p>
							<p class="mt-2 text-sm leading-6 text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.empty.filtered.desc")}</p>
						@else
							<p class="text-lg font-semibold text-base-content">${MessageUtil.getMessage("stock.monthly.etf.empty.title")}</p>
							<p class="mt-2 text-sm leading-6 text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.empty.desc")}</p>
							<a href="${referenceManageUrl}" class="btn btn-primary btn-sm mt-4">${MessageUtil.getMessage("stock.monthly.etf.manage")}</a>
						@endif
					</div>
				@else
					<%-- 넓은 화면에서는 열 이름이 늘 보이게 머리글을 붙인다(사용자 요청 2026-09-22).
					     가로 스크롤 상자를 걷어내야 sticky 가 페이지에 붙는다 - main.css 의 .table-head-sticky 참고. --%>
					<%-- 지금 걸린 조건 안에서 고른 셋(사용자 결정 2026-09-22). 셈은 적립 추천과 같다 -
					     연배당에서 분배금이 줄어든 만큼 뺀다. 추세를 아직 모르는 종목은 뺀다. --%>
					<%-- 추천 기준(사용자 요청 2026-10-06: "etf 추천 기준을 다양하게"). 아래 "지금 눈여겨볼 종목" 과 자리별 적립 추천이 같은 기준을 쓴다.
					     후보는 기준과 상관없이 같고 셈만 바뀐다(MonthlyContributionPickSupport.Basis). --%>
					@if(!monthlyEtfPicks.isEmpty() || !monthlyEtfContributionPicks.isEmpty() || !"dividend".equals(monthlyEtfBasis))
						<%-- 기준 단추는 위 고정 줄(기간 옆)로 옮겼다(사용자 요청 2026-10-08) - 설명은 카드 옆에 남긴다. --%>
						<p class="text-xs leading-5 text-base-content/60" data-pick-basis-desc>${StockPickBasisLabelUtil.description(monthlyEtfBasis)}</p>
						<%-- 수익률 기간도 추천에 쓴다(사용자 요청 2026-10-14). 12 개월이 아니면 무엇이 그 기간을 따르고 무엇이 12 회 그대로인지 적는다. --%>
						@if(monthlyEtfPeriod != 12)
							<p class="text-xs leading-5 text-base-content/60" data-pick-period-note>${StockViewSupport.msg("stock.monthly.etf.pick.period.note", pickPeriodLabel, monthlyEtfPeriod)}</p>
						@endif
					@endif
					@if(!buying && !monthlyEtfPicks.isEmpty())
						<div class="rounded-box border border-base-300 bg-base-200/40 p-2 sm:p-4 space-y-3" data-etf-picks>
							<div class="flex flex-wrap items-baseline gap-x-2 gap-y-1">
								<h3 class="font-semibold">${MessageUtil.getMessage("stock.monthly.etf.pick.title")}</h3>
								@if("dividend".equals(monthlyEtfBasis))<p class="text-xs leading-5 text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.pick.desc")}</p>@endif
								@if(!"total".equals(monthlyEtfBasis))<p class="text-xs leading-5 text-base-content/60" data-pick-behind-note>${MessageUtil.getMessage("stock.monthly.etf.pick.behind")}</p>@endif
							</div>
							<div class="grid gap-3 sm:grid-cols-3">
							@for(int pickIndex = 0; pickIndex < monthlyEtfPicks.size(); pickIndex++)
								!{var pick = monthlyEtfPicks.get(pickIndex);}
								<div class="rounded-box bg-base-100 p-2 sm:p-3 space-y-1" data-etf-pick data-pick-symbol="${pick.row().stockItemSymbol()}">
									<div class="flex flex-wrap items-baseline gap-2">
										<span class="badge badge-sm badge-neutral badge-outline" data-pick-rank>${StockViewSupport.msg("stock.monthly.etf.pick.rank", pickIndex + 1)}</span>
										<%-- 지급 시기를 함께 적는다(사용자 요청 2026-09-23) - 월중과 월말은 적립하는 날이 다르다. --%>
										<span class="badge badge-sm badge-outline" data-pick-window="${pick.row().payoutWindow()}">${"MID_MONTH".equals(pick.row().payoutWindow()) ? midMonthLabel : ("MONTH_END".equals(pick.row().payoutWindow()) ? monthEndLabel : ("OTHER".equals(pick.row().payoutWindow()) ? otherWindowLabel : unknownWindowLabel))}</span>
										<span class="font-medium break-keep wrap-anywhere">@template.stock.fragments.stockItemLink(stockItemId = pick.row().stockItemId(), name = pick.row().stockItemName())</span>
									</div>
									<div class="text-xs text-base-content/60">${pick.row().stockItemSymbol()}</div>
									!{var pickCandidate = monthlyEtfCandidates.get(pick.row().stockItemSymbol());}
									<div class="flex flex-wrap items-baseline gap-1">
										<span class="text-lg font-semibold tabular-nums" data-pick-score>${"steady".equals(monthlyEtfBasis) && pickCandidate != null ? String.valueOf(pickCandidate.payoutCutCount()) : percentFormat.format(pick.score())}</span>
										<span class="text-xs text-base-content/60">${"total".equals(monthlyEtfBasis) ? MessageUtil.getMessage("stock.pick.basis.unit.total") : ("stable".equals(monthlyEtfBasis) ? MessageUtil.getMessage("stock.pick.basis.unit.stable") : ("steady".equals(monthlyEtfBasis) ? StockViewSupport.msg("stock.pick.basis.unit.steady", pickCandidate != null && pickCandidate.payoutCutCount() != null ? pickCandidate.payoutCutCount() : 0) : MessageUtil.getMessage("stock.monthly.etf.pick.score")))}</span>
									</div>
									<%-- 점수가 어떻게 나왔는지 뺄셈으로 적는다(사용자 요청 2026-09-30). 두 수는 점수를 낼 때와 똑같이 반올림한다. --%>
									!{BigDecimal pickCut = MonthlyContributionPickSupport.cutOf(pick.row().payoutTrendPct());}
									<%-- 배당 값은 후보의 것(고른 기간 - 2026-10-14). 후보가 없을 때만 행의 12 개월 값. --%>
									!{BigDecimal pickYieldValue = pickCandidate != null && pickCandidate.annualYieldPct() != null ? pickCandidate.annualYieldPct() : pick.row().annualYieldPct();}
									!{String pickYield = percentFormat.format(pickYieldValue.setScale(2, RoundingMode.HALF_UP));}
									<div class="text-xs text-base-content/60 tabular-nums" data-pick-basis>
										@if("total".equals(monthlyEtfBasis))
											@if(monthlyEtfPeriod == 12)${StockViewSupport.msg("stock.pick.basis.value.total", percentFormat.format(pick.score()), pickYield)}@else${StockViewSupport.msg("stock.pick.basis.value.total.period", percentFormat.format(pick.score()), pickYield, pickPeriodLabel, monthlyEtfPeriod)}@endif
										@elseif("steady".equals(monthlyEtfBasis) && pickCandidate != null)
											${StockViewSupport.msg("stock.pick.basis.value.steady", pickCandidate.payoutCutPairs(), pickCandidate.payoutCutCount(), percentFormat.format(pickCandidate.dividendScore()))}
										@elseif("stable".equals(monthlyEtfBasis))
											${StockViewSupport.msg("stock.pick.basis.value.stable", percentFormat.format(MonthlyContributionPickSupport.score(pickYieldValue, pick.row().payoutTrendPct())), percentFormat.format(pick.row().volatilityPct()), percentFormat.format(pick.score()))}
										@elseif(pickCut.signum() > 0)
											@if(monthlyEtfPeriod == 12)${StockViewSupport.msg("stock.monthly.etf.pick.basis", pickYield, percentFormat.format(pickCut), percentFormat.format(pick.score()))}@else${StockViewSupport.msg("stock.monthly.etf.pick.basis.period", pickYield, percentFormat.format(pickCut), percentFormat.format(pick.score()), monthlyEtfPeriod)}@endif
										@else
											@if(monthlyEtfPeriod == 12)${StockViewSupport.msg("stock.monthly.etf.pick.basis.nocut", pickYield, percentFormat.format(pick.score()))}@else${StockViewSupport.msg("stock.monthly.etf.pick.basis.nocut.period", pickYield, percentFormat.format(pick.score()), monthlyEtfPeriod)}@endif
										@endif
									</div>
									<%-- 총수익 기준 · 1년이면 바로 위 줄이 같은 숫자다 - 경고할 것이 있을 때만 적는다. --%>
									@if(pickCandidate != null && !("total".equals(monthlyEtfBasis) && monthlyEtfPeriod == 12 && pickCandidate.returnCheck() == MonthlyContributionPickSupport.ReturnCheck.PASS))
										@template.stock.fragments.pickReturnNote(candidate = pickCandidate)
									@endif
									!{var pickCheck = monthlyEtfChecks.get(pick.row().stockItemSymbol());}
									@if(pickCheck != null)
										<div class="mt-2">@template.stock.fragments.etfCheckVerdict(check = pickCheck)</div>
									@endif
								</div>
							@endfor
							</div>
							<%-- 점수 계산 방법(사용자 요청 2026-09-30). 카드마다 뺄셈이 적혀 있으니 여기서는 규칙과 예만 - 접어 둔다. --%>
							@if("dividend".equals(monthlyEtfBasis))
							<details class="text-xs leading-5 text-base-content/70" data-score-how>
								<summary class="cursor-pointer font-medium text-base-content/80">${MessageUtil.getMessage("stock.monthly.etf.pick.how.title")}</summary>
								<div class="mt-2 space-y-1">
									<p class="font-medium text-base-content/80" data-score-formula>${MessageUtil.getMessage("stock.monthly.etf.pick.how.formula")}</p>
									<p>${MessageUtil.getMessage("stock.monthly.etf.pick.how.cut")}</p>
									<p>${MessageUtil.getMessage("stock.monthly.etf.pick.how.why")}</p>
									<p class="tabular-nums">${MessageUtil.getMessage("stock.monthly.etf.pick.how.example")}</p>
									<p>${MessageUtil.getMessage("stock.monthly.etf.pick.how.missing")}</p>
									<p hx-boost="true" data-swap-anchor-key="etf-score"><a href="${baseUrl}sort=score&direction=desc" class="link link-hover" data-score-sort-link>${MessageUtil.getMessage("stock.monthly.etf.pick.how.sort")}</a></p>
								</div>
							</details>
							@endif
						</div>
					@endif

					<%-- 자리마다 하나(사용자 요청 2026-09-23 · 2026-09-30). 다음 지급일이 아니라 자리(지급 시기 x 계좌)로 가르고, 매수 마감이 가까운 자리를 위에 둔다. 언제까지 사야 하는지는 카드에 적는다. --%>
					@if(buying)
						!{var nextBuyBy = monthlyEtfBuyBy.stream().min(java.util.Comparator.comparing(RecordDateBuyByView::buyByDate)).orElse(null);}
						!{var buyByFormat = java.time.format.DateTimeFormatter.ofPattern(MessageUtil.getMessage("stock.monthly.etf.buyby.date.pattern"), org.springframework.context.i18n.LocaleContextHolder.getLocale());}
						<div class="grid gap-3 sm:grid-cols-2" data-contribution-compare-cards hx-boost="true" data-swap-anchor-key="etf-compare">
							!{Function<String, LocalDate> deadlineOf = window -> monthlyEtfBuyBy.stream().filter(row -> row.payoutWindow().equals(window)).map(RecordDateBuyByView::buyByDate).findFirst().orElse(LocalDate.MAX);}
							@for(var slotPick : monthlyEtfContributionPicks.values().stream().sorted(java.util.Comparator.comparing(pick -> deadlineOf.apply(pick.payoutWindow()))).toList())
								!{var slotBuyBy = monthlyEtfBuyBy.stream().filter(row -> row.payoutWindow().equals(slotPick.payoutWindow())).findFirst().orElse(null);}
								<div class="surface-inset p-3" data-contribution-compare-card="${slotPick.payoutWindow()}|${slotPick.account()}">
									<div class="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-base-content/60">
										<span class="font-medium">${"MID_MONTH".equals(slotPick.payoutWindow()) ? midMonthLabel : monthEndLabel} · ${"BROKERAGE".equals(slotPick.account()) ? MessageUtil.getMessage("stock.simulator.monthly.contribution.account.brokerage") : MessageUtil.getMessage("stock.simulator.monthly.contribution.account.pension")}</span>
										@if(slotBuyBy != null)
											<span class="tabular-nums" data-slot-buyby>${StockViewSupport.msg("stock.monthly.etf.buyby.until", slotBuyBy.buyByDate().format(buyByFormat))}</span>
											@if(slotBuyBy == nextBuyBy)<span class="badge badge-sm badge-primary badge-outline" data-slot-next>${MessageUtil.getMessage("stock.monthly.etf.buy.next")}</span>@endif
										@endif
									</div>
									<div class="mt-1 flex flex-wrap items-baseline gap-2"><span class="tabular-nums font-semibold">${slotPick.symbol()}</span><span class="text-sm leading-tight wrap-anywhere" data-slot-name>@template.stock.fragments.stockItemLink(stockItemId = monthlyEtfRows.stream().filter(row -> row.stockItemSymbol().equals(slotPick.symbol())).map(row -> row.stockItemId()).filter(java.util.Objects::nonNull).findFirst().orElse(null), name = slotPick.name())</span></div>
									<%-- 점수만 보여 주면 무슨 수인지 알 수 없다 - 연배당과 추세를 함께 적는다. --%>
									<div class="mt-2 text-xs text-base-content/70" data-contribution-basis>${StockViewSupport.msg("stock.simulator.monthly.contribution.basis", percentFormat.format(slotPick.annualYieldPct()), slotPick.payoutTrendPct() == null ? MessageUtil.getMessage("stock.simulator.monthly.contribution.trend.unknown") : (slotPick.payoutTrendPct().signum() > 0 ? "+" : "") + percentFormat.format(slotPick.payoutTrendPct()) + "%")}</div>
									@template.stock.fragments.pickReturnNote(candidate = slotPick.candidate(), better = slotPick.betterReturn())
									!{var slotCheck = monthlyEtfChecks.get(slotPick.symbol());}
									@if(slotCheck != null)
										<div class="mt-2">@template.stock.fragments.etfCheckVerdict(check = slotCheck)</div>
									@endif
									@template.stock.fragments.contributionCompare(pick = slotPick, percentFormat = percentFormat)
								</div>
							@endfor
						</div>
					@endif

					<div class="overflow-x-auto table-head-sticky">
						<table class="table data-table phone-tight print-tight" data-monthly-etf-table aria-label="${MessageUtil.getMessage("stock.monthly.etf.section.table.title")}">
							<%-- 오른쪽 정렬 머리글의 링크는 상자(inline-flex)로 두지 않는다 - 두 줄 이름이면 설명 아이콘이 혼자 셋째 줄로 떨어진다(2026-12-22). --%>
							<thead hx-boost="true" data-swap-anchor-key="etf-thead">
								<tr>
									<%-- 고르는 데 쓰는 값(수익률 · 점수 · 위험)을 앞에, 참고 값(분배금 · 과세 · 보수)을 뒤에 둔다 - 좁은 창에서는 앞 몇 열만 보인다. --%>
									<%-- 종목 열 최소 폭 9rem -> 8rem(2026-09-30): 영어 1440px 표가 상자를 5px 넘었다(열 최소 폭 합 N / 상자 N). 긴 종목명은 원래 줄을 바꾼다. --%>
									<th scope="col" class="min-w-[7.75rem] align-bottom" aria-sort="${"symbol".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=symbol&direction=${"symbol".equals(monthlyEtfSort) && "asc".equals(monthlyEtfDirection) ? "desc" : "asc"}" class="link link-hover inline-flex items-center gap-1 font-medium">
											<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.item")}</span>
											@if("symbol".equals(monthlyEtfSort))<span class="text-xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif
										</a>
									</th>
									<th scope="col" data-keep-words class="align-bottom" aria-sort="${"payout-window".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=payout-window&direction=${"payout-window".equals(monthlyEtfSort) && "asc".equals(monthlyEtfDirection) ? "desc" : "asc"}" class="link link-hover inline-flex items-center gap-1 font-medium">
											<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.payout.window")}</span>
											@if("payout-window".equals(monthlyEtfSort))<span class="text-xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif
										</a>
									</th>
									<th scope="col" class="align-bottom text-right" aria-sort="${"annual-yield".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=annual-yield&direction=${"annual-yield".equals(monthlyEtfSort) && "desc".equals(monthlyEtfDirection) ? "asc" : "desc"}" class="link link-hover">
											@if("annual-yield".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.yield")}</span>
										</a>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.criteria.two"))
										<div class="text-2xs font-normal text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.header.yield.desc")}</div>
									</th>
									<%-- 점수 열(사용자 요청 2026-09-30: "점수 기준에 대한 설명도 추가해주고 점수 기준으로 정렬해서 볼 수 있으면").
									     "지금 눈여겨볼 종목" 과 같은 셈 - 바로 왼쪽 연배당에서 분배금이 줄어든 만큼 뺀다. 칸 안에 그 뺄셈을 적는다. --%>
									<th scope="col" class="align-bottom text-right" aria-sort="${"score".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}" data-score-header>
										<a href="${baseUrl}sort=score&direction=${"score".equals(monthlyEtfSort) && "desc".equals(monthlyEtfDirection) ? "asc" : "desc"}" class="link link-hover">
											@if("score".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.score")}</span>
										</a>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.table.header.score.help"))
										<div class="text-2xs font-normal text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.header.score.desc")}</div>
									</th>
									<th scope="col" class="align-bottom text-right" aria-sort="${"period-price".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=period-price&direction=${"period-price".equals(monthlyEtfSort) && "desc".equals(monthlyEtfDirection) ? "asc" : "desc"}" class="link link-hover">
											@if("period-price".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.period.price")}</span>
										</a>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.table.header.period.price.help"))
									</th>
									<th scope="col" class="align-bottom text-right" aria-sort="${"period-total".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=period-total&direction=${"period-total".equals(monthlyEtfSort) && "desc".equals(monthlyEtfDirection) ? "asc" : "desc"}" class="link link-hover">
											@if("period-total".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.period.total")}</span>
										</a>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.table.header.period.total.help"))
										<div class="text-2xs font-normal text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.header.period.total.desc")}</div>
									</th>
									<th scope="col" class="align-bottom text-right" aria-sort="${"max-drawdown".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=max-drawdown&direction=${"max-drawdown".equals(monthlyEtfSort) && "desc".equals(monthlyEtfDirection) ? "asc" : "desc"}" class="link link-hover">
											@if("max-drawdown".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.drawdown")}</span>
										</a>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.table.header.drawdown.help"))
										<div class="text-2xs font-normal text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.header.drawdown.desc")}</div>
									</th>
									<th scope="col" data-keep-words class="align-bottom text-right" aria-sort="${"volatility".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=volatility&direction=${"volatility".equals(monthlyEtfSort) && "desc".equals(monthlyEtfDirection) ? "asc" : "desc"}" class="link link-hover">
											@if("volatility".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.volatility")}</span>
										</a>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.table.header.volatility.help"))
										<div class="text-2xs font-normal text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.header.volatility.desc")}</div>
									</th>
									<th scope="col" class="align-bottom text-right" aria-sort="${"monthly-dividend".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=monthly-dividend&direction=${"monthly-dividend".equals(monthlyEtfSort) && "desc".equals(monthlyEtfDirection) ? "asc" : "desc"}" class="link link-hover">
											@if("monthly-dividend".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.dividend.per.share")}</span>
										</a>
										<%-- 계산 설명은 아래 "이 숫자는 이렇게 만듭니다" 까지 내려가지 않게 제목 옆 툴팁으로도 준다(사용자 요청 2026-11-30). 정렬 링크 밖에 둔다 - 안에 두면 아이콘을 눌러도 정렬된다. --%>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.criteria.one"))
									</th>
									<th scope="col" class="align-bottom text-right" aria-sort="${"taxable-base".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=taxable-base&direction=${"taxable-base".equals(monthlyEtfSort) && "asc".equals(monthlyEtfDirection) ? "desc" : "asc"}" class="link link-hover">
											@if("taxable-base".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.taxable")}</span>
										</a>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.table.header.taxable.help"))
									</th>
									<th scope="col" class="align-bottom text-right print:portrait:hidden" aria-sort="${"expense-ratio".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=expense-ratio&direction=${"expense-ratio".equals(monthlyEtfSort) && "asc".equals(monthlyEtfDirection) ? "desc" : "asc"}" class="link link-hover">
											@if("expense-ratio".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.expense.ratio")}</span>
										</a>
										@template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.table.header.expense.ratio.help"))
										<div class="text-2xs font-normal text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.header.expense.ratio.desc")}</div>
									</th>
									<th scope="col" class="align-bottom text-right">${MessageUtil.getMessage("stock.monthly.etf.table.header.price")} @template._components.ui.infoTip(desc = MessageUtil.getMessage("stock.monthly.etf.criteria.three"))</th>
									<th scope="col" class="align-bottom text-right print:portrait:hidden" aria-sort="${"payout-count".equals(monthlyEtfSort) ? ("asc".equals(monthlyEtfDirection) ? "ascending" : "descending") : "none"}">
										<a href="${baseUrl}sort=payout-count&direction=${"payout-count".equals(monthlyEtfSort) && "desc".equals(monthlyEtfDirection) ? "asc" : "desc"}" class="link link-hover">
											@if("payout-count".equals(monthlyEtfSort))<span class="-ml-3 inline-block w-3 text-2xs text-base-content/60" aria-hidden="true">${directionIndicator}</span>@endif<span>${MessageUtil.getMessage("stock.monthly.etf.table.header.history")}</span>
										</a>
									</th>
								</tr>
							</thead>
							<tbody>
								@for(MonthlyEtfRowView row : monthlyEtfRows)
									!{String windowLabel = "MID_MONTH".equals(row.payoutWindow()) ? midMonthLabel : ("MONTH_END".equals(row.payoutWindow()) ? monthEndLabel : ("OTHER".equals(row.payoutWindow()) ? otherWindowLabel : unknownWindowLabel));}
									<tr data-monthly-etf-row data-symbol="${row.stockItemSymbol()}">
										<%-- 시세가 없는 종목은 현재가 0 원이다. 그대로 두면 "수익률 0.00%" 가 사실처럼 읽힌다(실측 2026-09-21:
										     한 ETF가 이력 2 건인데 0.00%). 값이 없으면 '-' 로 적고 까닭을 함께 말한다. --%>
										!{boolean priceKnown = row.currentPrice() != null && row.currentPrice().signum() > 0;}
										!{boolean priceStale = priceKnown && MonthlyEtfViewSupport.priceStale(row.currentPriceDate(), LocalDate.now(ZoneId.of("Asia/Seoul")));}
										<th scope="row" class="align-top font-medium">
											<div class="flex items-center gap-2 whitespace-nowrap print:flex-wrap print:gap-x-1 print:gap-y-0">
												<span class="date-whole">${row.stockItemSymbol()}</span>
												@if(row.held())
													<span class="badge badge-primary tooltip badge-sm badge-outline" data-held-badge data-tip="${MessageUtil.getMessage("stock.monthly.etf.table.cell.held.title")}">${MessageUtil.getMessage("stock.monthly.etf.table.cell.held")}<span class="sr-only"> ${MessageUtil.getMessage("stock.monthly.etf.table.cell.held.title")}</span></span>
												@endif
												@if(!row.active())
													<span class="badge badge-sm badge-outline" data-inactive-badge>${MessageUtil.getMessage("stock.monthly.etf.table.cell.inactive")}</span>
												@endif
											</div>
											<div class="mt-1 font-normal leading-tight text-base-content/70">@template.stock.fragments.stockItemLink(stockItemId = row.stockItemId(), name = row.stockItemName())</div>
											<%-- 이번 적립 자리(시뮬레이터 월배당 탭의 4자리 추천과 같은 답 - 같은 코드로 낸다). --%>
											!{var contributionPick = monthlyEtfContributionPicks.get(row.stockItemSymbol());}
											@if(contributionPick != null)
												<div class="mt-1"><span class="badge badge-sm badge-primary whitespace-normal h-auto badge-outline" data-contribution-pick="${contributionPick.payoutWindow()}|${contributionPick.account()}">${StockViewSupport.msg("stock.monthly.etf.table.cell.contribution", "MID_MONTH".equals(contributionPick.payoutWindow()) ? midMonthLabel : monthEndLabel, "BROKERAGE".equals(contributionPick.account()) ? MessageUtil.getMessage("stock.simulator.monthly.contribution.account.brokerage") : MessageUtil.getMessage("stock.simulator.monthly.contribution.account.pension"))}</span></div>
											@endif
										</th>
										<td class="align-top" data-keep-line>${windowLabel}</td>
										<td class="align-top text-right max-lg:min-w-22">
											<div class="space-y-1 tabular-nums">
												@if(priceKnown)
													<div class="font-semibold" data-annual-yield>${percentFormat.format(row.annualYieldPct() != null ? row.annualYieldPct() : BigDecimal.ZERO)}%</div>
													<div class="text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.cell.monthly.yield")} ${percentFormat.format(row.monthlyYieldPct() != null ? row.monthlyYieldPct() : BigDecimal.ZERO)}%</div>
												@else
													<%-- 수익률은 현재가로 나눈 값이라 시세가 없으면 만들 수 없다 - 0% 라고 적지 않는다. --%>
													<div class="text-base-content/60" data-yield-unknown>${MessageUtil.getMessage("stock.monthly.etf.table.cell.yield.unknown")}</div>
												@endif
											</div>
										</td>
										<%-- 점수 = 연배당 - 분배금 감소. 두 수를 따로 반올림해 빼므로 적힌 뺄셈이 그대로 맞는다.
										     못 내면 0 이 아니라 까닭(시세 없음 · 지급 6 회 미만)을 적는다 - 빈 칸이 "가장 낮은 점수" 로 읽히면 안 된다. --%>
										!{BigDecimal rowScore = MonthlyEtfViewSupport.scoreOf(row);}
										<td class="align-top text-right break-keep" data-score-cell>
											@if(rowScore != null)
												!{BigDecimal rowCut = MonthlyContributionPickSupport.cutOf(row.payoutTrendPct());}
												!{String rowYield = percentFormat.format(row.annualYieldPct().setScale(2, RoundingMode.HALF_UP));}
												<div class="font-semibold tabular-nums" data-score>${percentFormat.format(rowScore)}</div>
												@if(rowCut.signum() > 0)
													<div class="text-2xs tabular-nums text-base-content/60" data-score-basis>${rowYield} − ${percentFormat.format(rowCut)}<span class="sr-only"> ${StockViewSupport.msg("stock.monthly.etf.table.cell.score.basis", rowYield, percentFormat.format(rowCut))}</span></div>
												@else
													<div class="text-2xs text-base-content/60" data-score-no-cut>${MessageUtil.getMessage("stock.monthly.etf.table.cell.score.no.cut")}</div>
												@endif
											@elseif(!priceKnown)
												<div class="text-base-content/60" data-score-missing>${MessageUtil.getMessage("stock.monthly.etf.table.cell.yield.unknown")}</div>
											@else
												<div class="text-base-content/60" data-score-missing>${MessageUtil.getMessage("stock.monthly.etf.table.cell.score.unknown")}</div>
											@endif
										</td>
										<%-- 고른 기간의 수익률. 이력이 그 기간을 못 덮으면 값이 없다 - 그때는 언제부터 있는지 적는다. --%>
										!{boolean periodKnown = row.periodPriceReturnPct() != null && row.periodTotalReturnPct() != null;}
										<td class="align-top text-right">
											@if(periodKnown)
												<div class="font-semibold ${row.periodPriceReturnPct().signum() > 0 ? "text-profit" : (row.periodPriceReturnPct().signum() < 0 ? "text-loss" : "text-base-content/60")}" data-period-price>${StockFormatUtil.signedPct(row.periodPriceReturnPct(), 2)}</div>
												@if(row.periodBaseDate() != null)
													
													<div class="break-keep text-2xs text-base-content/60" data-period-base>${periodBaseParts[0]}<span class="whitespace-nowrap date-whole">${String.valueOf(row.periodBaseDate())}</span><wbr>${periodBaseParts[1]}</div>
												@endif
											@else
												<div class="text-base-content/60" data-period-missing>@if(row.priceHistoryStartDate() != null)${periodMissingParts[0]}<span class="whitespace-nowrap date-whole">${String.valueOf(row.priceHistoryStartDate())}</span><wbr>${periodMissingParts[1]}@else${MessageUtil.getMessage("stock.monthly.etf.table.cell.yield.unknown")}@endif</div>
											@endif
										</td>
										<td class="align-top text-right">
											@if(periodKnown)
												<div class="font-semibold ${row.periodTotalReturnPct().signum() > 0 ? "text-profit" : (row.periodTotalReturnPct().signum() < 0 ? "text-loss" : "text-base-content/60")}" data-period-total>${StockFormatUtil.signedPct(row.periodTotalReturnPct(), 2)}</div>
											@else
												<div class="text-base-content/60">-</div>
											@endif
										</td>
										<%-- 최근 1 년 위험(사용자 결정 2026-09-22). 합산 수익률만 보면 "어떻게 벌었는지" 를 못 본다 -
										     실측: 합산 +165% 인 종목이 그 사이 전고점에서 43.1% 빠졌다. 이력이 1 년을 못 덮으면 언제부터인지 적는다. --%>
										<td class="align-top text-right">
											@if(row.maxDrawdownPct() != null)
												<div class="font-semibold ${row.maxDrawdownPct().signum() < 0 ? "text-loss" : "text-base-content/60"}" data-max-drawdown>${percentFormat.format(row.maxDrawdownPct())}%</div>
												@if(row.riskFromDate() != null && riskPartial.test(row.riskFromDate()))
													<div class="text-2xs text-base-content/60" data-risk-from>${riskFromParts[0]}<span class="whitespace-nowrap date-whole">${String.valueOf(row.riskFromDate())}</span><wbr>${riskFromParts[1]}</div>
												@endif
											@else
												<div class="text-base-content/60" data-risk-missing>${MessageUtil.getMessage("stock.monthly.etf.table.cell.risk.unknown")}</div>
											@endif
										</td>
										<td class="align-top text-right">
											@if(row.volatilityPct() != null)
												<div class="tabular-nums" data-volatility>${percentFormat.format(row.volatilityPct())}%</div>
											@else
												<div class="text-base-content/60">-</div>
											@endif
										</td>
										<td class="align-top text-right max-lg:min-w-28">
											<div class="space-y-1 tabular-nums">
												<div><span class="mr-1 text-2xs text-base-content/60">${averageLabel}</span><span class="amount-value">${StockFormatUtil.fullKrw(row.averageDividendPerShare1y(), 2)}</span></div>
												<div class="text-base-content/80"><span class="mr-1 text-2xs text-base-content/60">${latestLabel}</span><span class="amount-value">${StockFormatUtil.fullKrw(row.latestDividendPerShare(), 2)}</span></div>
												<%-- 분배금 추세(사용자 결정 2026-09-22): 최근 3 회 평균을 바로 위 1 년 평균과 견준다. 연배당 수익률은 1 년 평균으로
												     내는 값이라 최근 삭감을 앞쪽 큰 분배금이 가려 준다 - 그 삭감이 여기서 드러난다(실측: 한 ETF -23.3%).
												     이력이 여섯 회에 못 미치면 0% 대신 "이력 부족" 이라 적는다. 0 은 "안정적" 으로 읽혀 거짓이 된다.
												     금액과 증감률은 두 줄로 놓는다(사용자 결정 2026-09-22). 한 줄로 두면 이 칸이 106 → 196px 로 벌어져
												     1440px 넘침이 24 → 114px 가 됐다(실측). 두 줄이면 116px · 넘침 35px 이고 행만 20px 높아진다. --%>
												<div class="2xl:whitespace-nowrap">
													<span class="mr-1 text-2xs text-base-content/60">${trendLabel}</span>
													@if(row.payoutTrendPct() != null && row.averageDividendPerShare3m() != null)
														!{String trendBasis = StockViewSupport.msg("stock.monthly.etf.table.cell.trend.title", StockFormatUtil.fullKrw(row.averageDividendPerShare3m(), 2), StockFormatUtil.fullKrw(row.averageDividendPerShare1y(), 2));}
														<span class="amount-value tooltip" data-tip="${trendBasis}">${StockFormatUtil.fullKrw(row.averageDividendPerShare3m(), 2)}</span>
														<span class="block font-medium ${row.payoutTrendPct().signum() > 0 ? "text-profit" : (row.payoutTrendPct().signum() < 0 ? "text-loss" : "text-base-content/60")} tooltip" data-payout-trend data-tip="${trendBasis}">(${row.payoutTrendPct().signum() > 0 ? "+" : ""}${percentFormat.format(row.payoutTrendPct())}%)<span class="sr-only"> ${trendBasis}</span></span>
													@else
														<span class="text-base-content/60" data-payout-trend-missing>${trendUnknownLabel}</span>
													@endif
												</div>
											</div>
										</td>
										<td class="align-top text-right max-lg:min-w-24">
											<div class="space-y-1 tabular-nums">
												@if(row.averageTaxableBaseRatio1y() == null)<div><span class="text-base-content/60" data-taxable-unknown>${MessageUtil.getMessage("stock.monthly.taxable.unknown")}</span></div>@else<div>${percentFormat.format(row.averageTaxableBaseRatio1y())}%</div>@endif
												<div class="text-base-content/60"><span class="mr-1 text-2xs">${MessageUtil.getMessage("stock.monthly.etf.table.cell.taxable.per.share")}</span>@if(row.averageTaxableBasePerShare1y() == null)<span class="text-base-content/60" data-taxable-unknown>${MessageUtil.getMessage("stock.monthly.taxable.unknown")}</span>@else<span class="amount-value">${StockFormatUtil.fullKrw(row.averageTaxableBasePerShare1y(), 2)}</span>@endif</div>
											</div>
										</td>
										<%-- 총보수(연) · 상장일(2026-09-28). 운용사가 적은 자릿수 그대로(0.09% · 0.0795%) - 두 자리로 자르면 서로 다른 보수가 같아 보인다.
										     모르면 0% 가 아니라 "미확인" 이다(0 은 보수 없음으로 읽힌다). --%>
										<td class="align-top text-right print:portrait:hidden">
											<div class="space-y-1 tabular-nums">
												@if(row.totalExpenseRatioPct() != null)
													<div data-expense-ratio>${expenseFormat.format(row.totalExpenseRatioPct())}%</div>
												@else
													<div class="text-base-content/60" data-expense-missing>${MessageUtil.getMessage("stock.monthly.etf.table.cell.expense.unknown")}</div>
												@endif
												@if(row.listingDate() != null)
													<div class="text-2xs text-base-content/60" data-listing-date>${listingDateParts[0]}<span class="whitespace-nowrap date-whole">${String.valueOf(row.listingDate())}</span><wbr>${listingDateParts[1]}</div>
												@endif
											</div>
										</td>
										<td class="align-top text-right">
											<div class="space-y-1 tabular-nums">
												@if(priceKnown)
													<div class="amount-value">${StockFormatUtil.fullKrw(row.currentPrice(), 0)}</div>
													@if(row.currentPriceDate() != null)
														<div class="text-2xs ${priceStale ? "text-warning" : "text-base-content/60"}" data-price-date><span class="whitespace-nowrap date-whole">${row.currentPriceDate().toString()}</span>@if(priceStale) ${MessageUtil.getMessage("stock.monthly.etf.table.cell.price.stale")}@endif</div>
													@endif
												@else
													<div class="text-base-content/60" data-price-missing>${MessageUtil.getMessage("stock.monthly.etf.table.cell.price.missing")}</div>
												@endif
											</div>
										</td>
										<td class="align-top text-right print:portrait:hidden">
											<div class="space-y-1 tabular-nums">
												<div>${StockViewSupport.msg("stock.monthly.etf.table.cell.payout.count", row.payoutCount())}</div>
												@if(row.latestPayDate() != null)
													<div class="text-2xs text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.cell.latest.pay.date")} <span class="whitespace-nowrap date-whole">${row.latestPayDate().toString()}</span></div>
												@endif
												@if(row.lastVerifiedDate() != null)
													<div class="text-2xs text-base-content/60">${MessageUtil.getMessage("stock.monthly.etf.table.cell.verified")} <span class="whitespace-nowrap date-whole">${row.lastVerifiedDate().toString()}</span></div>
												@endif
												@if(row.sourceUrl() != null && !row.sourceUrl().isBlank())
													<div class="text-2xs"><a class="link link-hover" href="${row.sourceUrl()}" target="_blank" rel="noopener noreferrer" aria-label="${row.stockItemName() + " " + MessageUtil.getMessage("stock.monthly.etf.table.cell.source") + " (" + MessageUtil.getMessage("common.label.opens.new.window") + ")"}">${MessageUtil.getMessage("stock.monthly.etf.table.cell.source")}</a></div>
												@endif
											</div>
										</td>
									</tr>
								@endfor
							</tbody>
						</table>
					</div>
				@endif
			`)
			</div>

		</div>
	`
)
